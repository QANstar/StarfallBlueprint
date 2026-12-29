package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import cn.starfall.blueprint.NightKatana.Move;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid=StarfallBlueprint.ID,value=Dist.CLIENT)
public final class KatanaLight {
    private static final class Ink extends RenderType {
        private Ink() { super("katana",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{}); }
        static final RenderType GLOW=create("starfall_katana_light",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,
                65536,false,false,CompositeState.builder().setShaderState(POSITION_COLOR_SHADER)
                .setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    }
    private record Trace(Vec3 origin,Vec3 axis,Move move,NightKatana.Build build,long start,int caster,float width) {}
    private static final List<Trace> active=new ArrayList<>();
    private static final Map<UUID,Long> seen=new HashMap<>();
    private static ClientLevel world;
    static void tick(ClientLevel level) {
        if (level!=world) { active.clear(); seen.clear(); world=level; }
        if (level==null) return;
        long now=level.getGameTime();
        active.removeIf(t -> now-t.start>=(t.move==Move.RETURN ? Lingdie.RETURN_TICKS+16 : t.move==Move.PETAL ? 3 : 11));
        seen.values().removeIf(time -> now-time>40);
        for (var p:level.players()) {
            var stack=p.getMainHandItem();
            if (!stack.is(NightKatana.SWORD.get())) continue;
            var data=CatalogueEquipment.getData(stack);
            long time=data.getLong("CutTime");
            if (!data.contains("CutTime") || Math.abs(now-time)>10 || Objects.equals(seen.put(p.getUUID(),time),time)) continue;
            Move move=Move.values()[Math.clamp(data.getInt("Cut"),0,Move.values().length-1)];
            KatanaMotion.start(p,move);
            var path=data.getIntArray("CutVector");
            boolean aimed=path.length==3 && (move==Move.WAVE || move==Move.THUNDER || move==Move.CHARGE || move==Move.PETAL);
            if (move!=Move.SHEATHE) active.add(new Trace(aimed ? p.getEyePosition() : p.position().add(0,1.15,0),
                    aimed ? new Vec3(path[0]/1024.,path[1]/1024.,path[2]/1024.) : move==Move.FLURRY ? p.getLookAngle():Vec3.directionFromRotation(0,p.getYRot()),
                    move,NightKatana.Build.read(stack),now,p.getId(),Math.clamp(data.getFloat("CutWidth"),4,7)));
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || active.isEmpty()) return;
        var source=Minecraft.getInstance().renderBuffers().bufferSource();
        var pen=new Pen(source.getBuffer(Ink.GLOW),event.getPoseStack().last().pose());
        Vec3 eye=event.getCamera().getPosition();
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Trace trace:active) {
            if (trace.origin.distanceToSqr(eye)>4096) continue;
            float age=world.getGameTime()-trace.start+partial;
            if(trace.move==Move.RETURN) {
                var caster=world.getEntity(trace.caster);
                if(caster!=null && age>=Lingdie.RETURN_TICKS)
                    pen.sphere(caster.getPosition(partial).add(0,caster.getBbHeight()/2,0).subtract(eye),age-Lingdie.RETURN_TICKS);
                continue;
            }
            if(trace.move==Move.PETAL) {
                pen.petal(trace.origin.add(trace.axis).subtract(eye),trace.axis,age/3,trace.start);
                continue;
            }
            float t=(world.getGameTime()-trace.start+partial-1.5F)/9.5F;
            if (t<0) continue;
            pen.paint(trace,trace.origin.subtract(eye),Math.clamp(t,0,1));
        }
        source.endBatch(Ink.GLOW);
    }

    static void preview(net.minecraft.client.gui.GuiGraphics g,Move move,boolean fire) {
        var pen=new Pen(g.bufferSource().getBuffer(Ink.GLOW),g.pose().last().pose());
        pen.paint(new Trace(Vec3.ZERO,new Vec3(0,0,1),move,new NightKatana.Build(fire,false),0,0,4),Vec3.ZERO,0.34);
        g.flush();
    }

    private record Pen(VertexConsumer out,Matrix4f matrix) {
        void vertex(Vec3 v,int color,double alpha) {
            out.addVertex(matrix,(float)v.x,(float)v.y,(float)v.z).setColor(color>>16,color>>8&255,color&255,(int)(255*Math.clamp(alpha,0,1)));
        }
        void band(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int color,double inner,double outer) {
            vertex(a,color,inner); vertex(b,color,inner); vertex(c,color,outer); vertex(d,color,outer);
        }
        void bolt(Vec3 base,double t) {
            double alpha=(1-t)*(0.75+.25*Math.cos(t*42));
            Random rng=new Random((int)(t*7)*113L);
            Vec3 prev=base;
            for (int i=1;i<=24;i++) {
                Vec3 next=base.add(rng.nextGaussian()*.32,i*.52,rng.nextGaussian()*.32);
                for (Vec3 axis:List.of(new Vec3(1,0,0),new Vec3(0,0,1))) {
                    Vec3 w=axis.scale(.18),core=axis.scale(.038);
                    band(prev.subtract(w),next.subtract(w),next,prev,0x594aff,0,alpha);
                    band(prev.add(w),next.add(w),next,prev,0x598dff,0,alpha);
                    band(prev.add(core),next.add(core),next.subtract(core),prev.subtract(core),0xd6fbff,alpha,alpha);
                    if (i%4==1) {
                        Vec3 end=next.add(axis.scale(rng.nextGaussian()*1.6)).add(0,-1.6,0);
                        band(next,next.add(core),end.add(core),end,0x95bbff,alpha,0);
                    }
                }
                prev=next;
            }
        }
        void thread(Vec3 a,Vec3 b,Vec3 normal,double alpha,int tint) {
            for(int sign:new int[]{1,-1}) {
                Vec3 halo=normal.scale(.18*sign),core=normal.scale(.025*sign);
                band(a.add(halo),b.add(halo),b,a,tint,0,alpha);
                band(a.add(core),b.add(core),b,a,0xffefff,alpha,alpha);
            }
        }
        void butterfly(Vec3 p,Vec3 side,Vec3 up,double time,double fade) {
            for(int s:new int[]{-1,1}) {
                Vec3 w=side.scale(s*(.12+.07*Math.cos(time*22))), h=up.scale(.19);
                band(p,p.add(h.scale(.4)),p.add(w).add(h),p.add(w.scale(.85)),0xe3beff,fade,fade*.65);
                band(p,p.add(w.scale(.85)),p.add(w.scale(.63)).subtract(h.scale(.77)),p.subtract(h.scale(.36)),0xb98aff,fade,fade*.8);
            }
        }
        void petal(Vec3 p,Vec3 delta,double t,long seed) {
            Vec3 axis=delta.normalize(),side=axis.cross(new Vec3(0,1,0)).normalize(),up=side.cross(axis);
            Vec3 span=side.scale(Math.cos(seed*.78)).add(up.scale(Math.sin(seed*.78)));
            thread(p.subtract(span.scale(1.8)),p.add(span.scale(-1.8+3.6*Math.min(1,t*3+.1))),axis.cross(span),1-t*t,0xbc80ff);
            butterfly(p.add(span.scale(1+t)),side,up,t,1-t);
        }
        void sphere(Vec3 p,double age) {
            int wave=(int)(age/4);
            double t=age%4/4;
            for(int k=0;k<5;k++){
                double tilt=(wave*5+k)*2.4;
                Vec3 u=new Vec3(Math.cos(tilt),0,Math.sin(tilt));
                Vec3 v=u.cross(new Vec3(0,1,0)).scale(Math.cos(k*.61+wave)).add(0,Math.sin(k*.61+wave),0);
                Vec3 normal=u.cross(v);
                for(int i=0;i<64;i++){
                    double a=i*Math.PI/32+t*1.6,b=a+Math.PI/32;
                    Vec3 from=u.scale(Math.cos(a)).add(v.scale(Math.sin(a))).scale(Lingdie.RADIUS);
                    Vec3 to=u.scale(Math.cos(b)).add(v.scale(Math.sin(b))).scale(Lingdie.RADIUS);
                    thread(p.add(from),p.add(to),normal,1-t*t,0xc787ff);
                    if(i%32==0)butterfly(p.add(from),u,v,t,1-t);
                }
            }
        }
        void oneLine(Trace trace,Vec3 center,Vec3 axis,double t){
            double length=trace.axis.length();
            if(length<.1)return;
            Vec3 side=NightKatana.cutSide(axis),up=side.cross(axis);
            Vec3 base=center.subtract(up.scale(.24));
            int tint=trace.build.spirit()?0xba64ff:trace.build.fire()?0xff5622:0x249aff;
            // The blade opens sideways before its edge sweeps through the full depth.
            for(int echo=0;echo<3;echo++){
                double age=t-echo*.105;
                if(age<0)continue;
                double reach=Math.min(1,age*2.65);
                double distance=Math.min(length,.85+length*reach);
                double fade=Math.pow(1-t,1.35)*(echo==0?1:.42);
                double span=trace.width*(.55+.45*Math.min(1,age*7));
                Vec3 edge=base.add(axis.scale(distance)).add(up.scale(echo==1?.085:echo==2?-.06:0));
                for(int i=0;i<48;i++){
                    double a=i/24.-1,b=a+1/24.;
                    if(b>Math.min(1.001,age*15-.32))break;
                    Vec3 p=edge.add(side.scale(a*span)),q=edge.add(side.scale(b*span));
                    double weight=Math.max(0,1-Math.pow((a+b)*.5,4));
                    Vec3 tail=axis.scale(Math.min(distance*.68,1.65)*weight);
                    band(p.subtract(tail),q.subtract(tail),q,p,tint,0,fade*.68);
                    for(int sign=-1;sign<=1;sign+=2){
                        Vec3 haze=up.scale(sign*.31*weight),rim=up.scale(sign*.033*weight);
                        band(p.add(haze),q.add(haze),q,p,tint,0,fade*.87);
                        band(p.add(rim),q.add(rim),q,p,0xf7ffff,fade,fade);
                    }
                    if(echo==0 && i%3==0){
                        double split=Math.sin(i*51.1)*(.06+t*.79);
                        Vec3 spark=p.add(up.scale(split));
                        Vec3 tip=spark.add(side.scale(.24+.18*Math.sin(i))).subtract(axis.scale(.16));
                        band(spark,tip,tip.add(up.scale(.014)),spark.add(up.scale(.033)),0xc7faff,fade,0);
                    }
                }
            }
        }
        void paint(Trace trace,Vec3 center,double t) {
            Move m=trace.move;
            Vec3 axis=trace.axis.normalize(), up=new Vec3(0,1,0);
            if (m==Move.THUNDER) {
                center=center.add(trace.axis);
                bolt(center,t);
                axis=new Vec3(0,0,1);
            }
            if (m==Move.WAVE) {
                if (trace.axis.lengthSqr()<.1) return;
                center=center.add(trace.axis.scale(Math.min(1,t*1.15)));
            }
            Vec3 side=Math.abs(axis.y)>.99 ? new Vec3(1,0,0) : axis.cross(up).normalize();
            up=side.cross(axis).normalize();
            if(m==Move.CHARGE){
                oneLine(trace,center,axis,t);
                return;
            }
            int rgb=trace.build.fire()?0xff4216:0x199fff;
            rgb=switch(m) {
                case THUNDER -> 0x705aff; case WAVE -> 0x3fffea; case WARD -> 0xffbd38;
                case FLURRY -> 0xff5024; case DRAIN -> 0xff194e; case PURIFY -> 0x87ffbb; default -> rgb;
            };
            if(trace.build.spirit()){
                rgb=0xc696ff;
                for(int i=-2;i<=2;i++)butterfly(center.add(axis.scale(2+t)).add(side.scale(i*.86))
                        .add(up.scale(.55*Math.sin(i*7)+t)),side,up,t+i*.15,1-t*t);
            }
            double tilt=switch(m) {
                case FIRST,FROST -> -0.81; case THIRD,BREAK -> 1.46; case DASH,DRAW -> 0.34; default -> -0.09;
            };
            double radius=(trace.build.reach()?3.8:2.7)*(0.62+0.46*Math.sqrt(t));
            if (m==Move.WAVE) { radius=trace.build.reach()?1.55:1.14; center=center.subtract(axis.scale(radius*.75)); }
            if (m==Move.THUNDER) radius=2.7*Math.sqrt(t);
            if (m==Move.WIND) center=center.add(axis.scale(t*6));
            if (m==Move.BLAZE || m==Move.FROST || m==Move.BUTTERFLY) radius*=1.5;
            double fade=Math.min(1,1.65*Math.pow(1-t,1.4));
            int cuts=m==Move.FLURRY ? 5 : m==Move.FROST || m==Move.DASH || m==Move.BREAK ? 2:1;
            for (int k=0;k<cuts;k++) {
                double roll=m==Move.FLURRY ? (k-2)*.56 : k==0 ? tilt:-tilt+0.24;
                Vec3 span=side.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
                Vec3 normal=axis.cross(span);
                double sweep=m==Move.BLAZE || m==Move.BUTTERFLY || m==Move.THUNDER || m==Move.WARD ? 2*Math.PI : 2.8;
                double sign=(m==Move.FIRST || m==Move.THIRD) ? -1:1;
                for (int i=0;i<56;i++) {
                    double u=i/56.0;
                    if (u>Math.min(1,4*t+0.08)) break;
                    double a=sign*(u-0.5)*sweep, b=a+sign*sweep/56;
                    Vec3 v=axis.scale(Math.cos(a)).add(span.scale(Math.sin(a)));
                    Vec3 w=axis.scale(Math.cos(b)).add(span.scale(Math.sin(b)));
                    double width=Math.sin(Math.PI*(u+0.009));
                    Vec3 p=center.add(v.scale(radius)), q=center.add(w.scale(radius));
                    band(p.subtract(v.scale(0.95*width)),q.subtract(w.scale(0.95*width)),q,p,rgb,0,fade*width);
                    // The leading edge has depth so the arc remains bright when seen edge-on.
                    for (int s:new int[]{-1,1}) {
                        Vec3 halo=normal.scale(s*width*0.19);
                        band(p.add(halo),q.add(halo),q,p,rgb,0,fade*width);
                        Vec3 rim=normal.scale(s*width*0.04);
                        band(p.add(rim),q.add(rim),q.add(w.scale(0.09*width)),p.add(v.scale(0.09*width)),
                                0xfffbec,0.68*fade*width,fade*width);
                    }
                    for (int j=1;j<=2;j++) {
                        double r=radius+j*(0.12+0.25*t)+0.07*Math.sin(6*a+j);
                        band(center.add(v.scale(r)),center.add(w.scale(r)),center.add(w.scale(r+0.028)),center.add(v.scale(r+0.028)),rgb,0.78*fade,0.22*fade);
                    }
                    if ((i&1)==0) {
                        Vec3 drift=normal.scale(Math.sin(i*37)*t*2.2).add(v.scale(t*(0.5+Math.cos(i)*0.48)));
                        Vec3 shard=p.add(drift), tip=drift.normalize().scale(0.22+0.12*Math.sin(i*21));
                        Vec3 tangent=normal.cross(v).scale(0.038);
                        band(shard.subtract(tip),shard.add(tangent),shard.add(tip),shard.subtract(tangent),rgb,fade,fade*0.5);
                        if (i%6==0) {
                            Vec3 spark=shard.add(normal.scale(Math.sin(i)*0.09));
                            for (Vec3 ray:List.of(up,side,axis)) {
                                Vec3 d=ray.scale(0.16+Math.sin(i)*0.07);
                                band(spark.subtract(d),spark.add(tangent),spark.add(d),spark.subtract(tangent),0xfff6cb,fade,fade*0.58);
                            }
                        }
                    }
                }
            }
            if (m==Move.DASH) for (int i=-3;i<=3;i++) {
                Vec3 start=center.add(side.scale(i*0.32)).add(up.scale(Math.sin(i)*0.4));
                Vec3 tail=start.subtract(axis.scale(5*(1-t)));
                band(tail,tail.add(up.scale(0.035)),start.add(up.scale(0.09)),start,rgb,0,fade);
            }
        }
    }
}
