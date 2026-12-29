package cn.starfall.blueprint.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import cn.starfall.blueprint.BestMechRig;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Objects;
import static cn.starfall.blueprint.client.BestMechGeometry.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Feature.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Motion.*;

/** Uses the Warden's load-bearing members and plate joints as a common production chassis. */
final class FoundryChassis {
    private static final JsonArray CHASSIS = loadRig();
    private static JsonArray loadRig() {
        try (var reader = new InputStreamReader(Objects.requireNonNull(FoundryChassis.class.getResourceAsStream(
                "/assets/starfall_blueprint/rigs/player_chassis.json")), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonArray();
        } catch (java.io.IOException e) { throw new IllegalStateException("Cannot load player chassis", e); }
    }
    static Shape engineering() { return build(Variant.ENGINEERING); }
    static Shape combat() { return build(Variant.COMBAT); }
    static Shape universal() { return build(Variant.UNIVERSAL); }

    private enum Variant {
        ENGINEERING(new BestMechRig(1.05f, 1.02f), TEAL, YELLOW, CYAN_LAMP),
        COMBAT(BestMechRig.COMBAT, NAVY, BLUE, AMBER_LAMP),
        UNIVERSAL(BestMechRig.UNIVERSAL, IVORY, RUST, MINT_LAMP);
        final BestMechRig rig;
        final float width, height;
        final Material armor, trim, lamp;
        Variant(BestMechRig rig, Material armor, Material trim, Material lamp) {
            this.rig=rig; this.width=rig.width(); this.height=rig.height(); this.armor=armor; this.trim=trim; this.lamp=lamp;
        }
    }

    private static Shape build(Variant v) {
        var frame = new Shape(null,FRAME,0,0,0,0,0);
        var nodes = new HashMap<String,Shape>();
        nodes.put("root",frame.child(null,STATIC,0,24-21.5f*v.height,0,0,0));
        Material[] palette = {v.armor,v.trim,GRAPHITE,STEEL,GOLD,v.lamp,GLASS,RED_LAMP};
        for (var element : CHASSIS) {
            var node=element.getAsJsonObject();
            String name=node.get("name").getAsString();
            // The Warden's rigid shoulder rack and twin packs occupy our moving armor and flight housings.
            if (name.equals("mount") || name.equals("cannon") || name.equals("rack") || name.endsWith("_pack")) continue;
            if (name.endsWith("_louver")) continue;
            var parent=nodes.get(node.get("parent").getAsString());
            var pivot=node.getAsJsonArray("pivot"); var angles=node.getAsJsonArray("rotation");
            var motion=motion(name);
            boolean leg=motion==LEFT_HIP || motion==RIGHT_HIP || motion==LEFT_KNEE || motion==RIGHT_KNEE || motion==LEFT_ANKLE || motion==RIGHT_ANKLE;
            float x = motion == LEFT_ARM ? v.rig.shoulder()
                    : motion == RIGHT_ARM ? -v.rig.shoulder()
                    : motion == LEFT_HIP ? 7.2f * v.width
                    : motion == RIGHT_HIP ? -7.2f * v.width
                    : num(pivot,0)*v.width;
            float py = (motion == LEFT_HIP || motion == RIGHT_HIP) ? 2.0f * v.height : num(pivot,1)*v.height;
            if (name.equals("aerial")) x=-4.4f*v.width;
            var part=parent.child(null,motion,x,py,num(pivot,2)*v.width,
                    leg?0:(float)Math.toRadians(num(angles,0)),(float)Math.toRadians(num(angles,2)));
            nodes.put(name,part);
            var boxes = node.getAsJsonArray("boxes");
            for (int index=0; index<boxes.size(); index++) {
                var item = boxes.get(index);
                // Replace the old shoulder cap, knee stripe and cheek insert instead of layering over them.
                if ((name.endsWith("_arm") && (index==2 || index==3)) || (name.endsWith("_shin") && index==5)
                        || (name.endsWith("_cheek") && index==2)) continue;
                var b=item.getAsJsonArray();
                float bx=num(b,1), by=num(b,2), bz=num(b,3), dx=num(b,4), dy=num(b,5), dz=num(b,6);
                if (name.equals("ram")) {
                    if (index==0) dz=6.6f;
                    if (index==1) dy=8;
                    if (index==4) { bz=-4.8f; dz=8.6f; }
                    if (index>=5 && index<=7) { bx=-3.5f+(index-5)*2.5f; by=13; dy=3; }
                }
                if (name.equals("claw") && index>=3) { bx=-2.7f+(index-3)*1.95f; by=11; dy=2.4f; }
                if (name.endsWith("_thigh")) {
                    if (index==1) {
                        boolean port = name.startsWith("port_");
                        bx = port ? -4.2f : -2.6f;
                        dx = 6.8f;
                        dy = 5.7f;
                    }
                    if (index==2) { by=1.3f; dy=4.8f; }
                    if (index==3) { bx*=.94f; dx=1.8f; dz=2.25f; }
                }
                if (name.endsWith("_shin") && index==1) { by=-1.75f; dy=3.5f; bz=-4.25f; }
                if (name.endsWith("_foot") && index>=2) { by=4.15f; dy=1.7f; }
                if (name.equals("bridge") && index==1) { by=-7; dy=1; }
                if (name.equals("bridge") && index==5) bz=-3.8f;
                if (name.equals("aerial") && index==1) { bx=-.5f; bz=-.5f; }
                if (name.equals("aerial") && index==2) { bx=-.7f; bz=-.7f; }
                part.box(palette[b.get(0).getAsInt()],bx*v.width,by*v.height,bz*v.width,dx*v.width,dy*v.height,dz*v.width);
            }
        }
        Shape hull=nodes.get("hull"), bridge=nodes.get("bridge");
        bridge.box(STEEL,-4*v.width,-7.3f*v.height,-3*v.width,8*v.width,.6f,4*v.width)
                .box(v.armor,-5.9f*v.width,-6*v.height,-6*v.width,11.8f*v.width,1.25f*v.height,2*v.width);
        for(int side:new int[]{-1,1}) {
            armor(nodes, v, side);
            if(v==Variant.ENGINEERING) {
                frame.child(null,OUTRIGGER,side*10,9,4,0,0)
                        .box(STEEL,-1.5f,0,-1.5f,3,13,3).box(YELLOW,-2,6,-2,4,4,4)
                        .box(GRAPHITE,-4,12,-4,8,3,8);
            } else if(v==Variant.COMBAT) {
                Shape rack=hull.child(null,FIRE_RACK,side*9,-12,8,0,0);
                rack.box(GRAPHITE,-2,-8,-1,4,15,4).box(BLUE,-2.5f,-8,-2,5,5,6);
                rack.child(null,DEPLOY_LAMP,0,-7,-2.5f,0,0).box(AMBER_LAMP,-2,0,-.5f,4,2,1);
            }
            Shape hip=nodes.get(side<0?"port_thigh":"star_thigh");
            hip.box(STEEL,side*3.6f*v.width-.55f,2*v.height,-2.5f*v.width,1.1f,4*v.height,1.1f);
            Shape foot=nodes.get(side<0?"port_foot":"star_foot");
            foot.child(SERVO,WHEEL,side*3.7f*v.width,3.8f*v.height,0,0,0).box(RUBBER,-1,-2,-2,2,4,4);
        }
        if (v != Variant.COMBAT) {
            Shape slide = carriage(nodes.get("ram"), v, -1);
            toolHeads(slide.child(null,STATIC,0,-BestMechRig.AXIS,0,0,0));
            if (v == Variant.UNIVERSAL) FinalMechModules.press(slide.child(null,STATIC,0,-8,-1,0,0));
        }
        if (v != Variant.ENGINEERING) {
            Shape slide = carriage(nodes.get("claw"), v, 1);
            weapons(slide.child(null,STATIC,0,-BestMechRig.AXIS,0,0,0),v.armor,v.lamp);
        }
        if(v==Variant.ENGINEERING) {
            var hoist=nodes.get("port_arm").child(null,STATIC,-.6f,-8,1,0,0);
            hoist.box(GRAPHITE,-3,-3,-4,6,5,10).box(YELLOW,-3.4f,-4,-5,6.8f,2,12);
            for(int x:new int[]{-2,2}) hoist.box(STEEL,x-.5f,-2,-9,1,1,9).box(CYAN_LAMP,x-.7f,-2.4f,-10,1.4f,1.5f,1.5f);
        } else if(v==Variant.COMBAT) {
            var sight=nodes.get("star_arm").child(null,STATIC,1,-9,0,0,0);
            Shape rack=nodes.get("port_arm").child(null,STATIC,-1,-9,0,0,0);
            rack.box(NAVY,-3.5f,-3,-4,7,5,8).box(BLUE,-3.7f,-3.6f,-4.2f,7.4f,1,8.4f);
            for(int i:new int[]{-2,1}) rack.box(BLACK,i-.5f,-2,-4.5f,2,3,1).box(RED_LAMP,i,-1.6f,-4.8f,1,1,.5f);
            sight.box(GRAPHITE,-3,-4,-5,6,6,11).box(BLUE,-3.5f,-5,-6,7,2,11)
                 .box(STEEL,-2,-3,-10,4,3,6).box(AMBER_LAMP,-1.5f,-2.7f,-10.4f,3,1.8f,.6f);
        } else {
            // Right shoulder armored pod (left shoulder houses the dorsal Heavy Railgun turret without overlap).
            var pod=nodes.get("port_arm").child(null,STATIC,-1.8f,-9.2f,0,0,0);
            pod.box(RUST,-3,-3,-4,6,4.2f,10).box(IVORY,-3.5f,-4,-4.8f,7,2.5f,11)
               .box(STEEL,-2.4f,-1,-5,4.8f,3,1).box(MINT_LAMP,-1.8f,0,-5.4f,3.6f,.85f,.6f);
        }
        if (v == Variant.COMBAT || v == Variant.UNIVERSAL) FinalMechModules.launcher(hull, v.width, v.height);
        if (v == Variant.UNIVERSAL) {
            FinalMechModules.capacitor(hull, v.width, v.height);
            FinalMechModules.relay(hull);
        }
        fittings(hull,v.armor,-7,(int)(8*v.width)+1);
        return frame;
    }
    private static Shape carriage(Shape arm, Variant v, int side) {
        boolean tool = side < 0;
        float x = tool ? -(4*v.width+2.8f) : v.rig.rail();
        var slide = arm.child(null,tool ? HAND_SLIDE : WEAPON_SLIDE,x,v.rig.carriage(),0,BestMechRig.HALF_PI,0);
        slide.box(v.trim,-2.3f,-2.7f,tool?-2:0,4.6f,5.4f,tool?4:2).box(STEEL,-1.6f,-2,2,3.2f,4,1)
                .box(v.lamp,-1,-.45f,3,2,.9f,.25f);
        return slide;
    }

    private static void armor(HashMap<String, Shape> nodes, Variant v, int side) {
        String prefix = side < 0 ? "port_" : "star_";
        float w = v.width, h = v.height;
        Shape shoulder = nodes.get(prefix+"arm");
        float span = v == Variant.COMBAT ? 8.8f : 8.4f;
        shoulder = shoulder.child(null,STATIC,side*1.95f*w,0,0,0,0);
        shoulder.box(GRAPHITE,-span*w/2,-5.3f*h,-4.6f*w,span*w,2.5f*h,9.4f*w)
                .box(v.armor,-span*w/2+.4f,-5.95f*h,-4.9f*w,span*w-.8f,2*h,9*w)
                .box(v.trim,-4*w,-4*h,-5.15f*w,8*w,1.25f*h,.9f*w);
        if (v==Variant.ENGINEERING && side>0) for (int i=0;i<3;i++) shoulder.box(YELLOW,
                (i*2-2.6f)*w,-6.2f*h,-3*w,1.1f*w,.5f*h,5*w);
        shoulder.box(BLACK,-3*w,-2.35f*h,-4.22f*w,6*w,1.6f*h,.6f*w)
                .box(v.lamp,-2.55f*w,-2*h,-4.27f*w,5.1f*w,.72f*h,.45f*w);
        Shape bridge=nodes.get("bridge");
        bridge.box(GRAPHITE,side*5.5f*w-.85f,-5.3f*h,-5.2f*w,1.7f,5.4f*h,2*w)
                .box(v.trim,side*5.5f*w-.55f,-4.9f*h,-5.35f*w,1.1f,3*h,.55f*w);
        if(v==Variant.UNIVERSAL) bridge.box(IVORY,side*5.5f*w-.45f,-9*h,-3*w,.9f,4*h,1.4f*w);
        Shape shin=nodes.get(prefix+"shin");
        shin.box(GRAPHITE,-3.6f*w,2*h,-4.4f*w,7.2f*w,6*h,2.4f*w)
                .box(v.armor,-3.2f*w,2.4f*h,-4.7f*w,6.4f*w,4.9f*h,1.3f*w)
                .box(v.trim,-2.8f*w,6*h,-4.95f*w,5.6f*w,1*h,.6f*w);
        for(int x:new int[]{-2,2}) shin.box(SILVER,x*w-.4f,3*h,-5*w,.8f,.8f,.5f);
    }
    private static float num(JsonArray array,int index) { return array.get(index).getAsFloat(); }
    private static Motion motion(String name) {
        return switch(name) {
            case "hull" -> HULL;
            case "port_thigh" -> RIGHT_HIP; case "star_thigh" -> LEFT_HIP;
            case "port_shin" -> RIGHT_KNEE; case "star_shin" -> LEFT_KNEE;
            case "port_foot" -> RIGHT_ANKLE; case "star_foot" -> LEFT_ANKLE;
            case "port_arm" -> RIGHT_ARM; case "star_arm" -> LEFT_ARM;
            case "ram" -> TOOL; case "claw" -> WEAPON;
            default -> STATIC;
        };
    }
    private static void fittings(Shape body,Material panel,int y,int z) {
        body.box(GRAPHITE,-9,y-6,z-3,18,5,4);
        rearGear(body,0,y,z,panel); wirelessReceiver(body,0,y-9,z-1,panel);
        flightRig(body,7.9f,y-3,z+1,panel,STEEL);
        Feature[] sockets={EXTENSION,MOBILITY,ENDURANCE,FIRE_CONTROL,ARMOR,SUSTAINED_FIRE,REINFORCED};
        for(int i=0;i<sockets.length;i++) {
            float x=(i%5-2)*3;
            body.child(sockets[i]).box(STEEL,x-1.2f,y+5+(i/5)*3,z-1,2.4f,2.5f,5)
                .box(i<5?AMBER_LAMP:CYAN_LAMP,x-.7f,y+5.7f+(i/5)*3,z+3.8f,1.4f,.8f,.5f);
        }
    }
    private FoundryChassis() {}
}
