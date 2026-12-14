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
        ids = java.util.stream.IntStream.range(9,18).filter(i -> (mask & (1 << i)) != 0).toArray();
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
        hover = Math.hypot(dx,dy) < 15 ? -1 : Math.floorMod((int)Math.round(Math.atan2(dx,-dy)*ids.length/(2*Math.PI)),ids.length);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        int x = width/2, y = height/2, color = BestPilotBar.accent(mech);
        double step = 2*Math.PI / ids.length;
        g.fill(0,0,width,height,0x6608131e);
        for (int dy=-81; dy<=81; dy++) {
            int r = (int)Math.sqrt(81*81-dy*dy);
            g.fill(x-r,y+dy,x+r+1,y+dy+1,0xff122632);
        }
        for (int i=0;i<ids.length;i++) {
            int a=x+(int)Math.round(59*Math.sin(i*step)), b=y-(int)Math.round(59*Math.cos(i*step));
            g.fill(a-15,b-15,a+15,b+15,i==hover ? 0xff426878 : 0xff223d4c);
            g.renderOutline(a-15,b-15,30,30,i==hover ? color : 0xff547282);
            g.renderItem(BestPilotBar.icon(ids[i]),a-8,b-8);
            if (ids[i]==BestPilotBar.choice(mech,BestPilotBar.slot)) g.fill(a-7,b+11,a+7,b+13,color);
        }
        g.drawCenteredString(font,"槽位  " + (BestPilotBar.slot+1),x,y-12,color);
        g.drawCenteredString(font,hover<0 ? "居中取消" : BestPilotBar.icon(ids[hover]).getHoverName().getString(),x,y+4,0xffffffff);
        g.drawCenteredString(font,"移向装备后松开  ·  Esc 取消",x,y+89,0xffffffff);
    }
}
