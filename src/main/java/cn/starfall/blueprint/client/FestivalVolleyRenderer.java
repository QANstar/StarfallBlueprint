package cn.starfall.blueprint.client;

import cn.starfall.blueprint.FestivalVolley;
import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static java.lang.Math.*;

final class FestivalVolleyRenderer extends EntityRenderer<FestivalVolley> {
    private static final int GOLD=0xffb940,ICE=0x54dfff,ROSE=0xff5085,WHITE=0xfffae2;
    FestivalVolleyRenderer(EntityRendererProvider.Context context){super(context);}
    @Override public ResourceLocation getTextureLocation(FestivalVolley volley){
        return StarfallBlueprint.id("textures/block/fab02/white.png");
    }
    @Override public void render(FestivalVolley volley,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        double age=(volley.age()+partial)/20d;
        if(age<0 || age>=4)return;
        var eye=entityRenderDispatcher.camera.getPosition().subtract(volley.position());
        var pen=new Pen(pose.last().pose(),buffers.getBuffer(RenderType.lightning()),eye);
        boolean ring=volley.radial();
        for(int i=0;i<(ring?8:1);i++){
            double a=i*PI/4;
            Vec3 c=ring?new Vec3(19*cos(a),12+5*(i%2),19*sin(a)):volley.offset();
            int tint=ring?(i%2==0?ICE:ROSE):GOLD;
            if(age<1){
                Vec3 start=ring?c.normalize().scale(1.3):Vec3.ZERO;
                double f=age*(1.45-.45*age);
                Vec3 head=start.lerp(c,f),tail=start.lerp(c,max(0,f-.38));
                pen.ray(tail,head,.16,tint,.75);
                pen.ray(tail,head,.06,WHITE,1);
            }else{
                double t=age-1;
                pen.burst(c,t,ring?6:16,tint,ring?46:108);
                pen.halo(c,t-.16,ring?7:19,ring?GOLD:ICE);
                if(!ring)pen.burst(c,t-.45,9,ROSE,54);
            }
        }
    }

    private record Pen(Matrix4f matrix,VertexConsumer out,Vec3 eye) {
        private void point(Vec3 v,int color,int alpha){
            out.addVertex(matrix,(float)v.x,(float)v.y,(float)v.z).setColor(color>>16&255,color>>8&255,color&255,alpha);
        }
        void ray(Vec3 a,Vec3 b,double width,int color,double opacity){
            Vec3 axis=b.subtract(a);
            Vec3 right=axis.cross(eye.subtract(a));
            if(right.lengthSqr()<1e-6)right=axis.cross(new Vec3(0,1,0));
            Vec3 d=right.normalize().scale(width);
            int alpha=(int)(255*clamp(opacity,0,1));
            point(a.subtract(d),color,0);point(a.add(d),color,0);
            point(b.add(d),color,alpha);point(b.subtract(d),color,alpha);
        }
        private Vec3 spark(Vec3 c,Vec3 v,double t){
            return c.add(v.scale(1-exp(-3.6*t))).add(0,-1.95*t*t,0);
        }
        void burst(Vec3 c,double t,double radius,int color,int count){
            if(t<0)return;
            for(int i=0;i<count;i++){
                double a=i*2.39996323,y=1-2*(i+.5)/count,r=sqrt(1-y*y);
                double life=t/(2+.52*sin(a*13));
                if(life>=1)continue;
                Vec3 v=new Vec3(r*cos(a),y,r*sin(a)).scale(radius*(1+.07*sin(i*17)));
                Vec3 head=spark(c,v,t),tail=spark(c,v,max(0,t-.26));
                ray(tail,head,.14,i%7==0?WHITE:color,1-life*life);
                ray(spark(c,v,max(0,t-.09)),head,.065,WHITE,1-life);
                if(i%3==0 && t>.56 && t<1.65){
                    double u=t-.56;
                    for(int k=0;k<3;k++){
                        double b=a+k*2*PI/3;
                        ray(head,head.add(3*u*cos(b),3*u*sin(b)-u*u,2*u*sin(a+b)),.075,GOLD,1-u*.92);
                    }
                }
            }
        }
        void halo(Vec3 c,double t,double radius,int color){
            if(t<=0 || t>=1.8)return;
            double r=radius*(1-exp(-4*t));
            for(int i=0;i<72;i++){
                double a=i*PI/36;
                Vec3 v=new Vec3(cos(a),.85*sin(a),.53*sin(a)).scale(r);
                Vec3 head=c.add(v).add(0,-t*t,0);
                ray(head.subtract(v.scale(.14)),head,.11,color,1-t/1.8);
            }
        }
    }
}
