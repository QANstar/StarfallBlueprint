package cn.starfall.blueprint.client;

import static cn.starfall.blueprint.client.BestMechGeometry.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Feature.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Motion.*;

/** Fast interceptor with a circular turbine housing and swept shoulder vanes. */
final class TempestCombat {
    static Shape create() {
        Shape frame = new Shape(null, FRAME, 0, 0, 0, 0, 0);
        Shape hull = frame.child(null, HULL, 0, 0, 0, 0, 0);
        hull.box(STEEL,-7,-14,-3,14,8,8);
        Shape cab = torso(hull, cn.starfall.blueprint.BestMechSize.COMBAT);
        Section ridge = new Section(-1, 8, 4, -7, 9, 2);
        Section canopy = new Section(4, 12, 6, -11, 12, 5);
        Section prow = new Section(8, 15, 5, -14, 12, 6);
        Section chine = new Section(12, 13, 5, -13, 11, 5);
        Section keel = new Section(21, 9, 6, -8, 8, 2);
        closeSection(cab, ridge, NAVY, true);
        closeSection(cab, keel, GRAPHITE, false);
        armorBand(cab, ridge, canopy, BLUE, NAVY, BLUE);
        armorBand(cab, canopy, prow, GLASS, GLASS, STEEL);
        armorBand(cab, prow, chine, BLUE, SILVER, NAVY);
        armorBand(cab, chine, keel, NAVY, BLUE, GRAPHITE);
        cab.box(NAVY, -6, -1.6f, -6, 12, 1, 13)
                .box(GRAPHITE, -7, 21, -6, 14, 1, 13)
                .box(AMBER_LAMP, 2.1f, 6.8f, -13.7f, 2.8f, .85f, 1);
        hull.box(GRAPHITE, -5.9f, -32, 5, 11.8f, 12.4f, 6.7f)
                .box(NAVY, -5.45f, -31, 9.8f, 10.9f, 8, 3.1f);
        Shape engine=cab.child(null, STATIC,0,15,-11.2f,0,0);
        for(int i=0;i<8;i++){
            Shape segment=engine.child(null,STATIC,0,0,0,0,i*(float)Math.PI/4);
            segment.box(STEEL,-2,-5.6f,-1.4f,4,2,3).box(GOLD,-1.6f,-4.4f,-1.6f,3.2f,1.5f,2)
                    .box(AMBER_LAMP,-1,-3.6f,-1.8f,2,1.1f,1.5f);
        }
        engine.box(BLACK,-2.45f,-2.45f,-1.5f,4.9f,4.9f,2).box(AMBER_LAMP,-1.35f,-1.35f,-1.9f,2.7f,2.7f,1);
        for(int s:new int[]{-1,1}){
            Shape cheek = cab.child(null, STATIC, s*9, 10, -11, -.22f, s*.49f);
            cheek.box(GRAPHITE,-3,-1,-2,6,12,5).box(NAVY,-3.5f,-2,-3,7,7,5)
                    .box(BLUE,-3.6f,-2.6f,-3.3f,7.2f,3,6).box(SILVER,-2.6f,1,-3.2f,5.2f,1,2)
                    .box(AMBER_LAMP,-2.1f,3,-2.5f,4.2f,.8f,1);
            Shape rail = cab.child(null, STATIC, s*9.6f, 1, 1, -.18f, s*.23f);
            rail.box(NAVY,-2,-3,-8,4,5,18).box(BLUE,-1.6f,-4,-7,3.2f,3,16)
                    .box(AMBER_LAMP,-1,-2.7f,-8.4f,2,.9f,.7f);
            Shape collar=hull.child(null,STATIC,s*11,-33,-2,0,-s*.42f);
            collar.box(NAVY,-4.7f,-4,-3.3f,9.4f,8,5).box(BLUE,-4.6f,-4.5f,-3.6f,9.2f,3,5)
                    .box(SILVER,-3.8f,-4.6f,-3.75f,7.6f,.9f,2);
            Shape vane=hull.child(null,s < 0 ? RIGHT_VANE : LEFT_VANE,s*8,-28,5.5f,-.70f,s*.43f);
            vane.box(NAVY,-2.2f,-13,-1,4.4f,16,4).box(BLUE,-1.5f,-16,-.8f,3,11,2.5f)
                    .box(SILVER,-.7f,-17,.2f,1.4f,5,1.4f);
            Shape arm=hull.child(null,s<0?RIGHT_ARM:LEFT_ARM,s*15,-33,0,-.13f,-s*.12f);
            arm.box(BLACK,-3.1f,-2,-3.2f,6.2f,18,6.4f).box(BLUE,-3.8f,3,-3.7f,7.6f,6.8f,7.4f)
                    .box(STEEL,-3,10,-3.5f,6,4,7).box(NAVY,-4.2f,14,-5,8.4f,9,9)
                    .box(BLUE,-3.7f,14,-5.7f,7.4f,6.6f,3).box(GRAPHITE,-3.3f,22,-4,6.6f,3.5f,6.5f);
            Shape shield=arm.child(null,STATIC,0,-1,0,.06f,s*.36f);
            shield.box(NAVY,-5.4f,-3,-4.8f,10.8f,6,10).box(BLUE,-5.2f,-4.3f,-5,10.4f,3.2f,10.3f)
                    .box(SILVER,-4.4f,-4.5f,-5.1f,8.8f,.9f,3).box(GOLD,-2,-4.6f,-5.4f,2,3,2);
            shield.child(ARMOR).box(STEEL,-5.8f,-5.2f,-5.6f,11.6f,2,11.2f);
            if(s>0) weapons(arm.child(null,WEAPON,0,4,-.8f,0,0),NAVY,AMBER_LAMP);
            BestMechLegRig.COMBAT.addLeg(frame, s, 7.0f, 1.3f);
            hull.child(SUSTAINED_FIRE).box(GRAPHITE,s*5-2,-28,6,4,14,4).box(GOLD,s*5-1.5f,-27,9.5f,3,8,1);
        }
        hull.child(FIRE_CONTROL).box(GRAPHITE,8,-36,-1,4,5,5).box(RED_LAMP,8.7f,-35,-1.5f,2.6f,2.2f,1);
        hull.child(REINFORCED).box(STEEL,-5.5f,-19,-5.6f,11,3,2);
        rearGear(hull,0,-21,7,BLUE); wirelessReceiver(hull,-6,-30,5,BLUE);
        flightRig(hull, 7, -17, 7, NAVY, BLUE);
        return frame;
    }
}
