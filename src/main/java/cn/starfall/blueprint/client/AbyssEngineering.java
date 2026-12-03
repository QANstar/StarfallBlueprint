package cn.starfall.blueprint.client;

import static cn.starfall.blueprint.client.BestMechGeometry.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Feature.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Motion.*;

/** Abyssal salvage titan with a pressure cab and two shoulder air bottles. */
final class AbyssEngineering {
    static Shape create() {
        var frame = new Shape(null, FRAME, 0, 0, 0, 0, 0);
        var hull = frame.child(null, HULL, 0, 0, 0, 0, 0);
        hull.box(GRAPHITE, -5.5f, -8, -2, 11, 7, 7)
                .box(TEAL, -8, -4, -3, 16, 4, 8);
        pressureCab(hull);
        hull.box(GRAPHITE, -12,-33,-9,24,3,5).box(TEAL,-11,-33.8f,-8.8f,22,1.2f,4);
        for (int x : new int[]{-9,-6,5,8}) hull.box(CYAN_LAMP,x,-32.4f,-9.3f,2,1.5f,.6f);
        for (int s : new int[]{-1,1}) {
            Shape strut = hull.child(null, STATIC, s*10.3f,-31,-6,-.25f,s*.09f);
            strut.box(GRAPHITE,-1.5f,-2,-2,3,19,4).box(YELLOW,-1.7f,-2.2f,-2.4f,3.4f,7,4.8f)
                    .box(SILVER,-.7f,5,-2.5f,1.4f,9,2).box(TEAL,-2,14,-3,4,4,5);
            Shape sill = hull.child(null,STATIC,s*8,-18,-8,.12f,-s*.21f);
            sill.box(GRAPHITE,-4,-1,-4,8,5,7).box(TEAL,-4.2f,-1.5f,-4.4f,8.4f,2,8);
            for (int i=0;i<3;i++) sill.box(YELLOW,-3+i*2.4f,1,-4.2f,1,2,.7f);
        }
        for (int side : new int[]{-1, 1}) {
            tank(hull, side);
            arm(hull, side);
            BestMechLegRig.ENGINEERING.addLeg(frame, side, 7.65f, 1.15f);
        }

        equipment(hull);
        return frame;
    }

    private static void pressureCab(Shape hull) {
        Shape cab = torso(hull, cn.starfall.blueprint.BestMechSize.ENGINEERING);
        Section roof = new Section(-1, 9, 6, -7, 8, 2);
        Section brow = new Section(2, 14, 8, -10, 11, 5);
        Section sill = new Section(8, 14.5f, 9, -12, 11, 5);
        Section apron = new Section(14, 13, 7, -10, 10, 4);
        Section base = new Section(21, 9, 7, -7, 8, 2);
        closeSection(cab, roof, TEAL, true);
        closeSection(cab, base, GRAPHITE, false);
        armorBand(cab, roof, brow, IVORY, TEAL, TEAL);
        armorBand(cab, brow, sill, GLASS, GLASS, GRAPHITE);
        armorBand(cab, sill, apron, TEAL, TEAL, STEEL);
        armorBand(cab, apron, base, GRAPHITE, GOLD, GRAPHITE);
        cab.box(TEAL, -7, -1.6f, -6, 14, 1, 13)
                .box(GOLD, -8.4f, 8, -12.2f, 16.8f, .9f, 1)
                .box(GRAPHITE, -7, 21, -6, 14, 1, 13);
        for (int s : new int[]{-1, 1}) {
            var pillar = cab.child(null, STATIC, s * 5.2f, 2, -10.2f, -.32f, s * .10f);
            pillar.box(STEEL, -.55f, 0, -.3f, 1.1f, 6.6f, .8f);
            cab.box(CYAN_LAMP, s * 10.4f - 1, 9, -10.8f, 2, 1, 1.4f);
        }
    }

    private static void tank(Shape hull, int side) {
        var bottle = hull.child(null, STATIC, side * 9.3f, -25, 7.2f, .08f, side * .09f);
        bottle.box(GOLD, -3, -3.7f, -1.95f, 6, 14, 4)
                .box(GOLD, -2.05f, -3.7f, -3, 4.1f, 14, 6)
                .box(IVORY, -2, -4.5f, -2, 4, 1.6f, 4)
                .box(GRAPHITE, -1.1f, -5.8f, -1.15f, 2.2f, 1.45f, 2.3f);
        for (int y : new int[]{-2, 6}) bottle.box(GLASS, -3.2f, y, -2.1f, 6.4f, 1.35f, 4.2f)
                .box(GLASS, -2.15f, y, -3.15f, 4.3f, 1.35f, 6.3f);
    }

    private static void arm(Shape hull, int side) {
        var arm = joint(hull, null, side < 0 ? RIGHT_ARM : LEFT_ARM, side * 15.9f, -26, 0, side < 0 ? -.10f : -.06f);
        arm.box(GRAPHITE, -3.6f, -2.5f, -3.5f, 7.2f, 8, 7)
                .box(GLASS, -2.9f, 3, -3.2f, 5.8f, 7.4f, 6.4f)
                .box(GOLD, side * 2.6f - .8f, 4, -1.7f, 1.6f, 7.3f, 3.4f)
                .box(STEEL, -3.6f, 9, -2.7f, 7.2f, 4.6f, 5.4f);
        var cap = arm.child(null, STATIC, 0, -1, 0, -.08f, side * .17f);
        cap.box(GLASS, -5.7f, -2.3f, -4.5f, 11.4f, 5.7f, 9)
                .box(TEAL, -5.5f, -3.6f, -4.8f, 11, 4, 9.6f)
                .box(IVORY, -4.4f, -4.45f, -4.2f, 8.8f, 2, 8.4f)
                .box(GOLD, -4.8f, .2f, -4.9f, 9.6f, 1, 1.4f);
        if (side < 0) {
            arm.box(GLASS, -4.9f, 11, -2.2f, 9.8f, 9, 7)
                    .box(TEAL, -5.3f, 12, -2.4f, 2.3f, 6.8f, 7.6f)
                    .box(GOLD, -5.6f, 13.3f, -.8f, 1.4f, 4.3f, 4.3f)
                    .box(IVORY, -4.45f, 18.3f, -2.6f, 8.9f, 2.25f, 7.3f);
            toolHeads(arm.child(null, TOOL, 0, 2.6f, -.4f, 0, 0));
        } else {
            var claw = arm.child(null, STATIC, .5f, 12, 0, -.18f, -.04f);
            claw.box(GLASS, -4.15f, -.7f, -4, 8.3f, 9.2f, 8)
                    .box(IVORY, -4.6f, -.8f, -4.4f, 9.2f, 3.1f, 8.8f)
                    .box(TEAL, -4.6f, 2.5f, -4.3f, 9.2f, 4, 8.6f)
                    .box(GOLD, -4.2f, 7.2f, -4.1f, 8.4f, 1.5f, 8.2f);
            for (int i = -1; i <= 1; i++) claw.box(GRAPHITE, i * 2.5f - 1, 8.4f, -3.4f, 2, 4.2f, 3.3f)
                    .box(STEEL, i * 2.5f - 1, 11.7f, -2.1f, 2, 1.7f, 3.1f);
            claw.box(GOLD, -4.8f, 7.5f, 1.3f, 2.7f, 4.5f, 2.9f);
        }
    }

    private static void equipment(Shape hull) {
        var extension = hull.child(EXTENSION);
        extension.box(GLASS, -8, -17, 7, 16, 10, 3.9f).box(GOLD, -8.5f, -17.5f, 8, 17, 1.6f, 3.5f);
        var endurance = hull.child(ENDURANCE);
        for (int side : new int[]{-1, 1}) {
            extension.box(TEAL, side * 7.5f - 1, -16, 9, 2, 9, 2.6f);
            endurance.box(GLASS, side * 8 - 2, -26, 7, 4, 12, 3.6f)
                    .box(IVORY, side * 8 - 2.1f, -25.7f, 9, 4.2f, 2, 2)
                    .box(MINT_LAMP, side * 8 - .65f, -22, 10.4f, 1.3f, 5, .6f);
        }
        hull.child(REINFORCED).box(GLASS, -6.8f, -13, -5.2f, 13.6f, 6, 2.5f)
                .box(IVORY, -6.3f, -13.2f, -5.7f, 12.6f, 2.1f, 2)
                .box(GOLD, -5.4f, -8.7f, -5.5f, 10.8f, 1.1f, 1.2f);
        flightRig(hull, 6.4f, -11, 7, GLASS, GOLD);
        rearGear(hull, 0, -16, 10, TEAL);
        wirelessReceiver(hull, 0, -24, 6.8f, GOLD);
    }

    private AbyssEngineering() {}
}
