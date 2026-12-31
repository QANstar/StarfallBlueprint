package cn.starfall.gala.client;

import cn.starfall.gala.*;
import cn.starfall.blueprint.client.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static cn.starfall.gala.client.GalaFlight.ease;

/** Local stage frame: the centre of the audience is (0,-3,90). */
final class GalaArena {
    private static final int GOLD=0xffb548, ICE=0x42dcff, ROSE=0xff397c, IVORY=0xfff5cf;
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
    // Tapered masonry with alternating coloured facets and a closed top.
    private void drum(Vec3 o,double r,double top,double h,int n,int base,int rim){
        Vec3 c=o.add(0,h,0);
        for(int j=0;j<n;j++){
            double a=j*2*PI/n,b=(j+1)*2*PI/n;
            Vec3 l=polar(o,top,a,h),q=polar(o,top,b,h);
            m.facet(polar(o,r,b,0),polar(o,r,a,0),l,q,base,j%2==0?rim:(rim&0xfefefe)>>1);
            m.facet(c,q,l,c,rim,rim);
        }
    }
    private static Vec3 dial(double a,double r,double z){return new Vec3(1.84*r*cos(a),14+1.15*r*sin(a),z);}
    // Swept glass feathers. Front ribs and recessed tips share a curved spine.
    private static Vec3 feather(int side,int k,double u,double edge){
        double bow=sin(PI*u),length=55-3*k;
        return new Vec3(side*(18+length*u+edge*bow*2),
                4+(39-5.8*k)*u*u+bow*(10-1.7*k+edge*3.2),-7-12*u+bow*6+k*2.1);
    }
    void structure(double t){
        for(int j=0;j<3;j++) drum(new Vec3(0,-2+j,0),21-2*j,20-2*j,1,32,0x101433,0x245993);
        for(int j=0;j<48;j++){
            double a=j*PI/24,b=(j+1)*PI/24;
            m.facet(dial(a,0,2),dial(a,12,2),dial(b,12,2),dial(b,0,2),0x070d18,0x0d1b32);
            m.facet(dial(a,12,2),dial(a,14,0),dial(b,14,0),dial(b,12,2),0x293951,0x101d34);
            m.facet(dial(a,14,0),dial(a,14,-5),dial(b,14,-5),dial(b,14,0),0x28344c,0x132441);
        }
        for(int s=-1;s<=1;s+=2){
            for(int j=0;j<3;j++){
                Vec3 p=new Vec3(s*(24+14*j),-1.9,18-3*j);
                drum(p,8,6.9,1.9,12,0x151332,0x436998);
            }
            for(int k=0;k<7;k+=2)for(int j=0;j<28;j++){
                double u=j/28d,v=(j+1)/28d;
                int rim=0x33547a;
                m.facet(feather(s,k,u,-1),feather(s,k,v,-1),feather(s,k,v,0),feather(s,k,u,0),0x090e23,rim);
                m.facet(feather(s,k,u,0),feather(s,k,v,0),feather(s,k,v,1),feather(s,k,u,1),rim,0x0b152b);
            }
        }
    }
    void illuminate(double t){
        double peak=ease(60,60.35,t)*(1-ease(65,70,t));
        double light=(.55+.45*peak)*(1-.92*ease(48,57,t)+.92*ease(60,60.35,t));
        int trim=GalaMesh.mix(0xb4d9ff,GOLD,peak);
        for(int j=0;j<120;j++){
            double a=PI*j/60,b=a+PI/60;
            m.line(dial(a,11.85,2.2),dial(b,11.85,2.2),.068,trim,.65);
            if(j%10==0)m.line(dial(a,12.45,2.4),dial(a,13.5,2.4),.09,IVORY,.8);
        }
        m.glow(dial(PI/2-PI*t/30,13,3),1.55,IVORY,1);
        for(int k=0;k<64;k++){
            double a=k*PI/32;
            Vec3 o=new Vec3(0,.98,0);
            m.line(polar(o,16,a,0),polar(o,16,a+PI/32,0),.10,trim,light);
        }
        for(int s=-1;s<=1;s+=2){
            for(int k=0;k<7;k+=2){
                Vec3 tip=feather(s,k,1,0);
                m.glow(tip,1.4,trim,light);
                if(k==0||k==4)m.streak(tip,tip.add(-s*(29+16*sin(.41*t+k*.28)),52,-13),.19,7,trim,.26*light,0);
                for(int j=0;j<42;j++){
                    double u=j/42d,v=(j+1)/42d;
                    Vec3 a=feather(s,k,u,1).add(0,0,.27),b=feather(s,k,v,1).add(0,0,.27);
                    double pulse=pow(.5+.5*cos(9*u-3*t+k*.6),5);
                    m.line(a,b,.093,trim,light*(.7+.3*pulse));
                    m.glow(a,.69,trim,light*pulse*.62);
                }
            }
        }
        for(int w=0;w<PASSES.length;w++){
            double u=t-PASSES[w];if(u< -3 || u>8) continue;
            for(int i=0;i<9;i++){
                int tint=i==4?GOLD:i<4?ICE:ROSE;
                for(int j=0;j<16;j++){
                    double d=u-.09-j*.085,alpha=(1-j/16d)*ease(-3,-1.8,d)*(1-ease(5,7,d));
                    Vec3 p=wake(d,u,i,w),q=wake(d-.085,u,i,w);
                    m.streak(p,q,.065+.009*j,.074+.009*j,tint,.48*alpha,.42*alpha);
                    for(int n=0;n<(low?2:5);n++){
                        double f=n/5d;
                        Vec3 v=p.lerp(q,f);
                        m.glow(v,.54+.072*j,tint,alpha*(low?.38:.26));
                    }
                    if(j==0)m.glow(p,.68,IVORY,alpha);
                }
            }
        }
        // Lanterns rise outside the viewing aisle, including behind the audience.
        for(int j=0;j<156;j+=low?3:1){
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
