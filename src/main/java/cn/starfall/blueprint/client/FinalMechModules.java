package cn.starfall.blueprint.client;

import static cn.starfall.blueprint.client.BestMechGeometry.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Feature.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Motion.*;

/** Three independent hardpoints on the universal Warden frame. */
final class FinalMechModules {
    static void press(Shape wrist) {
        Shape collar = wrist.child(ZHENYUAN, STATIC, 0, 7, -1, 0, 0);
        collar.box(GRAPHITE,-6,-3,-4,12,7,9).box(GOLD,-6.4f,-3.4f,-4.4f,12.8f,2,10);
        for (int side : new int[]{-1,1}) {
            Shape sleeve = collar.child(null, STATIC, side*5.6f,0,0,0,0);
            sleeve.box(TEAL,-1.8f,-1.4f,-6,3.6f,5,11).box(IVORY,-2,-2,-5,4,1.6f,8);
            Shape piston = sleeve.child(null,PRESS_RAM,0,0,-1,0,0);
            piston.box(SILVER,-1,0,-8,2,2,9).box(GOLD,-1.5f,-.6f,-9,3,3.2f,3);
            piston.box(CYAN_LAMP,-1,-.1f,-9.3f,2,2,.5f);
        }
        // Three stepped contact shoes form the crown around the tool rather than over its bit.
        for (int i=0;i<3;i++) collar.box(CYAN_LAMP,-4.6f+i*3.7f,-3.6f,-3,2,1,5);
    }

    static void capacitor(Shape shoulder) {
        Shape cradle = shoulder.child(TIANPU, STATIC, 2,-14.8f,0,0,0);
        cradle.box(GRAPHITE,-4,-2,-5,8,4,11).box(RUST,-4.4f,-3,-4,8.8f,2,10.2f);
        Shape rail = cradle.child(null,CHARGE_RAIL,0,-4,0,0,0);
        rail.box(BLACK,-2.7f,-2,-12,5.4f,4,18).box(AMBER_LAMP,-1.2f,-2.3f,-14,2.4f,1.3f,17);
        for (int side : new int[]{-1,1}) {
            rail.box(IVORY,side*3-1,-3.2f,-13,2,4.5f,19)
                .box(GOLD,side*3-1.2f,-3.6f,-15,2.4f,3.6f,4);
            for (int i=0;i<4;i++) rail.box(STEEL,side*3.8f-.7f,-2,-8+i*3,1.4f,4.5f,1.2f);
        }
        Shape iris = rail.child(null,FLASH,0,-.7f,-15.3f,0,0);
        for(int i=0;i<4;i++) iris.child(null,STATIC,0,0,0,0,i*(float)Math.PI/2+.78f)
                .box(AMBER_LAMP,-.45f,-4,-1.5f,.9f,3.5f,2);
    }

    static void relay(Shape hull) {
        Shape back = hull.child(CHANGCHUAN, STATIC,0,-10,19,0,0);
        back.box(STEEL,-2.5f,-2,-9,5,4,6);
        back.box(GRAPHITE,-6,-6,-3,12,13,6).box(RUST,-5,-5,2,10,11,3);
        Shape hub = back.child(null,RELAY_CORE,0,0,5,0,0);
        for(int i=0;i<8;i++) hub.child(null,STATIC,0,0,0,0,i*(float)Math.PI/4)
                .box(GOLD,-1.9f,-4.7f,-1,3.8f,1.7f,2).box(MINT_LAMP,-1,-4.5f,.9f,2,.9f,.5f);
        for(int side:new int[]{-1,1}) {
            Shape wing=back.child(null,side<0?RELAY_PORT:RELAY_STAR,side*5,0,0,-.14f,side*.29f);
            wing.box(STEEL,-1.5f,-17,-1.3f,3,18,2.6f).box(GOLD,-2,-2,-2,4,4,4);
            for(int i=0;i<3;i++) {
                Shape blade=wing.child(null,STATIC,side*1.4f,-3-i*4,i*.32f,0,side*(.3f+i*.08f));
                blade.box(RUST,-2,-8,-1.8f,4,9,3.6f).box(IVORY,-1.8f,-9,-2,3.6f,7,4)
                        .box(MINT_LAMP,-.8f,-8,-2.3f,1.6f,5,.6f).box(MINT_LAMP,-.8f,-8,1.7f,1.6f,5,.6f);
            }
        }
    }
    private FinalMechModules() {}
}
