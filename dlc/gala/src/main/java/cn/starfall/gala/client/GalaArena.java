package cn.starfall.gala.client;

import cn.starfall.gala.*;
import cn.starfall.blueprint.client.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static cn.starfall.gala.client.GalaFlight.*;

/** Local stage frame: the centre of the audience is (0,-3,90). */
final class GalaArena {
    private static final int GOLD=0xffb548, ICE=0x42dcff, IVORY=0xfff5cf;
    private static final double[] PASSES={7,25,43,64,83};
    private final GalaMesh m;
    private final boolean low;
    GalaArena(GalaMesh mesh,boolean low){m=mesh;this.low=low;}

    static Vec3 escort(double u,int i,int wave){
        int lane=i-4;
        double d=u-abs(lane)*.29, split=ease(.15,5,d);
        double x=lane*(7+6*split)+sin(d*.56)*3;
        double z=90-23*d;
        double y=13+abs(lane)*2.2+split*29+2*sin(d+wave);
        if(wave==3)y+=10*ease(.1,2.5,d);
        if(wave==1 || wave==4) return new Vec3((wave==1?1:-1)*(90-z),y,90+x-10);
        return new Vec3(x,y,z);
    }
    static void flypast(PoseStack p,MultiBufferSource buffers,double t){
        for(int w=0;w<PASSES.length;w++){
            double u=t-PASSES[w];
            if(u<=-3 || u>=7) continue;
            var out=buffers.getBuffer(RenderType.entityTranslucent(PeregrineRenderer.TEXTURE));
            for(int i=0;i<9;i++){
                Vec3 a=escort(u,i,w),v=escort(u+.04,i,w).subtract(escort(u-.04,i,w));
                p.pushPose();p.translate(a.x,a.y,a.z);
                p.mulPose(Axis.YP.rotation((float)atan2(-v.x,-v.z)));
                p.mulPose(Axis.XP.rotation((float)atan2(v.y,v.horizontalDistance())));
                p.mulPose(Axis.ZP.rotation((float)(.36*signum(i-4)*sin(PI*ease(0,5,u)))));
                p.scale(-1.12f,-1.12f,1.12f);
                PeregrineModel.projection(p,out,LightTexture.FULL_BRIGHT,ease(-3,-1.8,u)*(1-ease(5,7,u)));
                p.popPose();
            }
        }
    }
    private static Vec3 polar(Vec3 o,double r,double a,double y){return o.add(r*cos(a),y,r*sin(a));}
    // An open, brushed-metal arch. Leave the sky visible through the entire centre.
    private static Vec3 arch(double u,double edge,double depth) {
        double a=PI*u;
        return new Vec3((28+edge)*cos(a),1+(26+edge)*sin(a),depth);
    }
    void structure(){
        Vec3 deck=new Vec3(0,1,0);
        for(int i=0;i<80;i++){
            double a=i*PI/40,b=(i+1)*PI/40;
            Vec3 p=polar(deck,17,a,0),q=polar(deck,17,b,0);
            m.facet(deck,q,p,deck,0x212934,0x212934);
            m.facet(q.add(0,-2.9,0),p.add(0,-2.9,0),p,q,0x070c14,0x27323e);
            double u=i/80d,v=(i+1)/80d;
            m.facet(arch(u,0,0),arch(u,.52,0),arch(v,.52,0),arch(v,0,0),0x6d7c88,0x303d4b);
            m.facet(arch(u,.52,0),arch(u,.52,-1.2),arch(v,.52,-1.2),arch(v,.52,0),0x384552,0x384552);
            m.facet(arch(u,0,-1.2),arch(u,0,0),arch(v,0,0),arch(v,0,-1.2),0x18212a,0x18212a);
            m.facet(arch(u,.52,-1.2),arch(u,0,-1.2),arch(v,0,-1.2),arch(v,.52,-1.2),0x293542,0x293542);
        }
        Vec3 front=new Vec3(0,0,21.64);
        for(int s=-1;s<=1;s+=2){
            Vec3 join=runway(s,8).add(0,0,4);
            Vec3 l=s<0?join:front,r=s<0?front:join;
            m.facet(l,r,r.add(0,0,-10),l.add(0,0,-10),0x27323e,0x151d28);
            m.facet(l.add(0,-1.9,0),r.add(0,-1.9,0),r,l,0x070c14,0x27323e);
            Vec3 left=runway(s,s>0?8:ENTRY_X+3), right=runway(s,s>0?ENTRY_X+3:8);
            Vec3 a=left.add(0,0,4),b=right.add(0,0,4),c=right.add(0,0,-4),d=left.add(0,0,-4);
            m.facet(a,b,c,d,0x27323e,0x151d28);
            m.facet(a.add(0,-1.9,0),b.add(0,-1.9,0),b,a,0x070c14,0x27323e);
            m.facet(b.add(0,-1.9,0),c.add(0,-1.9,0),c,b,0x070c14,0x1b2531);
            m.facet(c.add(0,-1.9,0),d.add(0,-1.9,0),d,c,0x070c14,0x1b2531);
            m.facet(d.add(0,-1.9,0),a.add(0,-1.9,0),a,d,0x070c14,0x1b2531);
        }
    }
    void illuminate(double t,GalaEffects.Lighting lights){
        double light=lights.ambient();
        int trim=GalaMesh.mix(0xc9e4ff,0xffd58b,ease(59.9,60.35,t));
        double progress=clamp((t-50)/10,0,1);
        for(int j=0;j<100;j++){
            double u=j/100d,v=(j+1)/100d;
            double power=t>=50 && t<60 ? (u<progress?1:.12) : .48+.4*lights.peak();
            m.line(arch(u,.08,.08),arch(v,.08,.08),.085,trim,power);
        }
        if(t>=50 && t<60)m.glow(arch(progress,.08,.1),1.1,IVORY,1);
        for(int s=-1;s<=1;s+=2){
            m.line(runway(s,8).add(0,-.22,4.1),runway(s,ENTRY_X+3).add(0,-.22,4.1),.064,trim,.49);
            m.line(new Vec3(0,-.22,21.74),runway(s,8).add(0,-.22,4.1),.064,trim,.49);
        }
        for(int w=0;w<PASSES.length;w++){
            double u=t-PASSES[w];if(u< -3 || u>8) continue;
            for(int i=0;i<9;i++){
                int tint=i==4?GOLD:ICE;
                for(int j=0;j<16;j++){
                    double d=u-.09-j*.085,alpha=(1-j/16d)*ease(-3,-1.8,d)*(1-ease(5,7,d));
                    Vec3 p=wake(d,u,i,w),q=wake(d-.085,u,i,w);
                    m.streak(p,q,.065+.009*j,.074+.009*j,tint,.48*alpha,.42*alpha);
                    if(!low && j%2==0)m.glow(p,.54+.045*j,tint,.32*alpha);
                    if(j==0)m.glow(p,.68,IVORY,alpha);
                }
            }
        }
        // Lanterns rise outside the viewing aisle, including behind the audience.
        for(int j=0;j<48 && t<57;j+=low?3:1){
            double a=.73+4.82*((j*.61803399)%1),f=(t*.058+j*.371)%1;
            Vec3 p=new Vec3(sin(a)*(23+j%37)+2*sin(t*.7+j),2+32*f,90-cos(a)*(23+j%37));
            double v=light*sin(PI*f);
            m.streak(p,p.add(0,.74,0),.23,.31,0xff4a16,v,v*.85);
            m.glow(p,1.23,GOLD,.6*v);m.glow(p,.34,IVORY,v);
        }
    }
    private static Vec3 wake(double sample,double now,int i,int wave){
        double age=now-sample,a=sample*4+i*5.13;
        return escort(sample,i,wave).add(.35*age*sin(a),.29*age*cos(a)-.24*age*age,.31*age*sin(a*.7));
    }
}
