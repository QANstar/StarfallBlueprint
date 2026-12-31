package cn.starfall.blueprint.client;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static cn.starfall.blueprint.client.GalaFlight.ease;

/** A light garden between the proscenium (z=0) and the standing audience (z=90). */
final class GalaGarden {
    private static final int GOLD=0xffbf62, PEARL=0xfffada, AQUA=0x87caff, ROSE=0xd3e4ff;
    private static final double[] SALVOS={12,24,40,61.65,71,90};
    // Sparse charges, not a floating sign. Coordinates specify launch velocities.
    private static final String[][] FACES={
        {"..#.......#..","...#.....#...","..#########..",".#.........#.","#..##...##..#","#..##...##..#","#...........#",".#..#...#..#.","..#..###..#..","...#######..."},
        {"..#.........#..",".#..#.....#..#.","#..#.#...#.#..#","#.............#","#.....#.#.....#",".#.....#.....#.","..#.........#.."},
        {"..#.........#..",".#..#.....#..#.","#....#...#....#","#...#.....#...#","#.............#",".#...#...#...#.","..#...###...#.."}
    };
    private final GalaMesh m;
    private final boolean low;
    GalaGarden(GalaMesh m,boolean low){this.m=m;this.low=low;}

    void draw(double t){
        double light=1-.94*ease(48,57,t)+.94*ease(60,60.25,t);
        double peak=ease(60,60.35,t)*(1-ease(66,71,t));
        light*=(.5+.5*peak)*(1-.58*ease(78,81,t)*(1-ease(94,97,t)));
        water(t,light,peak);
        for(int s=-1;s<=1;s+=2){
            int tint=s<0?AQUA:ROSE;
            for(int j=0;j<12;j++){
                double f=j/11d;
                Vec3 root=new Vec3(s*(69-27*f+4*sin(6*f)),0,3+56*f);
                if(m.behind(root,22))continue;
                double wave=pow(.5+.5*cos(2.6*t-8*f),3);
                double height=(4+11*wave+9*peak)*light;
                for(int k=-2;k<=2;k++){
                    double age=(t*.95+j*.17+k*.071+1)%1;
                    Vec3 last=root;
                    for(int q=1;q<=8;q++){
                        double u=q/8d;
                        Vec3 p=root.add(s*k*3.4*u,height*4*u*(1-u)*(1-.12*abs(k)),u*(5+k));
                        m.streak(last,p,.042,.079,k==0?GOLD:tint,light*.36,light*(1-u)*.83);
                        last=p;
                    }
                    Vec3 drop=root.add(s*k*3.4*age,height*4*age*(1-age)*(1-.12*abs(k)),age*(5+k));
                    m.glow(drop,.68,PEARL,light*sin(PI*age));
                }
                // A second row of comets leaves the ground in a travelling wave.
                double cycle=(t-j*.29+12)%6;
                if(cycle<2.8 && light>.12){
                    Vec3 end=root.add(s*7,18+6*cos(j*3.3),-6);
                    double u=1-pow(1-min(1,cycle/1.3),2);
                    Vec3 head=root.lerp(end,u);
                    m.streak(root.lerp(end,max(0,u-.37)),head,.025,.14,GOLD,0,light*(1-u*u));
                    m.glow(head,1.13,PEARL,light*(1-ease(1.2,1.6,cycle)));
                    if(cycle>1.25) bloom(end,cycle-1.25,tint,j,light);
                }
            }
            for(int j=0;j<5;j++){
                double at=switch(j){case 0->4;case 1->19;case 2->33;case 3->64;default->85;};
                double age=t-at;
                if(age>=0 && age<3.3) shell(new Vec3(s*47,47,-13),age,-1-j,tint);
            }
        }
        for(int j=0;j<SALVOS.length;j++){
            double age=t-SALVOS[j];if(age<0||age>=3.3)continue;
            int kind=switch(j){case 0->0;case 1->1;case 4->2;default->-j;};
            shell(new Vec3(0,j==5?60:53,-12),age,kind,j==0?0x80ffac:j==1?ROSE:GOLD);
        }
    }

    private void water(double t,double light,double peak){
        // Petal-shaped ripples at ankle height, reaching all the way to the viewing point.
        int steps=low?64:144;
        for(int ring=0;ring<6;ring+=3){
            double f=(ring/6d+t/6)%1, radius=2.6+21*f;
            double v=light*sin(PI*f)*(.4+.48*peak);
            Vec3 last=null;
            for(int j=0;j<=steps;j++){
                double a=2*PI*j/steps,r=radius*(1+.14*cos(8*a-1.25*t));
                Vec3 p=new Vec3(r*sin(a),-2.65+.11*sin(8*a+t),90-r*cos(a));
                if(last!=null && !m.behind(p,3)){
                    m.line(last,p,.017+f*.028,ring%2==0?GOLD:a<PI?ROSE:AQUA,v);
                    if(j%4==0)m.glow(p,.12+.15*f,PEARL,v);
                }
                last=p;
            }
        }
        if(peak>0)for(int j=0;j<4;j++){
            double age=t-60-j*.88;
            if(age<0 || age>4)continue;
            double r=age*31;
            for(int k=0;k<=steps;k++){
                double a=2.7*(k/(double)steps-.5);
                Vec3 p=new Vec3(r*sin(a),-2.28+.19*cos(7*a+t),r*cos(a));
                double alpha=sin(PI*age/4);
                m.streak(p.add(-3*sin(a),0,-3*cos(a)),p,.034,.15,GOLD,0,alpha);
                m.glow(p,.36,PEARL,alpha);
            }
        }
        // Reflected light below the eye line; leave a corridor immediately around the anchor.
        for(int j=0;j<36;j+=low?2:1){
            double z=14+j*2.05, width=72-.59*z, f=(90-z)/80;
            for(int k=-28;k<=28;k++){
                double x=(k+.44*sin(j*8+k*21))*width/28;
                double d=hypot(x,z),phase=.42*d-3.2*t;
                double swell=pow(.5+.5*cos(phase),5);
                double h=-2.46+(.19+.42*f)*sin(.32*x+phase)*.55;
                Vec3 p=new Vec3(x,h,z+.52*sin(k*7+j));
                if(m.behind(p,1))continue;
                int color=GalaMesh.mix(x<0?AQUA:ROSE,GOLD,max(peak,swell));
                double opacity=light*(.22+.58*swell)*(.65+.35*sin(9*j+7*k+t*2));
                m.streak(p.add(-.72*f-.08,0,0),p.add(.72*f+.08,0,0),.026+.06*f,.023,color,opacity,0);
                if((j+k)%3==0)m.glow(p,.12+.47*f,color,opacity);
            }
        }
        for(int s=-1;s<=1;s+=2)for(int j=0;j<54;j+=low?2:1){
            double u=(j*.61803399)%1,z=20+63*u;
            double x=s*(3+(j*.41421356%1)*(60-.6*z));
            double floatHeight=(j%4==0?2.3+1.7*sin(t*.83+j):0)*ease(5,18,abs(x));
            Vec3 p=new Vec3(x,-2.28+.19*sin(t*2+j)+floatHeight,z);
            if(m.behind(p,3))continue;
            double size=(.23+.67*(1-u))*(1+.24*sin(t*2-.12*z)+.48*peak);
            int color=j%3==0?GOLD:s<0?AQUA:ROSE;
            for(int k=0;k<7;k++){
                double a=k*2*PI/7+t*.32+j;
                Vec3 petal=p.add(size*cos(a),size*(.52+.25*sin(t*1.7+j)),size*sin(a));
                m.streak(p,petal,.19*size,.027,color,light*.8,light*.4);
                Vec3 core=p.add(0,.42*size,0);
                Vec3 bud=core.add(.55*size*cos(a+.45),size*(.68+.23*cos(a+t)),.55*size*sin(a+.45));
                m.streak(core,bud,.12*size,.018,PEARL,.67*light,.28*light);
                m.glow(petal.lerp(bud,.44),size*.38,color,.63*light);
                m.glow(petal,.24*size,color,.7*light);
            }
            m.glow(p.add(0,size*.38,0),size*.64,PEARL,light);
            if(floatHeight>.01)m.streak(p,p.add(0,-floatHeight,0),.048,.015,GOLD,.66*light,0);
            double age=(t*.23+j*.73)%1;
            double lift=min(1,abs(x)/20)*(2+6*peak);
            m.glow(p.add(.5*sin(t+j),age*lift,0),.19,GOLD,light*sin(age*PI));
        }
    }

    private void bloom(Vec3 c,double age,int tint,int j,double light){
        double f=age/1.55,r=5.3*(1-exp(-4*f)),v=light*(1-f*f);
        if(m.behind(c,7))return;
        for(int k=0;k<(low?12:24);k++){
            double a=k*PI/(low?6:12)+j;
            Vec3 p=c.add(r*cos(a)*sin(a*3),r*sin(a)*sin(a*3)-3*f*f,r*cos(3*a)*.65);
            m.streak(c.lerp(p,.48),p,.018,.088,tint,0,v);m.glow(p,.48,k%2==0?tint:GOLD,v);
        }
    }

    private void ascent(Vec3 c,double age,int tint){
        double f=clamp(age/1.24,0,1);
        Vec3 base=new Vec3(c.x*.64,4,c.z);
        Vec3 p=base.lerp(c,f*(1.5-.5*f));
        m.streak(base.lerp(p,.48),p,.036,.22,tint,0,1-f*f);
        m.glow(p,2.8,tint,1-ease(1.2,1.53,age));
        m.glow(c,12,PEARL,ease(1.13,1.25,age)*(1-ease(1.25,1.58,age))*.68);
    }
    private void shell(Vec3 c,double age,int kind,int tint){
        if(m.behind(c,38))return;
        ascent(c,age,tint);
        double f=age-1.24;if(f<=0 || f>1.95)return;
        if(kind>=0){
            String[] mask=FACES[kind];
            for(int row=0;row<mask.length;row++)for(int col=0;col<mask[row].length();col++){
                if(mask[row].charAt(col)!='#')continue;
                int id=row*31+col;
                double x=2.65*(col-(mask[row].length()-1)*.5),y=2.65*((mask.length-1)*.5-row);
                for(int k=0;k<(low?2:4);k++){
                    double a=k*1.571+id;
                    spark(c,new Vec3(x+.47*cos(a),y+.47*sin(a),1.7*cos(id)),f,id*4+k,tint);
                }
            }
        }
        int n=kind>=0?44:low?58:128;
        for(int i=0;i<n;i++){
            double a=i*2.39996323+kind, z=kind>=0?.19*sin(3*a):2*(i+.5)/n-1;
            double r=(kind>=0?24+2*sin(i):17+4*cos((5-kind)*a))*sqrt(1-z*z);
            spark(c,new Vec3(r*cos(a),r*sin(a),16*z),f,i+500,i%4==0?PEARL:kind>=0?GOLD:tint);
        }
    }
    static Vec3 ballistic(Vec3 c,Vec3 v,double f,int i){
        double a=i*2.39996323, drag=1-exp(-3.65*f), drift=f*f;
        return c.add(v.scale(drag)).add(drift*(.9+1.8*cos(a)),
                -(6.8+2.4*sin(a))*drift,drift*2*sin(a*.73));
    }
    private void spark(Vec3 c,Vec3 v,double f,int i,int tint){
        double a=i*2.39996323,life=1.4+.43*cos(a*1.61);
        double light=ease(0,.13,f)*(1-ease(.52,life,f));
        if(light<=0)return;
        Vec3 p=ballistic(c,v,f,i),tail=ballistic(c,v,max(0,f-.145),i);
        int color=GalaMesh.mix(tint,GOLD,ease(.55,1.3,f));
        m.streak(tail,p,.024,.115,color,0,light);
        m.glow(p,.96+.19*sin(a+f*18),color,light);m.glow(p,.36,PEARL,light);
        double u=f-.54-.13*sin(a);
        if(!low && u>0 && i%3==0){
            for(int k=0;k<3;k++){
                double b=a+k*2*PI/3;
                Vec3 tip=p.add(4*u*cos(b),4*u*sin(b)-2*u*u,2*u*sin(a));
                m.streak(p.lerp(tip,.55),tip,.02,.075,GOLD,0,light);
                m.glow(tip,.39,PEARL,light);
            }
        }
    }
}
