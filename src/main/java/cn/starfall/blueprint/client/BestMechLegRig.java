package cn.starfall.blueprint.client;

import static cn.starfall.blueprint.client.BestMechGeometry.Feature.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Motion.*;

import cn.starfall.blueprint.client.BestMechGeometry.Material;
import cn.starfall.blueprint.client.BestMechGeometry.Shape;

/** Two links for each leg and a separately articulated foot. Model-space lengths are in pixels. */
enum BestMechLegRig {
    ENGINEERING(13, 14, 2.0f, 4.5f, 3.3f, 4.55f, 7.8f, 6.1f, TEAL, GLASS, GOLD, CYAN_LAMP),
    COMBAT(16, 16, 1.8f, 6.5f, 5.0f, 3.95f, 7.4f, 6.2f, BLUE, NAVY, STEEL, AMBER_LAMP),
    UNIVERSAL(18, 17, 2.5f, 6.2f, 3.9f, 4.8f, 8.8f, 7.5f, IVORY, RUST, RED, MINT_LAMP);

    final float upper, lower, restBend, stride, lift;
    private final float sole, toe, heel;
    private final Material plate, casing, accent, lamp;

    BestMechLegRig(float upper, float lower, float restBend, float stride, float lift,
                   float sole, float toe, float heel, Material plate, Material casing, Material accent, Material lamp) {
        this.upper = upper;
        this.lower = lower;
        this.restBend = restBend;
        this.stride = stride;
        this.lift = lift;
        this.sole = sole;
        this.toe = toe;
        this.heel = heel;
        this.plate = plate;
        this.casing = casing;
        this.accent = accent;
        this.lamp = lamp;
    }

    float reach() { return upper + lower - restBend; }

    void addLeg(Shape frame, int side, float spacing, float hipZ) {
        float width = sole - .95f;
        float outer = side * width;
        Shape hip = frame.child(null, side > 0 ? LEFT_HIP : RIGHT_HIP,
                side * spacing, 21 - reach(), hipZ, 0, 0);
        hip.box(GRAPHITE, -width + .4f, -1, -2.4f, width * 2 - .8f, upper, 5.8f)
                .box(STEEL, -width - .4f, -.9f, -2.7f, width * 2 + .8f, 4.2f, 5.7f);
        Shape thigh = hip.child(null, STATIC, 0, 3, -.8f, .14f, side * .11f);
        thigh.box(casing, -width, -1, -3.5f, width * 2, upper - 3.2f, 6.6f)
                .box(plate, -width + .3f, -.9f, -4.25f, width * 2 - .6f, upper * .56f, 3.1f)
                .box(accent, -width + .65f, -.95f, -4.5f, width * 2 - 1.3f, 1.25f, 1.1f);
        hip.box(BLACK, outer - .76f, 4, 1.9f, 1.52f, upper - 4, 2.8f)
                .box(SILVER, outer - .48f, upper - 5, 2.5f, .96f, 5.2f, 1.3f);

        Shape shin = hip.child(null, side > 0 ? LEFT_KNEE : RIGHT_KNEE, 0, upper, 0, 0, 0);
        shin.box(GRAPHITE, -width + .4f, -1.8f, -2.6f, width * 2 - .8f, lower + 2.2f, 6.2f)
                .box(STEEL, -width - .9f, -2, -2, width * 2 + 1.8f, 4, 4.6f)
                .box(accent, outer + side * .65f - .48f, -1.65f, -1.5f, .96f, 3.3f, 3.6f);
        Shape kneeGuard = shin.child(null, STATIC, 0, 1, -2.3f, -.20f, 0);
        kneeGuard.box(casing, -width, -3.1f, -2.4f, width * 2, 6.3f, 4.4f)
                .box(plate, -width + .3f, -2.8f, -2.9f, width * 2 - .6f, 3.7f, 1.6f);
        Shape greave = shin.child(null, STATIC, 0, 5, -.25f, .15f, -side * .10f);
        greave.box(casing, -width, -.3f, -3.8f, width * 2, lower - 4.8f, 6)
                .box(plate, -width + .30f, 0, -4.65f, width * 2 - .6f, lower - 6.7f, 2.6f)
                .box(lamp, -1.1f, 1.3f, -4.9f, 2.2f, .65f, .35f);
        shin.box(casing, outer - .8f, 4, 2.75f, 1.6f, lower - 5, 2.8f)
                .box(SILVER, outer - .51f, lower - 5, 3.05f, 1.02f, 4.8f, 1.55f);
        shin.child(SERVO).box(casing, outer - 1.25f, 4.8f, 3.55f, 2.5f, lower - 5.75f, 3.2f)
                .box(accent, outer - .47f, 5.15f, 6.45f, .94f, lower - 6.35f, .65f);
        if (this == ENGINEERING) {
            shin.child(MOBILITY).box(GRAPHITE, outer - 1.5f, 2.4f, 1.0f, 3, lower - 2.4f, 2.6f)
                    .box(SILVER, outer - .62f, 7.4f, 3.35f, 1.24f, lower - 7.2f, .65f);
        }

        Shape foot = shin.child(null, side > 0 ? LEFT_ANKLE : RIGHT_ANKLE, 0, lower, 0, 0, 0);
        foot.box(RUBBER, -sole, 1.8f, -toe, sole * 2, 1.2f, toe + heel)
                .box(casing, -sole + .2f, -.6f, -toe + .4f, sole * 2 - .4f, 2.5f, toe + heel - .9f)
                .box(plate, -sole + .4f, -1.4f, -toe + .75f, sole * 2 - .8f, 2.2f, toe * .65f)
                .box(STEEL, -sole + .6f, -1.1f, heel - 3.5f, sole * 2 - 1.2f, 1.9f, 3.1f)
                .box(accent, -sole + .9f, -.45f, -toe + .2f, sole * 2 - 1.8f, .75f, 1.1f);
        for (int axle : new int[]{-4, 3}) {
            Shape wheel = foot.child(SERVO, WHEEL, side*(sole+.15f), .5f, axle, 0, 0);
            for (int i=0;i<4;i++) {
                Shape tread = wheel.child(null, STATIC, 0, 0, 0, i*.7854f, 0);
                tread.box(RUBBER,-1,-2.5f,-1,2,5,2);
            }
            wheel.box(accent,side*1.05f-.2f,-1.9f,-.45f,.4f,3.8f,.9f);
        }
        foot.box(GRAPHITE, -.42f, -1.47f, -toe + .60f, .84f, 1.1f, toe * .62f);
    }
}
