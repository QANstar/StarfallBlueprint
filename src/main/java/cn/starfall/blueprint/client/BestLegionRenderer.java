package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestLegion;
import cn.starfall.blueprint.BestLegion.Kind;
import cn.starfall.blueprint.StarfallBlueprint;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Multi-joint articulated renderer for the 10 Best Rogue Mechanical Legion units:
 * full knee/ankle/reverse-joint gaits, idle scanning sweeps, hydraulic motion, attack recoil,
 * hurt flinch feedback, custom mechanical death collapse, and emissive crimson/molten glow layer.
 */
public final class BestLegionRenderer extends MobRenderer<BestLegion, BestLegionRenderer.RigModel> {
    private static final ResourceLocation TEXTURE = StarfallBlueprint.id("textures/entity/best_legion.png");
    private static final RenderType GLOW = RenderType.eyes(StarfallBlueprint.id("textures/entity/best_legion_glow.png"));
    private static final Map<Kind, ModelLayerLocation> LAYERS = new EnumMap<>(Kind.class);

    static {
        for (Kind kind : Kind.values()) {
            LAYERS.put(kind, new ModelLayerLocation(StarfallBlueprint.id(kind.id), "main"));
        }
    }

    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (Kind kind : Kind.values()) {
            event.registerLayerDefinition(LAYERS.get(kind), () -> bakeRig(kind.id));
        }
    }

    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BestLegion.ROUND.get(),ctx->new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx,1.25f,true));
        for (Kind kind : Kind.values()) {
            event.registerEntityRenderer(BestLegion.ENTITIES.get(kind).get(), ctx -> new BestLegionRenderer(ctx, kind));
        }
    }

    private final Kind kind;

    private BestLegionRenderer(EntityRendererProvider.Context context, Kind kind) {
        super(context, new RigModel(context.bakeLayer(LAYERS.get(kind)), kind), kind.shadow);
        this.kind = kind;
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(BestLegion entity) {
        return TEXTURE;
    }

    /** Every legion unit has a dedicated mechanical collapse/shutdown death animation instead of vanilla 90-deg tip-over. */
    @Override
    protected float getFlipDegrees(BestLegion entity) {
        return 0.0f;
    }

    @Override
    protected void scale(BestLegion entity, PoseStack pose, float partialTick) {
        if (kind.scale != 1.0f) {
            pose.scale(kind.scale, kind.scale, kind.scale);
        }
    }

    private record Joint(String name, String parent, float[] pivot, float[] rotation, float[][] boxes) {}

    static LayerDefinition bakeRig(String id) {
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        parts.put("root", mesh.getRoot());
        ResourceLocation res = StarfallBlueprint.id("rigs/" + id + ".json");
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(res)) {
            for (Joint joint : new Gson().fromJson(reader, Joint[].class)) {
                CubeListBuilder cubes = CubeListBuilder.create();
                for (float[] box : joint.boxes()) {
                    cubes.texOffs(0, 32 * (int) box[0]).addBox(box[1], box[2], box[3], box[4], box[5], box[6]);
                }
                float[] p = joint.pivot();
                float[] r = joint.rotation();
                var pose = PartPose.offsetAndRotation(
                        p[0], p[1], p[2],
                        r[0] * Mth.DEG_TO_RAD, r[1] * Mth.DEG_TO_RAD, r[2] * Mth.DEG_TO_RAD);
                parts.put(joint.name(), parts.get(joint.parent()).addOrReplaceChild(joint.name(), cubes, pose));
            }
        } catch (IOException error) {
            throw new IllegalStateException("Unable to bake legion rig " + res, error);
        }
        return LayerDefinition.create(mesh, 128, 256);
    }

    static final class RigModel extends HierarchicalModel<BestLegion> {
        private final ModelPart root;
        private final Kind kind;

        RigModel(ModelPart root, Kind kind) {
            this.root = root;
            this.kind = kind;
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(BestLegion entity, float walk, float speed, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float partial = Mth.clamp(age - entity.tickCount, 0f, 1f);
            float death = entity.deathTime > 0 ? entity.deathTime + partial : 0f;
            float seed = (entity.getId() & 31) * 0.73f;

            ModelPart body = root.getChild("body");
            // Model instances are shared; restore visibility for intact units, including death poses.
            switch (kind) {
                case BASTION -> body.getChild("torso").getChild("arm_l").getChild("shield").visible=!entity.plateBroken(0) && !entity.staggered();
                case SLAG_THROWER -> body.getChild("torso").getChild("tanks").visible=!entity.plateBroken(0);
                case BORER -> {
                    var torso=body.getChild("torso");
                    torso.getChild("arm_l").getChild("drill_guard_l").visible=!entity.plateBroken(0);
                    torso.getChild("arm_r").getChild("drill_guard_r").visible=!entity.plateBroken(0);
                }
                case SIEGE_CARRIER -> body.getChild("turret").getChild("turret_guard").visible=!entity.plateBroken(0);
                case DELUGE -> {
                    var hull=body.getChild("hull");
                    hull.getChild("armor_chest_l").visible=entity.delugePhase()!=3 && !entity.plateBroken(0);
                    hull.getChild("armor_chest_r").visible=entity.delugePhase()!=3 && !entity.plateBroken(1);
                    hull.getChild("pod_l").getChild("pod_guard_l").visible=!entity.plateBroken(2);
                    hull.getChild("pod_r").getChild("pod_guard_r").visible=!entity.plateBroken(2);
                    hull.getChild("command_array").visible=!entity.plateBroken(3);
                }
                default -> {}
            }
            if (death > 0f) {
                animateDeath(body, death, seed);
                return;
            }

            float yawRad = Mth.clamp(yaw, -68f, 68f) * Mth.DEG_TO_RAD;
            float pitchRad = Mth.clamp(pitch, -42f, 42f) * Mth.DEG_TO_RAD;
            float move = Math.min(1.0f, speed);
            float idle = 1.0f - Mth.clamp(move * 2.5f, 0f, 1f);
            float breathe = Mth.sin(age * 0.10f + seed);
            // Organic idle sentry sweep (subtle left-right scanning while stationary)
            float idleScan = idle * Mth.sin(age * 0.042f + seed) * 0.24f;
            // Attack swing envelope (0 -> 1 -> 0) ready for melee/ranged impulses
            float swing = attackTime > 0f ? Mth.sin(Mth.sqrt(attackTime) * Mth.PI) : 0f;
            // Directional impact flinch on hurt
            float hurt = entity.hurtTime > 0 ? (entity.hurtTime - partial) / 10.0f : 0f;
            float hurtKick = hurt > 0f ? Mth.sin(hurt * Mth.PI) : 0f;
            float hurtJitter = hurt > 0f ? Mth.sin(age * 2.4f) * hurt * 0.06f : 0f;
            if (entity.staggered()) {
                body.xRot+=.31f;body.zRot+=.08f*Mth.sin(age*.65f);body.y+=1.4f;
            }
            if (entity.searching()) idleScan+=Mth.sin(age*.25f)*.52f;

            switch (kind) {
                case SAW_SPIDER -> {
                    float stepCycle = walk * 1.25f;
                    body.y += Math.abs(Mth.sin(stepCycle)) * move * 0.55f + breathe * 0.16f + hurtKick * 0.5f;
                    body.xRot += move * 0.08f - hurtKick * 0.16f + swing * 0.14f;
                    body.zRot += hurtJitter;
                    ModelPart head = body.getChild("head");
                    head.yRot += yawRad * 0.65f + idleScan * 0.8f;
                    head.xRot += pitchRad * 0.5f - swing * 0.12f;
                    body.getChild("core").xRot += breathe * 0.05f + move * 0.08f;
                    // Twin circular saws spin steadily at idle and rev up while moving/attacking
                    float sawSpin = age * (0.48f + move * 0.45f + swing * 0.8f);
                    ModelPart armL = body.getChild("arm_l");
                    ModelPart armR = body.getChild("arm_r");
                    armL.yRot += swing * 0.42f + breathe * 0.03f;
                    armR.yRot -= swing * 0.42f + breathe * 0.03f;
                    armL.xRot -= swing * 0.25f;
                    armR.xRot -= swing * 0.25f;
                    armL.getChild("saw_l").xRot += sawSpin;
                    armR.getChild("saw_r").xRot += sawSpin;
                    // Authentic 6-leg alternating tripod arachnid gait: {fl, mr, bl} vs {fr, ml, br}
                    float g1 = Mth.sin(stepCycle) * move;
                    float g2 = -g1;
                    stepSpiderLeg(body, "fl", g1, -1);
                    stepSpiderLeg(body, "mr", g1, 1);
                    stepSpiderLeg(body, "bl", g1, -1);
                    stepSpiderLeg(body, "fr", g2, 1);
                    stepSpiderLeg(body, "ml", g2, -1);
                    stepSpiderLeg(body, "br", g2, 1);
                    if (entity.preparing()) {
                        body.y+=2.1f;body.xRot-=.16f;
                        armL.yRot+=.38f;armR.yRot-=.38f;
                        for (String tag:SPIDER_LEGS) {
                            int sign=tag.endsWith("l")?-1:1;
                            var leg=body.getChild("leg_"+tag);
                            leg.zRot-=sign*.42f;leg.getChild("shin_"+tag).zRot+=sign*.68f;
                        }
                    } else if (entity.acting()) body.xRot+=.3f;
                    else if (entity.recovering()) body.xRot-=.12f;
                }
                case THUNDER_MINE -> {
                    float roll = walk * 0.85f;
                    body.getChild("wheel_l").xRot += roll;
                    body.getChild("wheel_r").xRot += roll;
                    body.y += Math.abs(Mth.sin(roll * 2.0f)) * move * 0.32f;
                    body.xRot += move * 0.14f - hurtKick * 0.22f;
                    body.zRot += hurtJitter * 1.4f;
                    // Beacon pulses rhythmically like an armed proximity mine
                    float pulse = Math.max(0f, Mth.sin(age * 0.24f + seed));
                    body.getChild("beacon").y -= pulse * 0.35f;
                    body.getChild("beacon").yRot += idleScan * 0.6f;
                    if (entity.preparing()) {
                        body.getChild("skid").xRot+=.85f;body.getChild("skid").y+=1.2f;
                        body.getChild("beacon").y-=1.6f+.55f*Mth.sin(age*1.6f);
                    }
                    body.getChild("skid").xRot -= move * 0.24f - Math.abs(Mth.sin(roll)) * move * 0.08f;
                }
                case RECON_WING -> {
                    float hoverY = Mth.sin(age * 0.13f + seed) * 1.25f;
                    float hoverX = Mth.cos(age * 0.08f + seed) * 0.45f * idle;
                    body.y += hoverY;
                    body.x += hoverX;
                    body.zRot += Mth.clamp(-yaw * 0.009f, -0.32f, 0.32f) + Mth.sin(age * 0.08f + seed) * 0.04f + hurtJitter * 1.6f;
                    body.xRot += move * 0.22f + Mth.cos(age * 0.11f + seed) * 0.045f - hurtKick * 0.24f;
                    float flex = Mth.sin(age * 0.12f + seed) * 0.045f;
                    ModelPart wingL = body.getChild("wing_l");
                    ModelPart wingR = body.getChild("wing_r");
                    wingL.zRot -= flex;
                    wingR.zRot += flex;
                    // Under-wing VTOL ducted thrusters tilt dynamically from hover (down) to cruise (aft)
                    float vtolTilt = move * 0.58f + Mth.sin(age * 0.25f) * 0.04f;
                    wingL.getChild("thruster_l").xRot += vtolTilt;
                    wingR.getChild("thruster_r").xRot += vtolTilt;
                    // 3-axis belly optic ball actively scans surroundings
                    ModelPart sensor = body.getChild("head");
                    sensor.yRot += yawRad + idleScan * 1.5f;
                    sensor.xRot += pitchRad * 0.8f + idle * Mth.sin(age * 0.07f + seed) * 0.14f;
                    if (entity.acting()) {
                        sensor.xRot+=.42f;wingL.zRot-=.24f;wingR.zRot+=.24f;
                    }
                }
                case RIVET_GUARD -> {
                    float gait = Mth.sin(walk * 0.72f) * move;
                    body.y += Math.abs(gait) * 0.55f;
                    body.zRot += gait * 0.025f;
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += breathe * 0.02f + move * 0.05f - hurtKick * 0.18f;
                    torso.yRot += -gait * 0.07f + hurtJitter;
                    ModelPart head = torso.getChild("head");
                    head.yRot += yawRad + idleScan;
                    head.xRot += pitchRad - hurtKick * 0.10f;
                    ModelPart armR = torso.getChild("arm_r");
                    ModelPart armL = torso.getChild("arm_l");
                    armR.xRot += pitchRad * 0.6f - gait * 0.14f - swing * 0.18f;
                    armR.getChild("gun_r").z += swing * 2.2f;
                    armL.xRot += gait * 0.34f + swing * 0.10f;
                    if (entity.preparing() || entity.acting()) {
                        torso.xRot+=.16f;armR.xRot-=1.15f;armL.xRot-=.88f;
                        armL.yRot+=.55f;armR.getChild("gun_r").z+=entity.preparing()?1.2f:0f;
                    } else if (entity.recovering()) { armR.xRot-=.42f;armL.yRot+=.32f; }
                    stepBipedLeg(body, "l", gait, move);
                    stepBipedLeg(body, "r", -gait, move);
                }
                case SLAG_THROWER -> {
                    float gait = Mth.sin(walk * 0.62f) * move;
                    body.y += Math.abs(gait) * 0.60f;
                    body.zRot += gait * 0.032f;
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += breathe * 0.025f + move * 0.06f - hurtKick * 0.15f;
                    torso.yRot += -gait * 0.06f + hurtJitter;
                    torso.getChild("tanks").y += Mth.sin(age * 0.22f + seed) * 0.18f;
                    if (entity.preparing() || entity.acting()) {
                        torso.getChild("arm_r").xRot-=1.25f;torso.getChild("arm_l").xRot-=.7f;
                        torso.xRot+=entity.preparing()?.28f:.09f;
                    }
                    ModelPart head = torso.getChild("head");
                    head.yRot += yawRad * 0.85f + idleScan * 0.8f;
                    head.xRot += pitchRad * 0.7f;
                    torso.getChild("arm_r").xRot += pitchRad * 0.55f - gait * 0.12f - swing * 0.22f;
                    torso.getChild("arm_l").xRot += gait * 0.28f - swing * 0.14f;
                    stepBipedLeg(body, "l", gait, move);
                    stepBipedLeg(body, "r", -gait, move);
                }
                case SKYLANCER -> {
                    float gait = Mth.sin(walk * 0.66f) * move;
                    body.y += Math.abs(gait) * 0.65f;
                    body.zRot += gait * 0.035f;
                    ModelPart turret = body.getChild("turret");
                    turret.yRot += yawRad + idleScan * 1.15f + hurtJitter;
                    turret.xRot -= hurtKick * 0.14f;
                    ModelPart guns = turret.getChild("guns");
                    guns.xRot += Mth.clamp(pitchRad * 0.78f, -0.58f, 0.35f) - swing * 0.08f;
                    // Alternating flak cannon barrel recoil on attack
                    boolean alt = (entity.tickCount & 4) == 0;
                    guns.getChild("barrel_l").z += (alt ? swing : swing * 0.35f) * 3.2f;
                    guns.getChild("barrel_r").z += (!alt ? swing : swing * 0.35f) * 3.2f;
                    turret.getChild("pod").xRot -= swing * 0.12f;
                    // Continuously spinning top phased-array surveillance radar
                    turret.getChild("radar").yRot += age * 0.16f;
                    if (entity.preparing()) {
                        guns.xRot-=.4f;turret.getChild("pod").xRot-=.48f;turret.getChild("radar").yRot+=age*.42f;
                    }
                    stepHeavyLeg(body, "l", gait);
                    stepHeavyLeg(body, "r", -gait);
                }
                case BASTION -> {
                    float gait = Mth.sin(walk * 0.52f) * move;
                    body.y += Math.abs(gait) * 0.65f;
                    body.zRot += gait * 0.028f;
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += breathe * 0.015f + move * 0.04f - hurtKick * 0.10f;
                    torso.yRot += -gait * 0.05f - swing * 0.24f + hurtJitter * 0.6f;
                    ModelPart head = torso.getChild("head");
                    head.yRot += yawRad * 0.72f + idleScan * 0.65f;
                    head.xRot += pitchRad * 0.5f;
                    // Shield braces forward while right hydraulic piledriver punches
                    ModelPart armL = torso.getChild("arm_l");
                    armL.xRot += gait * 0.07f - swing * 0.12f;
                    armL.yRot -= swing * 0.18f;
                    ModelPart armR = torso.getChild("arm_r");
                    armR.xRot -= gait * 0.20f + swing * 0.68f;
                    armR.getChild("hammer").z -= swing * 3.4f;
                    if (entity.preparing() || entity.recovering()) {
                        armL.yRot+=1.1f;armL.zRot+=.6f;armR.xRot-=entity.preparing()?1.55f:.32f;
                    }
                    // Alternating dual rear hydraulic pistons
                    torso.getChild("piston_l").y += Mth.sin(age * 0.20f + seed) * 0.75f;
                    torso.getChild("piston_r").y -= Mth.sin(age * 0.20f + seed) * 0.75f;
                    stepBipedLeg(body, "l", gait, move);
                    stepBipedLeg(body, "r", -gait, move);
                }
                case BORER -> {
                    float gait = Mth.sin(walk * 0.64f) * move;
                    body.y += Math.abs(gait) * 0.72f;
                    body.zRot += gait * 0.042f;
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += breathe * 0.02f + move * 0.11f + swing * 0.18f - hurtKick * 0.14f;
                    torso.yRot += -gait * 0.08f + hurtJitter;
                    ModelPart head = torso.getChild("head");
                    head.yRot += yawRad * 0.65f + idleScan * 0.7f;
                    head.xRot += pitchRad * 0.45f;
                    // Dual helical drills idle slowly and rev hard when charging or striking
                    float drillSpin = age * (0.28f + move * 0.55f + swing * 0.9f);
                    if (entity.preparing() || entity.acting()) {
                        drillSpin+=age*1.4f;torso.xRot+=entity.acting()?.48f:.24f;
                        torso.getChild("arm_l").xRot-=1.25f;torso.getChild("arm_r").xRot-=1.25f;
                    }
                    ModelPart armL = torso.getChild("arm_l");
                    ModelPart armR = torso.getChild("arm_r");
                    armL.xRot -= gait * 0.24f + swing * 0.45f;
                    armR.xRot += gait * 0.24f - swing * 0.45f;
                    armL.getChild("drill_l").zRot += drillSpin;
                    armR.getChild("drill_r").zRot -= drillSpin;
                    stepHeavyLeg(body, "l", gait);
                    stepHeavyLeg(body, "r", -gait);
                }
                case SIEGE_CARRIER -> {
                    // Heavy engine vibration + slight pitch heave on travel & recoil
                    body.y += Mth.sin(age * 0.42f + seed) * (0.07f + move * 0.18f) + swing * 0.55f;
                    body.xRot += move * 0.03f - swing * 0.08f - hurtKick * 0.05f;
                    ModelPart turret = body.getChild("turret");
                    turret.yRot += yawRad + idleScan * 0.85f + hurtJitter * 0.5f;
                    ModelPart barrel = turret.getChild("barrel");
                    barrel.xRot += Mth.clamp(pitchRad * 0.52f, -0.42f, 0.25f) - swing * 0.10f;
                    // Heavy sliding artillery barrel recoil
                    barrel.getChild("recoil_tube").z += swing * 5.2f;
                    // Rear hydraulic recoil spades automatically deploy into ground when stationary
                    float spadeDeploy = entity.preparing() || entity.recovering()?.62f:0f;
                    if (entity.preparing()) barrel.xRot-=.54f;
                    body.getChild("spade_l").xRot += spadeDeploy;
                    body.getChild("spade_r").xRot += spadeDeploy;
                }
                case DELUGE -> {
                    float gait = Mth.sin(walk * 0.48f) * move;
                    body.y += Math.abs(gait) * 0.82f;
                    body.zRot += gait * 0.036f;
                    ModelPart hull = body.getChild("hull");
                    hull.xRot += breathe * 0.018f + move * 0.04f - hurtKick * 0.10f;
                    hull.yRot += -gait * 0.045f + hurtJitter * 0.5f;
                    // Rotating fusion reactor core + chest plates subtly breathe
                    hull.getChild("core").zRot += age * 0.04f;
                    float plateBreath = (breathe + 1.0f) * 0.03f + hurtKick * 0.08f;
                    hull.getChild("armor_chest_l").zRot += plateBreath;
                    hull.getChild("armor_chest_r").zRot -= plateBreath;
                    // Commanding head scan + rotating tactical radar atop command tower
                    ModelPart head = hull.getChild("head");
                    head.yRot += Mth.clamp(yawRad, -0.85f, 0.85f) + idleScan * 0.7f;
                    head.xRot += pitchRad * 0.6f;
                    hull.getChild("command_array").getChild("cmd_radar").yRot += age * 0.11f;
                    // Twin shoulder missile pods pitch gently with elevation
                    hull.getChild("pod_l").xRot += pitchRad * 0.25f - swing * 0.10f;
                    hull.getChild("pod_r").xRot += pitchRad * 0.25f - swing * 0.10f;
                    // Left 6-barrel gatling + right heavy twin-rail electromagnetic cannon
                    ModelPart armL = hull.getChild("arm_l");
                    ModelPart armR = hull.getChild("arm_r");
                    armL.xRot += gait * 0.18f + pitchRad * 0.40f - swing * 0.15f;
                    armR.xRot -= gait * 0.18f - pitchRad * 0.40f + swing * 0.26f;
                    armL.getChild("minigun").zRot += age * (0.26f + move * 0.22f + swing * 0.75f);
                    armR.getChild("railgun").z += swing * 3.8f;
                    if (entity.delugePhase()>=2) hull.getChild("command_array").y-=2.5f;
                    if (entity.delugePhase()==3) { hull.xRot+=.16f;hull.getChild("core").zRot+=age*.24f; }
                    if (entity.weapon()==1 || entity.weapon()==4) armL.xRot-=1.1f;
                    if (entity.weapon()==3 || entity.weapon()==4) armR.xRot-=1.2f;
                    if (entity.weapon()==2 || entity.delugePhase()==3 && entity.preparing()) {
                        hull.getChild("pod_l").xRot-=.55f;hull.getChild("pod_r").xRot-=.55f;
                    }
                    // Heavy reverse-joint titan stride
                    stepHeavyLeg(body, "l", gait);
                    stepHeavyLeg(body, "r", -gait);
                }
            }
        }

        private void animateDeath(ModelPart body, float t, float seed) {
            float fold = (float) Mth.smoothstep(Mth.clamp(t / 11.0f, 0f, 1f));
            float slump = (float) Mth.smoothstep(Mth.clamp((t - 6.0f) / 12.0f, 0f, 1f));
            float jitter = Mth.sin(t * 2.1f + seed) * (1.0f - fold) * 0.08f;

            switch (kind) {
                case SAW_SPIDER -> {
                    body.y += 4.6f * fold;
                    body.xRot += 0.28f * slump;
                    body.zRot += 0.18f * slump + jitter;
                    body.getChild("head").xRot += 0.35f * slump;
                    for (String tag : new String[]{"fl", "ml", "bl"}) {
                        body.getChild("leg_" + tag).zRot += 0.55f * fold;
                        body.getChild("leg_" + tag).getChild("shin_" + tag).zRot -= 0.65f * fold;
                    }
                    for (String tag : new String[]{"fr", "mr", "br"}) {
                        body.getChild("leg_" + tag).zRot -= 0.55f * fold;
                        body.getChild("leg_" + tag).getChild("shin_" + tag).zRot += 0.65f * fold;
                    }
                }
                case THUNDER_MINE -> {
                    body.y += 1.6f * slump;
                    body.xRot -= 0.42f * fold;
                    body.zRot += 0.28f * slump + jitter;
                    body.getChild("beacon").y += 1.8f * slump;
                }
                case RECON_WING -> {
                    body.y += 6.5f * slump;
                    body.zRot += 1.15f * fold + jitter;
                    body.xRot += 0.65f * slump;
                    body.yRot += 0.9f * slump;
                }
                case SIEGE_CARRIER -> {
                    body.y += 1.2f * fold;
                    body.zRot += 0.10f * slump + jitter;
                    ModelPart turret = body.getChild("turret");
                    turret.yRot += 0.35f * fold;
                    turret.xRot += 0.14f * slump;
                    turret.getChild("barrel").xRot += 0.48f * slump;
                }
                case SKYLANCER -> {
                    body.y += 7.5f * fold;
                    kneelLeg(body, "l", fold);
                    kneelLeg(body, "r", fold * 0.85f);
                    ModelPart turret = body.getChild("turret");
                    turret.xRot += 0.72f * slump;
                    turret.zRot += 0.26f * slump + jitter;
                    turret.getChild("guns").xRot += 0.55f * slump;
                }
                case DELUGE -> {
                    body.y += 12.0f * fold;
                    kneelLeg(body, "l", fold);
                    kneelLeg(body, "r", fold * 0.82f);
                    ModelPart hull = body.getChild("hull");
                    hull.xRot += 0.82f * slump;
                    hull.zRot += 0.32f * slump + jitter;
                    hull.getChild("head").xRot += 0.40f * slump;
                    hull.getChild("arm_l").xRot += 0.65f * slump;
                    hull.getChild("arm_r").xRot += 0.55f * slump;
                    hull.getChild("core").zRot += 1.8f * fold;
                }
                default -> {
                    // RIVET_GUARD, SLAG_THROWER, BASTION, BORER: articulated knee-collapse & torso slump
                    body.y += 7.8f * fold;
                    kneelLeg(body, "l", fold);
                    kneelLeg(body, "r", fold * 0.85f);
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += 0.85f * slump;
                    torso.zRot += 0.28f * slump + jitter;
                    torso.getChild("head").xRot += 0.38f * slump;
                    torso.getChild("arm_l").xRot += 0.45f * slump;
                    torso.getChild("arm_r").xRot += 0.55f * slump;
                }
            }
        }

        private static final String[] SPIDER_LEGS={"fl","fr","ml","mr","bl","br"};
        private static void stepSpiderLeg(ModelPart body, String tag, float phase, int side) {
            ModelPart leg = body.getChild("leg_" + tag);
            ModelPart shin = leg.getChild("shin_" + tag);
            leg.yRot += phase * 0.28f;
            float lift = Math.max(0f, phase) * 0.26f;
            leg.zRot += side * -lift;
            shin.zRot += side * lift * 0.75f;
        }

        private static void stepBipedLeg(ModelPart body, String side, float gait, float move) {
            ModelPart thigh = body.getChild("thigh_" + side);
            ModelPart shin = thigh.getChild("shin_" + side);
            ModelPart foot = shin.getChild("foot_" + side);
            float kneeBend = Math.max(0f, -gait) * 0.52f + Math.max(0f, gait) * 0.14f;
            thigh.xRot += gait * 0.56f;
            shin.xRot += kneeBend;
            foot.xRot -= gait * 0.28f + kneeBend * 0.65f;
            if (move < 0.05f) {
                foot.xRot *= 0.2f;
            }
        }

        private static void stepHeavyLeg(ModelPart body, String side, float gait) {
            ModelPart thigh = body.getChild("thigh_" + side);
            ModelPart shin = thigh.getChild("shin_" + side);
            ModelPart foot = shin.getChild("foot_" + side);
            float fold = Math.max(0f, gait) * 0.48f;
            thigh.xRot += gait * 0.44f;
            shin.xRot += fold;
            foot.xRot -= gait * 0.30f + fold * 0.72f;
        }

        private static void kneelLeg(ModelPart body, String side, float amount) {
            ModelPart thigh = body.getChild("thigh_" + side);
            ModelPart shin = thigh.getChild("shin_" + side);
            ModelPart foot = shin.getChild("foot_" + side);
            thigh.xRot -= 0.72f * amount;
            shin.xRot += 1.38f * amount;
            foot.xRot -= 0.62f * amount;
        }
    }
}
