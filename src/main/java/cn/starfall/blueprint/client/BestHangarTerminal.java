package cn.starfall.blueprint.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

final class BestHangarTerminal {
    static final int INK=0xff0a1522, PANEL=0xff162b40, EDGE=0xff30485e, CYAN=0xff79f2dc,
            WHITE=0xffe3f1fa, MUTED=0xff96b1c6, AMBER=0xffffc17b;

    static void frame(GuiGraphics g, Font font, int x, int y, int w, int h, String id) {
        g.fill(x-1,y+1,x+w+1,y+h+2,0x99030710);
        g.fill(x,y,x+w,y+h,EDGE);
        g.fill(x+1,y+1,x+w-1,y+h-1,INK);
        g.fillGradient(x+1,y+1,x+w-1,y+19,0xff20394f,0xff142638);
        g.fill(x+1,y+19,x+w-1,y+20,EDGE);
        g.fill(x+1,y+1,x+4,y+19,CYAN);
        g.drawString(font,id,x+w-font.width(id)-10,y+6,CYAN,false);
        for (int i=0; i<3; i++) {
            int l=x+w-font.width(id)-18-i*4;
            g.fill(l,y+6,l+2,y+13,i==0?CYAN:i==1?0xff458f96:EDGE);
        }
        g.fill(x+w-22,y+h-1,x+w-1,y+h,CYAN);
    }

    static void well(GuiGraphics g,int x,int y) {
        StarfallUi.well(g, x, y);
    }

    static void tile(GuiGraphics g,int x,int y,int w,int h,boolean selected,boolean hover,boolean enabled,int accent) {
        int border = !enabled ? 0xff1f3142 : hover ? accent : selected ? accent : 0xff3b576d;
        int fill = !enabled ? 0xff101d2b : hover ? 0xff2b4c63 : selected ? 0xff204256 : 0xff182e42;
        g.fill(x, y, x + w, y + h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        if (enabled) g.fill(x + 1, y + 1, x + w - 1, y + 2, hover ? 0x33ffffff : 0x1affffff);
        if (selected && enabled) {
            g.fill(x + 1, y + 1, x + 3, y + h - 1, accent);
            g.fill(x + 3, y + h - 2, x + w - 1, y + h - 1, (accent & 0x00ffffff) | 0x66000000);
        }
    }
}
