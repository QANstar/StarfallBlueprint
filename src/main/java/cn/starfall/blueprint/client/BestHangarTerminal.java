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
        g.fill(x-1,y-1,x+17,y+17,0xff30455a);
        g.fillGradient(x,y,x+16,y+16,0xff122335,0xff172c3f);
    }

    static void tile(GuiGraphics g,int x,int y,int w,int h,boolean selected,boolean hover,boolean enabled,int accent) {
        g.fill(x,y,x+w,y+h,!enabled?0xff101d2b:hover?0xff31536a:selected?0xff214458:PANEL);
        if (selected) {
            g.fill(x,y,x+2,y+h,accent);
            g.fill(x+2,y+h-1,x+w,y+h,0x5545c5c9);
        }
        if (hover && enabled) g.renderOutline(x,y,w,h,accent);
    }
}
