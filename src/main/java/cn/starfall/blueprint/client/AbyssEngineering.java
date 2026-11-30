package cn.starfall.blueprint.client;

import static cn.starfall.blueprint.client.BestMechGeometry.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Feature.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Motion.*;

/** Abyssal salvage titan, built around a sealed helmet and two shoulder air bottles. */
final class AbyssEngineering {
    static Shape create() {
        var frame = new Shape(null, FRAME, 0, 0, 0, 0, 0);
        var hull = frame.child(null, HULL, 0, 0, 0, 0, 0);
        hull.box(GLASS, -10, -26, -4, 20, 11, 10)
                .box(GRAPHITE, -6, -16, -3.5f, 12, 11, 8)
                .box(TEAL, -8, -7, -4, 16, 6, 9)
                .box(GOLD, -7, -6, -4.5f, 14, 1.2f, 9.8f)
                .box(GLASS, -4, -4, -5, 8, 4, 3)
                .box(GRAPHITE, -5, -24, 5, 10, 19, 4);
        for (int i = 0; i < 3; i++) {
            float width = 12 - i;
            hull.box(i == 0 ? GOLD : GLASS, -width / 2, -16 + i * 3, -4.9f + i * .24f, width, 2.35f, 3);
        }
        helmet(hull);
        for (int side : new int[]{-1, 1}) {
            var chest = hull.child(null, STATIC, side * 6.4f, -22, -4.4f, -.08f, -side * .24f);
            chest.box(GLASS, -5.8f, -3.6f, -1.6f, 11.6f, 8.2f, 5)
                    .box(TEAL, -5.6f, -3.9f, -2.3f, 11.2f, 5.8f, 4)
                    .box(IVORY, -5.1f, -4.2f, -2.6f, 10.2f, 1.9f, 3.5f)
                    .box(GOLD, -4.8f, 1.5f, -2.55f, 9.6f, .85f, 1.5f);
            tank(hull, side);
            arm(hull, side);
            BestMechLegRig.ENGINEERING.addLeg(frame, side, 6.15f, 1.15f);
        }
        hull.box(GOLD, -2.1f, -22.4f, -7.3f, 4.2f, 4.2f, 2)
                .box(GLASS, -1.5f, -21.8f, -7.55f, 3, 3, .6f)
                .box(AMBER_LAMP, -.45f, -21.3f, -7.7f, .9f, 1.7f, .4f);
        equipment(hull);
        return frame;
    }

    private static void helmet(Shape hull) {
        hull.box(GRAPHITE, -6.8f, -33.1f, -4.6f, 13.6f, 9.1f, 12.9f)
                .box(GLASS, -6.7f, -33.45f, -7.1f, 13.4f, 6.6f, 9.7f)
                .box(IVORY, -5.75f, -35, -6.5f, 11.5f, 1.7f, 10.4f)
                .box(TEAL, -5.25f, -35.2f, -4.2f, 10.5f, 1.8f, 8.8f)
                .box(BLACK, -5.8f, -32.7f, -7.42f, 11.6f, 2.85f, .75f)
                .box(CYAN_LAMP, -4.7f, -31.55f, -7.52f, 9.4f, .72f, .24f)
                .box(GOLD, -5.55f, -29.5f, -7.2f, 11.1f, 1.2f, 3);
        for (int side : new int[]{-1, 1}) {
            Shape guard = hull.child(null, STATIC, side * 6, -30, -3, .10f, side * .12f);
            guard.box(TEAL, -1.15f, -3.2f, -4.1f, 2.3f, 6.5f, 10)
                    .box(IVORY, -1.2f, -3.55f, -2.9f, 2.4f, 1.1f, 7.8f)
                    .box(GOLD, -1.02f, 1.5f, 4.2f, 2.04f, 2, 3);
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
        var arm = joint(hull, null, side < 0 ? RIGHT_ARM : LEFT_ARM, side * 16, -23, 0, side < 0 ? -.10f : -.06f);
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
