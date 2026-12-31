package cn.starfall.blueprint.client;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static cn.starfall.blueprint.client.GalaFlight.*;

/** Headless regression check. Compile against the main classes and Minecraft runtime. */
public final class GalaFlightCheck {
    public static void main(String[] args) {
        double turn=0, step=0, roll=0, suitStep=0;
        for(int frame=0;frame<=cn.starfall.blueprint.GalaShow.DURATION*120;frame++) {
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
