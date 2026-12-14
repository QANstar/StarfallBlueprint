package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestPilotLayout;
import cn.starfall.blueprint.BestMechNetworking;
import cn.starfall.blueprint.CatalogueContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** Cockpit selections are local and never refer to a player inventory index. */
final class BestPilotBar {
    static int slot;
    private static int style, intro;
    private static boolean held, shown;
    private static double speed, vertical;
    private static final int WHITE = 0xffeef9fa, GOLD = 0xffffbf71;
    private static final ItemStack[] icons = {new ItemStack(Items.IRON_PICKAXE), ItemStack.EMPTY, ItemStack.EMPTY,
            new ItemStack(Items.LEAD), new ItemStack(Items.ENCHANTED_BOOK), new ItemStack(Items.ELYTRA),
            new ItemStack(Items.CHEST), new ItemStack(Items.BOOK), new ItemStack(Items.COMPARATOR)};
    private static final ItemStack[] gear = new ItemStack[9];
    private static final int[] choices = new int[9];
    private static int sent, duration;
    static ItemStack icon(int id) {
        if (id == 18) return ItemStack.EMPTY;
        if (id < 9) return icons[id];
        if (gear[id-9] == null) gear[id-9] = CatalogueContent.stack(BestPilotLayout.key(id), 1);
        return gear[id-9];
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
            default -> icon(id).getHoverName().getString() + (Integer.bitCount(m.pilotOptions(slot)) > 1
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
        g.fill(x, y + 10, x + width, y + 12, 0xff364d56);
        g.fill(x, y + 10, x + width * percent / 100, y + 12, color);
    }

    static void draw(GuiGraphics g, BestMechEntity m, String helpKey) {
        var mc = Minecraft.getInstance();
        var f = mc.font;
        int w = g.guiWidth(), h = g.guiHeight(), center = w / 2, color = accent(m);
        int bg = style == 1 ? 0x8010202b : 0xd5122632;
        String mode = m.flying() ? (vertical > 1 ? "爬升" : vertical < -1 ? "下降" : speed < .6 ? "悬停" : "飞行")
                : !m.onGround() ? "腾空" : speed > .6 ? "行走" : "待机";
        if (m.boosting()) mode = m.flying() ? "推进" + mode : "疾跑";
        g.fill(5, 5, 138, style == 2 ? 38 : 68, bg);
        g.fill(5, 5, 7, 21, color);
        BestMechClient.drawFit(g, m.getName(), 11, 9, 79, WHITE);
        g.drawString(f, mode, 132 - f.width(mode), 9, color, false);
        gauge(g, 11, 22, 56, "机体", m.getHealth() / m.getMaxHealth(), color);
        gauge(g, 76, 22, 56, "电量", (double)m.energy() / m.capacity(), color);
        if (style != 2) {
            gauge(g, 11, 38, 56, "热量", (double)m.heat() / BestMechEntity.MAX_HEAT, GOLD);
            gauge(g, 76, 38, 56, "磨损", (double)m.wear() / BestMechEntity.MAX_WEAR, GOLD);
            g.drawString(f, Math.round(speed) + " m/s", 11, 55, WHITE, false);
            g.drawString(f, "Y  " + m.getBlockY(), 76, 55, WHITE, false);
            if (mc.options.getCameraType().isFirstPerson()) {
                for (int side : new int[]{9, w - 10}) {
                    for (int i = -4; i <= 4; i++) {
                        int y = h / 2 + i * 7, len = i == 0 ? 10 : i % 2 == 0 ? 6 : 3;
                        g.fill(side, y, side + (side == 9 ? len : -len), y + 1, i == 0 ? color : 0x994c7984);
                    }
                }
            }
        }
        int y = h - 23;
        for (int i = 0; i < 9; i++) {
            int x = center - 99 + 22 * i;
            g.fill(x, y, x + 21, y + 21, i == slot ? 0xff355667 : bg);
            if (i == slot) g.renderOutline(x, y, 21, 21, color);
            int id = choice(m, i);
            if (id != 18) g.renderItem(icon(id), x + 3, y + 3);
            else g.drawString(f, "-", x + 9, y + 7, 0xff78919c, false);
            if (Integer.bitCount(m.pilotOptions(i)) > 1) g.fill(x+16, y+2, x+19, y+5, color);
            if (id >= 9 && id < 18 && (id < 13 ? m.drillCooldown() : m.weaponCooldownSynced()) > 0)
                g.fill(x + 1, y + 18, x + 20, y + 20, GOLD);
            g.pose().pushPose();
            g.pose().translate(x + 1, y + 1, 220);
            g.pose().scale(.7f,.7f,1);
            g.drawString(f, mc.options.keyHotbarSlots[i].getTranslatedKeyMessage(), 0, 0, WHITE, true);
            g.pose().popPose();
        }
        String title = caption(m);
        int half = f.width(title) / 2 + 6;
        int labelY = mc.player.isCreative() ? y - 15 : h - 61;
        g.fill(center - half, labelY, center + half, labelY + 13, bg);
        g.drawCenteredString(f, title, center, labelY + 3, WHITE);
        if (intro > 0) {
            String hint = "滚轮选槽  ·  点击使用  ·  双击跳跃飞行  ·  " + helpKey + " 帮助";
            int wide = Math.min(w - 12, f.width(hint) + 12);
            g.fill(center - wide/2, 81, center + wide/2, 97, bg);
            BestMechClient.drawFit(g, Component.literal(hint), center - wide/2 + 6, 85, wide - 12, color);
        }
    }
}
