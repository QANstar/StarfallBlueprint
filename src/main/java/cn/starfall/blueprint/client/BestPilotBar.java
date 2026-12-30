package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestPilotLayout;
import cn.starfall.blueprint.BestMechNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Cockpit selections are local and never refer to a player inventory index. */
final class BestPilotBar {
    static int slot;
    private static int style, captionTicks;
    private static String lastCaption = "";
    private static boolean leftHeld, rightHeld;
    static String styleLabel() { return style == 0 ? "标准" : style == 1 ? "半透明" : "简洁"; }
    static void cycleStyle() { style = (style + 1) % 3; }
    private static double speed, vertical;
    private static final int WHITE = 0xffeef9fa, GOLD = 0xffffbf71;
    private static final int[] choices = new int[9];
    private static final java.util.Map<java.util.UUID, SavedBar> SAVED = new java.util.HashMap<>();
    private static java.util.UUID activeMechId;
    private static int sent, duration;
    private record SavedBar(int slot, int[] choices) {}
    private static void saveCurrent() {
        if (activeMechId != null) SAVED.put(activeMechId, new SavedBar(slot, choices.clone()));
    }
    static Component gearName(int id) {
        return Component.translatable("item.starfall_blueprint."+BestPilotLayout.key(id));
    }
    static void drawSlot(GuiGraphics g, BestMechEntity m, int index, int x, int y) {
        int id=choice(m,index), mask=m.pilotMask(index);
        int glyph=id==BestPilotLayout.EMPTY_ID && mask!=0 ? Integer.numberOfTrailingZeros(mask) : id;
        HangarGlyph.pilot(glyph).draw(g,x,y,id==BestPilotLayout.EMPTY_ID);
        if (Integer.bitCount(m.pilotOptions(index))>1) {
            int color=accent(m);
            g.fill(x+12,y-1,x+14,y+1,color);
            g.fill(x+15,y-1,x+17,y+1,color);
        }
    }
    static int choice(BestMechEntity m, int index) {
        int options = m.pilotOptions(index);
        if (options == 0) return BestPilotLayout.EMPTY_ID;
        if ((options & (1 << choices[index])) != 0) return choices[index];
        int installed = options & (BestPilotLayout.bit(m.baseArm()) | BestPilotLayout.bit(m.baseWeapon()));
        return Integer.numberOfTrailingZeros(installed == 0 ? options : installed);
    }
    static void choose(BestMechEntity m, int id) {
        if ((m.pilotOptions(slot) & (1 << id)) != 0) {
            choices[slot] = id;
            captionTicks = 50;
            saveCurrent();
        }
    }
    static void cycleKey(BestMechEntity m, Minecraft mc) {
        var key = BestMechClient.CYCLE;
        boolean click = false;
        while (key.consumeClick()) click = true;
        if (m == null || mc.screen != null || mc.isPaused()) { duration = 0; return; }
        int mask = m.pilotOptions(slot) & (BestPilotLayout.TOOLS | BestPilotLayout.WEAPONS);
        if (key.isDown()) {
            if (++duration == 6 && mask != 0) mc.setScreen(new BestGearWheel(m, mask));
        } else {
            if ((click || duration > 0 && duration < 6) && mask != 0) {
                int higher = mask & (-1 << (choice(m, slot) + 1));
                choose(m, Integer.numberOfTrailingZeros(higher == 0 ? mask : higher));
            }
            duration = 0;
        }
    }

    static void reset(BestMechEntity mech) {
        saveCurrent();
        if (mech != null) {
            activeMechId = mech.getUUID();
            SavedBar prev = SAVED.get(activeMechId);
            if (prev != null) {
                slot = Math.clamp(prev.slot(), 0, 8);
                System.arraycopy(prev.choices(), 0, choices, 0, 9);
            } else {
                slot = 0;
                java.util.Arrays.fill(choices, -1);
            }
        } else {
            activeMechId = null;
        }
        sent = -1;
        duration = 0;
        speed = vertical = 0;
        leftHeld = rightHeld = true;
        lastCaption = "";
        captionTicks = mech != null ? 55 : 0;
    }

    static void select(int index) {
        if (slot != index) {
            duration = 0;
            captionTicks = 50;
        }
        slot = index;
        saveCurrent();
        var options = Minecraft.getInstance().options;
        leftHeld = options.keyAttack.isDown();
        rightHeld = options.keyUse.isDown();
    }

    static int activeRangedId(BestMechEntity m) {
        if (m == null) return -1;
        int id = choice(m, slot);
        return (id >= 14 && id <= 18) ? id : -1;
    }

    static boolean isRangedAiming(BestMechEntity m) {
        if (m == null) return false;
        var mc = Minecraft.getInstance();
        return mc.screen == null && !mc.isPaused() && activeRangedId(m) >= 0 && mc.options.keyUse.isDown();
    }

    static double aimFovScale(BestMechEntity m) {
        return switch (activeRangedId(m)) {
            case 15 -> 0.34; // Sniper: high-power optic
            case 18 -> 0.42; // Railgun: long-range accelerator optic
            case 16 -> 0.58; // Laser: precision targeting zoom
            case 14 -> 0.68; // Machine gun: tight tactical zoom
            case 17 -> 0.72; // Missile pod: wide lock-on zoom
            default -> 1.0;
        };
    }

    private static void send(int action) {
        PacketDistributor.sendToServer(new BestMechNetworking.Action(action));
    }

    static int input(BestMechEntity m, boolean left, boolean right) {
        if (captionTicks > 0) captionTicks--;
        String switchState = slot + ":" + choice(m, slot) + ":" + m.missileMode().code() + ":" + m.weaponModes() + ":" + m.shieldEnabled() + ":" + (m.liftTargetId() > 0) + ":" + m.flying();
        if (!switchState.equals(lastCaption)) {
            lastCaption = switchState;
            captionTicks = 50;
        }
        double dy = m.getY() - m.yo;
        double horizontal = Math.hypot(m.getX() - m.xo, m.getZ() - m.zo);
        speed += .35 * (Math.min(80, 20 * Math.hypot(horizontal, dy)) - speed);
        vertical += .35 * (20 * dy - vertical);
        boolean leftClick = left && !leftHeld;
        boolean rightClick = right && !rightHeld;
        boolean click = (left || right) && !leftHeld && !rightHeld;
        leftHeld = left;
        rightHeld = right;
        int id = choice(m, slot);
        choices[slot] = id;
        int selection = BestPilotLayout.SELECT + slot * 32 + id;
        if (sent != selection) { send(selection); sent = selection; }
        if (id == 0) {
            if (rightClick) send(7);
            return left ? BestMechEntity.INPUT_PRIMARY : 0;
        }
        if (id == 9) return left ? BestMechEntity.INPUT_PRIMARY : 0;
        if (id == 19) {
            int bits = 0;
            if (left) bits |= BestMechEntity.INPUT_PRIMARY;
            if (right) bits |= BestMechEntity.INPUT_ALT_FIRE;
            return bits;
        }
        if ((id >= 13 && id < 19) || id == BestPilotLayout.SHIELD) {
            int bits = 0;
            if (left) bits |= BestMechEntity.INPUT_SECONDARY;
            if (right) bits |= BestMechEntity.INPUT_ALT_FIRE;
            return bits;
        }
        if (click) switch (id) {
            case 3 -> send(7);
            case 4 -> send(3);
            case 5 -> send(9);
            case 6 -> send(8);
        }
        return 0;
    }

    private static String caption(BestMechEntity m) {
        int id = choice(m, slot);
        return switch (id) {
            case 0 -> m.liftTargetId() > 0 ? "机械手  ·  左键攻击/挖掘  ·  右键释放" : "机械手  ·  左键攻击/挖掘  ·  右键抓取";
            case 3 -> m.liftTargetId() > 0 ? "释放抓取" : "抓取";
            case 4 -> "切换采集模式  ·  需要镇渊";
            case 5 -> m.flying() ? "关闭推进" : "启动飞行";
            case 6 -> "机甲终端";
            case 7 -> "操作指南";
            case 8 -> "仪表样式  /  " + (style == 0 ? "标准" : style == 1 ? "半透明" : "简洁");
            case 13 -> "近战刀刃  ·  左键直斩 / 右键横扫";
            case 14 -> "机枪 [" + (m.isWeaponAltMode(cn.starfall.blueprint.BestMechCombatSystems.MACHINE_GUN) ? "速射压制" : "标准连射")
                    + "]  ·  左键射击 / 右键瞄准 / " + BestMechClient.FIRE_MODE.getTranslatedKeyMessage().getString() + " 切模式";
            case 15 -> "狙击炮  ·  左键射击 / 右键开镜瞄准";
            case 16 -> "激光炮 [" + (m.isWeaponAltMode(cn.starfall.blueprint.BestMechCombatSystems.LASER) ? "持续光束" : "脉冲射击")
                    + "]  ·  左键射击 / 右键瞄准 / " + BestMechClient.FIRE_MODE.getTranslatedKeyMessage().getString() + " 切模式";
            case 17 -> BestMechClient.GUIDANCE.getTranslatedKeyMessage().getString() + " "
                    + (m.missileMode().cruise() ? "巡航" : "手动") + " · "
                    + BestMechClient.PAYLOAD.getTranslatedKeyMessage().getString() + " "
                    + m.missileMode().round().label + " ×" + (m.syncedAmmo() < 0 || Minecraft.getInstance().player.isCreative() ? "∞" : m.syncedAmmo())
                    + " · [" + (m.isWeaponAltMode(cn.starfall.blueprint.BestMechCombatSystems.EXPLOSIVE) ? "六联齐射·瞄准集火" : "单发") + "] "
                    + BestMechClient.FIRE_MODE.getTranslatedKeyMessage().getString() + " 切模式 / 右键瞄准";
            case 18 -> "重型轨道炮 [" + (m.isWeaponAltMode(cn.starfall.blueprint.BestMechCombatSystems.RAILGUN) ? "过载攻城" : "常规穿透")
                    + "]  ·  左键蓄力 / 右键瞄准 / " + BestMechClient.FIRE_MODE.getTranslatedKeyMessage().getString() + " 切模式";
            case 19 -> "工程维修仪  ·  左键维修友方机甲 / 右键自身整备";
            case BestPilotLayout.SHIELD -> "能量盾 [" + (m.shieldEnabled() ? "开启" : "关闭") + "]  ·  左键盾击 / 右键蓄力冲锋 / "
                    + BestMechClient.FIRE_MODE.getTranslatedKeyMessage().getString() + " 开关";
            case BestPilotLayout.EMPTY_ID -> m.pilotMask(slot) == 0 ? "空槽  ·  在终端配置" : "暂无兼容装备";
            default -> gearName(id).getString() + (Integer.bitCount(m.pilotOptions(slot)) > 1
                    ? "  ·  " + BestMechClient.CYCLE.getTranslatedKeyMessage().getString() + " 轮换 / 长按轮盘" : "  ·  左键按住使用");
        };
    }

    static int accent(BestMechEntity m) {
        return switch (m.platformType()) {
            case "combat" -> 0xff8ecbff;
            case "universal" -> GOLD;
            default -> 0xff78e5cd;
        };
    }

    static void gauge(GuiGraphics g, int x, int y, int width, String name, double value, int color) {
        var font = Minecraft.getInstance().font;
        int percent = (int)Math.round(100 * Math.clamp(value, 0, 1));
        g.drawString(font, name, x, y, WHITE, false);
        g.drawString(font, percent + "%", x + width - font.width(percent + "%"), y, color, false);
        g.fill(x, y + 10, x + width, y + 13, 0xff364d56);
        g.fill(x, y + 10, x + width * percent / 100, y + 13, color);
        for (int i=1;i<5;i++) g.fill(x+width*i/5,y+10,x+width*i/5+1,y+13,0xff122334);
    }

    static void draw(GuiGraphics g, BestMechEntity m) {
        var mc = Minecraft.getInstance();
        var f = mc.font;
        int w = g.guiWidth(), h = g.guiHeight(), center = w / 2, color = accent(m);
        int bg = style == 1 ? 0x8a0c1824 : 0xde0c1824;
        int rim = style == 1 ? 0xaa365066 : 0xff365066;
        boolean creative = mc.player != null && mc.player.isCreative();
        String mode = m.wrecked() ? "损坏"
                : !creative && m.energy() < m.actionEnergy(m.movementCost()) ? "无电"
                : m.stanceTicks()!=0 ? (m.stanceTicks()>0?"展开":"收起") : m.supportDeployed()?"锚定":m.fireDeployed()?"阵地"
                : m.flying() ? (vertical > 1 ? "爬升" : vertical < -1 ? "下降" : speed < .6 ? "悬停" : "飞行")
                : !m.onGround() ? "腾空" : speed > .6 ? "行走" : "待机";
        if (m.boosting()) mode = m.flying() ? "推进" + mode : "疾跑";
        int modeColor = !creative && m.energy() < m.actionEnergy(m.movementCost())
                ? 0xffff8477 : color;

        // Top-left compact telemetry card matching StarfallUi styling
        boolean joint=m.hasUpgrade(cn.starfall.blueprint.BestMechProgression.TIANPU);
        int hudH = (style == 2 ? 36 : 50)+(joint?13:0);
        g.fill(4, 4, 141, 5 + hudH, rim);
        g.fill(5, 5, 140, 4 + hudH, bg);
        g.fill(5, 5, 140, 21, style == 1 ? 0x99183044 : 0xe8183044);
        g.fill(5, 21, 140, 22, 0xff273d50);
        g.fill(5, 5, 7, 21, color);
        (m.flying() ? HangarGlyph.FLIGHT : HangarGlyph.LEGS).draw(g, 9, 5, false);
        BestMechClient.drawFit(g, m.getName(), 27, 9, 68, WHITE);
        g.drawString(f, mode, 135 - f.width(mode), 9, modeColor, false);
        gauge(g, 11, 24, 56, "机体", m.hullHealth() / m.getMaxHealth(), m.hullHealth() < m.getMaxHealth() * .25 ? 0xffff8477 : color);
        gauge(g, 78, 24, 56, "电量", (double) m.energy() / m.capacity(), m.energy() < m.capacity() / 10 ? GOLD : color);
        if (style != 2) {
            g.drawString(f, Math.round(speed) + " m/s", 11, 41, WHITE, false);
            g.drawString(f, "Y " + m.getBlockY(), 78, 41, 0xffb3c9d8, false);
        }

        if (joint) BestMechClient.drawFit(g,net.minecraft.network.chat.Component.literal(
                "主武 "+m.groupTimer(0)+"  导弹 "+m.groupTimer(1)+"  肩炮 "+m.groupTimer(2)),11,hudH-7,123,color);

        // MC-native 182x22 unified hotbar with Starfall Blueprint industrial frame
        int barX = center - 91, barY = h - 22, barW = 182, barH = 22;
        g.fill(barX - 1, barY, barX + barW + 1, barY + barH, 0x6602060c);
        g.fill(barX, barY, barX + barW, barY + barH, rim);
        g.fill(barX + 1, barY + 1, barX + barW - 1, barY + barH - 1, bg);
        g.fill(barX + 1, barY + 1, barX + barW - 1, barY + 2, 0x22ffffff);
        g.fill(barX, barY + 4, barX + 2, barY + barH - 4, color);
        g.fill(barX + barW - 2, barY + 4, barX + barW, barY + barH - 4, color);

        for (int i = 0; i < 9; i++) {
            int sx = barX + 1 + i * 20, sy = barY + 1;
            if (i > 0) g.fill(sx, sy + 1, sx + 1, sy + 19, 0x99253a4d);
            // Subtle MC-recessed slot well
            g.fill(sx + 1, sy + 1, sx + 19, sy + 19, 0x6608111a);
            g.fill(sx + 2, sy + 2, sx + 19, sy + 19, 0x44162838);
            if (i == slot) continue;
            drawHotbarSlotContent(g, f, mc, m, i, sx, sy, color, false);
        }

        // Raised 24x24 MC-style selection bracket around active slot
        int selX = barX + slot * 20 - 1, selY = barY - 1;
        g.fill(selX, selY, selX + 24, selY + 24, color);
        g.fill(selX + 1, selY + 1, selX + 23, selY + 23, 0xff1c364b);
        g.fill(selX + 2, selY + 2, selX + 22, selY + 22, 0xee132738);
        g.fill(selX + 2, selY + 2, selX + 22, selY + 3, 0x44ffffff);
        g.fill(selX + 6, selY - 1, selX + 18, selY, color);
        drawHotbarSlotContent(g, f, mc, m, slot, barX + 1 + slot * 20, barY + 1, color, true);

        // MC-style temporary action tooltip: shown only when switching slots/modes, fades out and hides otherwise.
        if (captionTicks > 0) {
            String title = caption(m);
            float fade = Math.min(1f, captionTicks / 12f);
            int alpha = Math.max(8, (int) (fade * 255));
            int half = Math.min(w / 2 - 8, f.width(title) / 2 + 7);
            int labelY = mc.player.isCreative() ? h - 38 : h - 59;
            int boxBg = ((int) (fade * ((bg >>> 24) & 0xff)) << 24) | (bg & 0x00ffffff);
            int boxBorder = ((int) (fade * 0x77) << 24) | 0x2a4356;
            int textColor = (alpha << 24) | (WHITE & 0x00ffffff);
            g.fill(center - half - 1, labelY - 1, center + half + 1, labelY + 13, boxBorder);
            g.fill(center - half, labelY, center + half, labelY + 12, boxBg);
            BestMechClient.drawFit(g, Component.literal(title), center - half + 7, labelY + 2, half * 2 - 12, textColor);
        }
    }

    private static void drawHotbarSlotContent(GuiGraphics g, net.minecraft.client.gui.Font f, Minecraft mc,
                                              BestMechEntity m, int index, int sx, int sy, int color, boolean active) {
        int id = choice(m, index);
        drawSlot(g, m, index, sx + 2, sy + 2);
        int timer=id==9 ? m.drillCooldown() : active ? m.weaponCooldownSynced() : 0;
        if (id>=13 && id<=18) {
            boolean joint=m.hasUpgrade(cn.starfall.blueprint.BestMechProgression.TIANPU);
            timer=m.groupTimer(!joint?0:id==17?1:id==18?2:0);
        }
        if (id >= 9 && id < BestPilotLayout.EMPTY_ID && timer > 0) {
            g.fill(sx + 2, sy + 17, sx + 18, sy + 19, GOLD);
        } else if (id == BestPilotLayout.SHIELD) {
            g.fill(sx + 14, sy + 15, sx + 17, sy + 18, m.shieldEnabled() ? 0xff5ce6ff : 0xff556470);
        }
        var key = mc.options.keyHotbarSlots[index].getTranslatedKeyMessage();
        String keyStr = key.getString();
        if (keyStr.length() <= 2) {
            g.pose().pushPose();
            g.pose().translate(sx + 2.5f, sy + 2.0f, 0);
            g.pose().scale(0.65f, 0.65f, 1.0f);
            g.drawString(f, keyStr, 0, 0, active ? color : 0xb0a6bdce, true);
            g.pose().popPose();
        }
    }
}
