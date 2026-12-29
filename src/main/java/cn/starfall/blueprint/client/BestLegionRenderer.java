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

/** Articulated multi-joint renderer for the 10 Best Rogue Mechanical Legion units, with emissive scanner/core eyes. */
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

    @Override
    protected float getFlipDegrees(BestLegion entity) {
        return kind == Kind.DELUGE || kind == Kind.SIEGE_CARRIER ? 0.0f : super.getFlipDegrees(entity);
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
            float yawRad = Mth.clamp(yaw, -65f, 65f) * Mth.DEG_TO_RAD;
            float pitchRad = Mth.clamp(pitch, -40f, 40f) * Mth.DEG_TO_RAD;
            float move = Math.min(1.0f, speed);
            float breathe = Mth.sin(age * 0.11f);
            float hurtJitter = entity.hurtTime > 0 ? Mth.sin(entity.hurtTime * 1.8f) * entity.hurtTime * 0.012f : 0f;

            ModelPart body = root.getChild("body");
            body.zRot += hurtJitter;

            switch (kind) {
                case SAW_SPIDER -> {
                    body.y += Math.abs(Mth.sin(walk * 1.1f)) * move * 0.6f + breathe * 0.18f;
                    ModelPart head = body.getChild("head");
                    head.yRot += yawRad * 0.65f;
                    head.xRot += pitchRad * 0.5f;
                    body.getChild("core").xRot += breathe * 0.04f;
                    // Continuous twin circular saw rotation
                    float spin = age * 0.62f;
                    body.getChild("arm_l").getChild("saw_l").xRot += spin;
                    body.getChild("arm_r").getChild("saw_r").xRot += spin;
                    // Alternating diagonal 4-leg spider gait
                    float g1 = Mth.sin(walk * 1.15f) * move;
                    float g2 = -g1;
                    stepSpiderLeg(body, "fl", g1, -1);
                    stepSpiderLeg(body, "br", g1, 1);
                    stepSpiderLeg(body, "fr", g2, 1);
                    stepSpiderLeg(body, "bl", g2, -1);
                }
                case THUNDER_MINE -> {
                    float roll = walk * 0.75f;
                    body.getChild("wheel_l").xRot += roll;
                    body.getChild("wheel_r").xRot += roll;
                    body.y += Math.abs(Mth.sin(roll * 2.0f)) * move * 0.35f;
                    body.getChild("beacon").y += breathe * 0.25f;
                }
                case RECON_WING -> {
                    body.y += Mth.sin(age * 0.14f) * 1.35f;
                    body.zRot += Mth.clamp(-yaw * 0.008f, -0.28f, 0.28f);
                    body.xRot += move * 0.16f + Mth.cos(age * 0.11f) * 0.04f;
                    float flex = Mth.sin(age * 0.12f) * 0.05f;
                    body.getChild("wing_l").zRot -= flex;
                    body.getChild("wing_r").zRot += flex;
                    ModelPart sensor = body.getChild("head");
                    sensor.yRot += yawRad;
                    sensor.xRot += pitchRad * 0.8f;
                }
                case RIVET_GUARD -> {
                    float gait = Mth.cos(walk * 0.72f) * move;
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += breathe * 0.02f;
                    torso.yRot += gait * 0.06f;
                    ModelPart head = torso.getChild("head");
                    head.yRot += yawRad;
                    head.xRot += pitchRad;
                    torso.getChild("arm_r").xRot += pitchRad * 0.55f - gait * 0.15f;
                    torso.getChild("arm_l").xRot += gait * 0.28f;
                    body.getChild("leg_l").xRot += gait * 0.65f;
                    body.getChild("leg_r").xRot -= gait * 0.65f;
                }
                case SLAG_THROWER -> {
                    float gait = Mth.cos(walk * 0.62f) * move;
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += breathe * 0.025f;
                    torso.getChild("tanks").y += breathe * 0.15f;
                    ModelPart head = torso.getChild("head");
                    head.yRot += yawRad * 0.85f;
                    head.xRot += pitchRad * 0.7f;
                    torso.getChild("arm_r").xRot += pitchRad * 0.5f - gait * 0.12f;
                    torso.getChild("arm_l").xRot += gait * 0.22f;
                    body.getChild("leg_l").xRot += gait * 0.52f;
                    body.getChild("leg_r").xRot -= gait * 0.52f;
                }
                case SKYLANCER -> {
                    float gait = Mth.cos(walk * 0.64f) * move;
                    body.getChild("leg_l").xRot += gait * 0.52f;
                    body.getChild("leg_r").xRot -= gait * 0.52f;
                    ModelPart turret = body.getChild("turret");
                    turret.yRot += yawRad;
                    turret.getChild("guns").xRot += Mth.clamp(pitchRad * 0.75f, -0.55f, 0.35f);
                    // Continuously spinning top surveillance radar
                    turret.getChild("radar").yRot += age * 0.16f;
                }
                case BASTION -> {
                    float gait = Mth.cos(walk * 0.52f) * move;
                    body.y += Math.abs(gait) * 0.55f;
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += breathe * 0.015f;
                    torso.yRot += gait * 0.05f;
                    ModelPart head = torso.getChild("head");
                    head.yRot += yawRad * 0.75f;
                    head.xRot += pitchRad * 0.5f;
                    torso.getChild("arm_l").xRot += gait * 0.08f;
                    torso.getChild("arm_r").xRot -= gait * 0.18f;
                    // Rear exposed hydraulic pistons oscillate visibly
                    torso.getChild("pistons").y += Mth.sin(age * 0.22f) * 0.65f;
                    body.getChild("leg_l").xRot += gait * 0.44f;
                    body.getChild("leg_r").xRot -= gait * 0.44f;
                }
                case BORER -> {
                    float gait = Mth.cos(walk * 0.62f) * move;
                    body.y += Math.abs(gait) * 0.65f;
                    ModelPart torso = body.getChild("torso");
                    torso.xRot += breathe * 0.02f + move * 0.08f;
                    ModelPart head = torso.getChild("head");
                    head.yRot += yawRad * 0.65f;
                    head.xRot += pitchRad * 0.45f;
                    // Both giant stepped conical drills spin continuously
                    float drillSpin = age * 0.42f;
                    ModelPart armL = torso.getChild("arm_l");
                    ModelPart armR = torso.getChild("arm_r");
                    armL.xRot -= gait * 0.24f;
                    armR.xRot += gait * 0.24f;
                    armL.getChild("drill_l").zRot += drillSpin;
                    armR.getChild("drill_r").zRot -= drillSpin;
                    body.getChild("leg_l").xRot += gait * 0.50f;
                    body.getChild("leg_r").xRot -= gait * 0.50f;
                }
                case SIEGE_CARRIER -> {
                    body.y += Mth.sin(age * 0.35f) * (0.08f + move * 0.16f);
                    ModelPart turret = body.getChild("turret");
                    turret.yRot += yawRad;
                    turret.getChild("barrel").xRot += Mth.clamp(pitchRad * 0.5f, -0.40f, 0.25f);
                    float spadeSettle = (1.0f - move) * 0.12f;
                    body.getChild("spade_l").xRot += spadeSettle;
                    body.getChild("spade_r").xRot += spadeSettle;
                }
                case DELUGE -> {
                    float gait = Mth.sin(walk * 0.50f) * move;
                    body.y += Math.abs(gait) * 0.75f;
                    body.zRot += gait * 0.035f;
                    ModelPart hull = body.getChild("hull");
                    hull.xRot += breathe * 0.018f;
                    hull.yRot += gait * 0.03f;
                    hull.getChild("core").zRot += breathe * 0.08f;
                    ModelPart head = hull.getChild("head");
                    head.yRot += Mth.clamp(yawRad, -0.85f, 0.85f);
                    head.xRot += pitchRad * 0.6f;
                    ModelPart armL = hull.getChild("arm_l");
                    ModelPart armR = hull.getChild("arm_r");
                    armL.xRot += gait * 0.20f + pitchRad * 0.35f;
                    armR.xRot -= gait * 0.20f - pitchRad * 0.35f;
                    // Continuous rotary minigun barrel spin
                    armL.getChild("minigun").zRot += age * 0.34f;
                    // Articulated reverse-joint heavy war-mech stride
                    stepHeavyLeg(body, "l", gait);
                    stepHeavyLeg(body, "r", -gait);
                }
            }
        }

        private static void stepSpiderLeg(ModelPart body, String tag, float phase, int side) {
            ModelPart leg = body.getChild("leg_" + tag);
            ModelPart shin = leg.getChild("shin_" + tag);
            leg.yRot += phase * 0.26f;
            float lift = Math.max(0f, phase) * 0.22f;
            leg.zRot += side * -lift;
            shin.zRot += side * lift * 0.7f;
        }

        private static void stepHeavyLeg(ModelPart body, String side, float gait) {
            ModelPart thigh = body.getChild("thigh_" + side);
            ModelPart shin = thigh.getChild("shin_" + side);
            ModelPart foot = shin.getChild("foot_" + side);
            float fold = Math.max(0f, gait) * 0.45f;
            thigh.xRot += gait * 0.42f;
            shin.xRot += fold;
            foot.xRot -= gait * 0.30f + fold * 0.72f;
        }
    }
}
