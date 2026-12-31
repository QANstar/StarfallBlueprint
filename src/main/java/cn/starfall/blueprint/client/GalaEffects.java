package cn.starfall.blueprint.client;

import net.minecraft.world.phys.Vec3;

import static cn.starfall.blueprint.client.GalaShowRenderer.*;
import static cn.starfall.blueprint.client.GalaFlight.*;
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

    void draw(double t) {
        mesh.fade=ease(0,1.5,t)*(1-ease(101,105,t));
        var arena=new GalaArena(mesh,reduced);
        arena.structure(t);
        for (int side=-1;side<=1;side+=2) {
            if (planesVisible(t)) smoke(t,side);
            if (t>=20 && t<36) {
                balloons(t-20,side,1,false);
                balloons(t-23,side,3,false);
            }
        }
        mesh.luminous();
        arena.illuminate(t);
        new GalaSky(mesh,reduced).draw(t);
        new GalaGarden(mesh,reduced).draw(t);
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
        if(t>=48 && t<57) for(int i=0;i<10;i++) {
            double light=ease(48,49.8,t)*(1-ease(min(50.8+i,56.5),min(51+i,57),t));
            for(int side:new int[]{-1,1}) glow(new Vec3(side*(7.5+(9-i)*1.15),3.5,1),.74,BLUE,light);
        }
        if (t>=60 && t<71) ignition(t-60);
        if (t>84) curtain(t);
        for (int side=-1;side<=1;side+=2) {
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

    // Mirrored salvos roll from the proscenium past the stands and meet behind the crowd.
    private void festival(double t) {
        for(int s=-1;s<=1;s+=2){
            for(int wave=0;wave<8;wave++){
                double start=switch(wave){case 0->9;case 1->18;case 2->30;case 3->41;case 4->60;case 5->70;case 6->79;default->94;};
                double dt=t-start;
                if(dt<0 || dt>8) continue;
                int count=wave==4?16:8;
                for(int j=0;j<count;j++){
                    double u=j/(count-1d),angle=.43+2.62*u;
                    double age=dt-u*3.6;
                    if(age<0 || age>3.8)continue;
                    double r=54+42*pow(1-u,4)+7*sin(j*3.8+wave);
                    Vec3 base=new Vec3(s*r*sin(angle),1,90-r*cos(angle));
                    Vec3 tip=base.add(s*6,24+9*cos(j*2.2)+9*(1-u),-5);
                    int tint=COLORS[(wave+j)%5];
                    if(age<1) launch(base,tip,age);
                    burst(tip,(age-1)/1.8,wave==4?15:11,tint,reduced?20:52);
                    if(j%3==0) crownRing(tip,age-1.27,16,GOLD);
                }
            }
            double dt=t-60;
            if(dt>=0 && dt<6){
                Vec3 high=new Vec3(s*46,54,-18);
                burst(high,(dt-2.3)/2.2,22,s<0?BLUE:PINK,reduced?40:108);
                crownRing(high,dt-2.65,25,GOLD);
                for(int i=0;i<3;i++){
                    Vec3 p=new Vec3(s*(36+i*14),49-i*8,-21+i*8);
                    double age=dt-i*.21;
                    burst(p,age/2.2,23-i*2,i==0?GOLD:s<0?BLUE:PINK,reduced?44:112);
                    if(i==0) willow(p,age-.48,23);
                }
                for(int j=0;j<26;j++){
                    double f=dt-j*.044;if(f<=0||f>2.6)continue;
                    Vec3 base=new Vec3(s*(14+j*1.75),1,10+j*.33);
                    for(int k=0;k<(reduced?3:8);k++){
                        double v=(f+k*.13)%1.1;
                        Vec3 p=base.add(s*v*(3+sin(k)*2),v*(25+5*sin(j))-18*v*v,v*k);
                        mesh.streak(p.add(-s*.3,-2+v*3,0),p,.03,.15,GOLD,0,(1-ease(1,2.6,f))*(1-v/1.1));
                    }
                }
                if(dt<2.5)for(int i=0;i<144;i++){
                    double a=PI*i/144,r=9+dt*54;
                    Vec3 v=new Vec3(s*sin(a),0,cos(a));
                    Vec3 p=v.scale(r).add(0,12+sin(a*8)*2+dt*3,0);
                    mesh.streak(p.subtract(v.scale(8)),p,.06,.23,GOLD,0,1-dt/2.5);
                    glow(p,.65,WHITE,1-dt/2.5);
                }
            }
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
                Vec3 start=new Vec3(side*(24+14*(i%3)),6,18-3*(i%3));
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

    private void ignition(double t) {
        Vec3 sun=new Vec3(0,54,-16);
        for(int j=0;j<3;j++){
            double a=t-j*1.37;
            burst(sun,(a-.05)/2.1,26+j*3,j==0?GOLD:j==1?PINK:BLUE,reduced?76:180);
            crownRing(sun,a-.34,30+j*3,WHITE);
            if(j==2)willow(sun,a-.9,29);
        }
        // A two-tier coronet around the audience, open towards the central inscription.
        for(int j=0;j<24;j++){
            double a=.78+4.72*j/23,delay=abs(11.5-j)*.105;
            Vec3 dir=new Vec3(sin(a),0,-cos(a));
            Vec3 p=dir.scale(27).add(0,1,90);
            Vec3 q=dir.scale(34).add(0,18+6*(j%2),90);
            double f=t-delay;
            if(f>=0 && f<.85)launch(p,q,f/.85);
            burst(q,(f-.85)/1.5,7,COLORS[j%5],reduced?10:24);
            Vec3 roof=dir.scale(17).add(0,33+4*cos(a*6),90);
            double age=t-2.25-.12*j;
            if(age>=0 && age<1)launch(q,roof,age);
            burst(roof,(age-1)/1.68,9,j%2==0?GOLD:BLUE,reduced?14:32);
        }
        for(int i=0;i<640;i+=reduced?3:1){
            double a=i*2.39996323,age=t-.004*i;
            if(age<=0 || age>=8) continue;
            double r=(10+23*(.5+.5*sin(i*4.71)))*(1-exp(-age*1.7));
            double y=8+13*age-1.96*age*age+5*sin(i);
            Vec3 p=new Vec3(r*cos(a)+sin(age*2+i),y,90+r*sin(a));
            double alpha=ease(0,.5,age)*(1-ease(5.5,7.4,age));
            mesh.streak(p.add(.18*cos(a),.22*(age-3),.16*sin(a)),p,.026,.09,COLORS[i%5],0,alpha);
            glow(p,.29,GOLD,alpha);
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

    private void starCrown(double t,int x) {
        if (t<0||t>5.8) return;
        int index=(abs(x)-24)/14;
        Vec3 center=new Vec3(x,42-index*5,-9-index*4);
        if (t<1) {
            launch(new Vec3(x,6,18-3*index),center,t);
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
