package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechCombatSystems;
import cn.starfall.blueprint.BestMechEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Project using the world camera before the GUI switches to its orthographic projection. */
final class BestMissileHud {
    private record Mark(int x,int y,int rank,int distance) {}
    private static final java.util.List<Mark> marks=new java.util.ArrayList<>();
    private static int radius, lastLock = -100, lastId = -1;
    private static BestMechEntity vehicle;
    private static final int AQUA=0xff69f5dc, AMBER=0xffffb750, SHADOW=0xc0121c29;

    static void project(RenderLevelStageEvent event,Minecraft mc) {
        vehicle=null;
        marks.clear();
        if (!(mc.player.getVehicle() instanceof BestMechEntity mech) || !mech.isAlive() || !mech.weaponOut()
                || !mech.missileMode().cruise() || !mech.combatSystems().podActive()) return;
        vehicle=mech;
        int w=mc.getWindow().getGuiScaledWidth(), h=mc.getWindow().getGuiScaledHeight();
        var matrix=new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        radius=Math.round(h*.5f*event.getProjectionMatrix().m11()*.57735f);
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        int rank=0;
        for (int id:mech.missileLocks()) {
            rank++;
            if (!(mc.level.getEntity(id) instanceof LivingEntity e) || !e.isAlive() || e.isInvisibleTo(mc.player)) continue;
            var point=e instanceof cn.starfall.blueprint.BestLegion unit && mech.missileMode().round()==cn.starfall.blueprint.BestMissileMode.Round.AP
                    ? unit.armorAim(mc.player.getEyePosition()):e.getBoundingBox().getCenter();
            var delta=point.add(e.getPosition(partial).subtract(e.position())).subtract(event.getCamera().getPosition());
            var p=matrix.transform(new Vector4f((float)delta.x,(float)delta.y,(float)delta.z,1));
            if (p.w<=0 || Math.abs(p.x)>p.w || Math.abs(p.y)>p.w || Math.abs(p.z)>p.w) continue;
            marks.add(new Mark(Math.round((1+p.x/p.w)*w*.5f),Math.round((1-p.y/p.w)*h*.5f),rank,Math.round(mc.player.distanceTo(e))));
        }
    }

    static void render(GuiGraphics g) {
        var mc=Minecraft.getInstance();
        if (vehicle==null || mc.player==null || mc.player.getVehicle()!=vehicle || mc.options.hideGui || mc.screen!=null) return;
        int cx=g.guiWidth()/2,cy=g.guiHeight()/2;
        for(int i=0;i<72;i++) {
            double angle=i*Math.PI/36;
            int x=cx+(int)Math.round(radius*Math.cos(angle)),y=cy+(int)Math.round(radius*Math.sin(angle));
            int d=i%9==0?2:0;
            g.fill(x-d,y,x+d+1,y+1,0xaa74efdf);
        }
        int count = vehicle.missileLocks().length;
        if (lastId != vehicle.getId()) { lastId = vehicle.getId(); lastLock = -100; }
        if (count > 0) lastLock = vehicle.tickCount;
        String text=count == 0 ? (vehicle.tickCount - lastLock < 18 ? "目标丢失" : "搜索中") : "锁定  "+count;
        if (!BestMechCombatSystems.EXPLOSIVE.equals(vehicle.visualWeaponKey()))
            text+=" · "+vehicle.missileMode().round().label+" ["+BestMechClient.SALVO.getTranslatedKeyMessage().getString()+"]";
        int y=9,half=mc.font.width(text)/2+4,labelX=g.guiWidth()-half-7;
        g.fill(labelX-half,y-2,labelX+half,y+10,SHADOW);
        g.drawCenteredString(mc.font,text,labelX,y,marks.isEmpty()?AQUA:AMBER);
        for (int i=marks.size()-1;i>=0;i--) {
            Mark mark=marks.get(i);
            int x=mark.x,y0=mark.y,r=mark.rank==1?11:8,color=mark.rank<=6?AMBER:AQUA;
            for (int sx=-1;sx<=1;sx+=2) for(int sy=-1;sy<=1;sy+=2) {
                int a=x+sx*r,b=y0+sy*r;
                int left=Math.min(a,a-sx*4),top=Math.min(b,b-sy*4);
                g.fill(left-1,b-1,left+6,b+2,SHADOW);
                g.fill(a-1,top-1,a+2,top+6,SHADOW);
                g.fill(left,b,left+5,b+1,color);
                g.fill(a,top,a+1,top+5,color);
            }
            g.fill(x-2,y0,x+3,y0+1,color);
            g.fill(x,y0-2,x+1,y0+3,color);
            if (mark.rank==1) g.drawCenteredString(mc.font,mark.distance+" m",x,y0+r+3,AMBER);
        }
        vehicle=null;
    }
}
