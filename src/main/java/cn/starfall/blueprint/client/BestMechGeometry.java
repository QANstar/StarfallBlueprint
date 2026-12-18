package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechRig.Socket;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

import static cn.starfall.blueprint.client.BestMechGeometry.Feature.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;
import static cn.starfall.blueprint.client.BestMechGeometry.Motion.*;

/** Authored in Minecraft model pixels, with forward at -Z and the floor at Y=24. */
final class BestMechGeometry {
    enum Material {
        BLACK(0x192028), GRAPHITE(0x313c43), STEEL(0x687b81), SILVER(0x9caeb3),
        RUBBER(0x252a2d), YELLOW(0xe8b32c), GOLD(0xa96d19), IVORY(0xe6dfc9),
        RED(0x88343c), RUST(0x592d38), NAVY(0x253b58), BLUE(0x44627e),
        GLASS(0x204650), TEAL(0x2c8286), GREEN(0x5a9b78),
        AMBER_LAMP(0xffbd59, true), CYAN_LAMP(0x72f6ff, true),
        MINT_LAMP(0xa1ffc4, true), RED_LAMP(0xff755d, true);

        final int color;
        final boolean lamp;

        Material(int rgb) { this(rgb, false); }
        Material(int rgb, boolean lamp) { this.color = 0xff000000 | rgb; this.lamp = lamp; }
    }

    enum Feature {
        EXTENSION, MOBILITY, ENDURANCE, FIRE_CONTROL, ARMOR, SUSTAINED_FIRE, ZHENYUAN, TIANPU, CHANGCHUAN,
        SERVO, FLIGHT, REINFORCED, GENERATOR, FUSION, WIRELESS, RADIATOR, DRIVE, REPAIR, FRIENDLY_REPAIR,
        MAINTENANCE_DRONE, HEALING_DRONE, ATTACK_DRONE, DEFENSE_DRONE,
        TOOL_EMPTY, DRILL, EXCAVATOR, HEAVY_DRILL, HEAVY_EXCAVATOR, ARMORED_DRILL,
        LASER, MELEE, MACHINE_GUN, SNIPER, EXPLOSIVE, RAILGUN
    }

    enum Motion {
        STATIC, FRAME, HULL, LEFT_HIP, RIGHT_HIP, LEFT_KNEE, RIGHT_KNEE, LEFT_ANKLE, RIGHT_ANKLE,
        LEFT_ARM, RIGHT_ARM, TOOL, WEAPON, CUTTER, FLASH, WHEEL, NOZZLE, EXHAUST, LEFT_VANE, RIGHT_VANE, HAND_SLIDE, WEAPON_SLIDE, PRESS_RAM, CHARGE_RAIL, RELAY_PORT, RELAY_STAR, RELAY_CORE,
        RAILGUN_PYLON, RAILGUN_TURRET, RAILGUN_FORE, RAILGUN_UPPER, RAILGUN_LOWER, RAILGUN_CORE, RAILGUN_FLASH, RAIL_COIL,
        MISSILE_PYLON, MISSILE_POD, MISSILE_DOOR_TOP, MISSILE_DOOR_BOTTOM, MISSILE_TUBES, MISSILE_LAMP,
        SNIPER_BARREL
    }

    static final class Shape {
        final PartPose pose;
        final Feature feature;
        final Motion motion;
        final float restPitch;
        final EnumMap<Material, CubeListBuilder> materials = new EnumMap<>(Material.class);
        final List<Plate> plates = new ArrayList<>();
        final List<Shape> children = new ArrayList<>();

        Shape(Feature feature, Motion motion, float x, float y, float z, float pitch, float roll) {
            this.feature = feature;
            this.motion = motion;
            this.restPitch = pitch;
            this.pose = PartPose.offsetAndRotation(x, y, z, pitch, 0, roll);
        }

        Shape child(Feature feature, Motion motion, float x, float y, float z, float pitch, float roll) {
            var shape = new Shape(feature, motion, x, y, z, pitch, roll);
            children.add(shape);
            return shape;
        }

        Shape child(Feature feature) { return child(feature, STATIC, 0, 0, 0, 0, 0); }

        Shape box(Material material, float x, float y, float z, float width, float height, float depth) {
            materials.computeIfAbsent(material, ignored -> CubeListBuilder.create()).texOffs(material.lamp ? 102 : 2, material == Material.STEEL || material == Material.SILVER ? 72 : 2)
                    .addBox(x, y, z, width, height, depth);
            return this;
        }

        void bake(PartDefinition root, String name) {
            var part = root.addOrReplaceChild(name, CubeListBuilder.create(), pose);
            materials.forEach((material, cubes) -> part.addOrReplaceChild(material.name(), cubes, PartPose.ZERO));
            for (int i = 0; i < children.size(); i++) children.get(i).bake(part, "shape_" + i);
        }
    }

    static Shape create(BestMechModel.Platform platform) {
        return switch (platform) {
            case ENGINEERING -> FoundryChassis.engineering();
            case COMBAT -> FoundryChassis.combat();
            case UNIVERSAL -> FoundryChassis.universal();
        };
    }

    static Shape joint(Shape parent, Feature feature, Motion motion, float x, float y, float z, float pitch) {
        return parent.child(feature, motion, x, y, z, pitch, 0);
    }

    /** An eight-sided transverse section. The front is flat in the middle, with swept cheeks. */
    record Section(float y, float halfWidth, float noseWidth, float front, float back, float bevel) {
        org.joml.Vector3f point(int i) {
            // Clockwise when viewed from above in model coordinates.
            float x = switch (i) {
                case 0, 5 -> -noseWidth;
                case 1, 4 -> noseWidth;
                case 2, 3 -> halfWidth;
                default -> -halfWidth;
            };
            float z = switch (i) {
                case 0, 1 -> front;
                case 2, 7 -> front + bevel;
                case 3, 6 -> back - bevel;
                default -> back;
            };
            return new org.joml.Vector3f(x, y, z).div(16);
        }
    }

    record Plate(Material material, org.joml.Vector3f[] corners, org.joml.Vector3f normal) {
        static Plate between(Material material, Section upper, Section lower, int index) {
            int next = (index + 1) % 8;
            var a = upper.point(index);
            var b = lower.point(index);
            var c = lower.point(next);
            var normal = b.sub(a, new org.joml.Vector3f()).cross(c.sub(a, new org.joml.Vector3f())).normalize();
            return new Plate(material, new org.joml.Vector3f[]{a, b, c, upper.point(next)}, normal);
        }
    }

    static void armorBand(Shape hull, Section top, Section bottom, Material face, Material cheek, Material flank) {
        for (int i = 0; i < 8; i++) {
            Material finish = i == 0 ? face : i == 1 || i == 7 ? cheek : flank;
            hull.plates.add(Plate.between(finish, top, bottom, i));
        }
    }

    static void closeSection(Shape shell, Section section, Material finish, boolean roof) {
        // Three coplanar quads cover the octagon without extending past its bevels.
        for (int i = 0; i < 3; i++) {
            var a = section.point(i);
            var b = section.point(i + 1);
            var c = section.point(6 - i);
            var d = section.point(7 - i);
            var corners = roof ? new org.joml.Vector3f[]{a, b, c, d} : new org.joml.Vector3f[]{d, c, b, a};
            shell.plates.add(new Plate(finish, corners, new org.joml.Vector3f(0, roof ? -1 : 1, 0)));
        }
    }

    static Shape torso(Shape hull, cn.starfall.blueprint.BestMechSize size) {
        return hull.child(null, STATIC, 0, size.cabinRoofY(), -cn.starfall.blueprint.BestMechSize.CABIN_FORWARD, 0, 0);
    }

    static void flightRig(Shape frame, float spacing, float y, float z, Material shell, Material trim) {
        for (int side : new int[]{-1, 1}) {
            var housing = frame.child(null, STATIC, side * spacing, y, z, -.14f, side * .12f);
            housing.box(GRAPHITE, -2.65f, -3, -1, 5.3f, 7, 5)
                    .box(shell, -2.4f, -3.3f, 1, 4.8f, 5.4f, 4.4f)
                    .box(trim, -2, -2, 5.2f, 4, 1, .6f);
            for (int i=0; i<3; i++) {
                housing.child(null,side<0 ? RIGHT_VANE : LEFT_VANE,0,-.55f+i*1.1f,5.32f,0,0)
                        .box(trim,-2,-.28f,0,4,.56f,1.4f);
            }
            var nozzle = housing.child(null, NOZZLE, 0, 3.85f, 1.75f, 0, 0);
            nozzle.box(STEEL, -2, 0, -2, 4, 1.8f, 4).box(BLACK, -1.5f, 1.7f, -1.5f, 3, .45f, 3);
            nozzle.child(FLIGHT, EXHAUST, 0, 2.15f, 0, 0, 0).box(CYAN_LAMP, -1.25f, 0, -1.25f, 2.5f, .65f, 2.5f)
                    .box(CYAN_LAMP, -.57f, .65f, -.57f, 1.14f, 4.4f, 1.14f);
            housing.child(SERVO).box(trim, -2.9f, -3.5f, 0, 5.8f, 1.2f, 5.6f);
        }
    }

    static void toolHeads(Shape arm) {
        var coupler = arm.child(TOOL_EMPTY);
        coupler.box(GRAPHITE, -2.9f, 10.8f, -6.3f, 5.8f, 5.5f, 4.5f)
                .box(GOLD, -3.1f, 12.1f, -6.55f, 6.2f, 3.8f, 1.2f)
                .box(STEEL, -1.95f, 13.05f, -8.65f, 3.9f, 2, 2.2f)
                .box(BLACK, -.72f, 13.1f, -8.8f, 1.44f, 1.88f, .35f);
        var drill = arm.child(DRILL);
        drill.box(GRAPHITE, -3.8f, 9.8f, -10.15f, 7.6f, 7.6f, 10)
                .box(GOLD, -4.15f, 10.25f, -9.55f, 8.3f, 6.6f, 2.05f);
        drillBit(drill, 0, 13.6f, -9.7f, 1);
        bucket(arm.child(EXCAVATOR), 5.2f, 8.5f, 4);
        var heavy = arm.child(HEAVY_DRILL);
        heavy.box(GRAPHITE, -5.1f, 9.15f, -10.5f, 10.2f, 9.5f, 9.4f)
                .box(YELLOW, -5.45f, 9.7f, -10.9f, 10.9f, 2.15f, 7.3f)
                .box(BLACK, -5.2f, 12, -11.8f, 10.4f, 5.3f, 2);
        for (int x : new int[]{-3, 0, 3}) drillBit(heavy, x, 14.6f, -10.8f, .67f);
        bucket(arm.child(HEAVY_EXCAVATOR), 7.1f, 11, 5);
        var armored = arm.child(ARMORED_DRILL);
        armored.box(NAVY, -6.05f, 8.25f, -12.45f, 12.1f, 10.5f, 13.2f)
                .box(IVORY, -6.5f, 8.1f, -10.7f, 13, 3.1f, 10.7f)
                .box(BLUE, -6.7f, 11, -11.7f, 2.45f, 6.6f, 10.3f)
                .box(BLUE, 4.25f, 11, -11.7f, 2.45f, 6.6f, 10.3f)
                .box(GOLD, -5.65f, 10.8f, -12.7f, 11.3f, 1.5f, 2.4f)
                .box(BLACK, -5.7f, 12.3f, -13.1f, 11.4f, 5.4f, 1.5f);
        drillBit(armored, 0, 14.55f, -12.6f, 1.16f);
        for (int side : new int[]{-1, 1}) {
            drillBit(armored, side * 3.95f, 14.7f, -11.9f, .54f);
            armored.box(AMBER_LAMP, side * 4.85f - .62f, 8.7f, -10.95f, 1.24f, 1, .55f);
        }
    }

    static void drillBit(Shape shape, float x, float y, float z, float size) {
        shape = shape.child(null, CUTTER, x, y, z, 0, 0);
        x = y = z = 0;
        for (int step = 0; step < 4; step++) {
            float width = (4.2f - step * .91f) * size;
            float length = (step == 0 ? 2.8f : 2.4f) * size;
            shape.box(step % 2 == 0 ? STEEL : SILVER, x - width / 2, y - width / 2,
                    z - (2.15f * step * size) - length, width, width, length + .2f);
        }
    }

    static void bucket(Shape scoop, float halfWidth, float depth, int teeth) {
        float front = -6 - depth;
        scoop.box(STEEL, -3.2f, 10.45f, -7.6f, 6.4f, 6.2f, 5.9f)
                .box(GRAPHITE, -halfWidth, 13.1f, -8, 2 * halfWidth, 7.2f, 2.2f)
                .box(STEEL, -halfWidth-.12f, 19.2f, front, 2 * halfWidth+.24f, 1.7f, depth + .6f)
                .box(GRAPHITE, -halfWidth, 14.9f, front + .35f, 1.4f, 4.3f, depth - 2.35f)
                .box(GRAPHITE, halfWidth - 1.4f, 14.9f, front + .35f, 1.4f, 4.3f, depth - 2.35f)
                .box(GOLD, -halfWidth+.15f, 13.55f, -8.35f, 2 * halfWidth-.3f, 1.2f, 1.05f);
        for (int i = 0; i < teeth; i++) {
            float x = -halfWidth + (i + .5f) * 2 * halfWidth / teeth;
            scoop.box(SILVER, x - .75f, 19.3f, front - 2.05f, 1.5f, 1.4f, 2.2f);
        }
    }

    // Stylized, interchangeable in-game forearm silhouettes (compact mounts flush with the wrist).
    static void weapons(Shape arm, Material panel, Material light) {
        // Redesigned Laser: sleek flush emitter cuff & recessed focus crystal (no protruding block on the hand).
        var laser = arm.child(LASER);
        laser.box(GRAPHITE, -2.6f, 11.2f, -3.2f, 5.2f, 4.6f, 4.8f)
                .box(panel, -3.1f, 11.8f, -2.6f, 1.0f, 3.4f, 4.0f)
                .box(panel, 2.1f, 11.8f, -2.6f, 1.0f, 3.4f, 4.0f)
                .box(STEEL, -1.9f, 11.9f, -4.1f, 3.8f, 3.2f, 1.2f)
                .box(CYAN_LAMP, -1.1f, 12.6f, -4.4f, 2.2f, 1.8f, .5f);
        muzzle(laser, Socket.LASER, CYAN_LAMP, .85f);
        // Redesigned Melee: full-scale forearm high-frequency thermal greatsword (~2.45 blocks long).
        var melee = arm.child(MELEE);
        melee.box(GRAPHITE, -2.4f, 11.0f, -4.2f, 4.8f, 5.2f, 6.0f)
                .box(panel, -2.9f, 11.5f, -3.6f, 1.0f, 4.2f, 4.6f)
                .box(panel, 1.9f, 11.5f, -3.6f, 1.0f, 4.2f, 4.6f)
                .box(STEEL, -1.6f, 11.8f, 1.6f, 3.2f, 3.6f, 1.9f)
                .box(CYAN_LAMP, -2.55f, 12.9f, -2.8f, 5.1f, 1.4f, 2.4f)
                // Swept mecha crossguard
                .box(STEEL, -2.2f, 9.6f, -6.8f, 4.4f, 8.0f, 2.8f)
                .box(panel, -1.7f, 7.4f, -7.8f, 3.4f, 2.8f, 3.2f)
                .box(GOLD, -1.35f, 7.0f, -8.4f, 2.7f, .9f, 2.8f)
                .box(panel, -1.7f, 17.0f, -8.2f, 3.4f, 3.2f, 3.6f)
                .box(GOLD, -1.35f, 19.8f, -8.8f, 2.7f, .9f, 3.0f)
                // Reinforced dark spine & thermal ribs
                .box(GRAPHITE, -.9f, 10.0f, -18.0f, 1.8f, 2.2f, 11.2f)
                .box(STEEL, -.7f, 10.5f, -28.0f, 1.4f, 1.7f, 10.0f)
                .box(GOLD, -1.05f, 10.2f, -10.5f, 2.1f, 1.4f, 1.6f)
                .box(GOLD, -1.05f, 10.2f, -14.5f, 2.1f, 1.4f, 1.6f)
                .box(GOLD, -1.05f, 10.2f, -18.5f, 2.1f, 1.4f, 1.6f)
                // Thin tapered alloy blade body
                .box(SILVER, -.52f, 11.8f, -24.5f, 1.04f, 4.4f, 17.7f)
                .box(SILVER, -.42f, 11.4f, -30.5f, .84f, 3.8f, 6.0f)
                .box(SILVER, -.32f, 11.6f, -33.5f, .64f, 2.4f, 3.0f)
                // Inlaid energy fuller + full-length plasma cutting edge & tapered tip
                .box(CYAN_LAMP, -.62f, 12.4f, -26.5f, 1.24f, .8f, 19.1f)
                .box(CYAN_LAMP, -.26f, 16.0f, -25.5f, .52f, 1.3f, 18.7f)
                .box(CYAN_LAMP, -.24f, 14.9f, -30.8f, .48f, 1.5f, 5.8f)
                .box(CYAN_LAMP, -.20f, 13.5f, -33.8f, .40f, 1.6f, 3.4f)
                .box(MINT_LAMP, -.16f, 12.1f, -36.0f, .32f, 1.6f, 2.6f);
        var repeat = arm.child(MACHINE_GUN);
        muzzle(repeat, Socket.REPEATER, AMBER_LAMP, .75f);
        repeat.box(GRAPHITE, -3.1f, 10.9f, -5.8f, 6.2f, 6.2f, 6.4f)
                .box(panel, -3.35f, 10.7f, -6.0f, 6.7f, 1.9f, 6.0f)
                .box(BLACK, -2.4f, 12.1f, -10.8f, 4.8f, 3.4f, 1.8f);
        for (int x : new int[]{-1, 0, 1}) repeat.box(STEEL, x * 1.4f - .48f, 12.9f, -11.4f, .96f, 1.7f, 6.0f);
        // Redesigned Sniper: full-scale anti-materiel electromagnetic long rifle (~4.7 blocks total, reach 38.9 px).
        var focus = arm.child(SNIPER);
        muzzle(focus, Socket.LONG, AMBER_LAMP, 1.55f);
        // Heavy receiver, counterweight stock & side armor shrouds
        focus.box(GRAPHITE, -2.5f, 10.6f, -11.5f, 5.0f, 5.8f, 16.5f)
                .box(GRAPHITE, -2.0f, 11.4f, 4.2f, 4.0f, 4.4f, 3.8f)
                .box(STEEL, -2.3f, 10.8f, 7.6f, 4.6f, 5.6f, 1.2f)
                .box(GOLD, -2.8f, 12.2f, 5.2f, 5.6f, 1.2f, 1.4f)
                .box(panel, -2.75f, 10.0f, -12.5f, 5.5f, 1.8f, 14.8f)
                .box(panel, -3.1f, 11.4f, -10.5f, 1.0f, 4.0f, 12.5f)
                .box(panel, 2.1f, 11.4f, -10.5f, 1.0f, 4.0f, 12.5f)
                .box(light, -3.2f, 12.5f, -8.5f, .35f, .75f, 5.8f)
                .box(light, 2.85f, 12.5f, -8.5f, .35f, .75f, 5.8f)
                .box(STEEL, 2.6f, 11.9f, -1.5f, 1.3f, 1.1f, 1.8f);
        for (float rz : new float[]{-2.0f, -6.5f, -10.5f}) {
            focus.box(GOLD, -2.9f, 9.8f, rz, 5.8f, 1.0f, 1.1f);
        }
        // Oversized anti-materiel box magazine & under-receiver stabilizer frame
        focus.box(GRAPHITE, -1.65f, 16.2f, -6.8f, 3.3f, 4.6f, 5.2f)
                .box(STEEL, -1.85f, 20.4f, -7.1f, 3.7f, 1.0f, 5.8f)
                .box(GOLD, -1.75f, 17.8f, -6.9f, 3.5f, .7f, 2.2f)
                .box(GRAPHITE, -1.3f, 16.2f, -13.5f, 2.6f, 2.0f, 7.2f);
        // Elevated long-range dual-optic scope & side ballistic rangefinder
        focus.box(BLACK, -1.1f, 9.3f, -13.5f, 2.2f, .8f, 13.0f)
                .box(STEEL, -1.2f, 7.6f, -9.8f, 2.4f, 1.8f, 1.4f)
                .box(STEEL, -1.2f, 7.6f, -4.0f, 2.4f, 1.8f, 1.4f)
                .box(GRAPHITE, -1.05f, 6.8f, -11.5f, 2.1f, 2.1f, 9.2f)
                .box(BLACK, -1.55f, 6.2f, -15.2f, 3.1f, 3.1f, 4.2f)
                .box(panel, -1.65f, 5.9f, -16.8f, 3.3f, .8f, 3.2f)
                .box(GRAPHITE, -1.25f, 6.6f, -2.6f, 2.5f, 2.5f, 2.0f)
                .box(light, -1.1f, 6.65f, -15.45f, 2.2f, 2.2f, .35f)
                .box(STEEL, -2.45f, 7.2f, -12.8f, 1.2f, 1.2f, 3.4f)
                .box(CYAN_LAMP, -2.2f, 7.45f, -13.05f, .7f, .7f, .3f);
        // Ventilated forend shroud, cooling ribs & folded twin bipod legs
        focus.box(panel, -2.1f, 10.8f, -22.5f, 4.2f, 2.0f, 11.2f)
                .box(GRAPHITE, -1.6f, 14.8f, -23.5f, 3.2f, 1.8f, 12.2f);
        for (float fz : new float[]{-14.0f, -17.0f, -20.0f, -23.0f}) {
            focus.box(STEEL, -2.25f, 10.6f, fz, 4.5f, 6.1f, .85f)
                    .box(GOLD, -2.35f, 12.5f, fz + .1f, 4.7f, 1.6f, .65f);
        }
        for (int side : new int[]{-1, 1}) {
            focus.box(STEEL, side * 2.05f - .45f, 15.6f, -22.6f, .9f, 1.0f, 9.2f)
                    .box(SILVER, side * 2.05f - .6f, 15.3f, -13.6f, 1.2f, 1.6f, 1.3f);
        }
        // Telescoping free-floating fluted barrel, accelerator rails & dual-baffle muzzle brake
        var sniperBarrel = focus.child(null, SNIPER_BARREL, 0, 0, 0, 0, 0);
        sniperBarrel.box(STEEL, -1.15f, 12.15f, -34.5f, 2.3f, 2.3f, 22.5f)
                .box(SILVER, -.55f, 11.55f, -33.2f, 1.1f, .65f, 19.5f)
                .box(SILVER, -.55f, 14.4f, -33.2f, 1.1f, .65f, 19.5f)
                .box(light, -1.28f, 12.95f, -31.8f, 2.56f, .6f, 17.5f)
                .box(GRAPHITE, -1.6f, 11.7f, -29.2f, 3.2f, 3.2f, 2.4f)
                .box(GOLD, -1.7f, 12.4f, -28.6f, 3.4f, 1.8f, 1.2f)
                // Heavy dual-baffle anti-materiel muzzle brake
                .box(BLACK, -1.6f, 11.6f, -34.8f, 3.2f, 3.4f, 1.6f)
                .box(BLACK, -2.35f, 11.35f, -38.6f, 4.7f, .9f, 4.2f)
                .box(BLACK, -2.35f, 14.35f, -38.6f, 4.7f, .9f, 4.2f)
                .box(BLACK, -2.5f, 11.2f, -35.6f, 5.0f, 4.2f, .75f)
                .box(BLACK, -2.5f, 11.2f, -37.0f, 5.0f, 4.2f, .75f)
                .box(BLACK, -2.5f, 11.2f, -38.4f, 5.0f, 4.2f, .75f)
                .box(BLACK, -.95f, 12.35f, -38.9f, 1.9f, 1.9f, .5f);
    }

    private static void muzzle(Shape host, Socket socket, Material light, float radius) {
        Shape flare = host.child(null, FLASH, 0, socket.y, -socket.reach, 0, 0);
        float length = socket == Socket.LONG ? 11 : socket == Socket.LASER ? 9 : socket == Socket.POD ? 3 : 6;
        flare.box(light,-radius,-radius,-length,2*radius,2*radius,length)
                .box(MINT_LAMP,-radius*.4f,-radius*.4f,-length-2,.8f*radius,.8f*radius,2.1f);
        for (int sign : new int[]{-1,1}) {
            flare.box(light,sign*1.55f*radius-.7f,-.28f,-2.5f,1.4f,.56f,1.8f)
                    .box(light,-.28f,sign*1.55f*radius-.7f,-2.5f,.56f,1.4f,1.8f);
        }
    }

    static void wirelessReceiver(Shape frame, float x, float y, float z, Material shell) {
        frame.child(WIRELESS).box(GRAPHITE, x - 2, y, z - 1.5f, 4, 3.4f, 3)
                .box(shell, x - 2.35f, y - .75f, z - 1.85f, 4.7f, 1.75f, 3.7f)
                .box(CYAN_LAMP, x - 1.15f, y + 1, z - 1.87f, 2.3f, .9f, .48f)
                .box(CYAN_LAMP, x - 1.15f, y + 1, z + 1.4f, 2.3f, .9f, .48f)
                .box(STEEL, x + 1.15f, y - 3.35f, z, .75f, 2.85f, .75f)
                .box(TEAL, x + .8f, y - 3.75f, z - .3f, 1.45f, .65f, 1.25f);
    }

    static void rearGear(Shape frame, float x, float y, float z, Material shell) {
        frame.child(GENERATOR).box(GRAPHITE, x - 3.5f, y - 3, z - 2, 7, 9, 6)
                .box(GOLD, x - 3.75f, y - 4.2f, z - 2.12f, 7.5f, 2.2f, 6.24f)
                .box(BLACK, x - 3.1f, y - 9, z, 2, 9, 2)
                .box(BLACK, x + 1.1f, y - 7, z, 2, 7, 2)
                .box(RED_LAMP, x - 2, y + 1.25f, z + 3.8f, 4, 1.3f, .55f);
        frame.child(FUSION).box(NAVY, x - 4.6f, y - 4, z - 1, 9.2f, 11, 6)
                .box(IVORY, x - 4.8f, y - 5, z + .1f, 9.6f, 2, 5)
                .box(TEAL, x - 2.6f, y - 2, z + 4.65f, 5.2f, 7.1f, .75f)
                .box(CYAN_LAMP, x - 1.5f, y - 1, z + 5.25f, 3, 5, .5f);
        var cooler = frame.child(RADIATOR);
        cooler.box(GRAPHITE, x - 9.6f, y + .2f, z - .5f, 5.1f, 8, 4.1f)
                .box(TEAL, x - 9.4f, y + 1, z + 3.3f, 4.5f, 6, .7f);
        for (int fin = 0; fin < 4; fin++) cooler.box(STEEL, x - 9.8f, y + 1 + fin * 1.6f, z + 3.5f, 5.4f, .65f, 1.3f);
        frame.child(DRIVE).box(GRAPHITE, x + 4.6f, y + 1.6f, z - 1.5f, 5.2f, 6.2f, 6.1f)
                .box(shell, x + 4.4f, y + 1.3f, z - 1.45f, 5.6f, 2, 6.3f)
                .box(AMBER_LAMP, x + 6.1f, y + 4.8f, z + 4.5f, 2.25f, 1.25f, .6f);
        supportBox(frame.child(REPAIR), x - 5.3f, y, z, GOLD, AMBER_LAMP, false);
        supportBox(frame.child(FRIENDLY_REPAIR), x - 5.3f, y, z, GREEN, MINT_LAMP, false);
        supportBox(frame.child(MAINTENANCE_DRONE), x - 5.3f, y, z, TEAL, CYAN_LAMP, true);
        supportBox(frame.child(HEALING_DRONE), x - 5.3f, y, z, IVORY, MINT_LAMP, true);
        supportBox(frame.child(ATTACK_DRONE), x + 6.5f, y - 2.5f, z, RED, AMBER_LAMP, true);
        supportBox(frame.child(DEFENSE_DRONE), x + 6.5f, y - 2.5f, z, BLUE, CYAN_LAMP, true);
    }

    static void supportBox(Shape module, float x, float y, float z, Material shell, Material light, boolean dock) {
        module.box(GRAPHITE, x - 2.4f, y, z, 4.8f, 5.2f, 4.2f)
                .box(shell, x - 2.45f, y + .35f, z + 3.5f, 4.9f, 4.8f, 1.1f)
                .box(light, x - 1.35f, y + 2.2f, z + 4.5f, 2.7f, .9f, .45f);
        if (dock) {
            module.box(shell, x - 3.25f, y - .5f, z + 1.8f, 6.5f, 1.5f, 4.4f)
                    .box(BLACK, x - 2.9f, y + .1f, z + 5.3f, 5.8f, 2.6f, 1.15f);
        } else {
            module.box(light, x - .45f, y + 1.35f, z + 4.5f, .9f, 2.6f, .45f);
        }
    }

    private BestMechGeometry() {}
}
