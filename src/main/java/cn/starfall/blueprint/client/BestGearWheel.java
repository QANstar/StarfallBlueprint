package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class BestGearWheel extends Screen {
    private final BestMechEntity mech;
    private final int[] ids;
    private final int mask;
    private int hover = -1;
    BestGearWheel(BestMechEntity mech, int mask) {
        super(Component.literal("装备轮盘"));
        this.mech = mech;
        this.mask = mask;
        ids = java.util.stream.IntStream.range(9,21).filter(i -> (mask & (1 << i)) != 0).toArray();
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() {
        if (!minecraft.isWindowActive() || minecraft.player == null || minecraft.player.getVehicle() != mech || mech.pilotOptions(BestPilotBar.slot) != mask) onClose();
    }
    private boolean finish() {
        if (hover >= 0 && minecraft.player != null && minecraft.player.getVehicle() == mech) BestPilotBar.choose(mech, ids[hover]);
        onClose();
        return true;
    }
    @Override public boolean keyReleased(int key, int scan, int mods) {
        return BestMechClient.CYCLE.matches(key, scan) ? finish() : super.keyReleased(key, scan, mods);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        return BestMechClient.CYCLE.matchesMouse(button) ? finish() : super.mouseReleased(x, y, button);
    }
    @Override public void mouseMoved(double mx, double my) {
        double dx = mx-width/2, dy = my-height/2;
        hover = Math.hypot(dx,dy) < 23 ? -1 : Math.floorMod((int)Math.round(Math.atan2(dx,-dy)*ids.length/(2*Math.PI)),ids.length);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        int x = width/2, y = height/2, color = BestPilotBar.accent(mech);
        double step = 2*Math.PI / ids.length;
        g.fill(0,0,width,height,0x88061121);
        for (int dy=-72; dy<=72; dy++) {
            int outer=(int)Math.sqrt(72*72-dy*dy);
            int inner=(int)Math.sqrt(Math.max(0,46*46-dy*dy));
            g.fill(x-outer,y+dy,x-inner,y+dy+1,0xda142a3f);
            g.fill(x+inner,y+dy,x+outer,y+dy+1,0xda142a3f);
        }
        for (int i=0;i<48;i++) {
            double angle=2*Math.PI*i/48;
            int a=x+(int)Math.round(77*Math.sin(angle)),b=y-(int)Math.round(77*Math.cos(angle));
            boolean selected=hover>=0 && Math.cos(angle-hover*step)>Math.cos(step/2);
            g.fill(a-1,b-1,a+1,b+1,selected?color:0xff59748b);
        }
        for (int i=0;i<ids.length;i++) {
            int a=x+(int)Math.round(59*Math.sin(i*step)), b=y-(int)Math.round(59*Math.cos(i*step));
            g.fill(a-15,b-15,a+15,b+15,i==hover ? 0xff426878 : 0xff223d4c);
            g.renderOutline(a-15,b-15,30,30,i==hover ? color : 0xff547282);
            HangarGlyph.pilot(ids[i]).draw(g,a-8,b-8,false);
            if (ids[i]==BestPilotBar.choice(mech,BestPilotBar.slot)) g.fill(a-7,b+11,a+7,b+13,color);
        }
        g.fill(x-41,y-14,x+41,y+15,0xe6091829);
        g.drawCenteredString(font,"槽位  " + (BestPilotBar.slot+1),x,y-10,color);
        Component name=hover<0?Component.literal("居中取消"):BestPilotBar.gearName(ids[hover]);
        BestMechClient.drawFit(g,name,x-Math.min(39,font.width(name)/2),y+3,78,0xffffffff);
        g.drawCenteredString(font,"松开 "+BestMechClient.CYCLE.getTranslatedKeyMessage().getString()+" 选择  ·  Esc 取消",x,y+88,0xffffffff);
    }
}
