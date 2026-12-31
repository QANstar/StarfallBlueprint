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
    private float bodyDrop, lean, bank, flight, forward, side, toolStroke, handStroke, recoil, railRecoil, missileRecoil, railCharge, exhaust, vents;
    private float flightYaw, flightPitch, cutterAngle, wheelAngle, flash, railFlash, aimPitch, animAge;
    private boolean powered, wrecked;
    private float relayDeployment, relayAngle, handExtension, weaponExtension, railDeploy;
    private float railRaw, railRise, railSwing, railExtend, railFore, railSplit, railIgnite, railBootFlash;
    private float missileRaw, missileRise, missileSwing, missileDoors, missileTubes;

    public BestMechModel(ModelPart root) {
        PLANS.forEach((platform, shape) -> chassis.put(platform, new BakedShape(shape, root.getChild(platform.key))));
        posePreview(Platform.ENGINEERING, 0);
    }

    public static LayerDefinition createLayer() {
        var mesh = new MeshDefinition();
        PLANS.forEach((platform, shape) -> shape.bake(mesh.getRoot(), platform.key));
        return LayerDefinition.create(mesh, 128, 128);
    }

    private float stance;
    @Override
    public void setupAnim(BestMechEntity entity, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        Platform type = Platform.fromKey(entity.platformType());
        MotionState state = motion.computeIfAbsent(entity, unused -> new MotionState(entity, age));
        // Tracking can restart at tick zero after respawn. Never replay a future shot on a new timeline.
        if (age + 1 < state.age) {
            state = new MotionState(entity, age);
            motion.put(entity, state);
        }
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
        boolean missileSelected = entity.weaponOut() && BestMechCombatSystems.EXPLOSIVE.equals(selected);
        boolean wristWeaponOut = entity.weaponOut() && !entity.shieldSelected() && !railSelected && !missileSelected;
        boolean fired = weapon != state.weapon && entity.weaponOut();
        if (!wristWeaponOut || !selected.equals(state.key)) state.fired = -1000;
        if (fired) {
            if (railSelected) {
                state.railFired = age;
                state.railSlide = 1;
            } else if (missileSelected) {
                state.missileFired = age;
                state.missileSlide = 1;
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
        state.weaponSlide = Mth.approach(state.weaponSlide, wristWeaponOut && sameWeapon ? 1 : 0, delta / (type==Platform.COMBAT ? (sameWeapon?3f:2f) : (sameWeapon ? 5f : 3f)));
        float prevRail = state.railSlide;
        state.railSlide = Mth.approach(prevRail, railSelected ? 1 : 0, delta / (railSelected ? 18f : 14f));
        if (prevRail < 0.999f && state.railSlide >= 0.999f) state.railBooted = age;
        if (!BestMechLoadoutScreen.renderingPreview && entity.hasUpgrade(BestMechProgression.TIANPU) && prevRail != state.railSlide) {
            playRailStageSound(entity, prevRail, state.railSlide);
        }
        float prevMissile = state.missileSlide;
        boolean podOpen = missileSelected || entity.combatSystems().podActive() && (entity.missileMode().cruise() || entity.firedTubes()!=0);
        if (entity.firedTubes()!=0 && entity.firedTubes()!=state.lastTubes) state.missileFired=age;
        state.lastTubes=entity.firedTubes();
        state.missileSlide = Mth.approach(prevMissile, podOpen ? 1 : 0, delta / (podOpen ? 16f : 12f));
        boolean hasMissile = (entity.rackMask() & (1 << BestMechEntity.RACK_EXPLOSIVE)) != 0 || podOpen;
        if (!BestMechLoadoutScreen.renderingPreview && hasMissile && prevMissile != state.missileSlide) {
            playMissileStageSound(entity, prevMissile, state.missileSlide);
        }
        if (state.extension == 0) state.tool = tool;
        if (state.weaponSlide == 0) state.key = selected;
        configure(type, entity.upgradeMask(), state.tool, entity.legsKey(), entity.bodyKey(), entity.coreKey(),
                state.key, entity.rackMask(), entity.visualWirelessInstalled());
        if (type != Platform.ENGINEERING && state.missileSlide > 0.001f) active.add(Feature.EXPLOSIVE);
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
        state.vents = Mth.lerp(smoothing, state.vents, state.flight * .72f);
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
                fade(age - state.worked, 11), pulse(age - state.fired, .85f, active.contains(Feature.MACHINE_GUN) ? 3.8f : 6),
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
        railRaw = state.railSlide;
        railDeploy = ease(railRaw);
        railRise = easeOutBack(window(railRaw, 0.00f, 0.32f), 1.15f);
        railSwing = easeOutBack(window(railRaw, 0.16f, 0.58f), 1.45f);
        railExtend = easeOutBack(window(railRaw, 0.44f, 0.78f), 1.35f);
        railFore = easeOutBack(window(railRaw, 0.56f, 0.88f), 1.65f);
        railSplit = easeOutBack(window(railRaw, 0.70f, 0.96f), 1.35f);
        railIgnite = window(railRaw, 0.76f, 1.00f);
        railBootFlash = railRaw >= 0.999f ? fade(age - state.railBooted, 8) : 0f;
        missileRaw = state.missileSlide;
        missileRise = easeOutBack(window(missileRaw, 0.00f, 0.36f), 1.15f);
        missileSwing = easeOutBack(window(missileRaw, 0.16f, 0.56f), 1.35f);
        missileDoors = easeOutBack(window(missileRaw, 0.38f, 0.78f), 1.40f);
        missileTubes = easeOutBack(window(missileRaw, 0.58f, 0.96f), 1.30f);
        missileRecoil = pulse(age - state.missileFired, 1.0f, 10f);
        int rawCharge = entity.railgunChargeSynced();
        railCharge = (rawCharge > 100 ? rawCharge - 100 : rawCharge) / 100f;
        animAge = age;
        railRecoil = pulse(age - state.railFired, 1.2f, 18f);
        railFlash = fade(age - state.railFired, 5.5f);
        flash = entity.laserBeaming()
                ? 0.68f + 0.06f * Mth.sin(age * 1.1f)
                : fade(age - state.fired, active.contains(Feature.LASER) ? 2.1f : 1.55f);
        state.relayPhase += delta * state.relay * .11f;
        relayDeployment = state.relay;
        relayAngle = state.relayPhase;
        wrecked = entity.wrecked();
        int ticks=entity.stanceTicks();
        stance=ticks>0?1-ticks/16f:ticks<0?-ticks/16f:entity.supportDeployed() || entity.fireDeployed()?1:0;
        powered = !wrecked && !entity.isolated() && entity.energy() > 0;
        if (wrecked) {
            flight = flightYaw = flightPitch = recoil = railRecoil = missileRecoil = 0;
            toolStroke = handStroke = flash = railFlash = railCharge = relayDeployment = 0;
            handExtension = weaponExtension = 0;
            bodyDrop = legRig(type).reach() * .36f;
            lean = .38f;
            bank = -.095f;
            left = step(legRig(type), 0, 0, 0, 1);
            right = new LegPose(.04f, 1.34f, -.48f);
        }
    }

    private static float fade(float elapsed, float duration) {
        return elapsed >= 0 && elapsed < duration ? 1 - elapsed / duration : 0;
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
        stance=0; wrecked = false;
        String effectiveArm = arm.isEmpty() ? defaultArm(type, mask) : arm;
        configure(type, mask, effectiveArm, legs, body, core, weapon, previewRackMask(utility, drone), wireless);
        applyMotion(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        handStroke = railRecoil = missileRecoil = railFlash = railCharge = 0;
        flightYaw = flightPitch = aimPitch = relayDeployment = relayAngle = handExtension = weaponExtension = railDeploy = 0;
        railRaw = railRise = railSwing = railExtend = railFore = railSplit = railIgnite = railBootFlash = 0;
        missileRaw = missileRise = missileSwing = missileDoors = missileTubes = 0;
        powered = true;
    }

    private static float window(float value, float start, float end) {
        return Mth.clamp((value - start) / (end - start), 0f, 1f);
    }

    private static float easeOutBack(float t, float overshoot) {
        float u = Mth.clamp(t, 0f, 1f) - 1f;
        return 1f + (overshoot + 1f) * u * u * u + overshoot * u * u;
    }

    private static void playRailStageSound(BestMechEntity entity, float prev, float cur) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null || !entity.isAlive()) return;
        double x = entity.getX(), y = entity.getY() + entity.getBbHeight() * 0.85, z = entity.getZ();
        var cat = net.minecraft.sounds.SoundSource.PLAYERS;
        if (cur > prev) {
            if (prev < 0.05f && cur >= 0.05f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.PISTON_EXTEND, cat, 0.65f, 0.70f, false);
            }
            if (prev < 0.48f && cur >= 0.48f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.IRON_DOOR_OPEN, cat, 0.55f, 1.28f, false);
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.PISTON_EXTEND, cat, 0.48f, 1.18f, false);
            }
            if (prev < 0.86f && cur >= 0.86f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, cat, 0.42f, 1.68f, false);
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.ANVIL_PLACE, cat, 0.28f, 1.58f, false);
            }
        } else {
            if (prev > 0.80f && cur <= 0.80f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.PISTON_CONTRACT, cat, 0.55f, 1.12f, false);
            }
            if (prev > 0.20f && cur <= 0.20f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE, cat, 0.55f, 0.74f, false);
            }
        }
    }

    private static void playMissileStageSound(BestMechEntity entity, float prev, float cur) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null || !entity.isAlive()) return;
        double x = entity.getX(), y = entity.getY() + entity.getBbHeight() * 0.85, z = entity.getZ();
        var cat = net.minecraft.sounds.SoundSource.PLAYERS;
        if (cur > prev) {
            if (prev < 0.05f && cur >= 0.05f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.PISTON_EXTEND, cat, 0.60f, 0.78f, false);
            }
            if (prev < 0.40f && cur >= 0.40f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN, cat, 0.58f, 1.15f, false);
            }
            if (prev < 0.78f && cur >= 0.78f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.PISTON_EXTEND, cat, 0.45f, 1.38f, false);
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.ANVIL_PLACE, cat, 0.22f, 1.65f, false);
            }
        } else {
            if (prev > 0.72f && cur <= 0.72f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.PISTON_CONTRACT, cat, 0.48f, 1.18f, false);
            }
            if (prev > 0.36f && cur <= 0.36f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE, cat, 0.58f, 0.82f, false);
            }
            if (prev > 0.08f && cur <= 0.08f) {
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.PISTON_CONTRACT, cat, 0.55f, 0.72f, false);
            }
        }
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
    private float danceReach,danceSwing,danceSpread;
    void poseGala(float lift, float kick) {
        danceReach=danceSwing=danceSpread=0;
        weaponExtension = handExtension = lift;
        aimPitch = -1.22f * lift;
        applyMotion(0,0,0,0,0,0,0,0,kick,.5f*lift,0);
    }

    void galaStep(float phase,float amount,float spread,float punch){
        if(amount<=0)return;
        float swing=Mth.sin(phase*Mth.TWO_PI);
        float down=.5f-.5f*Mth.cos(phase*Mth.TWO_PI*2);
        applyMotion(phase,.9f*amount,0,0,0,0,1.25f*down*amount,0,0,.5f*amount,phase*20);
        bank=.17f*swing*amount;
        flightYaw=18*swing*amount;
        lean=amount*(.12f*down-.07f);
        danceReach=amount*(.38f+.7f*punch);
        danceSwing=amount*.69f*swing;
        danceSpread=amount*spread;
    }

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
        float age, phase, forward, side, flight, air, vents, travelYaw, flightPitch, relay, relayPhase, extension, weaponSlide, railSlide, missileSlide;
        String key, tool;
        int walkTick = -1;
        float previousPhase, previousPace, walkPace;
        float landed = -1000, worked = -1000, fired = -1000, railFired = -1000, missileFired = -1000, railBooted = -1000, swung = -1000;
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
            boolean initMissile = entity.weaponOut() && BestMechCombatSystems.EXPLOSIVE.equals(key);
            weaponSlide = entity.weaponOut() && !entity.railgunOut() && !initMissile ? 1 : 0;
            railSlide = entity.railgunOut() ? 1 : 0;
            missileSlide = initMissile ? 1 : 0;
            handSwing = entity.handSwingSynced();
        }
        int lastTubes;
    }

    private static String defaultArm(Platform platform, int mask) {
        if ((mask & (BestMechProgression.ENGINEERING_EXTENSION | BestMechProgression.ZHENYUAN)) != 0) {
            return BestMechArms.DRILL;
        }
        return platform == Platform.UNIVERSAL ? BestMechArms.DRILL : "";
    }

    private static int previewRackMask(String utility, String drone) {
        int mask = 0;
        if (BestMechModules.EFFICIENCY.equals(utility)) mask |= 1 << BestMechEntity.RACK_EFFICIENCY;
        else if (BestMechModules.DRIVE.equals(utility)) mask |= 1 << BestMechEntity.RACK_DRIVE;
        else if (BestMechSupport.MAINTENANCE_DRONE.equals(utility)) mask |= 1 << BestMechEntity.RACK_MAINT_DRONE;
        else if (BestMechSupport.HEALING_DRONE.equals(utility)) mask |= 1 << BestMechEntity.RACK_HEAL_DRONE;
        if (BestMechCombatSystems.ATTACK_DRONE.equals(drone)) mask |= 1 << BestMechEntity.RACK_ATTACK_DRONE;
        else if (BestMechCombatSystems.DEFENSE_DRONE.equals(drone)) mask |= 1 << BestMechEntity.RACK_DEFENSE_DRONE;
        return mask;
    }

    private void configure(Platform type, int upgrades, String workArm, String legs, String body, String core,
                           String weapon, int rackMask, boolean wireless) {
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
        if ((rackMask & (1 << BestMechEntity.RACK_EFFICIENCY)) != 0) active.add(Feature.EFFICIENCY);
        if ((rackMask & (1 << BestMechEntity.RACK_DRIVE)) != 0) active.add(Feature.DRIVE);
        if ((rackMask & (1 << BestMechEntity.RACK_MAINT_DRONE)) != 0) active.add(Feature.MAINTENANCE_DRONE);
        if ((rackMask & (1 << BestMechEntity.RACK_HEAL_DRONE)) != 0) active.add(Feature.HEALING_DRONE);
        active.add(workArm.isEmpty() ? Feature.TOOL_EMPTY : Feature.DRILL);
        if (type != Platform.ENGINEERING || BestMechCombatSystems.MELEE.equals(weapon) || BestMechCombatSystems.MACHINE_GUN.equals(weapon)) {
            active.add(switch (weapon) {
                case BestMechCombatSystems.MELEE -> Feature.MELEE;
                case BestMechCombatSystems.MACHINE_GUN -> Feature.MACHINE_GUN;
                case BestMechCombatSystems.SNIPER -> Feature.SNIPER;
                case BestMechCombatSystems.EXPLOSIVE -> Feature.EXPLOSIVE;
                case BestMechCombatSystems.RAILGUN -> Feature.RAILGUN;
                default -> Feature.LASER;
            });
            if ((rackMask & (1 << BestMechEntity.RACK_EXPLOSIVE)) != 0) active.add(Feature.EXPLOSIVE);
            if ((rackMask & (1 << BestMechEntity.RACK_ATTACK_DRONE)) != 0) active.add(Feature.ATTACK_DRONE);
            if ((rackMask & (1 << BestMechEntity.RACK_DEFENSE_DRONE)) != 0) active.add(Feature.DEFENSE_DRONE);
        }
    }

    private void addUpgrade(int mask, int bit, Feature feature) {
        if ((mask & bit) != 0) active.add(feature);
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
        if (stance<=0 && (shape.motion==BestMechGeometry.Motion.OUTRIGGER || shape.motion==BestMechGeometry.Motion.DEPLOY_LAMP)) return;
        if (wrecked && shape.motion == BestMechGeometry.Motion.EXHAUST) return;
        if (shape.motion == BestMechGeometry.Motion.FLASH && (flash <= 0 || BestMechLoadoutScreen.renderingPreview)) return;
        if (shape.motion == BestMechGeometry.Motion.RAILGUN_CORE && railSplit < 0.08f) return;
        if (shape.motion == BestMechGeometry.Motion.RAIL_COIL) {
            if (railRaw < 0.76f) return;
            float threshold = 1 + (-shape.pose.z - 6) / 4.7f - .01f;
            boolean booting = railRaw < 0.999f ? (railIgnite * 6 >= threshold) : (railBootFlash > 0f);
            boolean charging = railCharge * 6 >= threshold;
            if (!booting && !charging) return;
        }
        if (shape.motion == BestMechGeometry.Motion.RAILGUN_FLASH && (railFlash <= 0 || BestMechLoadoutScreen.renderingPreview)) return;
        if (shape.motion == BestMechGeometry.Motion.MISSILE_LAMP && missileDoors < 0.20f) return;
        if (shape.feature != null && !active.contains(shape.feature)) return;
        ModelPart pivot = baked.transform;
        // Lift first, then slide the rigid module past the wrist. Keep the frame level while aiming.
        float free = 1 - Math.max(weaponExtension, railDeploy);
        float kick = active.contains(Feature.MELEE) ? recoil : recoil * (1 - ease(flash * 4));
        float railVaneFlare = Math.max(0f, Math.min(1f, railSplit)) * (1f - Math.max(0f, Math.min(1f, railSplit))) * 2.2f
                + Math.max(0f, railSplit) * 0.16f;
        pivot.x = shape.pose.x + switch (shape.motion) {
            case OUTRIGGER, FIRE_RACK -> Math.signum(shape.pose.x)*stance*5;
            case LEFT_HIP, RIGHT_HIP -> Math.signum(shape.pose.x)*stance*1.6f;
            case RAILGUN_PYLON -> -2.2f * (1f - railRise);
            case MISSILE_PYLON -> 2.4f * (1f - missileRise);
            default -> 0f;
        };
        pivot.y = shape.pose.y + switch (shape.motion) {
            case OUTRIGGER -> -12*(1-stance);
            case FIRE_RACK -> -4*stance;
            case FRAME -> bodyDrop * free + 1.3f*railCharge + 1.8f*railRecoil;
            case HAND_SLIDE -> -8 * (1 - ease((handExtension - .22f) / .78f)) + 2 * toolStroke;
            case WEAPON_SLIDE -> -7 * (1 - ease((weaponExtension - .25f) / .75f)) - 2.5f * kick;
            case RAILGUN_PYLON -> 2.8f * (1f - railRise);
            case MISSILE_PYLON -> 6.5f * (1f - missileRise);
            case RAILGUN_UPPER -> Mth.lerp(railSplit, 0.38f, -0.65f) - 0.85f * railCharge;
            case RAILGUN_LOWER -> Mth.lerp(railSplit, -0.38f, 0.65f) + 0.85f * railCharge;
            default -> 0;
        };
        pivot.z = shape.pose.z + switch (shape.motion) {
            case PRESS_RAM -> -4.3f * toolStroke;
            case MG_BARREL -> 3.2f * recoil;
            case RAILGUN_PYLON -> 2.6f * (1f - railRise);
            case MISSILE_PYLON -> 2.8f * (1f - missileRise);
            case MISSILE_POD -> 1.6f * missileRecoil;
            case MISSILE_TUBES -> 1.35f * (1f - missileTubes);
            case SNIPER_BARREL -> 11.5f * (1f - ease((weaponExtension - .18f) / .82f)) + 4.2f * kick;
            case CHARGE_RAIL -> 16.0f * (1f - railExtend) + 8.8f * railRecoil + 2.2f * recoil + (railCharge > 0 ? Mth.sin(animAge * 5.2f) * .32f * railCharge : 0);
            case RAILGUN_FORE -> 16.6f * (1f - railFore);
            default -> 0;
        };
        pivot.yRot = shape.pose.yRot + switch (shape.motion) {
            case FRAME -> flightYaw * Mth.DEG_TO_RAD * free;
            case RAILGUN_TURRET -> -0.18f * (1f - railSwing);
            case MISSILE_POD -> 0.18f * (1f - missileSwing);
            default -> 0f;
        };
        pivot.xRot = shape.restPitch + switch (shape.motion) {
            case HULL -> lean * free - railRecoil * .16f;
            case WHEEL -> wheelAngle;
            case LEFT_HIP -> left.hip;
            case RIGHT_HIP -> right.hip;
            case LEFT_KNEE -> left.knee;
            case RIGHT_KNEE -> right.knee;
            case LEFT_ANKLE -> left.ankle;
            case RIGHT_ANKLE -> right.ankle;
            case LEFT_ARM -> -danceReach+danceSwing+free * (-.22f * (left.hip - right.hip) + flight * .18f)
                    + weaponExtension * (BestMechRig.upper(aimPitch) - BestMechRig.HULL - shape.restPitch);
            case WEAPON -> weaponExtension * (BestMechRig.elbow(aimPitch) - shape.restPitch)
                    - kick * (active.contains(Feature.MELEE) ? 1.15f : .08f);
            case RAILGUN_TURRET -> Mth.lerp(railSwing, -1.78f, aimPitch - BestMechRig.HULL) - railRecoil * .22f;
            case MISSILE_POD -> -1.27f * (1f - missileSwing) - missileRecoil * 0.08f;
            case MISSILE_DOOR_TOP -> -2.05f * Mth.clamp(missileDoors, 0f, 1.08f);
            case MISSILE_DOOR_BOTTOM -> 1.95f * Mth.clamp(missileDoors, 0f, 1.08f);
            case RIGHT_ARM -> -danceReach-danceSwing+(1 - handExtension) * (.18f * (left.hip - right.hip) + flight * .16f - handStroke * .94f)
                    + handExtension * (-.32f + aimPitch * .32f - toolStroke * .18f);
            case NOZZLE -> .34f * flight * forward;
            case TOOL -> handExtension * (-.52f + .68f * aimPitch + .06f * toolStroke);
            case LEFT_VANE, RIGHT_VANE -> -.29f * Math.max(vents, railCharge + railRecoil + railVaneFlare);
            default -> 0;
        };
        pivot.zRot = shape.pose.zRot + switch (shape.motion) {
            case RELAY_CORE -> relayAngle;
            case RELAY_PORT -> -.94f * relayDeployment;
            case RELAY_STAR -> .94f * relayDeployment;
            case CUTTER -> cutterAngle;
            case HULL -> free * (bank + toolStroke * .055f + handStroke * .07f);
            case LEFT_ARM -> -Math.signum(shape.pose.x)*danceSpread-shape.pose.zRot * weaponExtension + (active.contains(Feature.MELEE) ? kick * .78f : 0);
            case RIGHT_ARM -> -Math.signum(shape.pose.x)*danceSpread-handStroke * .26f;
            case RAILGUN_TURRET -> -0.10f * (1f - railSwing);
            case MISSILE_POD -> 0.10f * (1f - missileSwing);
            case LEFT_VANE -> .42f * Math.max(vents, railCharge + railRecoil + railVaneFlare);
            case RIGHT_VANE -> -.42f * Math.max(vents, railCharge + railRecoil + railVaneFlare);
            case NOZZLE -> .22f * flight * side;
            default -> 0;
        };
        float railRearGirth = Mth.lerp(Mth.clamp(railExtend, 0f, 1f), 0.78f, 1.0f);
        float railForeGirth = Mth.lerp(Mth.clamp(railFore, 0f, 1f), 0.90f, 1.0f);
        pivot.yScale = switch (shape.motion) {
            case EXHAUST -> exhaust;
            case FLASH -> flash;
            case RAILGUN_FLASH -> railFlash * 1.45f;
            case CHARGE_RAIL -> railRearGirth;
            case RAILGUN_FORE -> railForeGirth;
            default -> 1f;
        };
        pivot.xScale = switch (shape.motion) {
            case FLASH -> flash;
            case RAILGUN_FLASH -> railFlash * 1.45f;
            case CHARGE_RAIL -> railRearGirth;
            case RAILGUN_FORE -> railForeGirth;
            default -> 1f;
        };
        pivot.zScale = switch (shape.motion) {
            case FLASH -> flash;
            case RAILGUN_FLASH -> railFlash * 1.45f;
            default -> 1f;
        };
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
            if (wrecked) tint = FastColor.ARGB32.multiply(tint, 0xff968780);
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
