package cn.starfall.blueprint.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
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
    private static final JsonArray WARDEN = loadRig();
    private static JsonArray loadRig() {
        try (var reader = new InputStreamReader(Objects.requireNonNull(FoundryChassis.class.getResourceAsStream(
                "/assets/starfall_blueprint/rigs/furnace_warden.json")), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonArray();
        } catch (java.io.IOException e) { throw new IllegalStateException("Cannot load Warden frame", e); }
    }
    static Shape engineering() { return build(Variant.ENGINEERING); }
    static Shape combat() { return build(Variant.COMBAT); }
    static Shape universal() { return build(Variant.UNIVERSAL); }

    private enum Variant {
        ENGINEERING(1.05f, 1.02f, TEAL, YELLOW, CYAN_LAMP),
        COMBAT(1.14f, 1.20f, NAVY, BLUE, AMBER_LAMP),
        UNIVERSAL(1.27f, 1.34f, IVORY, RUST, MINT_LAMP);
        final float width, height;
        final Material armor, trim, lamp;
        Variant(float width, float height, Material armor, Material trim, Material lamp) {
            this.width=width; this.height=height; this.armor=armor; this.trim=trim; this.lamp=lamp;
        }
    }

    private static Shape build(Variant v) {
        var frame = new Shape(null,FRAME,0,0,0,0,0);
        var nodes = new HashMap<String,Shape>();
        nodes.put("root",frame.child(null,STATIC,0,24-21.5f*v.height,0,0,0));
        Material[] palette = {v.armor,v.trim,GRAPHITE,STEEL,GOLD,v.lamp,GLASS,RED_LAMP};
        for (var element : WARDEN) {
            var node=element.getAsJsonObject();
            String name=node.get("name").getAsString();
            // Shoulders have role-specific mounts. Only the combat frame carries the Warden sensor rack.
            if (name.equals("mount") || name.equals("cannon") || (name.equals("rack") && v!=Variant.COMBAT)) continue;
            var parent=nodes.get(node.get("parent").getAsString());
            var pivot=node.getAsJsonArray("pivot"); var angles=node.getAsJsonArray("rotation");
            var motion=motion(name);
            boolean leg=motion==LEFT_HIP || motion==RIGHT_HIP || motion==LEFT_KNEE || motion==RIGHT_KNEE || motion==LEFT_ANKLE || motion==RIGHT_ANKLE;
            var part=parent.child(null,motion,num(pivot,0)*v.width,num(pivot,1)*v.height,num(pivot,2)*v.width,
                    leg?0:(float)Math.toRadians(num(angles,0)),(float)Math.toRadians(num(angles,2)));
            nodes.put(name,part);
            for (var item : node.getAsJsonArray("boxes")) {
                var b=item.getAsJsonArray();
                part.box(palette[b.get(0).getAsInt()],num(b,1)*v.width,num(b,2)*v.height,num(b,3)*v.width,
                        num(b,4)*v.width,num(b,5)*v.height,num(b,6)*v.width);
            }
        }
        Shape hull=nodes.get("hull"), bridge=nodes.get("bridge");
        bridge.box(STEEL,-4*v.width,-7.3f*v.height,-3*v.width,8*v.width,.6f,4*v.width);
        for(int side:new int[]{-1,1}) {
            Shape hip=nodes.get(side<0?"port_thigh":"star_thigh");
            hip.box(STEEL,side*3.6f*v.width-.55f,2*v.height,-2.5f*v.width,1.1f,4*v.height,1.1f);
            Shape foot=nodes.get(side<0?"port_foot":"star_foot");
            foot.child(SERVO,WHEEL,side*3.7f*v.width,3.8f*v.height,0,0,0).box(RUBBER,-1,-2,-2,2,4,4);
        }
        if (v != Variant.COMBAT) {
            Shape slide = nodes.get("ram").child(null,HAND_SLIDE,.5f*v.width,12*v.height,-5*v.width,0,0);
            toolHeads(slide.child(null,STATIC,0,-13.6f,-1,0,0));
            if (v == Variant.UNIVERSAL) FinalMechModules.press(slide.child(null,STATIC,0,-8,-1,0,0));
        }
        if (v != Variant.ENGINEERING) {
            Shape slide = nodes.get("claw").child(null,WEAPON_SLIDE,0,10*v.height,-3*v.width,0,0);
            weapons(slide.child(null,STATIC,0,-13.6f,-1,0,0),v.armor,v.lamp);
        }
        if(v==Variant.ENGINEERING) {
            var hoist=hull.child(null,STATIC,-10,-15,2,-.13f,0);
            hoist.box(GRAPHITE,-3,-3,-4,6,5,10).box(YELLOW,-3.4f,-4,-5,6.8f,2,12);
            for(int x:new int[]{-2,2}) hoist.box(STEEL,x-.5f,-2,-9,1,1,9).box(CYAN_LAMP,x-.7f,-2.4f,-10,1.4f,1.5f,1.5f);
        } else if(v==Variant.COMBAT) {
            var sight=hull.child(null,STATIC,10,-17,0,-.06f,0);
            sight.box(GRAPHITE,-3,-4,-5,6,6,11).box(BLUE,-3.5f,-5,-6,7,2,11)
                 .box(STEEL,-2,-3,-10,4,3,6).box(AMBER_LAMP,-1.5f,-2.7f,-10.4f,3,1.8f,.6f);
        } else {
            for(int side:new int[]{-1,1}) {
                var pod=hull.child(null,STATIC,side*12,-18,3,-.1f,side*.08f);
                pod.box(RUST,-3,-3,-4,6,7,10).box(IVORY,-3.5f,-4,-4.8f,7,2.5f,11)
                   .box(STEEL,-2.4f,-1,-5,4.8f,3,1).box(MINT_LAMP,-1.8f,0,-5.4f,3.6f,.85f,.6f);
            }
        }
        if (v == Variant.UNIVERSAL) {
            FinalMechModules.capacitor(nodes.get("star_arm"));
            FinalMechModules.relay(hull);
        }
        fittings(hull,v.armor,-7,(int)(8*v.width));
        return frame;
    }
    private static float num(JsonArray array,int index) { return array.get(index).getAsFloat(); }
    private static Motion motion(String name) {
        return switch(name) {
            case "hull" -> HULL;
            case "port_thigh" -> RIGHT_HIP; case "star_thigh" -> LEFT_HIP;
            case "port_shin" -> RIGHT_KNEE; case "star_shin" -> LEFT_KNEE;
            case "port_foot" -> RIGHT_ANKLE; case "star_foot" -> LEFT_ANKLE;
            case "port_arm" -> RIGHT_ARM; case "star_arm" -> LEFT_ARM;
            case "port_louver" -> RIGHT_VANE; case "star_louver" -> LEFT_VANE;
            case "ram" -> TOOL; case "claw" -> WEAPON;
            default -> STATIC;
        };
    }
    private static void fittings(Shape body,Material panel,int y,int z) {
        rearGear(body,0,y,z,panel); wirelessReceiver(body,3,y-4,z,panel);
        flightRig(body,7,y,z,panel,STEEL);
        Feature[] sockets={EXTENSION,MOBILITY,ENDURANCE,FIRE_CONTROL,ARMOR,SUSTAINED_FIRE,REINFORCED};
        for(int i=0;i<sockets.length;i++) {
            float x=(i%5-2)*3;
            body.child(sockets[i]).box(STEEL,x-1.2f,y+5+(i/5)*3,z-1,2.4f,2.5f,5)
                .box(i<5?AMBER_LAMP:CYAN_LAMP,x-.7f,y+5.7f+(i/5)*3,z+3.8f,1.4f,.8f,.5f);
        }
    }
    private FoundryChassis() {}
}
