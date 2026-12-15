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
    private static int style, intro;
    private static boolean held, shown;
    private static double speed, vertical;
    private static final int WHITE = 0xffeef9fa, GOLD = 0xffffbf71;
    private static final int[] choices = new int[9];
    private static int sent, duration;
    static Component gearName(int id) {
        return Component.translatable("item.starfall_blueprint."+BestPilotLayout.key(id));
    }
    static void drawSlot(GuiGraphics g, BestMechEntity m, int index, int x, int y) {
        int id=choice(m,index), mask=m.pilotMask(index);
        int glyph=id==18 && mask!=0 ? Integer.numberOfTrailingZeros(mask) : id;
        HangarGlyph.pilot(glyph).draw(g,x,y,id==18);
        if (Integer.bitCount(m.pilotOptions(index))>1) {
            int color=accent(m);
            g.fill(x+12,y-1,x+14,y+1,color);
            g.fill(x+15,y-1,x+17,y+1,color);
        }
    }
    static int choice(BestMechEntity m, int index) {
        int options = m.pilotOptions(index);
        if (options == 0) return 18;
        if ((options & (1 << choices[index])) != 0) return choices[index];
        int installed = options & (BestPilotLayout.bit(m.baseArm()) | BestPilotLayout.bit(m.baseWeapon()));
        return Integer.numberOfTrailingZeros(installed == 0 ? options : installed);
    }
    static void choose(BestMechEntity m, int id) {
        if ((m.pilotOptions(slot) & (1 << id)) != 0) choices[slot] = id;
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
        slot = 0;
        java.util.Arrays.fill(choices, -1);
        sent = -1;
        duration = 0;
        speed = vertical = 0;
        held = true;
        if (mech != null) {
            intro = shown ? 45 : 180;
            shown = true;
        }
    }

    static void select(int index) {
        if (slot != index) duration = 0;
        slot = index;
        var options = Minecraft.getInstance().options;
        held = options.keyAttack.isDown() || options.keyUse.isDown();
    }

    private static void send(int action) {
        PacketDistributor.sendToServer(new BestMechNetworking.Action(action));
    }

    static int input(BestMechEntity m, boolean left, boolean right) {
        if (intro > 0) intro--;
        double dy = m.getY() - m.yo;
        double horizontal = Math.hypot(m.getX() - m.xo, m.getZ() - m.zo);
        speed += .35 * (Math.min(80, 20 * Math.hypot(horizontal, dy)) - speed);
        vertical += .35 * (20 * dy - vertical);
        boolean click = (left || right) && !held;
        held = left || right;
        int id = choice(m, slot);
        choices[slot] = id;
        int selection = BestPilotLayout.SELECT + slot * 32 + id;
        if (sent != selection) { send(selection); sent = selection; }
        if (id == 0) return left ? BestMechEntity.INPUT_PRIMARY : 0;
        if (id >= 9 && id < 18 && held) return id < 13 ? BestMechEntity.INPUT_PRIMARY : BestMechEntity.INPUT_SECONDARY;
        if (click) switch (id) {
            case 3 -> send(7);
            case 4 -> send(3);
            case 5 -> send(9);
            case 6 -> send(8);
            case 7 -> BestMechClient.help();
            case 8 -> style = (style + 1) % 3;
        }
        return 0;
    }

    private static String caption(BestMechEntity m) {
        int id = choice(m, slot);
        return switch (id) {
            case 0 -> "机械手  ·  近战 / 采掘";
            case 3 -> m.liftTargetId() > 0 ? "释放吊运物" : "吊运";
            case 4 -> "切换采集模式  ·  需要镇渊";
            case 5 -> m.flying() ? "关闭推进" : "启动飞行";
            case 6 -> "机甲终端";
            case 7 -> "操作指南";
            case 8 -> "仪表样式  /  " + (style == 0 ? "标准" : style == 1 ? "半透明" : "简洁");
            case 18 -> m.pilotMask(slot) == 0 ? "空槽  ·  在终端配置" : "暂无兼容装备";
            default -> gearName(id).getString() + (Integer.bitCount(m.pilotOptions(slot)) > 1
                    ? "  ·  " + BestMechClient.CYCLE.getTranslatedKeyMessage().getString() + " 轮换 / 长按轮盘" : "  ·  按住使用");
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

    static void draw(GuiGraphics g, BestMechEntity m, String helpKey) {
        var mc = Minecraft.getInstance();
        var f = mc.font;
        int w = g.guiWidth(), h = g.guiHeight(), center = w / 2, color = accent(m);
        int bg = style == 1 ? 0x88102133 : 0xe10a1726;
        String mode = m.flying() ? (vertical > 1 ? "爬升" : vertical < -1 ? "下降" : speed < .6 ? "悬停" : "飞行")
                : !m.onGround() ? "腾空" : speed > .6 ? "行走" : "待机";
        if (m.boosting()) mode = m.flying() ? "推进" + mode : "疾跑";
        g.fill(5, 5, 140, 21, 0xdc172e43);
        g.fill(5, 21, 140, style == 2 ? 40 : 69, bg);
        g.fill(5, 5, 7, 21, color);
        (m.flying()?HangarGlyph.FLIGHT:HangarGlyph.LEGS).draw(g,9,5,false);
        BestMechClient.drawFit(g, m.getName(), 28, 9, 67, WHITE);
        g.drawString(f, mode, 134 - f.width(mode), 9, color, false);
        gauge(g, 11, 23, 56, "机体", m.getHealth() / m.getMaxHealth(), m.getHealth()<m.getMaxHealth()*.25 ? 0xffff8477 : color);
        gauge(g, 78, 23, 56, "电量", (double)m.energy() / m.capacity(), m.energy()<m.capacity()/10 ? GOLD : color);
        if (style != 2) {
            gauge(g, 11, 40, 56, "热量", (double)m.heat() / BestMechEntity.MAX_HEAT, m.heat()>=800?0xffff8477:GOLD);
            gauge(g, 78, 40, 56, "磨损", (double)m.wear() / BestMechEntity.MAX_WEAR, GOLD);
            g.drawString(f, Math.round(speed) + " m/s", 11, 57, WHITE, false);
            g.drawString(f, "Y  " + m.getBlockY(), 78, 57, WHITE, false);
        }
        int y = h - 24;
        for (int i = 0; i < 9; i++) {
            int x = center - 117 + 26 * i;
            g.fill(x, y, x + 25, y + 22, i == slot ? 0xfa274460 : bg);
            if (i == slot) {
                g.renderOutline(x, y, 25, 22, color);
                g.fill(x+7,y,x+18,y+2,color);
            }
            int id = choice(m, i);
            drawSlot(g,m,i,x+7,y+4);
            if (id >= 9 && id < 18 && (id < 13 ? m.drillCooldown() : m.weaponCooldownSynced()) > 0)
                g.fill(x + 2, y + 19, x + 23, y + 21, GOLD);
            var key=mc.options.keyHotbarSlots[i].getTranslatedKeyMessage();
            if (f.width(key)<=7) g.drawString(f,key,x+2,y+3,i==slot?color:0xffa6bdce,false);
            else BestMechClient.drawFit(g,key,x+2,y+14,12,WHITE);
        }
        String title = caption(m);
        int half = Math.min(w/2-8,f.width(title) / 2 + 7);
        int labelY = mc.player.isCreative() ? y - 16 : h - 72;
        g.fill(center - half, labelY, center + half, labelY + 13, bg);
        BestMechClient.drawFit(g,Component.literal(title),center-half+7,labelY+3,half*2-12,WHITE);
        if (intro > 0 && mc.screen==null) {
            String hint = "滚轮选槽  ·  点击使用  ·  双击跳跃飞行  ·  " + helpKey + " 帮助";
            int wide = Math.min(w - 12, f.width(hint) + 12);
            g.fill(center - wide/2, 81, center + wide/2, 97, bg);
            BestMechClient.drawFit(g, Component.literal(hint), center - wide/2 + 6, 85, wide - 12, color);
        }
    }
}
