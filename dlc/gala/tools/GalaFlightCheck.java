package cn.starfall.gala.client;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static cn.starfall.gala.client.GalaFlight.*;

/** Headless regression check. Compile against the main classes and Minecraft runtime. */
public final class GalaFlightCheck {
    private static void checkMarch() {
        if(MECHS_PER_SIDE!=6)throw new AssertionError("Expected two files of six");
        double lastEntrance=0;
        for(int i=0;i<MECHS_PER_SIDE;i++){
            March prev=march(61,1,i);
            double entrance=0;
            for(int frame=1;frame<=42*120;frame++){
                double t=61+frame/120d;
                March right=march(t,1,i),left=march(t,-1,i);
                Vec3 p=right.position(),q=left.position();
                if(p.x!=-q.x || p.z!=q.z || right.yaw()!=-left.yaw() || right.opacity()!=left.opacity())
                    throw new AssertionError("Asymmetric march at "+t);
                if(right.opacity()>0 && entrance==0)entrance=t;
                if(p.x>prev.position().x || p.distanceTo(prev.position())>.035 ||
                        (i>0 && p.x-march(t,1,i-1).position().x<8))
                    throw new AssertionError("March speed or spacing at "+t);
                if(t>=76.2 && t<=98 && (!p.equals(mechMark(1,i)) || right.yaw()!=0 ||
                        right.pace()!=0 || right.opacity()!=1))
                    throw new AssertionError("Missed mark at "+t);
                prev=right;
            }
            if(entrance<=lastEntrance+2 || entrance>=73 || prev.opacity()!=0)
                throw new AssertionError("Entry or exit timing for pair "+i);
            lastEntrance=entrance;
        }
        System.out.println("Two mirrored files of six, stationary by 76.2s, cleared by 103s");
    }

    public static void main(String[] args) {
        checkMarch();
        Vec3 target=new Vec3(0,1,12.5), previous=suit(79,1,0);
        for(int frame=0;frame<=22*120;frame++){
            double t=79+frame/120d;
            Vec3 p=lead(t);
            if(!(p.y>=1 && p.distanceTo(previous)<(frame==0?1e-6:.3)
                    && (t<82 || p.distanceTo(target)<1e-6)))
                throw new AssertionError("Lead handoff or touchdown at "+t);
            previous=p;
        }
        // Even the highest face pixel must already be descending before the first second ends.
        for(int i=0;i<1200;i++){
            Vec3 v=new Vec3(19,13,2);
            Vec3 last=GalaGarden.ballistic(Vec3.ZERO,v,.8,i);
            for(int k=97;k<=216;k++){
                Vec3 p=GalaGarden.ballistic(Vec3.ZERO,v,k/120d,i);
                if(!(p.y<last.y))throw new AssertionError("Held sky charge: "+i+" at "+k);
                last=p;
            }
        }
        System.out.println("1200 shell seeds descending continuously from 0.8s");
        double turn=0, step=0, roll=0, suitStep=0;
        double gap=Double.MAX_VALUE,clearance=Double.MAX_VALUE,escortTurn=0;
        for(int w=0;w<5;w++) for(int frame=-360;frame<=840;frame++){
            double u=frame/120d;
            for(int i=0;i<9;i++){
                Vec3 p=GalaArena.escort(u,i,w);
                Vec3 a=p.subtract(GalaArena.escort(u-.05,i,w)).normalize();
                Vec3 b=GalaArena.escort(u+.05,i,w).subtract(p).normalize();
                escortTurn=max(escortTurn,toDegrees(acos(clamp(a.dot(b),-1,1))));
                for(int k=0;k<i;k++)gap=min(gap,p.distanceTo(GalaArena.escort(u,k,w)));
                if(abs(p.z-90)<18 && abs(p.x)<18)clearance=min(clearance,p.y+3);
                if(abs(p.z)<7 && abs(p.x)<16 && p.y<30)throw new AssertionError("Dial collision");
            }
        }
        System.out.printf("Escort gap %.2f, clearance above anchor %.2f, turn %.2f deg/50ms%n",gap,clearance,escortTurn);
        if(!(gap>6 && clearance>=14 && escortTurn<3))throw new AssertionError("Unsafe pass");
        for(int frame=0;frame<=cn.starfall.gala.GalaShow.DURATION*120;frame++) {
            double t=frame/120d;
            for(int i=0;i<4;i++) {
                Vec3 a=plane(t-.05,1,i), b=plane(t,1,i), c=plane(t+.05,1,i);
                if(b.distanceTo(plane(t,-1,i))<7.99) throw new AssertionError("Wing overlap at "+t);
                if(planeLight(t)>0) {
                    if(t<20 && 90*(b.y+1.38)/(90-b.z)-1.38<19)
                        throw new AssertionError("Opening crosses the clock at "+t);
                    Vec3 u=b.subtract(a), v=c.subtract(b);
                    step=max(step,v.length());
                    turn=max(turn,toDegrees(acos(clamp(u.normalize().dot(v.normalize()),-1,1))));
                    roll=max(roll,toDegrees(abs(bank(t,1,i)-bank(t-.05,1,i))));
                    if(i>0 && b.distanceTo(plane(t,1,i-1))<4) throw new AssertionError("Insufficient spacing at "+t);
                }
            }
            for(int i=0;i<6;i++) if(suitLight(t,i)>0)
                suitStep=max(suitStep,suit(t,1,i).distanceTo(suit(t+.05,1,i)));
        }
        System.out.printf("Peak per 50ms: turn %.3f deg, bank change %.3f deg, travel %.3f blocks, suit %.3f blocks%n",turn,roll,step,suitStep);
        if(!(turn<3 && roll<3 && step<1.1 && suitStep<1.4)) throw new AssertionError("Abrupt flight motion");
    }
}
