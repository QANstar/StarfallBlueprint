package cn.starfall.blueprint.client;

import java.util.*;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static cn.starfall.blueprint.client.GalaFlight.ease;

/** One deterministic constellation. Hex pairs are pen positions on a 16 by 16 sketchpad. */
final class GalaLetters {
    private static final String[] WORDS={"星落蓝图","2026","万家灯火","逐星而行","星落蓝图","10","9","8","7","6","5","4","3","2","1","2027","星河灿烂","2027","新年快乐"};
    private static final double[] AT={0,11,22,35,45,50,51,52,53,54,55,56,57,58,59,60,70,78,89};
    private static final int N=720;
    private static final Vec3[][] CLOUDS=new Vec3[WORDS.length][];
    private static String ink(char c){return switch(c){
        case '星'->"3136 31c1c636 33c3 471a 39d9 878e 4bcb 1eee";
        case '落'->"12e2 5054 a0a4 1536 1839 1e3b 8448 66c6995b 67abeb 6b6e 6bcbce6e";
        case '蓝'->"12e2 5054 a0a4 3639 555a 9569 86e6 98ba 3e3bcbce 6b6e 9b9e 1eee";
        case '图'->"111e 11d1de1e 6346 54a47739 56b9 699a 5b9d";
        case '万'->"12e2 6267481e 66c6aE8d";
        case '家'->"7082 2315 23d3c5 45b5 7528 57899d8e6e 782b 892e b78a 9ace";
        case '灯'->"1624 4149 6547 492e 485b 73e3 b3be9d";
        case '火'->"2537 71786b4d1e c397 789bceee";
        case '逐'->"1133 16363c 1e3c6dbeee 52d2 9256 7597aC9d7c 8659 975c d58a 99dc";
        case '而'->"11e1 8155 252e 25d5debd 656e 959e";
        case '行'->"4114 5619 474e 81d1 66e6 b6be9d";
        case '河'->"1133 1638 1e4a 52e2 c2cead 666b 66969b6b";
        case '灿'->"1624 41492e 6547 495b 767ddd d5de a1ad";
        case '烂'->"1624 41492e 6547 495b 7194 d1b4 65e5 79d9 6eee";
        case '新'->"4052 1373 2446 7466 1676 1979 464e 2b1d 6b7c e192989b7e 96e6 c6ce";
        case '年'->"4116 33d3 838e 46c6 464a 1aea";
        case '快'->"1528 414e 5567 74c4c8 68e8 91989b7d5e 99bcde";
        case '乐'->"c23327 27d7 848e6d 4a1d aaed";
        case '1'->"45818e 4ece";
        case '2'->"2533527191b2c4b6985b2e 2eaecc";
        case '3'->"235181b2b59767 6797b8cabc9e6e3d2c";
        case '4'->"aea11ada";
        case '5'->"c141362878b7daCdaE6e3d";
        case '6'->"c19254372b4e8eccd9b77738";
        case '7'->"2331d1 d1986e";
        case '8'->"78b5b38141345678baCcae6e3c3a78";
        case '9'->"4e8dbaD6b27134375898d6";
        default->throw new IllegalArgumentException("Missing stroke: "+c);
    };}
    private static Vec3 point(String pen,int j){
        int i=2*clamp(j,0,pen.length()/2-1);
        return new Vec3(Character.digit(pen.charAt(i),16)-7.5,7.5-Character.digit(pen.charAt(i+1),16),0);
    }
    // Curved numerals, crisp brush turns for the Chinese strokes. Sample by travelled distance.
    private static Vec3[] make(String word){
        boolean digit=Character.isDigit(word.charAt(0));
        double size=digit?(word.length()>2?.64:1.13):.52;
        List<Vec3> dots=new ArrayList<>();
        for(int l=0;l<word.length();l++){
            double x=(l-(word.length()-1)*.5)*(digit?15:18)*size;
            if(word.charAt(l)=='0'){
                for(int k=0;k<432;k++){
                    double a=k*PI/216,y=6.5*cos(a);
                    dots.add(new Vec3(x+size*(5*sin(a)+.075*y),14+size*y,3.4));
                }
                continue;
            }
            for(String pen:ink(word.charAt(l)).split(" ")){
                for(int j=0;j<pen.length()/2-1;j++){
                    Vec3 a=point(pen,j),b=point(pen,j+1);
                    Vec3 v=b.subtract(point(pen,j-1)).scale(.5),w=point(pen,j+2).subtract(a).scale(.5);
                    int steps=(int)ceil(a.distanceTo(b)*12);
                    for(int k=0;k<steps;k++){
                        double f=k/(double)steps;
                        Vec3 p=a.lerp(b,f);
                        if(digit && word.charAt(l)!='4' && word.charAt(l)!='1')
                            p=a.lerp(b,f*f*(3-2*f)).add(v.scale(f*(1-f)*(1-f))).subtract(w.scale(f*f*(1-f)));
                        dots.add(new Vec3(x+size*(p.x+.075*p.y),14+size*p.y,3.4));
                    }
                }
            }
        }
        Vec3[] cloud=new Vec3[N];
        for(int i=0;i<N;i++)cloud[i]=dots.get(i*dots.size()/N);
        return cloud;
    }
    static {for(int i=0;i<WORDS.length;i++)CLOUDS[i]=make(WORDS[i]);}
    static void draw(GalaMesh m,double t){
        int scene=0;while(scene+1<AT.length && t>=AT[scene+1])scene++;
        boolean count=scene>=5 && scene<=14;
        double age=t-AT[scene],duration=count?.27:scene==15?.48:2.1;
        double fade=1-ease(99,104,t);
        for(int i=0;i<N;i++){
            double seed=i*2.39996323, phase=seed+t*.9;
            double u=ease(0,1,(age/duration-.12*(.5+.5*sin(seed)))/.88),arc=4*u*(1-u);
            Vec3 to=CLOUDS[scene][i];
            Vec3 from=scene==0?new Vec3(46*cos(seed),16+18*sin(seed),12):CLOUDS[scene-1][i];
            double spread=arc*(count?1.4:scene==15?4:7);
            Vec3 p=from.lerp(to,u).add(spread*cos(phase),spread*sin(phase),spread*(1+.7*sin(seed*3))+.12*sin(phase));
            double shine=.5+.5*cos(seed*3+t*3), sweep=pow(max(0,cos(.21*p.x-t*2)),16);
            double power=fade*(1-.63*arc)*(intensity(scene-1)*(1-u)+intensity(scene)*u);
            int tint=GalaMesh.mix(0xffb237,i%2==0?0x56eaff:0xff629b,ease(.08,.8,arc));
            m.glow(p,.44+.11*shine+.24*sweep,tint,power*(.55+.26*shine));
            m.glow(p,.205+.1*sweep,0xfffbde,power);
            if(i%17==0)m.glow(p,1.16,tint,sweep*.49*fade);
            if(arc>.02)m.streak(p.add(-arc*cos(phase),-arc*sin(phase),0),p,.012,.06,tint,0,.8*arc);
        }
    }
    private static double intensity(int scene){return scene>=5 && scene<=14?.46:scene==15||scene==17?.72:1;}
}
