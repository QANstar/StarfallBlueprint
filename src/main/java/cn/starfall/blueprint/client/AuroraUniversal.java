package cn.starfall.blueprint.client;

import static cn.starfall.blueprint.client.BestMechGeometry.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Feature.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Motion.*;

/** The flagship carries a folding heat mantle over an articulated pressure hull. */
final class AuroraUniversal {
    static Shape create() {
        Shape frame = new Shape(null, FRAME, 0, 0, 0, 0, 0);
        Shape hull = frame.child(null, HULL, 0, 0, 0, 0, 0);
        hull.box(BLACK, -6, -20, -3, 12, 7, 9)
                .box(STEEL, -9, -15, -4, 18, 6, 10);
        Shape hatch = torso(hull, cn.starfall.blueprint.BestMechSize.UNIVERSAL);
        Section crown = new Section(-1, 9, 6, -7, 9, 3);
        Section visor = new Section(3, 13, 6, -10, 12, 4);
        Section collar = new Section(7, 16, 5, -12, 13, 6);
        Section breast = new Section(12, 14, 4, -13, 12, 5);
        Section waist = new Section(21, 9, 6, -8, 8, 2);
        closeSection(hatch, crown, RUST, true);
        closeSection(hatch, waist, GRAPHITE, false);
        armorBand(hatch, crown, visor, RUST, RED, GRAPHITE);
        armorBand(hatch, visor, collar, GLASS, GLASS, RUST);
        armorBand(hatch, collar, breast, RED, IVORY, IVORY);
        armorBand(hatch, breast, waist, RUST, RED, GRAPHITE);
        hatch.box(RED, -7, -1.7f, -6, 14, 1, 13)
                .box(GRAPHITE, -7, 21, -6, 14, 1, 13);
        for (int s : new int[]{-1, 1}) {
            Shape intake = hull.child(null, STATIC, s * 8.5f, -28, -4, .06f, -s * .27f);
            for (int j = 0; j < 3; j++) intake.box(j == 0 ? IVORY : STEEL, -3.1f, j * 2, -.7f + j * .3f, 6.2f, 1.25f, 4);
            Shape sideArmor = hull.child(null, STATIC, s * 9.1f, -30, 3.4f, -.17f, s * .21f);
            sideArmor.box(RUST, -2.75f, -5.8f, -4.3f, 5.5f, 11.8f, 13.1f)
                    .box(IVORY, -2.9f, -5.1f, -.9f, 5.8f, 4.7f, 10.6f)
                    .box(STEEL, -2.05f, 2.2f, 6.8f, 4.1f, 2.2f, 3.8f)
                    .box(MINT_LAMP, -1.60f, -3.2f, 9.75f, 3.2f, .65f, .3f);
            Shape tower = hull.child(null, STATIC, s*10,-38,9,-.16f,s*.12f);
            tower.box(GRAPHITE,-3,-6,-2,6,22,8).box(RUST,-3.6f,-6.5f,-2.4f,7.2f,7,9)
                    .box(IVORY,-4,-7,-3,8,3,10).box(STEEL,-2.5f,-2,5,5,15,2);
            for (int j=0;j<4;j++) tower.box(MINT_LAMP,-1.8f,j*3,6.8f,3.6f,.8f,.5f);
            Shape skirt=hull.child(null,s<0?RIGHT_VANE:LEFT_VANE,s*9,-22,-4,.04f,-s*.24f);
            skirt.box(RUST,-4,-1,-4,8,13,7).box(IVORY,-4.5f,-1.8f,-5,9,7,7)
                    .box(RED,-3.5f,4.8f,-4.7f,7,4,5).box(SILVER,-2.8f,9,-4.3f,5.6f,2,3);
            mantle(hull, s);
            arm(hull, s);
            BestMechLegRig.UNIVERSAL.addLeg(frame, s, 8.25f, 1.5f);
        }
        Shape keel = hatch.child(null, STATIC, 0, 13.1f, -12.3f, -.08f, .7854f);
        keel.box(BLACK, -3, -3, -1, 6, 6, 3).box(TEAL, -2.6f, -2.6f, -1.4f, 5.2f, 5.2f, 2)
                .box(MINT_LAMP, -1.65f, -1.65f, -1.7f, 3.3f, 3.3f, 1);
        Shape battery = hull.child(CHANGCHUAN);
        battery.box(BLACK, -3.7f, -38, 8, 7.4f, 20, 6).box(IVORY, -4, -39, 9, 8, 3, 5.5f);
        for (int i=0; i<5; i++) battery.box(MINT_LAMP, -2.3f, -34+i*3, 13.8f, 4.6f, 1.4f, .7f);
        hull.child(REINFORCED).box(RED, -5, -23, -7.2f, 10, 3.2f, 2.5f);
        flightRig(hull, 9.2f, -17, 8, GRAPHITE, IVORY);
        rearGear(hull, 0, -16, 7, IVORY);
        wirelessReceiver(hull, 5, -19, 8, IVORY);
        return frame;
    }

    private static void mantle(Shape hull, int side) {
        Shape spar = hull.child(null, side < 0 ? RIGHT_VANE : LEFT_VANE, side * 7.8f, -33, 7.5f, -.42f, side * .69f);
        spar.box(GRAPHITE, -3, -19, -2, 6, 22, 5)
                .box(RED, -2.6f, -21, -2.2f, 5.2f, 17, 3.6f)
                .box(IVORY, -1.6f, -22.5f, -2.4f, 3.2f, 14, 2.5f)
                .box(SILVER, -.65f, -24, -1, 1.3f, 4, 1.8f);
        for (int i=0; i<5; i++) spar.box(STEEL, -3.2f, -16+i*3.1f, 2.5f, 6.4f, 1.25f, 2.4f);
    }

    private static void arm(Shape hull, int s) {
        Shape arm = hull.child(null, s < 0 ? RIGHT_ARM : LEFT_ARM, s * 16.8f, -37, 0, -.10f, -s * .11f);
        arm.box(GRAPHITE, -4.2f, -3, -4.5f, 8.4f, 11, 9).box(STEEL, -2.8f, 5, -2.8f, 5.6f, 13, 6)
                .box(RED, -3.3f, 7, -3.5f, 6.6f, 5.5f, 4).box(BLACK, -3.6f, 14, -4, 7.2f, 5.5f, 8);
        Shape cap = arm.child(null, STATIC, 0, -2, 0, -.13f, s * .29f);
        cap.box(RUST, -6, -2, -6, 12, 7, 12).box(IVORY, -6.5f, -3.5f, -6.5f, 13, 4.4f, 12.8f)
                .box(SILVER, -5, -4.3f, -5, 10, 2.3f, 10).box(RED, -3, -3.7f, -6.8f, 6, 1.9f, 1);
        Shape gauntlet = arm.child(null, STATIC, 0, 16, -1, -.17f, 0);
        gauntlet.box(GRAPHITE, -4.3f, 0, -4, 8.6f, 11, 9).box(IVORY, -4.7f, 1, -5.3f, 9.4f, 6.5f, 3)
                .box(RED, -3.5f, 7.3f, -4.7f, 7, 4, 2).box(STEEL, -3.4f, 11, -3.5f, 6.8f, 2.8f, 6);
        for (int i=0; i<3; i++) gauntlet.box(BLACK, -3.4f+i*2.4f, 12.4f, -3.9f, 2.05f, 3, 5);
        Shape hardpoint = gauntlet.child(null, s < 0 ? TOOL : WEAPON, 0, -9, -1, 0, 0);
        if (s < 0) {
            toolHeads(hardpoint);
            gauntlet.child(ZHENYUAN).box(RUST, -5.6f, -1, -5.4f, 11.2f, 4.2f, 10.8f);
        } else {
            weapons(hardpoint, IVORY, MINT_LAMP);
            arm.child(TIANPU).box(RED, -3, -7, -2, 6, 4, 6).box(MINT_LAMP, -1.6f, -6.3f, -2.4f, 3.2f, 1.4f, 1);
            gauntlet.child(TIANPU).box(TEAL, 3.7f, 1, -4, 2, 7, 5).box(MINT_LAMP, 4.1f, 2, -4.45f, 1.3f, 4, 1);
        }
    }
}
