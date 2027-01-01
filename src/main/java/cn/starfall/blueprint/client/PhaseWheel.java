package cn.starfall.blueprint.client;

import java.util.List;
import java.util.ArrayList;
import cn.starfall.blueprint.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.network.PacketDistributor;

final class PhaseWheel extends Screen {
    private static int held;
    private final List<Integer> ids;
    private final KeyMapping key;
    private int selected=-1;
    private static final int[] COLORS={0xff66ebcf,0xff70bcff,0xffcb9aff,0xffff975c};
    private record Span(int x,int y,int end,int sector,boolean rim) {}
    private final List<Span> spans=new ArrayList<>();

    static boolean handle(Minecraft mc,KeyMapping key) {
        var p=mc.player;
        if (p==null || mc.screen!=null || !PhaseBlade.equipped(p) || p.isSpectator()) {
            held=0;
            return false;
        }
        boolean tap=false;
        while (key.consumeClick()) tap=true;
        if (key.isDown()) {
            if (++held==6) {
                var ids=PhaseBlade.order(p);
                if (!ids.isEmpty()) mc.setScreen(new PhaseWheel(key,ids));
                else p.displayClientMessage(Esper.label("empty_case"),true);
            }
        } else {
            if (tap || held>0 && held<6) {
                if (PhaseBlade.order(p).isEmpty()) p.displayClientMessage(Esper.label("empty_case"),true);
                else PacketDistributor.sendToServer(new PhaseBlade.Load(-1));
            }
            held=0;
        }
        return true;
    }
    private PhaseWheel(KeyMapping key,List<Integer> ids) {
        super(Esper.label("wheel"));
        this.key=key;
        this.ids=ids;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() {
        if (minecraft.player==null || !PhaseBlade.equipped(minecraft.player)) onClose();
    }
    private void confirm() {
        if (selected>=0) PacketDistributor.sendToServer(new PhaseBlade.Load(ids.get(selected)));
        onClose();
    }
    @Override public boolean keyReleased(int code,int scan,int mods) {
        if (key.matches(code,scan)) { confirm(); return true; }
        return super.keyReleased(code,scan,mods);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if (key.matchesMouse(button)) { confirm(); return true; }
        return super.mouseReleased(x,y,button);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button==0) { confirm(); return true; }
        return super.mouseClicked(x,y,button);
    }
    private int radius() { return Math.min(105,Math.min(width/2,height/2)-12); }
    @Override protected void init() {
        spans.clear();
        int r=radius();
        double angle=Math.PI*2/ids.size();
        // Draw horizontal spans so the annulus stays crisp at every GUI scale.
        for (int y=-r;y<=r;y++) {
            int start=-r,prev=0;
            for (int x=-r;x<=r+1;x++) {
                double radius=Math.hypot(x,y);
                int color=0;
                if (radius<=r && radius>=r*.48) {
                    double a=Math.atan2(x,-y);
                    int i=Math.floorMod((int)Math.round(a/angle),ids.size());
                    if (ids.size()==1 || Math.abs(Math.IEEEremainder(a,angle))<angle*.5-.025)
                        color=radius>r-3 ? -(i+1) : i+1;
                }
                if (color!=prev) {
                    if (prev!=0) spans.add(new Span(start,y,x,Math.abs(prev)-1,prev<0));
                    prev=color; start=x;
                }
            }
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        int cx=width/2,cy=height/2,r=radius();
        double angle=Math.PI*2/ids.size();
        double pointer=Math.atan2(mx-cx,cy-my);
        selected=Math.hypot(mx-cx,my-cy)<r*.36?-1:Math.floorMod((int)Math.round(pointer/angle),ids.size());
        g.fill(0,0,width,height,0x65101924);
        for (var span:spans) {
            int tint=COLORS[ids.get(span.sector)];
            int color=span.rim?tint:span.sector==selected?0xcf000000|(tint&0xffffff):0xe115202c;
            g.fill(cx+span.x,cy+span.y,cx+span.end,cy+span.y+1,color);
        }
        for (int i=0;i<ids.size();i++) {
            int x=cx+(int)(Math.sin(i*angle)*r*.73),y=cy-(int)(Math.cos(i*angle)*r*.73);
            g.pose().pushPose();
            g.pose().translate(x,y-6,0);
            float scale=i==selected?1.75f:1.25f;
            g.pose().scale(scale,scale,1);
            g.renderItem(PhaseBlade.chip(ids.get(i)),-8,-8);
            g.pose().popPose();
            g.drawCenteredString(font,Esper.School.values()[ids.get(i)].title(),x,y+10,0xfff3faff);
        }
        g.drawCenteredString(font,selected<0?title:Esper.School.values()[ids.get(selected)].title(),cx,cy-4,
                selected<0?0xffe0edf5:COLORS[ids.get(selected)]);
    }
}
