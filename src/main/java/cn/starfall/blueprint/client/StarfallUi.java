package cn.starfall.blueprint.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Shared Starfall Blueprint industrial UI primitives and mod-styled button widget. */
public final class StarfallUi {
    public static final int SHADOW = 0x99030710;
    public static final int BG = 0xff0d1824;
    public static final int PANEL = 0xff152636;
    public static final int PANEL_ALT = 0xff192d40;
    public static final int EDGE = 0xff30495e;
    public static final int EDGE_SOFT = 0xff243a4c;
    public static final int HEADER_TOP = 0xff1f374b;
    public static final int HEADER_BOTTOM = 0xff142535;
    public static final int SLOT_BG = 0xff132231;
    public static final int SLOT_DARK = 0xff08111a;
    public static final int SLOT_LIGHT = 0xff364f64;

    public static final int TEXT = 0xffe6f2f8;
    public static final int MUTED = 0xff92adc2;
    public static final int DIM = 0xff678094;

    // Domain accents
    public static final int TEAL = 0xff64dec9;
    public static final int CYAN = 0xff79f2dc;
    public static final int AMBER = 0xfff5ba63;
    public static final int WATER = 0xff54b7e6;
    public static final int GREEN = 0xff62d49a;
    public static final int RED = 0xffe8786a;
    public static final int PLUM = 0xffd487a8;
    public static final int SKY = 0xff7ad8f5;
    public static final int ORANGE = 0xffefa650;

    private StarfallUi() {}

    public static void frame(GuiGraphics g, Font font, int x, int y, int w, int h, String tag, int accent) {
        g.fill(x - 1, y + 1, x + w + 1, y + h + 2, SHADOW);
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BG);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + 19, HEADER_TOP, HEADER_BOTTOM);
        g.fill(x + 1, y + 19, x + w - 1, y + 20, EDGE);
        g.fill(x + 1, y + 1, x + 4, y + 19, accent);
        if (tag != null && !tag.isEmpty()) {
            int tw = font.width(tag);
            g.drawString(font, tag, x + w - tw - 8, y + 6, accent, false);
        }
        g.fill(x + w - 20, y + h - 1, x + w - 1, y + h, accent);
    }

    public static void subframe(GuiGraphics g, Font font, int x, int y, int w, int h, String title, int accent) {
        g.fill(x - 1, y + 1, x + w + 1, y + h + 1, 0x77030710);
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BG);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + 17, HEADER_TOP, HEADER_BOTTOM);
        g.fill(x + 1, y + 17, x + w - 1, y + 18, EDGE);
        g.fill(x + 1, y + 1, x + 3, y + 17, accent);
        if (title != null && !title.isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth(title, Math.max(1, w - 12)), x + 7, y + 5, TEXT, false);
        }
    }

    public static void card(GuiGraphics g, int x, int y, int w, int h) {
        card(g, x, y, w, h, EDGE_SOFT, PANEL);
    }

    public static void card(GuiGraphics g, int x, int y, int w, int h, int border, int fill) {
        g.fill(x, y, x + w, y + h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    public static void divider(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, EDGE_SOFT);
    }

    /** Tactile MC-style 3D recessed slot well in dark industrial steel. */
    public static void well(GuiGraphics g, int x, int y) {
        well(g, x, y, 0);
    }

    /** Recessed slot well with an optional subtle accent tint (0 = default neutral slot). */
    public static void well(GuiGraphics g, int x, int y, int accentBorder) {
        g.fill(x - 1, y - 1, x + 17, y, accentBorder != 0 ? accentBorder : SLOT_DARK);
        g.fill(x - 1, y - 1, x, y + 17, accentBorder != 0 ? accentBorder : SLOT_DARK);
        g.fill(x, y + 16, x + 17, y + 17, SLOT_LIGHT);
        g.fill(x + 16, y, x + 17, y + 17, SLOT_LIGHT);
        g.fillGradient(x, y, x + 16, y + 16, 0xff101d2b, SLOT_BG);
        if (accentBorder != 0) {
            g.fill(x, y, x + 16, y + 16, (accentBorder & 0x00ffffff) | 0x1c000000);
        }
    }

    public static void bar(GuiGraphics g, int x, int y, int w, int h, double ratio, int color) {
        g.fill(x, y, x + w, y + h, EDGE_SOFT);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, SLOT_DARK);
        int innerW = Math.max(0, w - 2);
        int fill = (int) Math.round(innerW * Math.clamp(ratio, 0.0, 1.0));
        if (fill > 0 && h > 2) {
            g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, color);
            if (h >= 5) {
                g.fill(x + 1, y + 1, x + 1 + fill, y + 2, 0x38ffffff);
            }
        }
    }

    public static void inputBox(GuiGraphics g, int x, int y, int w, int h, boolean focused, int accent) {
        g.fill(x, y, x + w, y + h, focused ? accent : EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xff09131d);
    }

    public static void drawFit(GuiGraphics g, Font font, String text, int x, int y, int maxWidth, int color) {
        if (maxWidth <= 0) return;
        String shown = font.width(text) <= maxWidth ? text : font.plainSubstrByWidth(text, Math.max(1, maxWidth - 5)) + "…";
        g.drawString(font, shown, x, y, color, false);
    }

    /** Unified mod-styled button keeping vanilla sound, narration, focus and keyboard activation. */
    public static final class StarfallButton extends Button {
        public boolean selected;
        public boolean primary;
        public int accent = TEAL;

        public StarfallButton(int x, int y, int w, int h, Component label, OnPress action) {
            super(x, y, w, h, label, action, DEFAULT_NARRATION);
        }

        public StarfallButton accent(int color) {
            this.accent = color;
            return this;
        }

        public StarfallButton selected(boolean state) {
            this.selected = state;
            return this;
        }

        public StarfallButton primary(boolean state) {
            this.primary = state;
            return this;
        }

        public StarfallButton hint(Component tip) {
            if (tip != null) setTooltip(Tooltip.create(tip));
            return this;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY();
            boolean hover = isHoveredOrFocused();
            int border = !active ? EDGE_SOFT : hover ? accent : selected ? accent : primary ? 0xff456d7f : 0xff3b576d;
            int fill = !active ? 0xff111c27
                    : hover ? 0xff29475e
                    : selected ? 0xff1f4052
                    : primary ? 0xff1c3648
                    : 0xff182c3d;
            g.fill(x, y, x + width, y + height, border);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, fill);
            if (active) {
                g.fill(x + 1, y + 1, x + width - 1, y + 2, hover ? 0x33ffffff : 0x1cffffff);
            }
            if ((selected || primary) && active) {
                g.fill(x + 1, y + 1, x + 3, y + height - 1, accent);
                if (selected) {
                    g.fill(x + 3, y + height - 2, x + width - 1, y + height - 1, (accent & 0x00ffffff) | 0x66000000);
                }
            }
            Font font = Minecraft.getInstance().font;
            String raw = getMessage().getString();
            int avail = Math.max(1, width - (selected || primary ? 8 : 6));
            String shown = font.width(raw) <= avail ? raw : font.plainSubstrByWidth(raw, Math.max(1, avail - 5)) + "…";
            int textColor = !active ? DIM : selected ? accent : TEXT;
            int tx = x + (width - font.width(shown)) / 2 + (selected || primary ? 1 : 0);
            int ty = y + (height - 8) / 2;
            g.drawString(font, shown, tx, ty, textColor, false);
        }
    }
}
