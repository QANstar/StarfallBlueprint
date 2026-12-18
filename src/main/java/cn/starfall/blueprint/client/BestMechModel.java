package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechRig;

import cn.starfall.blueprint.BestMechArms;
import cn.starfall.blueprint.BestMechBodies;
import cn.starfall.blueprint.BestMechCombatSystems;
import cn.starfall.blueprint.BestMechCores;
import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestMechLegs;
import cn.starfall.blueprint.BestMechModules;
import cn.starfall.blueprint.BestMechProgression;
import cn.starfall.blueprint.BestMechSupport;
import cn.starfall.blueprint.StarfallBlueprint;
import cn.starfall.blueprint.client.BestMechGeometry.Feature;
import cn.starfall.blueprint.client.BestMechGeometry.Material;
import cn.starfall.blueprint.client.BestMechGeometry.Shape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/** Three chassis on the same renderer, driven by tracked platform, upgrade and equipment state. */
public final class BestMechModel extends EntityModel<BestMechEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(StarfallBlueprint.ID, "best_engineering_mech"), "main");
    static final ResourceLocation PALETTE_TEXTURE = StarfallBlueprint.id("textures/entity/best_mech_surface.png");

    public enum Platform {
        ENGINEERING(BestMechProgression.ENGINEERING), COMBAT(BestMechProgression.COMBAT), UNIVERSAL(BestMechProgression.UNIVERSAL);

        final String key;

        Platform(String key) { this.key = key; }

        static Platform fromKey(String key) {
            return switch (key) {
                case BestMechProgression.COMBAT -> COMBAT;
                case BestMechProgression.UNIVERSAL -> UNIVERSAL;
                default -> ENGINEERING;
            };
        }
    }

    private static final EnumMap<Platform, Shape> PLANS = new EnumMap<>(Platform.class);
    static {
        for (Platform platform : Platform.values()) PLANS.put(platform, BestMechGeometry.create(platform));
    }

    private final EnumMap<Platform, BakedShape> chassis = new EnumMap<>(Platform.class);
    private final EnumSet<Feature> active = EnumSet.noneOf(Feature.class);
    private Platform platform;
    private final WeakHashMap<BestMechEntity, MotionState> motion = new WeakHashMap<>();
    private LegPose left = LegPose.NEUTRAL, right = LegPose.NEUTRAL;
    private static final float STANCE_FRACTION = .67f;
    private float bodyDrop, lean, bank, flight, forward, side, toolStroke, handStroke, recoil, railRecoil, railCharge, exhaust, vents;
    private float flightYaw, flightPitch, cutterAngle, wheelAngle, flash, railFlash, aimPitch, animAge;
    private boolean powered;
    private float relayDeployment, relayAngle, handExtension, weaponExtension, railDeploy;

    public BestMechModel(ModelPart root) {
        PLANS.forEach((platform, shape) -> chassis.put(platform, new BakedShape(shape, root.getChild(platform.key))));
        posePreview(Platform.ENGINEERING, 0);
    }

    public static LayerDefinition createLayer() {
        var mesh = new MeshDefinition();
        PLANS.forEach((platform, shape) -> shape.bake(mesh.getRoot(), platform.key));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(BestMechEntity entity, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        Platform type = Platform.fromKey(entity.platformType());
        MotionState state = motion.computeIfAbsent(entity, unused -> new MotionState(entity, age));
        float delta = Mth.clamp(age - state.age, 0, 3);
        float smoothing = 1 - (float) Math.pow(.52, delta);
        state.age = age;
        if (state.grounded != entity.onGround() && entity.onGround()) state.landed = age;
        state.grounded = entity.onGround();
        int drill = entity.drillCooldown(), weapon = entity.shotSequence(), swing = entity.handSwingSynced();
        if (drill > state.drill) state.worked = age;
        // Keep the old module on its carriage until it reaches the parked position.
        String selected = entity.visualWeaponKey(), tool = entity.workArmKey();
        boolean railSelected = entity.railgunOut();
        boolean wristWeaponOut = entity.weaponOut() && !railSelected;
        boolean fired = weapon != state.weapon && entity.weaponOut();
        if (!wristWeaponOut || !selected.equals(state.key)) state.fired = -1000;
        if (fired) {
            if (railSelected) {
                state.railFired = age;
                state.railSlide = 1;
            } else {
                state.fired = age;
                state.weaponSlide = 1;
                state.key = selected;
            }
        }
        if (entity.laserBeaming()) {
            state.weaponSlide = 1;
            state.key = selected;
        }
        boolean sameTool = tool.equals(state.tool), sameWeapon = selected.equals(state.key);
        state.extension = Mth.approach(state.extension, entity.armOut() && sameTool ? 1 : 0, delta / (sameTool ? 7f : 3f));
        state.weaponSlide = Mth.approach(state.weaponSlide, wristWeaponOut && sameWeapon ? 1 : 0, delta / (sameWeapon ? 5f : 3f));
        state.railSlide = Mth.approach(state.railSlide, railSelected ? 1 : 0, delta / 6f);
        if (state.extension == 0) state.tool = tool;
        if (state.weaponSlide == 0) state.key = selected;
        configure(type, entity.upgradeMask(), state.tool, entity.legsKey(), entity.bodyKey(), entity.coreKey(),
                entity.moduleKey(), state.key, entity.visualDroneKey(), entity.visualWirelessInstalled());
        if (swing != state.handSwing) state.swung = age;
        state.drill = drill;
        state.weapon = weapon;
        state.handSwing = swing;
        float angle = entity.getYRot() * Mth.DEG_TO_RAD;
        double dx = entity.getX() - entity.xo, dz = entity.getZ() - entity.zo;
        state.forward = Mth.lerp(smoothing, state.forward, Mth.clamp((float) (dz * Mth.cos(angle) - dx * Mth.sin(angle)) * 2.5f, -1, 1));
        state.side = Mth.lerp(smoothing, state.side, Mth.clamp((float) (dx * Mth.cos(angle) + dz * Mth.sin(angle)) * 2.5f, -1, 1));
        boolean flying = entity.flying();
        float partialTick = Mth.clamp(age - entity.tickCount, 0, 1);
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        double horizontalSpeed = Math.hypot(dx, dz);
        if (!flying) {
            state.travelYaw = state.flight < .01f ? bodyYaw : Mth.rotLerp(smoothing, state.travelYaw, bodyYaw);
        } else if (horizontalSpeed > .035 && horizontalSpeed < 2.5) {
            state.travelYaw = Mth.rotLerp(smoothing, state.travelYaw, heading(dx, dz));
        }
        float targetPitch = flying && horizontalSpeed < 2.5
                ? leanFromVelocity(horizontalSpeed, entity.getY() - entity.yo) : 0;
        state.flightPitch = Mth.lerp(smoothing, state.flightPitch, targetPitch);
        state.flight = Mth.lerp(smoothing, state.flight, flying ? 1 : 0);
        state.air = Mth.lerp(smoothing, state.air, entity.onGround() || entity.isInWater() ? 0 : 1);
        state.vents = Mth.lerp(smoothing, state.vents, entity.thermalLocked() ? 1 : state.flight * .72f);
        float landing = pulse(age - state.landed, 1.6f, 8) * 2.35f;
        if (state.walkTick != entity.tickCount) {
            state.walkTick = entity.tickCount;
            state.previousPhase = state.phase;
            state.previousPace = state.walkPace;
            float speed = entity.onGround() && horizontalSpeed < 1.8 ? (float)horizontalSpeed : 0;
            state.walkPace = Mth.lerp(.32f, state.walkPace, Mth.clamp(speed * 3, 0, 1));
            state.phase += Math.min(.055f, speed * 8 * STANCE_FRACTION / (2 * legRig(type).stride));
            if (state.previousPhase >= 1) { state.previousPhase--; state.phase--; }
        }
        float pace = Mth.lerp(partialTick, state.previousPace, state.walkPace);
        float speedAlongHeading = (float) Math.min(1, horizontalSpeed / .72);
        handStroke = pulse(age - state.swung, 2.0f, 7.5f);
        applyMotion(Mth.lerp(partialTick, state.previousPhase, state.phase) % 1, pace, state.flight, state.air,
                Mth.lerp(state.flight, state.forward, speedAlongHeading), state.side * (1 - state.flight), landing,
                Math.max(0, 1 - (age - state.worked) / 11), pulse(age - state.fired, .85f, active.contains(Feature.MACHINE_GUN) ? 3.8f : 6),
                state.vents, age);
        flightYaw = Mth.wrapDegrees(state.travelYaw - bodyYaw);
        flightPitch = state.flightPitch * Mth.DEG_TO_RAD;
        if (flying || state.flight > .22f) active.add(Feature.FLIGHT);
        float viewPitch = entity.getControllingPassenger() instanceof net.minecraft.world.entity.LivingEntity pilot
                ? pilot.getViewXRot(partialTick) : pitch;
        aimPitch = viewPitch * Mth.DEG_TO_RAD;
        state.relay = Mth.lerp(smoothing * .45f, state.relay, entity.changchuanSynced() && !entity.isolated() && entity.energy() > 0 ? 1 : 0);
        weaponExtension = ease(state.weaponSlide);
        handExtension = ease(state.extension);
        railDeploy = ease(state.railSlide);
        int rawCharge = entity.railgunChargeSynced();
        railCharge = (rawCharge > 100 ? rawCharge - 100 : rawCharge) / 100f;
        animAge = age;
        railRecoil = pulse(age - state.railFired, 1.2f, 18f);
        railFlash = Math.max(0, 1 - (age - state.railFired) / 5.5f);
        flash = entity.laserBeaming()
                ? 0.68f + 0.06f * Mth.sin(age * 1.1f)
                : Math.max(0, 1 - (age - state.fired) / (active.contains(Feature.LASER) ? 2.1f : 1.55f));
        state.relayPhase += delta * state.relay * .11f;
        relayDeployment = state.relay;
        relayAngle = state.relayPhase;
        powered = !entity.isolated() && entity.energy() > 0;
    }

    /** Standalone rendering uses the same rig as the entity, including its default equipment. */
    public void posePreview(Platform type, int upgrades) {
        posePreview(type, upgrades, "", "", "", "", "", "", "");
    }

    /** Optional installed-item keys use the same resolution rules as live tracked equipment. */
    public void posePreview(Platform type, int upgrades, String arm, String legs, String body, String core,
                            String utility, String weapon, String drone) {
        posePreview(type, upgrades, arm, legs, body, core, utility, weapon, drone, false);
    }

    public void posePreview(Platform type, int upgrades, String arm, String legs, String body, String core,
                            String utility, String weapon, String drone, boolean wireless) {
        int mask = BestMechProgression.sanitize(type.key, upgrades);
        String effectiveArm = arm.isEmpty() ? defaultArm(type, mask) : arm;
        configure(type, mask, effectiveArm, legs, body, core, utility, weapon, drone, wireless);
        applyMotion(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        handStroke = railRecoil = railFlash = railCharge = 0;
        flightYaw = flightPitch = aimPitch = relayDeployment = relayAngle = handExtension = weaponExtension = railDeploy = 0;
        powered = true;
    }

    private static float ease(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // Cubic attack and release keep displacement and velocity continuous at each boundary.
    static float pulse(float elapsed, float peak, float duration) {
        float t = Mth.clamp(elapsed < peak ? elapsed / peak : (duration - elapsed) / (duration - peak), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Uses the live posture solver for reproducible walk and flight views. */
    void poseActionPreview(float elapsed) {
        handExtension = weaponExtension = 1;
        applyMotion(0,0,0,0,0,0,platform == Platform.UNIVERSAL ? pulse(elapsed,1.6f,8)*2.35f : 0,
                platform == Platform.ENGINEERING ? Math.max(0,1-elapsed/11) : 0, platform == Platform.COMBAT ? pulse(elapsed,.85f,6) : 0,.85f,7);
    }

    void poseFinalPreview(int slot, float time) {
        handExtension = weaponExtension = slot == 0 || slot == 1 ? 1 : 0;
        float cycle = time % 18;
        applyMotion(0,0,0,0,0,0,0, slot == 0 ? Math.max(0,1-cycle/11) : 0,
                slot == 1 ? pulse(cycle,.85f,6) : 0,0,time);
        relayDeployment = slot == 2 ? pulse(cycle,8,18) : 0;
        relayAngle = time * .11f;
    }

    void poseWalkPreview(float phase) {
        applyMotion(phase, .95f, 0, 0, .85f, .06f, 0, 0, 0, 0, phase * 12);
    }

    void poseFlightPreview(double x, double y, double z, float age) {
        double horizontal = Math.hypot(x, z);
        flightYaw = horizontal > .035 ? heading(x, z) : 0;
        flightPitch = leanFromVelocity(horizontal, y) * Mth.DEG_TO_RAD;
        applyMotion(0, 0, 1, 1, (float) Math.min(1, horizontal / .72), 0, 0, 0, 0, .72f, age);
        active.add(Feature.FLIGHT);
    }

    static float heading(double x, double z) {
        return (float) Math.toDegrees(Math.atan2(-x, z));
    }

    static float leanFromVelocity(double horizontal, double vertical) {
        float speed = Mth.clamp((float) (horizontal - .035) / .685f, 0, 1);
        float blend = speed * speed * (3 - 2 * speed);
        // A stationary or vertically lifting mech stays upright. At cruise, align with the flight path.
        return blend * (float) Math.min(105, Math.toDegrees(Math.atan2(horizontal, vertical)));
    }

    private static BestMechLegRig legRig(Platform type) {
        return switch (type) {
            case ENGINEERING -> BestMechLegRig.ENGINEERING;
            case COMBAT -> BestMechLegRig.COMBAT;
            case UNIVERSAL -> BestMechLegRig.UNIVERSAL;
        };
    }

    private void applyMotion(float phase, float pace, float flightBlend, float air, float direction, float lateral,
                             float landing, float work, float shot, float ventBlend, float age) {
        BestMechLegRig rig = legRig(platform);
        flight = flightBlend;
        forward = direction;
        side = lateral;
        vents = ventBlend;
        recoil = shot * shot * (active.contains(Feature.MACHINE_GUN) ? .55f : active.contains(Feature.LASER) ? .28f : 1);
        flash = Mth.clamp((shot-.48f)*2,0,1);
        cutterAngle = (1-work)*Mth.TWO_PI*3;
        wheelAngle = phase*Mth.TWO_PI*2*(direction<0?-1:1);
        toolStroke = Mth.sin(work * Mth.PI) + .18f * work * Mth.sin(work * 5 * Mth.PI);
        float groundPace = pace * (1 - air);
        float weight = Mth.cos(phase * Mth.TWO_PI * 2);
        bodyDrop = groundPace * (.92f - .78f * weight) + landing * (1 - air) + recoil * 1.25f + toolStroke * .8f;
        lean = direction * .085f * (1 - flight) + landing * .031f - recoil * .105f + toolStroke * .085f;
        bank = groundPace * Mth.sin(phase * Mth.TWO_PI) * .043f - lateral * (.06f + .16f * flight);
        exhaust = .65f + flight * .4f + .40f * Math.abs(direction) + .13f * Mth.sin(age * 1.7f);
        left = step(rig, phase, groundPace, air, 1);
        right = step(rig, phase + .5f, groundPace, air, -1);
    }

    private LegPose step(BestMechLegRig rig, float phase, float pace, float air, int sideSign) {
        float cycle = phase - Mth.floor(phase);
        float travel = Math.abs(forward) < .18f && Math.abs(side) > .15f ? .5f : forward < -.18f ? -1 : 1;
        float contact = STANCE_FRACTION;
        float swing = Mth.clamp((cycle - contact) / (1 - contact), 0, 1);
        float longitudinal = cycle < contact ? Mth.lerp(cycle / contact, -1, 1) : Mth.lerp(swing * swing * (3 - 2 * swing), 1, -1);
        float arc = Mth.sin(swing * Mth.PI);
        float lift = arc * arc * rig.lift * pace;
        float z = longitudinal * rig.stride * pace * travel;
        float height = rig.reach() - bodyDrop - lift;
        float airTuck = 1.25f + flight * (2.8f + sideSign * .65f);
        height = Mth.lerp(air, height, rig.reach() - airTuck);
        z = Mth.lerp(air, z, flight * (3.6f + forward * 4f + sideSign * 1.45f));
        float reachSq = z * z + height * height;
        float bend = (float) Math.acos(Mth.clamp((reachSq - rig.upper * rig.upper - rig.lower * rig.lower)
                / (2 * rig.upper * rig.lower), -1, 1));
        float hip = (float) (Math.atan2(z, height) - Math.atan2(rig.lower * Mth.sin(bend), rig.upper + rig.lower * Mth.cos(bend)));
        float footPitch = .29f * Mth.sin(swing * Mth.TWO_PI) * pace + air * (.14f + flight * .12f);
        return new LegPose(hip, bend, footPitch - hip - bend);
    }

    private record LegPose(float hip, float knee, float ankle) {
        static final LegPose NEUTRAL = new LegPose(0, 0, 0);
    }

    private static final class MotionState {
        float age, phase, forward, side, flight, air, vents, travelYaw, flightPitch, relay, relayPhase, extension, weaponSlide, railSlide;
        String key, tool;
        int walkTick = -1;
        float previousPhase, previousPace, walkPace;
        float landed = -1000, worked = -1000, fired = -1000, railFired = -1000, swung = -1000;
        int drill, weapon, handSwing;
        boolean grounded;

        MotionState(BestMechEntity entity, float age) {
            this.age = age;
            travelYaw = entity.yBodyRot;
            grounded = entity.onGround();
            flight = entity.flying() ? 1 : 0;
            air = grounded || entity.isInWater() ? 0 : 1;
            drill = entity.drillCooldown();
            weapon = entity.shotSequence();
            key = entity.visualWeaponKey();
            tool = entity.workArmKey();
            extension = entity.armOut() ? 1 : 0;
            weaponSlide = entity.weaponOut() && !entity.railgunOut() ? 1 : 0;
            railSlide = entity.railgunOut() ? 1 : 0;
            handSwing = entity.handSwingSynced();
        }
    }

    private static String defaultArm(Platform platform, int mask) {
        if ((mask & (BestMechProgression.ENGINEERING_EXTENSION | BestMechProgression.ZHENYUAN)) != 0) {
            return BestMechArms.HEAVY_DRILL;
        }
        return platform == Platform.UNIVERSAL ? BestMechArms.DRILL : "";
    }

    private void configure(Platform type, int upgrades, String workArm, String legs, String body, String core,
                           String utility, String weapon, String drone, boolean wireless) {
        platform = type;
        active.clear();
        if (wireless) active.add(Feature.WIRELESS);
        int mask = BestMechProgression.sanitize(type.key, upgrades);
        addUpgrade(mask, BestMechProgression.ENGINEERING_EXTENSION, Feature.EXTENSION);
        addUpgrade(mask, BestMechProgression.MOBILITY, Feature.MOBILITY);
        addUpgrade(mask, BestMechProgression.ENDURANCE, Feature.ENDURANCE);
        addUpgrade(mask, BestMechProgression.FIRE_CONTROL, Feature.FIRE_CONTROL);
        addUpgrade(mask, BestMechProgression.ARMOR, Feature.ARMOR);
        addUpgrade(mask, BestMechProgression.SUSTAINED_FIRE, Feature.SUSTAINED_FIRE);
        addUpgrade(mask, BestMechProgression.ZHENYUAN, Feature.ZHENYUAN);
        addUpgrade(mask, BestMechProgression.TIANPU, Feature.TIANPU);
        addUpgrade(mask, BestMechProgression.CHANGCHUAN, Feature.CHANGCHUAN);
        if (BestMechLegs.CRUISE.equals(legs)) active.add(Feature.SERVO);
        if (BestMechBodies.REINFORCED.equals(body)) active.add(Feature.REINFORCED);
        if (BestMechCores.GENERATOR.equals(core)) active.add(Feature.GENERATOR);
        if (BestMechCores.FUSION.equals(core)) active.add(Feature.FUSION);
        addFeature(switch (utility) {
            case BestMechModules.RADIATOR -> Feature.RADIATOR;
            case BestMechModules.DRIVE -> Feature.DRIVE;
            case BestMechSupport.REPAIR -> Feature.REPAIR;
            case BestMechSupport.FRIENDLY_REPAIR -> Feature.FRIENDLY_REPAIR;
            case BestMechSupport.MAINTENANCE_DRONE -> Feature.MAINTENANCE_DRONE;
            case BestMechSupport.HEALING_DRONE -> Feature.HEALING_DRONE;
            default -> null;
        });
        if (type != Platform.COMBAT) {
            boolean armored = active.contains(Feature.ZHENYUAN);
            active.add(switch (workArm) {
                case BestMechArms.DRILL -> armored ? Feature.ARMORED_DRILL : Feature.DRILL;
                case BestMechArms.EXCAVATOR -> Feature.EXCAVATOR;
                case BestMechArms.HEAVY_DRILL -> armored ? Feature.ARMORED_DRILL : Feature.HEAVY_DRILL;
                case BestMechArms.HEAVY_EXCAVATOR -> Feature.HEAVY_EXCAVATOR;
                default -> Feature.TOOL_EMPTY;
            });
        }
        if (type != Platform.ENGINEERING) {
            active.add(switch (weapon) {
                case BestMechCombatSystems.MELEE -> Feature.MELEE;
                case BestMechCombatSystems.MACHINE_GUN -> Feature.MACHINE_GUN;
                case BestMechCombatSystems.SNIPER -> Feature.SNIPER;
                case BestMechCombatSystems.EXPLOSIVE -> Feature.EXPLOSIVE;
                case BestMechCombatSystems.RAILGUN -> Feature.RAILGUN;
                default -> Feature.LASER;
            });
            addFeature(switch (drone) {
                case BestMechCombatSystems.ATTACK_DRONE -> Feature.ATTACK_DRONE;
                case BestMechCombatSystems.DEFENSE_DRONE -> Feature.DEFENSE_DRONE;
                default -> null;
            });
        }
    }

    private void addUpgrade(int mask, int bit, Feature feature) {
        if ((mask & bit) != 0) active.add(feature);
    }

    private void addFeature(Feature feature) {
        if (feature != null) active.add(feature);
    }

    public void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        renderToBuffer(pose, buffers.getBuffer(renderType(PALETTE_TEXTURE)), light, overlay, -1);
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer vertices, int light, int overlay, int color) {
        draw(chassis.get(platform), pose, vertices, light, overlay, color);
    }

    private void draw(BakedShape baked, PoseStack pose, VertexConsumer vertices, int light, int overlay, int color) {
        Shape shape = baked.shape;
        if (shape.motion == BestMechGeometry.Motion.FLASH && flash <= 0) return;
        if (shape.motion == BestMechGeometry.Motion.RAIL_COIL && railCharge * 6 < 1 + (-shape.pose.z - 6) / 4.7f - .01f) return;
        if (shape.motion == BestMechGeometry.Motion.RAILGUN_FLASH && railFlash <= 0) return;
        if (shape.feature != null && !active.contains(shape.feature)) return;
        ModelPart pivot = baked.transform;
        // Lift first, then slide the rigid module past the wrist. Keep the frame level while aiming.
        float free = 1 - Math.max(weaponExtension, railDeploy);
        float kick = active.contains(Feature.MELEE) ? recoil : recoil * (1 - ease(flash * 4));
        pivot.y = shape.pose.y + switch (shape.motion) {
            case FRAME -> bodyDrop * free + 1.3f*railCharge + 1.8f*railRecoil;
            case HAND_SLIDE -> -8 * (1 - ease((handExtension - .22f) / .78f)) + 2 * toolStroke;
            case WEAPON_SLIDE -> -7 * (1 - ease((weaponExtension - .25f) / .75f)) - 2.5f * kick;
            case RAILGUN_UPPER -> -.65f * railDeploy - .85f * railCharge;
            case RAILGUN_LOWER -> .65f * railDeploy + .85f * railCharge;
            default -> 0;
        };
        pivot.z = shape.pose.z + switch (shape.motion) {
            case PRESS_RAM -> -4.3f * toolStroke;
            case CHARGE_RAIL -> 8.8f * railRecoil + 2.2f * recoil + (railCharge > 0 ? Mth.sin(animAge * 5.2f) * .32f * railCharge : 0);
            default -> 0;
        };
        pivot.yRot = shape.pose.yRot + (shape.motion == BestMechGeometry.Motion.FRAME ? flightYaw * Mth.DEG_TO_RAD * free : 0);
        pivot.xRot = shape.restPitch + switch (shape.motion) {
            case HULL -> lean * free - railRecoil * .16f;
            case WHEEL -> wheelAngle;
            case LEFT_HIP -> left.hip;
            case RIGHT_HIP -> right.hip;
            case LEFT_KNEE -> left.knee;
            case RIGHT_KNEE -> right.knee;
            case LEFT_ANKLE -> left.ankle;
            case RIGHT_ANKLE -> right.ankle;
            case LEFT_ARM -> free * (-.22f * (left.hip - right.hip) + flight * .18f)
                    + weaponExtension * (BestMechRig.upper(aimPitch) - BestMechRig.HULL - shape.restPitch);
            case WEAPON -> weaponExtension * (BestMechRig.elbow(aimPitch) - shape.restPitch)
                    - kick * (active.contains(Feature.MELEE) ? 1.15f : .08f);
            case RAILGUN_TURRET -> Mth.lerp(railDeploy, -0.26f, aimPitch - BestMechRig.HULL) - railRecoil * .22f;
            case RIGHT_ARM -> (1 - handExtension) * (.18f * (left.hip - right.hip) + flight * .16f - handStroke * .94f)
                    + handExtension * (-.32f + aimPitch * .32f - toolStroke * .18f);
            case NOZZLE -> .34f * flight * forward;
            case TOOL -> handExtension * (-.52f + .68f * aimPitch + (active.contains(Feature.EXCAVATOR) || active.contains(Feature.HEAVY_EXCAVATOR) ? -.58f : .18f) * toolStroke);
            case LEFT_VANE, RIGHT_VANE -> -.29f * Math.max(vents, railCharge + railRecoil);
            default -> 0;
        };
        pivot.zRot = shape.pose.zRot + switch (shape.motion) {
            case RELAY_CORE -> relayAngle;
            case RELAY_PORT -> -.94f * relayDeployment;
            case RELAY_STAR -> .94f * relayDeployment;
            case CUTTER -> cutterAngle;
            case HULL -> free * (bank + toolStroke * .055f + handStroke * .07f);
            case LEFT_ARM -> -shape.pose.zRot * weaponExtension + (active.contains(Feature.MELEE) ? kick * .78f : 0);
            case RIGHT_ARM -> -handStroke * .26f;
            case LEFT_VANE -> .42f * Math.max(vents,railCharge+railRecoil);
            case RIGHT_VANE -> -.42f * Math.max(vents,railCharge+railRecoil);
            case NOZZLE -> .22f * flight * side;
            default -> 0;
        };
        pivot.yScale = shape.motion == BestMechGeometry.Motion.EXHAUST ? exhaust : 1;
        pivot.xScale = pivot.zScale = shape.motion == BestMechGeometry.Motion.FLASH ? flash
                : shape.motion == BestMechGeometry.Motion.RAILGUN_FLASH ? railFlash * 1.45f : 1;
        if (shape.motion == BestMechGeometry.Motion.FLASH) pivot.yScale = flash;
        else if (shape.motion == BestMechGeometry.Motion.RAILGUN_FLASH) pivot.yScale = railFlash * 1.45f;
        pose.pushPose();
        pivot.translateAndRotate(pose);
        if (shape.motion == BestMechGeometry.Motion.FRAME && flightPitch != 0) {
            // Pivot the whole frame at the waist so the legs and torso follow the same flight path.
            float waist = -10f / 16;
            pose.translate(0, waist, 0);
            pose.mulPose(Axis.XP.rotation(flightPitch * free));
            pose.translate(0, -waist, 0);
        }
        for (Surface surface : baked.surfaces) {
            int tint = color == -1 ? surface.material.color : FastColor.ARGB32.multiply(color, surface.material.color);
            int lit = light;
            if (surface.material.lamp) {
                if (powered) lit = LightTexture.FULL_BRIGHT;
                else tint = FastColor.ARGB32.multiply(tint, 0xff65747a);
            }
            surface.model.render(pose, vertices, lit, overlay, tint);
        }
        for (var plate : shape.plates) {
            var material = plate.material();
            int tint = color == -1 ? material.color : FastColor.ARGB32.multiply(color, material.color);
            var normal = plate.normal();
            for (var corner : plate.corners()) {
                vertices.addVertex(pose.last(), corner.x, corner.y, corner.z).setColor(tint).setUv(.35f + (corner.x + corner.z)*.16f, .13f + corner.y*.17f)
                        .setOverlay(overlay).setLight(light).setNormal(pose.last(), normal.x, normal.y, normal.z);
            }
        }
        for (BakedShape child : baked.children) draw(child, pose, vertices, light, overlay, color);
        pose.popPose();
    }

    private record Surface(Material material, ModelPart model) {}

    private static final class BakedShape {
        final Shape shape;
        final ModelPart transform;
        final List<Surface> surfaces = new ArrayList<>();
        final List<BakedShape> children = new ArrayList<>();

        BakedShape(Shape shape, ModelPart transform) {
            this.shape = shape;
            this.transform = transform;
            for (Material material : shape.materials.keySet()) surfaces.add(new Surface(material, transform.getChild(material.name())));
            for (int i = 0; i < shape.children.size(); i++) {
                children.add(new BakedShape(shape.children.get(i), transform.getChild("shape_" + i)));
            }
        }
    }
}
