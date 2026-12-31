package cn.starfall.gala.client;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static cn.starfall.gala.client.GalaFlight.ease;

/** Distant curtains and close, articulated phoenix flyovers. Absolute playhead, no entity state. */
final class GalaSky {
    private static final int GOLD=0xffad29, WHITE=0xfff4b0, RED=0xff3820, PINK=0xff3973;
    private final GalaMesh m;
    private final boolean low;
    GalaSky(GalaMesh m,boolean low){this.m=m;this.low=low;}
    void draw(double t,GalaEffects.Lighting lights){
        if(lights.ambient()>0) aurora(t,lights.ambient(),lights.peak());
        phoenix(t-15.6,1);
        phoenix(t-82,-1);
    }
    private void aurora(double t,double light,double peak){
        // Leave a clean notch in the northern sky for the stage lettering.
        int n=low?168:480;
        Vec3 previous=null,cap=null;int lastColor=0;double lastLight=0;
        for(int j=0;j<=n;j++){
            double a=j*2*PI/n, edge=ease(.22,1.12,min(a,2*PI-a));
            double phase=3*a+t*.32, r=82+9*sin(phase*2)+5*cos(11*a-t*.33);
            double y=28+8*cos(phase)+5*sin(8*a-t*.51);
            Vec3 p=new Vec3(r*sin(a),y,90-r*cos(a));
            if(m.behind(p,25)){previous=null;continue;}
            double q=.5+.5*cos(phase+sin(phase*2));
            int tint=GalaMesh.mix(0x395aa4,0x66ccff,q);
            double v=light*edge*(.24+.22*peak)*(.74+.26*cos(9*a+t*.64));
            Vec3 top=p.add(-13*sin(a),27+10*q+7*sin(a*13+t*.41),13*cos(a));
            if(previous!=null){
                m.curtain(previous,p,top,cap,lastColor,tint,lastLight,v,true);
                m.curtain(previous.add(0,-8,0),p.add(0,-8,0),p,previous,lastColor,tint,lastLight,v,false);
            }
            previous=p;cap=top;lastLight=v;lastColor=tint;
            if(j%4==0)m.glow(p,.67,WHITE,light*.55*edge);
        }
    }
    // Cross above the dial, then bank toward and pass over the audience. Tails use the
    // same world curve with delayed samples so they cannot snap when the bird banks.
    static Vec3 body(double u,int s){
        double x=s*(-74+17*u+17*sin(.63*u)-25*ease(4,7,u));
        return new Vec3(x,51+11*sin(u*.68)-10*ease(4,8,u),-46+12*u+1.2*u*u);
    }
    private void phoenix(double u,int side){
        if(u<=0||u>=10.5)return;
        double opacity=ease(0,1.45,u)*(1-ease(8.3,10.5,u));
        Vec3 o=body(u,side),d=body(u+.02,side).subtract(body(u-.02,side)).normalize();
        Vec3 across=new Vec3(d.z,0,-d.x).normalize();
        Vec3 up=d.cross(across).normalize();
        for(int s=-1;s<=1;s+=2){
            Vec3 last=o;
            for(int j=0;j<=32;j++){
                double f=j/32d,beat=sin(3.1*u-1.6*f),bank=.26*side*cos(u*.82);
                Vec3 ridge=o.add(across.scale(s*21*f)).add(up.scale(4*sin(PI*f)+f*(8*beat+s*bank*17))).add(d.scale(3*sin(PI*f)-3*f*f));
                Vec3 tip=ridge.add(d.scale(-(3.5+7*f+2*sin(f*PI)))).add(across.scale(s*(1+3*f))).add(up.scale(1.6*cos(3.1*u-f*2)));
                double pulse=.5+.5*sin(f*12-u*5);
                m.line(last,ridge,.14,GOLD,opacity);
                m.streak(ridge,tip,.43,.034,GalaMesh.mix(RED,GOLD,pulse),opacity,.32*opacity);
                m.glow(tip,.7,WHITE,opacity);m.glow(ridge,.88,GOLD,opacity);
                if(!low){
                    Vec3 covert=ridge.lerp(tip,.58).add(up.scale(.53)).add(across.scale(s*.68));
                    m.streak(ridge,covert,.27,.047,GOLD,.62*opacity,opacity);
                    m.glow(covert,.53,WHITE,opacity);
                    for(int k=1;k<=3;k++){
                        Vec3 root=ridge.lerp(tip,.35+k*.14);
                        m.streak(root,root.add(across.scale(s*.61)).subtract(d.scale(.98)),.093,.01,RED,opacity,0);
                    }
                }
                if(j%3==0)m.streak(ridge,tip,.12,.02,WHITE,opacity,0);
                last=ridge;
            }
            for(int j=0;j<4;j++){
                Vec3 prev=o;
                for(int k=1;k<=36;k++){
                    double f=k/36d;
                    Vec3 p=body(u-f*(1.95-.24*j),side).add(across.scale(s*f*(2+3*j+2*sin(7*f-3*u)))).add(up.scale(f*(3*sin(9*f-3*u+j)-5)));
                    double v=opacity*(1-.75*f);
                    m.streak(prev,p,.47-.36*f,.45-.36*f,j==0?WHITE:j==3?PINK:GOLD,v,.92*v);
                    if(k%2==0)m.glow(p,.66,j%2==0?GOLD:RED,v);
                    prev=p;
                }
            }
        }
        Vec3 head=o.add(d.scale(4.8)).add(up.scale(2));
        for(int j=0;j<34;j++){
            double f=j/33d,r=1.4*sin(PI*f),a=j*2.399963;
            Vec3 p=o.add(d.scale(9*f-5)).add(up.scale(1.8*f*f+r*cos(a))).add(across.scale(r*sin(a)));
            m.glow(p,.97,j%3==0?GOLD:RED,opacity);
            m.streak(p,p.subtract(d.scale(1.7)).add(up.scale(-.44)),.18,.028,GOLD,opacity,0);
        }
        m.streak(o.subtract(d.scale(5)),o,.56,1.51,RED,opacity*.55,opacity);
        m.streak(o,head,1.45,.58,GOLD,opacity,opacity);
        m.glow(head,2.2,WHITE,opacity);
        m.streak(head,head.add(d.scale(2)),.51,.03,GOLD,opacity,opacity);
        for(int j=-1;j<=1;j++)m.streak(head,head.add(up.scale(3)).subtract(d.scale(3)).add(across.scale(j)),.24,.02,RED,opacity,opacity);
    }
}
