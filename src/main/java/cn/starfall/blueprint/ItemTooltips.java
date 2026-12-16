package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLEnvironment;

/** Concise, wrapped, dedicated-server-safe item tooltip helpers. */
public final class ItemTooltips {
    private ItemTooltips() {}

    public static boolean shiftDown() {
        return FMLEnvironment.dist.isClient() && ClientShift.down();
    }

    private static final class ClientShift {
        static boolean down() {
            return net.minecraft.client.gui.screens.Screen.hasShiftDown();
        }
    }

    public static void hintShift(List<Component> lines) {
        lines.add(Component.literal("按住 Shift 查看详情").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Wraps long CJK/ASCII tooltip strings so no tooltip stretches across the screen. */
    public static void wrapped(List<Component> lines, Component text, ChatFormatting color) {
        wrapped(lines, text.getString(), color, 24.0);
    }

    public static void wrapped(List<Component> lines, String raw, ChatFormatting color, double maxUnits) {
        if (raw == null || raw.isEmpty()) return;
        for (String paragraph : raw.split("\n")) {
            StringBuilder buf = new StringBuilder();
            double width = 0;
            for (int i = 0; i < paragraph.length(); i++) {
                char c = paragraph.charAt(i);
                double cw = c < 128 ? 0.55 : 1.0;
                if (width + cw > maxUnits && !buf.isEmpty()) {
                    lines.add(Component.literal(buf.toString().trim()).withStyle(color));
                    buf.setLength(0);
                    width = 0;
                }
                buf.append(c);
                width += cw;
            }
            if (!buf.isEmpty()) {
                lines.add(Component.literal(buf.toString().trim()).withStyle(color));
            }
        }
    }
}
