package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static cn.starfall.blueprint.EsperNetworking.Pattern.*;
import static cn.starfall.blueprint.client.BlackDogBeamRenderer.*;

/** Local procedural meshes. The wire carries only a start point, axis, size and lifetime. */
final class PhaseGeometry {
    private static final Vec3 X=new Vec3(1,0,0),Y=new Vec3(0,1,0),Z=new Vec3(0,0,1);
    private final VertexConsumer out;
    private final Matrix4f pose;
    private final Vec3 c;
    private final double time;
    private final float opacity;
    private PhaseGeometry(VertexConsumer out,Matrix4f pose,Vec3 center,double time,float opacity){
        this.out=out; this.pose=pose; c=center; this.time=time; this.opacity=opacity;
    }
    private static Vec3 polar(double a,double r,double y){return new Vec3(r*Math.cos(a),y,r*Math.sin(a));}
    private void v(Vec3 p,int rgb,float a){
        out.addVertex(pose,(float)(p.x+c.x),(float)(p.y+c.y),(float)(p.z+c.z))
                .setColor((Math.clamp((int)(255*a*opacity),0,255)<<24)|rgb);
    }
    private void ribbon(Vec3 a,Vec3 b,Vec3 d,Vec3 e,int inner,int edge,float strength) {
        v(a,inner,strength);v(b,inner,strength);v(d,edge,strength*.18f);v(e,edge,strength*.18f);
    }
    private void facet(Vec3 a,Vec3 b,Vec3 tip,int rgb,float alpha){
        v(a,rgb,alpha*.4f);v(b,rgb,alpha);v(tip,0xf5ffff,alpha);v(tip,0xf5ffff,alpha);
    }
    private void crystal(Vec3 at,Vec3 axis,double w,int color,int shade){
        var u=axis.cross(Math.abs(axis.normalize().y)>.94?X:Y).normalize().scale(w);
        var v=axis.normalize().cross(u);
        for(int i=0;i<5;i++) {
            double a=i*Math.TAU/5,b=(i+1)*Math.TAU/5;
            Vec3 p=at.add(u.scale(Math.cos(a))).add(v.scale(Math.sin(a)));
            Vec3 q=at.add(u.scale(Math.cos(b))).add(v.scale(Math.sin(b)));
            facet(p,q,at.add(axis),i%2==0?color:shade,.96f);
            facet(p,q,at.subtract(axis.scale(.4)),shade,.82f);
        }
    }
    private void orbit(double r,double pitch,double roll,int color,double width,int gaps) {
        for(int i=0;i<64;i++) {
            if(gaps>0 && i%gaps==0)continue;
            double a=i*Math.TAU/64+time,b=a+Math.TAU/64;
            Vec3 p=polar(a,1,0).xRot((float)pitch).zRot((float)roll);
            Vec3 q=polar(b,1,0).xRot((float)pitch).zRot((float)roll);
            ribbon(p.scale(r),q.scale(r),q.scale(r+width),p.scale(r+width),0xf8ffff,color,.94f);
            ribbon(p.scale(r),q.scale(r),q.scale(r-width*2),p.scale(r-width*2),color,color,.57f);
        }
    }
    private static double noise(int seed){
        double x=Math.sin(seed*41.31+17.7)*753.12;
        return x-Math.floor(x);
    }
    private void solar(double r,boolean explosion) {
        for(int j=0;j<18;j++) {
            double lat=j*Math.PI/18-Math.PI/2,lat2=lat+Math.PI/18;
            for(int i=0;i<36;i++){
                double a=i*Math.TAU/36,b=a+Math.TAU/36;
                for(int corner=0;corner<4;corner++){
                    double theta=corner==0 || corner==3?a:b,y=corner<2?lat:lat2;
                    var normal=polar(theta,Math.cos(y),Math.sin(y));
                    double flow=normal.y*9+Math.sin(normal.x*6+time*1.6);
                    double heat=Math.sin(flow+normal.z*8+time)+.7*Math.cos(normal.x*14+flow-time)
                            +.62*Math.sin(17*normal.z-2*flow+time);
                    v(normal.scale(r),heat>1.2?0xffffee:heat>0?0xffed93:heat>-.9?0xffa225:0xef4110,1);
                }
            }
        }
        // Looping prominences anchored at both ends, with a diffuse corona behind them.
        for(int k=0;k<17;k++){
            float tilt=(float)(k*2.4+time*.13);
            double start=k*1.92+time*.19, span=.35+noise(k)*.87;
            Vec3 prev=null,edge=null;
            for(int j=0;j<=18;j++){
                double t=j/18., lift=Math.sin(t*Math.PI);
                double h=.98+lift*(.1+.32*noise(k+27)+.055*Math.sin(t*10+time*3+k));
                var n=polar(start+span*t,1,0).xRot(tilt).zRot(k*.73f);
                var a=n.scale(r*h);
                var b=n.scale(r*(h+.035+.1*lift));
                if(j>0){
                    ribbon(prev,a,b,edge,0xffdd66,0xff3605,.78f);
                    ribbon(prev,a,a.scale(.84),prev.scale(.84),0xff7a0b,0xff3000,.52f);
                }
                prev=a;edge=b;
            }
        }
        if(explosion)flames(r*2.6,Y);
    }
    private void flames(double r,Vec3 axis){
        boolean cone=axis.horizontalDistanceSqr()>.001;
        double heading=Math.atan2(axis.z,axis.x);
        // A turbulent flame front connects the individual tongues at their roots.
        for(int k=0;k<3;k++){
            Vec3 base=null,tip=null;
            for(int i=0;i<=88;i++) {
                double a=heading+(i/88.-.5)*(cone?2.41:Math.TAU);
                double roll=Math.sin(9*a+time*2+k)+.5*Math.sin(21*a-time*4);
                double d=r*(.52+.19*k+.068*roll);
                double h=r*(.11+.053*roll+.075*Math.sin(29*a+k-time*3));
                var next=polar(a,d,.025);
                var crown=polar(a+.05,d+r*.09,Math.max(.05,h));
                if(i!=0){
                    ribbon(base,next,crown,tip,0xffb212,0xf23604,.92f);
                    ribbon(base,next,next.scale(.68),base.scale(.68),0xff6108,0xec2005,.58f);
                }
                base=next;tip=crown;
            }
        }
        for(int i=0;i<46;i++) {
            double a=cone?heading+(noise(i)-.5)*2.36:i*2.39996;
            double d=r*(.3+.67*Math.sqrt(noise(i+51)));
            double height=r*(.15+.51*noise(i+4))*(.88+.16*Math.sin(time*5+i));
            var root=polar(a,d,.04);
            for(int layer=0;layer<3;layer++){
                var side=polar(a+1.57+layer*1.12,r*(.04+.06*noise(i+32)),0);
                Vec3 left=null,right=null;
                for(int j=0;j<=8;j++){
                    double u=j/8., sway=Math.sin(8*u-4*time+i)+.45*Math.sin(15*u+time*3);
                    var mid=root.add(polar(a,r*.13*u,height*u)).add(side.scale(sway*u*.85));
                    var w=side.scale((1-u)*(.87+.22*Math.sin(u*11+i+time*4))*(layer==2?.54:1));
                    var l=mid.subtract(w);var b=mid.add(w);
                    if(j>0){
                        float alpha=(float)((1-u*u)*.76);
                        int color=j<=1?0xffffbf:j<=3?0xffb311:j<=5?0xff5007:0xd42505;
                        int edge=j<=2?0xffbd21:j<=4?0xff6005:0xe32604;
                        v(left,color,alpha);v(right,color,alpha);
                        v(b,edge,alpha*.82f);v(l,edge,alpha*.82f);
                    }
                    left=l;right=b;
                }
            }
            double lift=(time*.46+noise(i+88))%1;
            var spark=root.add(polar(a,r*.22*lift,height*(.7+lift)));
            ribbon(spark,spark.add(X.scale(.012*r)),spark.add(0,-.08*r,0),spark,
                    0xfffcac,0xff550a,(float)(1-lift));
        }
    }
    private void vein(Vec3 a,Vec3 b,double width,float alpha) {
        var side=b.subtract(a).cross(Y).normalize().scale(width);
        ribbon(a,b,b.add(side),a.add(side),0xf3ffff,0x5cd9ff,alpha);
        ribbon(a,b,b.subtract(side),a.subtract(side),0xf3ffff,0x5cd9ff,alpha);
    }
    private void frost(double r,float age) {
        for(int k=0;k<6;k++){
            double a=k*Math.PI/3+.26;
            var stem=polar(a,r,0);
            var origin=Y.scale(.055);
            vein(origin.add(stem.scale(.16)),origin.add(stem.scale(.94)),r*.024,.89f);
            for(int sign:new int[]{-1,1}){
                var branch=polar(a+sign*1.04,r,0);
                for(int j=0;j<2;j++){
                    var base=origin.add(stem.scale(.38+j*.26));
                    vein(base,base.add(branch.scale(.25-j*.065)),r*.018,.85f);
                }
                vein(origin.add(stem.scale(.17)),origin.add(branch.scale(.17)),r*.012,.74f);
            }
            var tip=origin.add(stem.scale(.94));
            crystal(tip,Y.scale(.08*r),.024*r,0xb4f7ff,0x50baff);
            for(int j=-6;j<6;j++) {
                var u=polar(a+j*.076,r,.05);
                var v=polar(a+(j+1)*.076,r,.05);
                ribbon(u,v,v.scale(.85),u.scale(.85),0x89eaff,0x438dce,.32f);
                ribbon(u,v,v.scale(1.012),u.scale(1.012),0xebffff,0x6adfff,.92f);
            }
            double lift=(age+noise(k))%1;
            var flake=polar(a+age*.27,r*(.5+.37*noise(k+2)),r*.36*lift);
            crystal(flake,Y.scale(.036*r),r*.012,0xeaffff,0x69ceff);
        }
    }
    private void rain(double r,double ceiling) {
        double h=Math.clamp(ceiling,.6,10);
        for(int i=0;i<54;i++){
            double u=(time*(.54+.16*noise(i))+noise(i+72))%1;
            double a=2.39996*i;
            var tip=polar(a,r*Math.sqrt(noise(i+19)),h*(1-u));
            var tail=tip.add(0,Math.min(h*.3,1.35),0);
            var offset=polar(a,.043,0);
            ribbon(tip,tip.add(offset),tail.add(offset),tail,0xc6fbff,0x459cf9,.87f);
            ribbon(tip,tip.subtract(offset),tail.subtract(offset),tail,0xf5ffff,0x8deaff,.8f);
            crystal(tip,Y.scale(.21),.057,0xdbfcff,0x5acedf);
            if(u>.91)vein(tip.multiply(1,0,1).add(0,.06,0),tip.multiply(1,0,1).add(polar(a,.29,.06)),.055,.78f);
        }
    }
    private void sword(Vec3 forward,double r,float age) {
        // Hold the hilt above the marked point. Accelerate the edge into the strike on tick 12.
        var right=forward.cross(Y).normalize();
        double swing=Math.clamp((age-.22)/.38,0,1), angle=1.72*(1-swing*swing);
        double length=r*1.72;
        var hilt=Y.scale(length+.055);
        var axis=Y.scale(-Math.cos(angle)).add(forward.scale(-Math.sin(angle)));
        var tip=hilt.add(axis.scale(length));
        var base=hilt.add(axis.scale(length*.76));
        var ridge=hilt.add(axis.scale(length*.04));
        double w=length*.103;
        for(int side:new int[]{-1,1}){
            var edge=right.scale(side*w);
            var a=hilt.add(edge.scale(.82));var b=base.add(edge);
            for(int face:new int[]{-1,1}){
                var bevel=axis.cross(right).scale(w*.46*face);
                var start=ridge.add(bevel);var stop=base.add(bevel.scale(.7));
                int color=side==face?0x338ccc:0x85eaff;
                v(a,0xf6ffff,1);v(b,0xe6ffff,1);v(stop,color,.93f);v(start,color,.98f);
                facet(b,stop,tip,color,1);
                ribbon(a,b,b.add(edge.scale(.19)),a.add(edge.scale(.19)),0xfaffff,0x49ccff,.97f);
                ribbon(b,tip,tip,b.add(edge.scale(.19)),0xffffff,0x49ccff,1);
            }
            crystal(hilt,edge.scale(3.15).subtract(axis.scale(.42)),w*.42,0xd3fcff,0x348fcc);
        }
        crystal(hilt,axis.scale(-length*.25),w*.48,0xe4ffff,0x1f6ca4);
        crystal(hilt,axis.scale(w*1.2),w*1.08,0xcaffff,0x1878bb);
        if(swing>0 && age<.75)for(int j=0;j<16;j++) {
            double a=angle+j*.053;
            var u=Y.scale(-Math.cos(a)).add(forward.scale(-Math.sin(a)));
            var b=Y.scale(-Math.cos(a+.053)).add(forward.scale(-Math.sin(a+.053)));
            ribbon(hilt.add(u.scale(length)),hilt.add(b.scale(length)),hilt.add(b.scale(length*.45)),
                    hilt.add(u.scale(length*.45)),0xc5fbff,0x56cbff,(16-j)*.036f);
        }
        if(age<.6)orbit(r,0,0,0x66e5ff,r*.016,8);
    }
    private void jet(Vec3 axis,double length,float age,long seed){
        var side=axis.cross(Math.abs(axis.y)>.95?X:Y).normalize();
        var up=axis.cross(side);
        // Rolling tongues and rising sparks at the cooler end of the plume.
        for(int i=0;i<36;i++) {
            double u=(noise(i+22)+age*.45)%1;
            double a=i*2.4+u*1.85;
            double spread=Math.min(length*.09,1.18)*(.28+u*.74);
            var radial=side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            var at=axis.scale(length*(.32+.59*u)).add(radial.scale(spread*(.2+noise(i))));
            var edge=axis.cross(radial).scale(.45*spread);
            var curl=axis.scale(Math.min(length*.09,1.05)).add(radial.scale(spread*.52)).add(0,spread*.28,0);
            var tip=at.add(curl);
            ribbon(at.subtract(edge),at.add(edge),tip,tip,0xff9b10,0xf73200,.7f);
            var ember=tip.add(radial.scale(spread*.22));
            ribbon(ember,ember.add(up.scale(.052)),ember.subtract(axis.scale(.29)),ember,0xffefa0,0xff6f09,.96f);
        }
        for(int k=0;k<15;k++) {
            double a=2.4*k+(seed%73)*.19;
            var dir=side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            var tangent=axis.cross(dir);
            Vec3 l=null,b=null;
            double stop=length*(.72+.28*noise(k));
            for(int j=0;j<=16;j++){
                double t=j/16., phase=t*13+age*4+k;
                double width=(.045+.24*t)*(1-.78*t*t);
                double spread=.048+Math.min(length*.085,1.18)*t;
                var mid=axis.scale(t*stop).add(dir.scale(spread*(.28+.71*noise(k+9)+.12*Math.sin(phase))))
                        .add(tangent.scale(Math.sin(phase)*spread*.2));
                var left=mid.subtract(tangent.scale(width));var right=mid.add(tangent.scale(width));
                if(j>0){
                    float alpha=(float)(.93*(1-t*t));
                    int hot=t<.28?0xfff9d6:t<.54?0xffd951:0xff7510;
                    ribbon(l,left,right,b,hot,t<.4?0xffc34c:0xf33803,alpha);
                }
                l=left;b=right;
            }
        }
    }
    private void vortex(double r){
        for(int k=0;k<7;k++){
            Vec3 prev=null,tail=null;
            for(int i=0;i<=62;i++) {
                double h=i/62.,angle=h*12+time*2+k*Math.TAU/7;
                double width=r*(.17+.64*h*h+.088*Math.cos(11*h+time+k));
                var shift=X.scale(Math.sin(h*4+time)*h*.8);
                var point=polar(angle,width,h*r*1.8).add(shift);
                var other=polar(angle-.29,width*.85,h*r*1.8-.27*r*(1-h*.64)).add(shift);
                if(prev!=null)ribbon(prev,point,other,tail,k%3==0?0xebffff:0x48fff8,0x125bea,.87f);
                if(i%13==k)crystal(point,polar(angle+1,.18,.35),.11,0x50b5ff,0x4cf4ff);
                prev=point;tail=other;
            }
        }
        orbit(r*.9,.04,.04,0x3af8ff,.4,8);
    }
    private void burst(double r){
        orbit(r,.04,.02,0x8b57ff,r*.1,9);
        for(int i=0;i<22;i++){
            double a=i*Math.TAU/22, height=r*(.2+.36*(.5+.5*Math.cos(i*9.1)));
            var p=polar(a,r*(.5+.4*(i%3)/2),height*.55);
            crystal(p,polar(a,height*.38,height),r*.082,0xe09aff,0x6242df);
        }
    }
    private void ray(Vec3 axis,double distance) {
        var u=axis.cross(Math.abs(axis.y)>.95?X:Y).normalize();
        var w=axis.cross(u);
        for(int i=0;i<24;i++) {
            var a=axis.scale(distance*i/24);
            var b=axis.scale(distance*(i+1)/24);
            double t=i*.54+time*2;
            for(int sign:new int[]{-1,1}){
                var p=u.scale(Math.cos(t)*.19*sign).add(w.scale(Math.sin(t)*.19*sign));
                var q=u.scale(Math.cos(t+.54)*.19*sign).add(w.scale(Math.sin(t+.54)*.19*sign));
                ribbon(a,b,b.add(q),a.add(p),0xf8f7ff,sign>0?0x9755ff:0x4bfff8,.95f);
            }
        }
    }
    static boolean draw(EsperNetworking.Fracture f,VertexConsumer out,Matrix4f pose,Vec3 center,float t) {
        var type=f.pattern();
        if(type.ordinal()<QUANTUM.ordinal())return false;
        double time=t*f.life()*.16;
        if(type==SUN && net.minecraft.client.Minecraft.getInstance().level!=null)
            time=net.minecraft.client.Minecraft.getInstance().level.getGameTime()*.16+(t*f.life()%1)*.16;
        var g=new PhaseGeometry(out,pose,center,time,type==SUN?1:Math.min(1,(1-t)*4));
        double r=f.radius(),growth=Math.min(1,Math.sqrt(t*2.5));
        switch(type) {
            case SUN -> g.solar(r,false);
            case SOLAR_FLARE -> g.solar(r*(.09+.32*growth)*(1-.65*t),true);
            case ICE -> g.frost(r*growth,t);
            case ICE_RAIN -> g.rain(r,f.normal().y);
            case FROST_SWORD -> g.sword(f.normal(),r,t);
            case FIRE_JET -> g.jet(f.normal(),r,t,f.seed());
            case FLAME_WAVE -> g.flames(r*growth,f.normal());
            case Q_BURST -> g.burst(r*growth);
            case VORTEX -> g.vortex(r*Math.min(1,.25+growth*1.3));
            case Q_RAY -> g.ray(f.normal(),r);
            case QUANTUM,Q_FIELD -> {
                for(int k=0;k<3;k++)g.orbit(r*(.7+k*.11),k*1.05+time*.7,k*.7,k==1?0x4efff2:0xab6bff,.054,9);
                for(int i=0;i<8;i++) {
                    double a=i*Math.TAU/8+time;
                    g.crystal(polar(a,r,.25*Math.sin(a*3)),Y.scale(r*.2),r*.046,0xba71ff,0x67fdff);
                }
            }
            default -> {return false;}
        }
        return true;
    }

    // Blade vertices bend toward +X above y=17. Follow the center of the actual model,
    // keeping both the front and back rails outside the 1.6 x 0.6 pixel cross section.
    private static Vec3 spine(double h) {
        double x=h<.56?-.12+.34*h:.07+1.24*Math.pow((h-.56)/.44,1.8);
        return new Vec3(x/16,(22.45*h-.36)/16,0);
    }
    static void rampage(PoseStack pose,MultiBufferSource buffers,float t,boolean critical) {
        var out=buffers.getBuffer(ADDITIVE_ENERGY);
        for(int k=0;k<(critical?9:6);k++){
            double rise=(t*.026+noise(k))%1;
            double a=k*2.4+t*.076;
            float power=(float)Math.sin(rise*Math.PI);
            var head=polar(a,.68+.22*noise(k+14),.14+rise*2.52);
            flareSpike(out,pose,head,Y,X,.16,.036,0xeabaff,power);
            var prev=head;
            for(int i=1;i<=9;i++) {
                double jitter=noise(k*43+i+(int)(t*.38))-.5;
                var next=polar(a-i*.097,.69+.24*jitter,head.y-i*.084+jitter*.15);
                float fade=power*(10-i)*.1f;
                tube(out,pose,prev,next,.085,0x7514ef,.28f*fade,4);
                tube(out,pose,prev,next,.012,critical?0xfd6eff:0xc683ff,fade,3);
                prev=next;
            }
        }
    }
    static void blade(PoseStack pose,MultiBufferSource buffers,int id,float t) {
        var out=buffers.getBuffer(ADDITIVE_ENERGY);
        int color=switch(id){case 0->0x4effde;case 1->0x4d94ff;case 2->0xb986ff;default->0xff571a;};
        for(int k=0;k<4;k++){
            int tint=color;
            if ((k&1)==1 && id==3)tint=0x49e4ff;
            if ((k&1)==1 && id==2)tint=0x6dfffe;
            Vec3 from=null;
            for(int i=0;i<=30;i++){
                double h=i/30.,a=k*Math.PI*.5+t*.13+h*(id==0?2.35:id==2?12.56:8.5);
                double wave=Math.sin(h*Math.PI);
                double radius=.096+wave*.021;
                if (id==1) {
                    double flicker=Math.sin(Math.floor(t/2)*4+i*17+k*7);
                    radius+=.022*(1+flicker);
                    a+=.26*flicker;
                }
                if(id==3)radius+=.018*Math.sin(t*.38-i*.68);
                double taper=Math.clamp((h-.92)/.08,0,1);
                radius*=1-taper*taper;
                Vec3 at=spine(h).add(Math.cos(a)*radius,.072*taper,Math.sin(a)*radius*.72);
                if(from!=null){
                    tube(out,pose,from,at,.025,tint,.18f,3);
                    tube(out,pose,from,at,id==1?.011:.008,tint,.92f,4);
                }
                if((i+k*5)%13==0)flareSpike(out,pose,at,Y,X,.075,.026,tint,.85f);
                from=at;
            }
        }
        if(id==0 || id==2)for(int i=0;i<2;i++)
            ring(out,pose,spine((t*.012+i*.5)%1),X,Z.xRot(id==2?.54f:.23f),.147,.008,color,.84f);
    }
}
