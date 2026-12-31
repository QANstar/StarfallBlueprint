package cn.starfall.blueprint.client;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** Continuous stage-space paths shared by the actors, payloads and historical trails. */
final class GalaFlight {
    static double ease(double a, double b, double t) {
        double u=clamp((t-a)/(b-a),0,1);
        return u*u*u*(10+u*(-15+6*u));
    }

    // Integral of smoothstep: acceleration starts and ends at zero, no heading snap.
    private static double ramp(double t, double half) {
        if (t<=-half) return 0;
        if (t>=half) return t;
        double u=(t+half)/(2*half);
        return half*u*u*u*(2-u);
    }

    static Vec3 plane(double t,int side,int i) {
        double fan=ease(0,15,t-i*.45);
        double first=4+5*i+fan*(11+7*i)+14*ramp(t-23.5-i*.2,5);
        double pass=5+11*i+15*ramp(76.8-t,4)+16*ramp(t-83,4);
        // Bank round behind the wings, out of sight rather than teleporting at re-entry.
        double u=ease(34,65,t);
        double x=first+(pass-first)*u;
        // Clear the top of the clock even at the furthest, lowest opening position.
        double y=21+17*(1-ease(8,22,t))+fan*(18-i*2.5)+3*sin(t*.23);
        double z=-72+3.6*t-i*3;
        return new Vec3(side*x, y+(50-i+1.4*(t-78)-y)*u, z+(-12+(t-78)*6-i*1.5-z)*u);
    }

    static Vec3 suit(double t,int side,int i) {
        double d=t-(38+4*(i/2));
        double x=16+i*6+6*sin(d*.55), y=15+4*(i%2)+2*d*d;
        double u=ease(54,66,t);
        double pass=5+i*8+13*ramp(77-t,3.5)+16*ramp(t-83,3.5);
        return new Vec3(side*(x+(pass-x)*u),y+(24+4*sin(i*.65+(t-78)*.65)-y)*u,
                -9+4*d+(5+(t-78)*3-4*d)*u);
    }

    static Vec3 lead(double t){
        double u=ease(79,82,t),d=clamp((t-79)/3,0,1);
        Vec3 from=suit(t,1,0);
        double drop=1-d*d*d;
        return new Vec3(from.x*(1-u),1+(from.y-1)*drop,from.z+(12.5-from.z)*u);
    }
    static double suitLight(double t,int i) {
        if (t<60) return 1-ease(4.2,6,abs(t-(38+4*(i/2))));
        return ease(66,70,t)*(1-ease(86,89,t));
    }

    static double planeLight(double t) {
        return ease(0,1.5,t)*(1-ease(31,35,t))+ease(64,69,t)*(1-ease(87,90,t));
    }

    static double bank(double t,int side,int i) {
        Vec3 p=plane(t,side,i), a=p.subtract(plane(t-.45,side,i)), b=plane(t+.45,side,i).subtract(p);
        return clamp(atan2(a.z*b.x-a.x*b.z,a.x*b.x+a.z*b.z)*1.25,-.65,.65);
    }
}
