package cn.starfall.gala.client;

import cn.starfall.gala.GalaShow;
import net.minecraft.world.phys.Vec3;

import static cn.starfall.gala.client.GalaShowRenderer.*;
import static cn.starfall.gala.client.GalaFlight.*;
import static java.lang.Math.*;

/** Stage-space effects evaluated at the shared playhead, including for late arrivals. */
final class GalaEffects {
    private static final int GOLD=0xffbe48, WHITE=0xfff7df, BLUE=0x52dfff, PINK=0xff5387;
    private static final int[] COLORS={GOLD,BLUE,PINK,0x8affab,0xba8cff};
    private final GalaMesh mesh;
    private final boolean reduced = net.minecraft.client.Minecraft.getInstance().options.particles().get()
            != net.minecraft.client.ParticleStatus.ALL;

    GalaEffects(GalaMesh mesh) {
        this.mesh=mesh;
    }

    // The dial and foreground cues stay legible while all background layers dim together.
    record Lighting(double ambient,double peak) {
        static Lighting at(double t) {
            double peak=ease(60,60.35,t)*(1-ease(61,63,t));
            double ambient=.42*(1-ease(48,57,t))+.75*peak+.11*ease(60,63,t);
            return new Lighting(ambient,peak);
        }
    }

    void draw(double elapsed) {
        double t=min(elapsed,GalaShow.HOLD);
        mesh.fade=ease(0,1.5,t);
        var arena=new GalaArena(mesh,reduced);
        arena.structure();
        for (int side=-1;side<=1;side+=2) {
            if (planesVisible(t)) smoke(t,side);
            if (t>=20 && t<36) {
                balloons(t-20,side,1,false);
                balloons(t-23,side,3,false);
            }
        }
        mesh.luminous();
        Lighting lights=Lighting.at(t);
        arena.illuminate(t,lights);
        new GalaSky(mesh,reduced).draw(t,lights);
        new GalaGarden(mesh,reduced).draw(t,lights);
        festival(t);
        if(planesVisible(t)) engines(t);
        if (t>=27 && t<=35) for (int side=-1;side<=1;side+=2) {
            balloons(t-20,side,1,true);
            balloons(t-23,side,3,true);
        }
        GalaLetters.draw(mesh,t);
        if(t>=82 && t<83.6){
            double age=t-82, r=13*(1-exp(-2.7*age)),power=1-ease(.1,1.6,age);
            Vec3 hit=new Vec3(-1,1.11,15);
            glow(hit,6,WHITE,power*exp(-7*age));
            for(int j=0;j<96;j++){
                double a=j*PI/48;
                Vec3 v=new Vec3(cos(a),0,sin(a));
                Vec3 p=hit.add(v.scale(r)).add(0,.09,0);
                mesh.streak(p.subtract(v.scale(1.7)),p,.035,.13,BLUE,0,power);
                double y=age*(4+3*sin(17*j))-6*age*age;
                if(y>0)glow(hit.add(v.scale(r*(.36+.25*cos(j)))).add(0,y,0),.34,WHITE,power);
            }
        }
        if (t>=60 && t<64) ignition(t-60);
        for(int second:GalaShow.SALVOS) {
            double age=elapsed-second;
            if(age>=0 && age<4) salute(age,(second-1)/4%3);
        }
        for (int side=-1;side<=1;side+=2) {
            for(int n=0;n<3;n++) star(t-30.5-n*1.1,side*(52-7*n),20+n*6);
            if (suitsVisible(t)) meteors(t,side);
        }
    }

    private static final int[] FESTIVAL={9,18,30,41,60};

    // Mirrored salvos roll from the proscenium past the stands and meet behind the crowd.
    private void festival(double t) {
        for(int s=-1;s<=1;s+=2){
            for(int wave=0;wave<FESTIVAL.length;wave++){
                double dt=t-FESTIVAL[wave];
                if(dt<0 || dt>8) continue;
                int count=wave==4?8:4;
                for(int j=0;j<count;j++){
                    double u=j/(count-1d),angle=.43+2.62*u;
                    double age=dt-u*3.6;
                    if(age<0 || age>3.8)continue;
                    double r=54+42*pow(1-u,4)+7*sin(j*3.8+wave);
                    Vec3 base=new Vec3(s*r*sin(angle),1,90-r*cos(angle));
                    Vec3 tip=base.add(s*6,24+9*cos(j*2.2)+9*(1-u),-5);
                    int tint=wave==4?GOLD:COLORS[(wave+j)%3];
                    if(age<1) launch(base,tip,age);
                    burst(tip,(age-1)/1.8,wave==4?15:11,tint,reduced?14:32);
                }
            }
        }
    }

    private void engines(double t) {
        for(int side=-1;side<=1;side+=2) for(int i=0;i<4;i++) {
            Vec3 pos=plane(t,side,i), dir=plane(t+.02,side,i).subtract(plane(t-.02,side,i)).normalize();
            Vec3 across=new Vec3(dir.z,0,-dir.x).normalize();
            for(int sign=-1;sign<=1;sign+=2) {
                Vec3 nozzle=pos.subtract(dir.scale(2.4)).add(across.scale(.48*sign));
                mesh.streak(nozzle,nozzle.subtract(dir.scale(1.4+.2*sin(t*12+i))),.16,.04,BLUE,planeLight(t),0);
                glow(nozzle,.33,WHITE,.8*planeLight(t));
            }
        }
    }

    private void line(Vec3 a,Vec3 b,double width,int color,double opacity) {
        mesh.line(a,b,width,color,opacity);
    }

    private void glow(Vec3 v,double radius,int color,double opacity) {
        mesh.glow(v,radius,color,opacity);
    }

    private void ignition(double t) {
        Vec3 sun=new Vec3(0,54,-16);
        burst(sun,(t-.05)/2.1,26,GOLD,reduced?60:120);
        crownRing(sun,t-.34,30,WHITE);
        willow(sun,t-.6,23);
    }

    private void smoke(double t,int side) {
        for (int i=0;i<4;i++) {
            double begin=t<40?i*.5:76.6, end=begin+(t<40?12:6);
            for (int k=0;k<42;k++) {
                double sample=min(t,end)-k/7d;
                double age=t-sample;
                if (sample<begin || age>=6) break;
                Vec3 at=plane(sample,side,i);
                Vec3 dir=plane(sample+.02,side,i).subtract(at).normalize();
                Vec3 a=at.subtract(dir.scale(3.3));
                double spread=.36+age*.41;
                double light=(1-age/6)*ease(begin,begin+.6,sample)*(1-ease(end-.7,end,sample));
                if(age<2.5) {
                    Vec3 across=new Vec3(dir.z,0,-dir.x).normalize().scale(.48);
                    for(int sign=-1;sign<=1;sign+=2) {
                        Vec3 tip=a.add(across.scale(sign));
                        mesh.streak(tip,tip.subtract(dir.scale(plane(sample-1/7d,side,i).distanceTo(at))),
                                .09+age*.08,.1+age*.08,side<0?BLUE:PINK,.7*light*(1-age/2.5),.65*light*(1-age/2.5));
                    }
                }
                for(int n=0;n<(reduced?2:3);n++) {
                    double wave=sample*3+n*2.1+i;
                    Vec3 drift=new Vec3(.32*cos(wave),.46*sin(wave),.32*sin(wave)).scale(spread);
                    glow(a.add(drift),spread*1.5,side<0?BLUE:PINK,.72*light);
                }
            }
        }
    }

    private void balloons(double elapsed,int side,int i,boolean sparks) {
        if (elapsed<0 || elapsed>12) return;
        double release=i==1?20:23;
        Vec3 origin=plane(release,side,i);
        Vec3 velocity=plane(release+.01,side,i).subtract(plane(release-.01,side,i)).scale(50);
        Vec3 landing=new Vec3(origin.x+velocity.x*2,0,origin.z+velocity.z*2);
        if (elapsed<2) {
            Vec3 pod=origin.add(velocity.scale(elapsed)).add(0,-(origin.y+2*velocity.y)*elapsed*elapsed*.25,0);
            glow(pod,1.5,GOLD,1);
            return;
        }
        for (int n=0;n<36;n++) {
            double age=elapsed-2-(2-n/12)*.6;
            if (age<0) continue;
            double r=11*sqrt((n+1)/36d), angle=n*2.4, duration=5+n%7*.32;
            double rise=min(age,duration);
            Vec3 v=landing.add(r*cos(angle)+sin(angle+rise),rise*(4+.6*sin(n*5)),r*sin(angle));
            if (age>duration) {
                if (sparks) burst(v,age-duration,2.35,GOLD,11);
            } else if (!sparks) {
                mesh.balloon(v,(.72+.21*sin(n*4.7))*ease(0,.35,age),COLORS[n%5],age*3+angle);
            }
        }
    }

    private void meteors(double t,int side) {
        for (int i=0;i<6;i++) {
            double low=38+4*(i/2);
            if (t<60 && (t<low-6 || t>low+7.5)) continue;
            for (int k=0;k<15;k++) {
                double sample=t-k*.1;
                double light=suitLight(sample,i);
                if(light<=0) continue;
                boolean solo=side==1&&i==0&&sample>=79;
                if(solo&&sample>=82)continue;
                Vec3 a=solo?lead(sample):suit(sample,side,i), b=solo?lead(sample-.1):suit(sample-.1,side,i);
                line(a,b,.37-.021*k,BLUE,light*(.8-k*.05));
                line(a,b,.11,WHITE,light*(1-k*.066));
            }
            for (int wave=0;wave<6;wave++) {
                double launch=low+wave*.32, age=t-launch;
                if (age<0||age>1.5) continue;
                Vec3 from=suit(launch,side,i);
                for (int d=-1;d<=1;d+=2) {
                    Vec3 end=from.add(d*(5+wave),wave*.85,0);
                    if (age<.5) line(from,from.lerp(end,age*2),.09,WHITE,1);
                    else burst(end,age-.5,2.5,wave%2==0?GOLD:BLUE,9);
                }
            }
        }
    }

    private void star(double age,double x,double y) {
        if(age<0 || age>=3.4) return;
        Vec3 center=new Vec3(x,y,-6);
        if(age<.8) {launch(center.add(0,-13,0),center,age/.8);return;}
        double f=(age-.8)/2.6, light=1-ease(.35,1,f);
        for(int i=0;i<8;i++) {
            double a=i*PI/4;
            Vec3 dir=new Vec3(cos(a),sin(a),.22*cos(2*a));
            Vec3 tip=center.add(dir.scale((i%2==0?7:4)*(1-exp(-8*f)))).add(0,-3*f*f,0);
            mesh.streak(center,tip,.17,.04,i%2==0?WHITE:BLUE,light,.4*light);
            glow(tip,.57,GOLD,light);
        }
        glow(center,1.1,WHITE,light);
    }

    // Golden-angle sampling gives a full sphere without latitude bands or frame-to-frame noise.
    private void burst(Vec3 center,double age,double radius,int color,int rays) {
        if (age<0||age>=1||mesh.behind(center,radius*1.5)) return;
        double flash=.65*max(0,1-age*5);
        if (flash>0) glow(center,radius*.75,WHITE,flash);
        double seed=center.x*.71+center.y*.33;
        for(int i=0;i<rays;i++) {
            double y=1-2*(i+.5)/rays, a=i*2.39996323+seed;
            double r=sqrt(1-y*y);
            Vec3 v=new Vec3(cos(a)*r,y,sin(a)*r).scale(radius*(.92+.12*sin(a*15)));
            double f=age*(1+.18*cos(i*1.13));
            if (f>=1) continue;
            // Bound the combined light while the sparks still share the launch point.
            double opacity=(1-pow(f,3))*min(1,.04+f*8);
            Vec3 tip=petal(center,v,f,radius);
            Vec3 tail=petal(center,v,max(0,f-.38),radius);
            int tint=i%9==0?WHITE:color;
            mesh.streak(tail,tip,.058,.15,tint,0,opacity);
            glow(tip,rays<16?.45:.78,tint,.82*opacity);
            glow(tip,rays<16?.16:.28,WHITE,opacity);
            if(radius>=10 && i%(reduced?12:5)==0){
                double u=f-.43-.11*sin(i*4.63);
                if(u>0){
                    double split=1-exp(-6*u),shine=opacity*(1-ease(.18,.53,u));
                    glow(tip,1.6,WHITE,shine*exp(-22*u));
                    for(int j=0;j<5;j++){
                        double b=a+j*2*PI/5;
                        Vec3 child=tip.add(cos(b)*radius*.17*split,radius*(.17*sin(b)*split-.54*u*u),sin(b+a)*split*radius*.12);
                        mesh.streak(tip.lerp(child,.42),child,.023,.096,GOLD,0,shine);
                        glow(child,.52,j%2==0?WHITE:tint,shine);
                    }
                }
            }
            if(rays>16 && !reduced) {
                for(int n=1;n<=3;n++) {
                    double back=f-n*.048;
                    if(back>0) glow(petal(center,v,back,radius),.15,WHITE,opacity*(.45+.45*sin(i+n+f*24)));
                }
            }
        }
    }

    private static Vec3 petal(Vec3 center,Vec3 v,double f,double radius) {
        return center.add(v.scale(1-exp(-3.7*f))).add(0,-radius*.34*f*f,0);
    }

    private void willow(Vec3 center,double age,double radius) {
        if (age<0||age>3.4) return;
        for(int i=0;i<54;i++) {
            double a=i*2.39996323, spread=.62+.4*sin(i*.8);
            double life=age/(2.7+.68*cos(i*1.17));
            if (life>=1) continue;
            Vec3 ray=new Vec3(cos(a)*spread,.18+.48*sin(i*2.4),sin(a)*spread).scale(radius);
            Vec3 last=center;
            for(int k=1;k<=14;k++) {
                double f=k*age/14;
                Vec3 point=center.add(ray.scale(1-exp(-2.5*f))).add(.34*sin(i+f*3)*f,-2.25*f*f,0);
                double fade=(1-life*life)*k/14;
                int tint=i%5==0?0xff773a:GOLD;
                mesh.streak(last,point,.052,.108,tint,.54*fade,fade);
                if((k+i)%(reduced?6:2)==0) glow(point,.24,WHITE,fade*(.6+.4*sin(i+k+age*19)));
                last=point;
            }
            glow(last,.39,WHITE,1-life);
        }
    }

    private void crownRing(Vec3 center,double age,double width,int color) {
        if(age<0||age>1.6) return;
        double f=1-exp(-4.1*age);
        for(int i=0;i<72;i++) {
            double a=2*PI*i/72;
            Vec3 v=new Vec3(cos(a),.85*sin(a),.55*sin(a)).scale(width);
            Vec3 tip=center.add(v.scale(f)).add(0,-age*age,0);
            double alpha=(1-age/1.6)*(.87+.13*sin(i+age*18));
            mesh.streak(tip.subtract(v.scale(f*.18)),tip,.025,.12,color,0,alpha);
            glow(tip,.51,color,alpha);
            glow(tip,.21,WHITE,alpha);
        }
    }

    private void launch(Vec3 base,Vec3 target,double progress) {
        progress=progress*(1.45-.45*progress);
        Vec3 tip=base.lerp(target,progress);
        mesh.streak(base.lerp(target,max(0,progress-.43)),tip,.045,.135,GOLD,0,1-ease(.9,1,progress));
        glow(tip,1.3,GOLD,.9);
        glow(tip,.62,WHITE,1);
        for (int i=0;i<16;i++) {
            double d=i*.011;
            if (progress<d) break;
            glow(base.lerp(target,progress-d).add(d*3*sin(i*5),0,d*3*cos(i*5)),.23,GOLD,1-i/16d);
        }
    }


    // Stagger paired rockets from the centre out, keeping the text below the burst line.
    private void salute(double age,int pattern) {
        for(int side=-1;side<=1;side+=2) for(int i=0;i<MECHS_PER_SIDE;i++) {
            int group=i/2;
            double a=age-.14*group;
            if(a<0)continue;
            int color=switch(pattern){
                case 0->GOLD;
                case 1->side<0?BLUE:PINK;
                default->group==1?0xff7845:0xffdb80;
            };
            Vec3 center=new Vec3(side*(15+28*group),48-6*group+(pattern==1?8*(group-1):0),-15);
            if(a<1.1) {
                Vec3 base=mechMark(side,i).add(0,6.4+1.2*(i%3),0);
                double u=a/1.1;
                Vec3 head=base.lerp(center,u*(1.45-.45*u));
                double flash=1-ease(.03,.34,a);
                glow(base,3.6,GOLD,flash);
                glow(base,1.6,WHITE,flash);
                mesh.streak(base,head,.07,.25,color,.34,1);
                mesh.streak(base,head,.025,.095,WHITE,0,1);
                glow(head,1.9,color,1);
                glow(head,.74,WHITE,1);
            } else if(i%2==0) {
                double f=a-1.1;
                double radius=group==1?16:13;
                burst(center,f/2.45,radius,color,reduced?42:84);
                if(pattern==0) crownRing(center,f-.22,radius*1.13,WHITE);
                else if(pattern==1) burst(center,(f-.36)/1.8,radius*.56,GOLD,reduced?18:36);
                else if(group==1) willow(center,f*1.4,radius*.85);
            }
        }
    }
}
