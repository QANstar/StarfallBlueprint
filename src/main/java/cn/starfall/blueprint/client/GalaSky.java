package cn.starfall.blueprint.client;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static cn.starfall.blueprint.client.GalaFlight.ease;

/** Distant curtains and close, articulated phoenix flyovers. Absolute playhead, no entity state. */
final class GalaSky {
    private static final int GOLD=0xffad29, WHITE=0xfff4b0, RED=0xff3820, CYAN=0x29f6fa, PINK=0xff3973;
    private final GalaMesh m;
    private final boolean low;
    GalaSky(GalaMesh m,boolean low){this.m=m;this.low=low;}
    void draw(double t){
        double light=1-.97*ease(49,57,t)+.97*ease(60,60.33,t);
        double peak=ease(60,60.6,t)*(1-ease(67,73,t));
        aurora(t,light,peak);
        waterfalls(t,light,peak);
        phoenix(t-15.6,1);
        phoenix(t-82,-1);
        if(!low) fireflies(t,light,peak);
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
            int tint=GalaMesh.mix(0x6436ff,GalaMesh.mix(0x19ffbf,0xff268f,ease(-.42,.42,sin(a))),q);
            double v=light*edge*(.24+.22*peak)*(.74+.26*cos(9*a+t*.64));
            Vec3 top=p.add(-13*sin(a),27+10*q+7*sin(a*13+t*.41),13*cos(a));
            if(previous!=null){
                m.curtain(previous,p,top,cap,lastColor,tint,lastLight,v,true);
                m.curtain(previous.add(0,-8,0),p.add(0,-8,0),p,previous,lastColor,tint,lastLight,v,false);
            }
            previous=p;cap=top;lastLight=v;lastColor=tint;
            if(j%4==0)m.glow(p,.67,WHITE,light*.55*edge);
        }
        for(int j=0;j<(low?15:48);j++){
            double u=(t*.24+j*.618)%1,a=j*2.399963;
            Vec3 v=new Vec3(76*sin(a),71+14*sin(j*5.3),90-76*cos(a));
            Vec3 d=new Vec3(28*cos(a),-45,28*sin(a));
            Vec3 p=v.add(d.scale(u));
            double f=light*pow(sin(PI*u),3);
            if(m.behind(p,14))continue;
            m.streak(p.subtract(d.scale(.26)),p,.014,.135,j%3==0?GOLD:CYAN,0,.59*f);
            m.glow(p,.89,WHITE,f);
        }
    }
    private void waterfalls(double t,double light,double peak){
        // Cascades hang from the outer wing spars, not in the centre sight line.
        for(int s=-1;s<=1;s+=2)for(int i=0;i<(low?90:320);i++){
            double u=(i*.61803399)%1, a=t*.5-u*7;
            double h=10+21*u*u+3*sin(a),x=s*(38+45*u);
            double f=(i*.75487766+t*(.43+.1*sin(i*7.2)))%1;
            double z=-9+9*sin(u*4)+.9*sin(i*5);
            Vec3 p=new Vec3(x+s*f*f*4,h*(1-f*f),z+f*3);
            if(m.behind(p,6)) continue;
            double v=light*(.36+.49*peak+.28*pow(.5+.5*sin(a*2),5))*sin(PI*f);
            int c=i%4==0?(s<0?CYAN:PINK):GOLD;
            m.streak(p.add(0,1+3*f,0),p,.014,.085,c,0,v);
            m.glow(p,.54,c,v);
            if(i%5==0)m.glow(p,.22,WHITE,v);
        }
    }
    private void fireflies(double t,double light,double peak){
        for(int j=0;j<420;j++){
            double a=j*2.39996323+t*.055,r=9+37*((j*.4142)%1);
            double f=(j*.618+t*.119)%1;
            double x=r*sin(a),z=90-r*cos(a);
            double clear=ease(3,16,abs(x));
            Vec3 p=new Vec3(x+1.2*sin(t+j),-2.45+f*(.5+clear*(5+6*peak)),z);
            if(m.behind(p,1))continue;
            double v=sin(PI*f)*light*(.55+.45*cos(j*13+t*3));
            m.glow(p,.24,j%3==0?CYAN:GOLD,v);m.glow(p,.1,WHITE,v);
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
