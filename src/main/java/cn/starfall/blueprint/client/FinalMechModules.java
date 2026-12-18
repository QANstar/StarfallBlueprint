package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechRig;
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

    static void launcher(Shape hull, float width, float height) {
        // Elevating dorsal-right pylon; tucks inward/down behind the shoulder when stowed.
        Shape mount = hull.child(EXPLOSIVE, MISSILE_PYLON, -13 * width, -20 * height, 5 * width, 0, 0);
        mount.box(STEEL,-3,0,-2,6,9,5).box(GOLD,-4,3,-3,8,1,6);
        // Articulated 6-tube launcher pod; folds back vertically when stowed, swings forward on deploy.
        Shape pod = mount.child(null, MISSILE_POD,0,0,0,BestMechRig.POD_PITCH - BestMechRig.HULL,0);
        pod.box(GRAPHITE,-5,-3.5f,-7,10,7,14).box(RUST,-5.3f,-3.9f,-6,10.6f,.8f,11)
                .box(STEEL,-5.2f,-3.6f,-7.7f,10.4f,7.2f,1.3f);
        for (int side : new int[]{-1,1}) {
            for (int j=0;j<4;j++) pod.box(SILVER,side*5-.25f,-2,1+j*1.3f,.5f,4,.55f);
            pod.box(GOLD,side*5-.35f,-3,-5,.7f,6,1);
        }
        // Sliding 6-tube rack: tucked flush behind the blast doors when closed, extends on deploy.
        Shape tubes = pod.child(null, MISSILE_TUBES, 0, 0, 0, 0, 0);
        Shape lamps = tubes.child(null, MISSILE_LAMP, 0, 0, 0, 0, 0);
        for (int tube=0;tube<6;tube++) {
            float x=BestMechRig.tubeX(tube), y=BestMechRig.tubeY(tube);
            tubes.box(SILVER,x-1.45f,y-1.45f,-8.6f,2.9f,2.9f,1.3f)
                    .box(BLACK,x-1.2f,y-1.2f,-8.8f,2.4f,2.4f,.3f);
            lamps.box(RED_LAMP,x-.65f,y-.65f,-9,1.3f,1.3f,.25f);
            pod.box(BLACK,x-1,y-1,7,2,2,.45f);
        }
        // Twin clam-shell armored blast doors sealing the front face (z = -7.8) when stowed.
        Shape topDoor = pod.child(null, MISSILE_DOOR_TOP, 0, -3.6f, -7.8f, 0, 0);
        topDoor.box(RUST, -5.0f, 0.0f, -1.25f, 10.0f, 3.65f, 1.25f)
                .box(STEEL, -5.15f, 2.7f, -1.35f, 10.3f, 0.9f, 0.35f)
                .box(GOLD, -3.6f, 0.55f, -1.35f, 7.2f, 0.7f, 0.25f);
        Shape bottomDoor = pod.child(null, MISSILE_DOOR_BOTTOM, 0, 3.6f, -7.8f, 0, 0);
        bottomDoor.box(GRAPHITE, -5.0f, -3.65f, -1.25f, 10.0f, 3.65f, 1.25f)
                .box(STEEL, -5.15f, -3.6f, -1.35f, 10.3f, 0.9f, 0.35f)
                .box(IVORY, -3.6f, -1.25f, -1.35f, 7.2f, 0.7f, 0.25f);
    }

    static void capacitor(Shape hull, float width, float height) {
        // Armored dorsal-left shoulder turret pedestal anchored on an elevating pylon.
        Shape pedestal = hull.child(TIANPU, RAILGUN_PYLON, 13.0f * width, -18.2f * height, 1.5f * width, 0, 0);
        pedestal.box(GRAPHITE, -4.4f, -1.6f, -4.8f, 8.8f, 4.2f, 10.6f)
                .box(RUST, -4.8f, -2.4f, -4.2f, 9.6f, 1.6f, 9.4f)
                .box(STEEL, -3.6f, -4.6f, -2.4f, 1.4f, 3.2f, 4.8f)
                .box(STEEL, 2.2f, -4.6f, -2.4f, 1.4f, 3.2f, 4.8f)
                .box(IVORY, -4.1f, -4.2f, -1.8f, 1.0f, 2.6f, 3.6f)
                .box(IVORY, 3.1f, -4.2f, -1.8f, 1.0f, 2.6f, 3.6f);

        // Articulated heavy railgun turret: folds back over the shoulder when stowed, swings forward on deploy.
        Shape turret = pedestal.child(null, RAILGUN_TURRET, 0, -3.5f, 0, 0, 0);
        // Counterbalanced heavy breech & twin capacitor drums (z = -4.5..+14.4 houses nested barrel when stowed).
        turret.box(GRAPHITE, -3.2f, -3.2f, -4.5f, 6.4f, 6.4f, 17.5f)
                .box(RUST, -3.5f, -3.8f, -3.5f, 7.0f, 1.6f, 14.5f)
                .box(IVORY, -3.7f, -2.6f, -2.5f, 1.2f, 4.8f, 13.5f)
                .box(IVORY, 2.5f, -2.6f, -2.5f, 1.2f, 4.8f, 13.5f)
                .box(BLACK, -2.4f, -2.4f, 12.6f, 4.8f, 4.8f, 1.6f)
                .box(AMBER_LAMP, -1.8f, -1.5f, 13.9f, 3.6f, 3.0f, .5f);
        for (int side : new int[]{-1, 1}) {
            turret.box(STEEL, side * 4.0f - .9f, -1.9f, .5f, 1.8f, 3.8f, 10.5f)
                    .box(GOLD, side * 4.0f - 1.0f, -2.1f, 2.0f, 2.0f, 4.2f, 1.5f)
                    .box(GOLD, side * 4.0f - 1.0f, -2.1f, 7.5f, 2.0f, 4.2f, 1.5f)
                    .box(CYAN_LAMP, side * 4.85f - .25f, -.65f, 1.5f, .5f, 1.3f, 8.5f);
        }
        for (int side : new int[]{-1, 1}) {
            Shape vent = turret.child(null, side < 0 ? LEFT_VANE : RIGHT_VANE, side * 4.9f, -1.9f, 2, 0, 0);
            for (int i = 0; i < 4; i++) vent.box(STEEL, -.22f, 0, 2 * i, .44f, 3.8f, 1.15f);
        }

        // Stage-1 telescoping rear accelerator barrel (z = -20.5..-4.0; retracts cleanly inside breech when stowed).
        Shape barrel = turret.child(null, CHARGE_RAIL, 0, 0, 0, 0, 0);
        for (int i = 0; i < 3; i++) {
            Shape coil = barrel.child(null, RAIL_COIL, 0, 0, -6 - i * 4.7f, 0, 0);
            for (int side : new int[]{-1, 1}) coil.box(CYAN_LAMP, side * 1.82f - .24f, -1.32f, -.5f, .48f, 2.64f, 1);
        }
        barrel.box(BLACK, -1.5f, -1.35f, -20.5f, 3.0f, 2.7f, 16.5f);
        Shape rearCore = barrel.child(null, RAILGUN_CORE, 0, 0, 0, 0, 0);
        rearCore.box(CYAN_LAMP, -.85f, -.75f, -20.5f, 1.7f, 1.5f, 16.5f)
                .box(AMBER_LAMP, -1.65f, -.35f, -20.5f, 3.3f, .7f, 15.5f);

        Shape rearUpper = barrel.child(null, RAILGUN_UPPER, 0, 0, 0, 0, 0);
        rearUpper.box(STEEL, -2.1f, -3.1f, -20.5f, 4.2f, 1.75f, 16.5f)
                .box(IVORY, -2.4f, -3.95f, -20.5f, 4.8f, 1.3f, 16.5f)
                .box(RUST, -1.3f, -4.25f, -20.5f, 2.6f, .7f, 15.0f);

        Shape rearLower = barrel.child(null, RAILGUN_LOWER, 0, 0, 0, 0, 0);
        rearLower.box(STEEL, -2.1f, 1.35f, -20.5f, 4.2f, 1.75f, 16.5f)
                .box(IVORY, -2.4f, 2.65f, -20.5f, 4.8f, 1.3f, 16.5f)
                .box(GRAPHITE, -1.5f, 3.4f, -20.0f, 3.0f, .8f, 15.0f);

        for (int i = 0; i < 2; i++) {
            float cz = -8.5f - i * 5.6f;
            for (int side : new int[]{-1, 1}) {
                barrel.box(GRAPHITE, side * 2.55f - .65f, -3.3f, cz, 1.3f, 6.6f, 2.1f)
                        .box(GOLD, side * 2.85f - .45f, -2.6f, cz + .35f, .9f, 5.2f, 1.4f);
            }
        }

        // Stage-2 telescoping fore-barrel & muzzle assembly (z = -36.8..-19.5; nests inside rear barrel & breech).
        Shape fore = barrel.child(null, RAILGUN_FORE, 0, 0, 0, 0, 0);
        for (int i = 3; i < 6; i++) {
            Shape coil = fore.child(null, RAIL_COIL, 0, 0, -6 - i * 4.7f, 0, 0);
            for (int side : new int[]{-1, 1}) coil.box(CYAN_LAMP, side * 1.82f - .24f, -1.32f, -.5f, .48f, 2.64f, 1);
        }
        fore.box(BLACK, -1.5f, -1.35f, -34.5f, 3.0f, 2.7f, 14.5f);
        Shape foreCore = fore.child(null, RAILGUN_CORE, 0, 0, 0, 0, 0);
        foreCore.box(CYAN_LAMP, -.85f, -.75f, -35.8f, 1.7f, 1.5f, 15.8f)
                .box(AMBER_LAMP, -1.65f, -.35f, -33.5f, 3.3f, .7f, 13.5f);

        Shape foreUpper = fore.child(null, RAILGUN_UPPER, 0, 0, 0, 0, 0);
        foreUpper.box(STEEL, -2.1f, -3.1f, -35.2f, 4.2f, 1.75f, 15.0f)
                .box(IVORY, -2.4f, -3.95f, -31.5f, 4.8f, 1.3f, 11.3f)
                .box(RUST, -1.3f, -4.25f, -22.0f, 2.6f, .7f, 1.8f)
                .box(GOLD, -2.25f, -3.55f, -36.8f, 4.5f, 1.9f, 3.0f);

        Shape foreLower = fore.child(null, RAILGUN_LOWER, 0, 0, 0, 0, 0);
        foreLower.box(STEEL, -2.1f, 1.35f, -35.2f, 4.2f, 1.75f, 15.0f)
                .box(IVORY, -2.4f, 2.65f, -31.5f, 4.8f, 1.3f, 11.3f)
                .box(GOLD, -2.25f, 1.65f, -36.8f, 4.5f, 1.9f, 3.0f);

        for (int i = 2; i < 5; i++) {
            float cz = -8.5f - i * 5.6f;
            for (int side : new int[]{-1, 1}) {
                fore.box(GRAPHITE, side * 2.55f - .65f, -3.3f, cz, 1.3f, 6.6f, 2.1f)
                        .box(GOLD, side * 2.85f - .45f, -2.6f, cz + .35f, .9f, 5.2f, 1.4f);
            }
        }

        // Muzzle electromagnetic flare crown.
        Shape iris = fore.child(null, RAILGUN_FLASH, 0, 0, -37.2f, 0, 0);
        iris.box(CYAN_LAMP, -1.6f, -1.6f, -9.5f, 3.2f, 3.2f, 9.5f)
                .box(MINT_LAMP, -.7f, -.7f, -13.5f, 1.4f, 1.4f, 4.5f);
        for (int i = 0; i < 4; i++) {
            iris.child(null, STATIC, 0, 0, 0, 0, i * (float) Math.PI / 2 + .785f)
                    .box(AMBER_LAMP, -.55f, -5.2f, -1.8f, 1.1f, 4.4f, 2.2f);
        }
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
