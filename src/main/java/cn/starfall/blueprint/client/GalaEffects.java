package cn.starfall.blueprint.client;

import net.minecraft.world.phys.Vec3;

import static cn.starfall.blueprint.client.GalaShowRenderer.*;
import static cn.starfall.blueprint.client.GalaFlight.*;
import static java.lang.Math.*;

/** Stage-space effects evaluated at the shared playhead, including for late arrivals. */
final class GalaEffects {
    private static final int GOLD=0xffbe48, WHITE=0xfff7df, BLUE=0x52dfff, PINK=0xff5387;
    private static final int[] COLORS={GOLD,BLUE,PINK,0x8affab,0xba8cff};
    // Seven bits per row. Two unlit columns between glyphs, common baseline.
    private static final int[] TWO={62,65,65,1,2,4,8,16,32,64,127};
    private static final int[] ZERO={62,65,65,65,65,65,65,65,65,65,62};
    private static final int[] SEVEN={127,1,2,2,4,8,8,16,16,32,32};
    private static final int[][] YEAR={TWO,ZERO,TWO,SEVEN};
    private static final String[] DIGITS={"abcdef","bc","abdeg","abcdg","bcfg","acdfg","acdefg","abc","abcdefg","abcdfg"};
    private static final int[][] SEGMENTS={{-3,5,3,5},{3,5,3,0},{3,0,3,-5},{3,-5,-3,-5},
            {-3,-5,-3,0},{-3,0,-3,5},{-3,0,3,0}};
    private final GalaMesh mesh;
    private final boolean reduced = net.minecraft.client.Minecraft.getInstance().options.particles().get()
            != net.minecraft.client.ParticleStatus.ALL;

    GalaEffects(GalaMesh mesh) {
        this.mesh=mesh;
    }

    void draw(double t) {
        mesh.fade=ease(0,1.5,t)*(1-ease(101,105,t));
        double stageFade=mesh.fade;
        mesh.panel(0,12,26,10,0x081222);
        mesh.fade*=1-ease(61,64,t);
        mesh.panel(0,3.5,12,6,0x081222);
        mesh.fade=stageFade;
        for (int side=-1;side<=1;side+=2) {
            if (planesVisible(t)) smoke(t,side);
            if (t>=20 && t<36) {
                balloons(t-20,side,1,false);
                balloons(t-23,side,3,false);
            }
        }
        mesh.luminous();
        if(planesVisible(t)) engines(t);
        if (t>=27 && t<=35) for (int side=-1;side<=1;side+=2) {
            balloons(t-20,side,1,true);
            balloons(t-23,side,3,true);
        }
        digits(t<60?"2026":"2027",12,.7,t<60?WHITE:GOLD);
        int remain=max(0,60-(int)t);
        mesh.fade*=1-ease(61,64,t);
        double pulse=t>=50 && t<61?pow(1-(t-floor(t)),4):0;
        digits(Integer.toString(remain),3.5,.35+.11*ease(49.3,50,t)+.06*pulse,remain==0?GOLD:BLUE);
        mesh.fade=stageFade;
        if(t>=48 && t<57) for(int i=0;i<10;i++) {
            double light=ease(48,49.8,t)*(1-ease(min(50.8+i,56.5),min(51+i,57),t));
            for(int side:new int[]{-1,1}) glow(new Vec3(side*(7.5+(9-i)*1.15),3.5,1),.74,BLUE,light);
        }
        if (t>=60 && t<67.5) year(t-60);
        if (t>84) curtain(t);
        for (int side=-1;side<=1;side+=2) {
            line(new Vec3(side*6,0,1),new Vec3(side*57,0,1),.17,GOLD,1-ease(49,50,t)+ease(60,60.45,t));
            for(int n=0;n<3;n++) star(t-30.5-n*1.1,side*(52-7*n),20+n*6);
            if (suitsVisible(t)) meteors(t,side);
            for (int i=0;i<3;i++) {
                int x=side*(24+14*i);
                starCrown(t-66-i,x);
                starCrown(t-78,x);
            }
            for (int i=0;i<6;i++) wingShell(t-72-2*i,side,i/2);
        }
    }

    // One light for each performer. The two wings fold into an arch, then break into rain.
    private void curtain(double t) {
        for(int side=-1;side<=1;side+=2) {
            Vec3 previous=null;
            for(int i=0;i<13;i++) {
                double u=i/12d, age=t-84-(12-i)*.22;
                double rise=ease(0,5,age), lit=ease(0,.8,age);
                double fall=max(0,t-97-u*1.3);
                double x=side*(2+u*47), y=48-20*u*u+1.5*sin(PI*u*4);
                int tint=i<4?(side<0?BLUE:PINK):i<10?WHITE:GOLD;
                Vec3 start=new Vec3(side*(24+14*(i%3)),6,-2);
                Vec3 end=new Vec3(x,y,-5);
                Vec3 v=start.lerp(end,rise).add(side*sin(PI*rise)*7,7*sin(PI*rise)-1.42*fall*fall,0);
                double light=lit*(1-ease(2,5.5,fall));
                if(previous!=null) line(previous,v,.046,GOLD,.64*ease(3,5,age)*(1-ease(96,98,t)));
                previous=v;
                glow(v,1.23+.16*sin(4*t+i),tint,light);
                glow(v,.48,WHITE,light);
                if(fall>0) mesh.streak(v,v.add(0,fall*1.7,0),.13,.025,GOLD,light,0);
                if(!reduced && age>0 && age<5) {
                    for(int j=1;j<=6;j++) {
                        double r=ease(0,5,age-j*.06);
                        glow(start.lerp(end,r).add(side*sin(PI*r)*7,7*sin(PI*r),0),.35,tint,light*(1-r));
                    }
                }
            }
            for(int n=0;n<3;n++) {
                double age=t-91.5-1.25*n;
                Vec3 tip=new Vec3(side*(54-9*n),33+n*8,-14);
                if(age>=0 && age<1.3) launch(tip.add(0,-31,0),tip,age/1.3);
                burst(tip,age-1.3,6+n,side<0?BLUE:PINK,44);
                willow(tip,age-1.7,7+n);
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

    private void digits(String text,double y,double scale,int color) {
        for (int i=0;i<text.length();i++) {
            double x=(i-(text.length()-1)*.5)*9;
            for (char c:DIGITS[text.charAt(i)-'0'].toCharArray()) {
                int[] s=SEGMENTS[c-'a'];
                Vec3 start=new Vec3((x+s[0])*scale,y+s[1]*scale,.1);
                Vec3 end=new Vec3((x+s[2])*scale,y+s[3]*scale,.1);
                line(start,end,scale*.57,color,1);
            }
        }
    }

    private void year(double t) {
        if (t<2) {
            launch(new Vec3(0,3,-4),new Vec3(0,35,-4),t/2);
        } else {
            double age=t-2;
            for(int i=0;i<4;i++) for(int row=0;row<11;row++) for(int col=0;col<7;col++) {
                if((YEAR[i][row] & (64>>col))==0) continue;
                double fall=max(0,age-3-.06*(10-row));
                double light=ease(0,.12,age)*(1-ease(.1,1.45,fall));
                double phase=i*11+row*5+col;
                Vec3 v=new Vec3(i*9+col-16.5+.35*fall*sin(phase),35+(5-row)*1.12-6*fall*fall,.1);
                glow(v,1.32,GOLD,light*(.63+.12*sin(age*9+phase)));
                glow(v,.55,WHITE,light);
                if(fall>0) mesh.streak(v,v.add(0,2*fall,0),.08,.02,GOLD,light,0);
            }
            for(int i=0;i<84;i++) {
                double a=t-2-i*.012;
                if(a<0||a>3) continue;
                Vec3 point=new Vec3(i*.5-21,27-.48*a*a+.42*sin(i*.12),-.6);
                glow(point,.47,GOLD,1-a/3);
                glow(point.add(0,-a*(1+sin(i)),0),.22,WHITE,.65*(1-a/3));
            }
        }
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
                Vec3 a=suit(sample,side,i), b=suit(sample-.1,side,i);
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
        if (age<0||age>=1) return;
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

    private void starCrown(double t,int x) {
        if (t<0||t>5.8) return;
        int index=(abs(x)-24)/14;
        Vec3 center=new Vec3(x,42-index*5,-9-index*4);
        if (t<1) {
            launch(new Vec3(x,6,0),center,t);
            return;
        }
        crownRing(center,t-1,8.5,GOLD);
        burst(center,t-1,6.5,0xff823f,48);
        burst(center,t-1.6,9.6,index==0?BLUE:index==1?0x54ffd2:PINK,96);
        burst(center.add(0,2,0),t-1.85,6.2,0xb5baff,56);
        willow(center,t-2.4,9);
    }

    private void wingShell(double t,int side,int type) {
        if (t<0||t>5) return;
        Vec3 center=new Vec3(side*56,21+type*7,-20);
        if (t<1.1) {
            launch(new Vec3(side*56,0,-20),center,t/1.1);
        } else if (type==0) {
            burst(center,t-1.1,8,PINK,76);
            burst(center.add(4*side,4,0),t-1.38,5,GOLD,46);
        } else if (type==1) {
            burst(center,t-1.1,8,BLUE,80);
            crownRing(center,t-1.1,10,0x83fff1);
            burst(center,t-1.57,4,WHITE,34);
        } else {
            burst(center,t-1.1,7,GOLD,52);
            willow(center,t-1.1,12);
        }
    }
}
