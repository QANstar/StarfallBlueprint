package cn.starfall.blueprint.client;

import cn.starfall.blueprint.IndustrialMech;
import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static cn.starfall.blueprint.client.BestMechGeometry.Material.*;

/** Authentic Best Engineering compact bipedal pioneer walker rendered with the unified mech material atlas. */
public final class IndustrialRenderer extends MobRenderer<IndustrialMech, IndustrialRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(StarfallBlueprint.ID, "best_industrial_mech"), "main");

    public IndustrialRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(LAYER)), 0.85f);
    }

    @Override protected void scale(IndustrialMech entity, PoseStack pose, float partialTick) {
        pose.scale(1.48f, 1.48f, 1.48f);
    }

    @Override public ResourceLocation getTextureLocation(IndustrialMech entity) {
        return BestMechModel.PALETTE_TEXTURE;
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Pelvis & central frame (floor is Y=24 in entity model coordinates, forward is -Z)
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0, 12, 0));
        // Chassis floor, graphite frame & side gunwales
        part(body, "chassis_base", GRAPHITE, -6.5f, -1.5f, -6.5f, 13, 3.5f, 13);
        part(body, "side_l", YELLOW, -7.2f, -4.5f, -5.5f, 1.8f, 4.0f, 11.0f);
        part(body, "side_r", YELLOW, 5.4f, -4.5f, -5.5f, 1.8f, 4.0f, 11.0f);
        part(body, "side_trim_l", GRAPHITE, -7.5f, -3.5f, -4.5f, 0.6f, 2.0f, 9.0f);
        part(body, "side_trim_r", GRAPHITE, 6.9f, -3.5f, -4.5f, 0.6f, 2.0f, 9.0f);

        // Sloped front prow cowl + recessed cyan optical sensor + hazard bumper
        PartDefinition cowl = body.addOrReplaceChild("cowl", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -1.5f, -6.5f, 0.24f, 0, 0));
        part(cowl, "cowl_plate", YELLOW, -6.2f, -4.5f, -2.6f, 12.4f, 5.5f, 3.0f);
        part(cowl, "cowl_bumper", BLACK, -6.6f, -0.5f, -3.2f, 13.2f, 1.8f, 1.4f);
        part(cowl, "cowl_visor_bg", BLACK, -4.8f, -3.6f, -2.9f, 9.6f, 2.4f, 0.6f);
        part(cowl, "cowl_visor", GLASS, -4.2f, -3.2f, -3.1f, 8.4f, 1.6f, 0.4f);
        part(cowl, "cowl_eye", CYAN_LAMP, -3.4f, -2.7f, -3.3f, 6.8f, 0.6f, 0.3f);

        // Rear power core, on-board smelter pack & modular cargo panniers
        part(body, "back_frame", GRAPHITE, -6.0f, -10.5f, 4.5f, 12.0f, 11.0f, 4.2f);
        part(body, "back_cap", YELLOW, -5.4f, -12.0f, 4.0f, 10.8f, 2.2f, 5.2f);
        part(body, "core_slot", BLACK, -2.8f, -9.2f, 8.2f, 5.6f, 7.2f, 1.2f);
        part(body, "core_glow", CYAN_LAMP, -1.8f, -8.4f, 8.8f, 3.6f, 5.6f, 0.8f);
        part(body, "smelt_vent_l", AMBER_LAMP, -5.2f, -8.5f, 8.5f, 1.4f, 3.0f, 0.6f);
        part(body, "smelt_vent_r", AMBER_LAMP, 3.8f, -8.5f, 8.5f, 1.4f, 3.0f, 0.6f);
        // Compact side cargo boxes
        part(body, "pannier_l", NAVY, -8.2f, -7.8f, 3.2f, 2.6f, 5.8f, 5.2f);
        part(body, "pannier_r", NAVY, 5.6f, -7.8f, 3.2f, 2.6f, 5.8f, 5.2f);
        part(body, "pannier_latch_l", SILVER, -8.5f, -5.4f, 4.8f, 0.5f, 1.4f, 2.0f);
        part(body, "pannier_latch_r", SILVER, 8.0f, -5.4f, 4.8f, 0.5f, 1.4f, 2.0f);

        // Open roll-cage pillars & overhead mining headlamp bar (hidden in 1st person to keep view 100% clear)
        PartDefinition canopy = body.addOrReplaceChild("canopy", CubeListBuilder.create(), PartPose.ZERO);
        part(canopy, "pillar_l", GRAPHITE, -6.2f, -16.5f, 2.2f, 1.5f, 12.5f, 2.4f);
        part(canopy, "pillar_r", GRAPHITE, 4.7f, -16.5f, 2.2f, 1.5f, 12.5f, 2.4f);
        part(canopy, "roof_bar", YELLOW, -6.4f, -18.0f, -2.4f, 12.8f, 1.8f, 6.8f);
        part(canopy, "roof_rail", STEEL, -5.6f, -18.6f, -1.6f, 11.2f, 0.8f, 5.0f);
        part(canopy, "lamp_housing_l", BLACK, -5.2f, -17.6f, -3.4f, 2.6f, 1.6f, 1.2f);
        part(canopy, "lamp_housing_r", BLACK, 2.6f, -17.6f, -3.4f, 2.6f, 1.6f, 1.2f);
        part(canopy, "headlamp_l", AMBER_LAMP, -4.8f, -17.3f, -3.7f, 1.8f, 1.0f, 0.5f);
        part(canopy, "headlamp_r", AMBER_LAMP, 3.0f, -17.3f, -3.7f, 1.8f, 1.0f, 0.5f);

        // Articulated bipedal industrial legs
        buildLeg(root, "left_leg", -4.2f);
        buildLeg(root, "right_leg", 4.2f);

        // Right Arm: Interchangeable Tool Mount (Rotary Drill / Phase Harvester / Excavator)
        PartDefinition rightArm = body.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(8.2f, -6.5f, 0.0f));
        part(rightArm, "r_shoulder", YELLOW, -0.8f, -2.4f, -2.8f, 3.8f, 4.4f, 5.6f);
        part(rightArm, "r_joint", STEEL, 0.2f, 1.4f, -1.5f, 2.2f, 3.5f, 3.0f);
        part(rightArm, "r_forearm", GRAPHITE, -0.4f, 3.2f, -6.8f, 3.4f, 3.4f, 7.6f);
        part(rightArm, "r_guard", YELLOW, -0.8f, 2.8f, -7.2f, 4.2f, 1.4f, 5.5f);

        // Head 1: Standard Rotary Rock Drill
        PartDefinition drill = rightArm.addOrReplaceChild("drill", CubeListBuilder.create(), PartPose.offset(1.3f, 4.9f, -7.2f));
        part(drill, "drill_base", STEEL, -1.6f, -1.6f, -2.0f, 3.2f, 3.2f, 2.2f);
        part(drill, "drill_mid", SILVER, -1.1f, -1.1f, -4.2f, 2.2f, 2.2f, 2.4f);
        part(drill, "drill_tip", STEEL, -0.6f, -0.6f, -6.2f, 1.2f, 1.2f, 2.2f);
        part(drill, "drill_flute_a", GRAPHITE, -1.9f, -0.4f, -3.4f, 3.8f, 0.8f, 1.4f);
        part(drill, "drill_flute_b", GRAPHITE, -0.4f, -1.9f, -3.4f, 0.8f, 3.8f, 1.4f);

        // Head 2: Phase Harvester / Heavy Phase Harvester Emitter (replaces drill when installed!)
        PartDefinition phase = rightArm.addOrReplaceChild("phase_emitter", CubeListBuilder.create(), PartPose.offset(1.3f, 4.9f, -7.2f));
        part(phase, "phase_shroud", NAVY, -2.1f, -2.1f, -3.2f, 4.2f, 4.2f, 3.6f);
        part(phase, "phase_collar", GRAPHITE, -1.8f, -1.8f, -4.4f, 3.6f, 3.6f, 1.4f);
        part(phase, "phase_core", CYAN_LAMP, -0.95f, -0.95f, -6.4f, 1.9f, 1.9f, 4.4f);
        part(phase, "phase_ring", CYAN_LAMP, -1.75f, -1.75f, -6.0f, 3.5f, 3.5f, 0.7f);
        part(phase, "phase_prong_l", SILVER, -2.5f, -0.65f, -8.4f, 0.85f, 1.3f, 5.4f);
        part(phase, "phase_prong_r", SILVER, 1.65f, -0.65f, -8.4f, 0.85f, 1.3f, 5.4f);
        part(phase, "phase_tip_l", CYAN_LAMP, -2.4f, -0.45f, -8.8f, 0.65f, 0.9f, 0.7f);
        part(phase, "phase_tip_r", CYAN_LAMP, 1.75f, -0.45f, -8.8f, 0.65f, 0.9f, 0.7f);
        PartDefinition heavyPhase = phase.addOrReplaceChild("heavy_phase", CubeListBuilder.create(), PartPose.ZERO);
        part(heavyPhase, "heavy_rail_t", YELLOW, -1.4f, -2.75f, -9.2f, 2.8f, 0.85f, 6.4f);
        part(heavyPhase, "heavy_rail_b", STEEL, -1.4f, 1.9f, -9.2f, 2.8f, 0.85f, 6.4f);
        part(heavyPhase, "heavy_cap_l", AMBER_LAMP, -2.9f, -1.6f, -5.2f, 0.7f, 3.2f, 2.8f);
        part(heavyPhase, "heavy_cap_r", AMBER_LAMP, 2.2f, -1.6f, -5.2f, 0.7f, 3.2f, 2.8f);

        // Head 3: Industrial Excavator Bucket (when excavator arm is installed)
        PartDefinition excavator = rightArm.addOrReplaceChild("excavator", CubeListBuilder.create(), PartPose.offset(1.3f, 4.9f, -7.2f));
        part(excavator, "scoop_back", GRAPHITE, -2.6f, -2.0f, -1.8f, 5.2f, 4.0f, 1.8f);
        part(excavator, "scoop_bot", YELLOW, -2.6f, 1.2f, -6.0f, 5.2f, 0.9f, 4.4f);
        part(excavator, "scoop_side_l", YELLOW, -2.8f, -1.8f, -5.6f, 0.8f, 3.8f, 4.0f);
        part(excavator, "scoop_side_r", YELLOW, 2.0f, -1.8f, -5.6f, 0.8f, 3.8f, 4.0f);
        part(excavator, "scoop_teeth", SILVER, -2.4f, 1.4f, -7.0f, 4.8f, 0.7f, 1.2f);

        // Left Arm: Heavy Hydraulic Utility Claw + Geological Sonar Pod (Mode 2 & 3)
        PartDefinition leftArm = body.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(-8.2f, -6.5f, 0.0f));
        part(leftArm, "l_shoulder", YELLOW, -3.0f, -2.4f, -2.8f, 3.8f, 4.4f, 5.6f);
        part(leftArm, "l_joint", STEEL, -2.4f, 1.4f, -1.5f, 2.2f, 3.5f, 3.0f);
        part(leftArm, "l_forearm", GRAPHITE, -3.0f, 3.2f, -6.8f, 3.4f, 3.4f, 7.6f);
        part(leftArm, "l_claw_top", SILVER, -2.5f, 2.6f, -11.4f, 2.4f, 1.2f, 4.8f);
        part(leftArm, "l_claw_bot", STEEL, -2.5f, 5.8f, -11.0f, 2.4f, 1.2f, 4.4f);
        part(leftArm, "sonar_pod", NAVY, -3.8f, 2.4f, -5.8f, 1.2f, 2.8f, 3.8f);
        part(leftArm, "sonar_lens", CYAN_LAMP, -4.1f, 3.0f, -5.2f, 0.5f, 1.6f, 2.4f);

        return LayerDefinition.create(mesh, 128, 128);
    }

    private static void buildLeg(PartDefinition root, String name, float xOffset) {
        PartDefinition leg = root.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(xOffset, 13.0f, 0.0f));
        part(leg, "hip", BLACK, -2.0f, -1.0f, -2.0f, 4.0f, 4.2f, 4.0f);
        part(leg, "piston", SILVER, -1.2f, 2.5f, 0.5f, 2.4f, 5.8f, 2.0f);
        part(leg, "shin", YELLOW, -2.2f, 3.2f, -2.4f, 4.4f, 5.5f, 3.6f);
        part(leg, "knee_pad", GRAPHITE, -2.4f, 3.6f, -2.8f, 4.8f, 2.4f, 1.2f);
        part(leg, "foot", RUBBER, -2.6f, 8.4f, -4.0f, 5.2f, 2.6f, 7.4f);
        part(leg, "toe", STEEL, -2.4f, 9.2f, -4.6f, 4.8f, 1.8f, 1.2f);
    }

    private static void part(PartDefinition parent, String name, BestMechGeometry.Material mat,
                             float x, float y, float z, float w, float h, float d) {
        int u = mat.lamp ? 102 : 2;
        int v = (mat == STEEL || mat == SILVER) ? 72 : 2;
        parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d), PartPose.ZERO);
    }

    public static final class Model extends EntityModel<IndustrialMech> {
        private final ModelPart root, body, canopy, leftLeg, rightLeg, rightArm, drill, phaseEmitter, heavyPhase, excavator, leftArm;
        private final ModelPart headlampL, headlampR, smeltL, smeltR, coreGlow, sonarLens, cowlEye, phaseCore, phaseRing, phaseTipL, phaseTipR;
        private boolean lampOn, smelting, scanning, powered, drilling;

        public Model(ModelPart root) {
            this.root = root;
            this.body = root.getChild("body");
            this.canopy = body.getChild("canopy");
            this.leftLeg = root.getChild("left_leg");
            this.rightLeg = root.getChild("right_leg");
            this.rightArm = body.getChild("right_arm");
            this.drill = rightArm.getChild("drill");
            this.phaseEmitter = rightArm.getChild("phase_emitter");
            this.heavyPhase = phaseEmitter.getChild("heavy_phase");
            this.excavator = rightArm.getChild("excavator");
            this.leftArm = body.getChild("left_arm");
            this.headlampL = canopy.getChild("headlamp_l");
            this.headlampR = canopy.getChild("headlamp_r");
            this.smeltL = body.getChild("smelt_vent_l");
            this.smeltR = body.getChild("smelt_vent_r");
            this.coreGlow = body.getChild("core_glow");
            this.sonarLens = leftArm.getChild("sonar_lens");
            this.cowlEye = body.getChild("cowl").getChild("cowl_eye");
            this.phaseCore = phaseEmitter.getChild("phase_core");
            this.phaseRing = phaseEmitter.getChild("phase_ring");
            this.phaseTipL = phaseEmitter.getChild("phase_tip_l");
            this.phaseTipR = phaseEmitter.getChild("phase_tip_r");
        }

        @Override public void setupAnim(IndustrialMech m, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw, float headPitch) {
            canopy.visible = true;
            powered = m.energy() > 0;
            lampOn = m.headlampOn() && powered;
            smelting = m.smeltProgress() > 0 && powered;
            scanning = m.scanPulse() > 0;
            drilling = m.drilling();

            // Swap right-arm attachment geometry to match installed tool
            int armType = m.armTypeSynced();
            drill.visible = armType == IndustrialMech.ARM_DRILL;
            phaseEmitter.visible = armType == IndustrialMech.ARM_PHASE || armType == IndustrialMech.ARM_HEAVY_PHASE;
            heavyPhase.visible = armType == IndustrialMech.ARM_HEAVY_PHASE;
            excavator.visible = armType == IndustrialMech.ARM_EXCAVATOR;

            float stride = Mth.sin(limbSwing * 0.7f) * limbSwingAmount * 0.72f;
            leftLeg.xRot = stride;
            rightLeg.xRot = -stride;
            body.y = 12.0f + Math.abs(stride) * 0.85f;
            body.xRot = limbSwingAmount * 0.08f;

            // Neutral walking/idle pose — identical across all hotbar modes (arms never bob when switching slots!)
            float aim = Mth.clamp(headPitch * Mth.DEG_TO_RAD * 0.55f, -0.65f, 0.65f);
            rightArm.xRot = -0.14f + stride * 0.25f;
            rightArm.yRot = 0f;
            rightArm.zRot = 0f;
            rightArm.z = 0f;
            leftArm.xRot = -0.14f - stride * 0.25f;
            leftArm.yRot = 0f;
            leftArm.zRot = 0f;
            leftArm.z = 0f;
            drill.zRot = 0f;
            phaseEmitter.zRot = 0f;

            // Continuous left-click mining animation (only while actually holding left-click on a block)
            if (drilling) {
                float progress = m.digProgressSynced() / 100f;
                rightArm.xRot = -0.58f + aim;
                if (phaseEmitter.visible) {
                    rightArm.z = -1.35f + Mth.sin(ageInTicks * 1.6f) * 0.10f;
                    phaseCore.zRot = ageInTicks * (0.22f + progress * 0.35f);
                } else {
                    float vibe = Mth.sin(ageInTicks * 2.8f);
                    rightArm.xRot += vibe * 0.045f;
                    rightArm.z = -1.65f + vibe * 0.35f;
                    drill.zRot = ageInTicks * (1.25f + progress * 0.65f);
                }
            } else {
                phaseCore.zRot = 0f;
            }

            // One-shot melee claw strike / hydraulic shockwave (smooth lunge & return, never toggle-flips)
            int swing = m.swingTick();
            int hand = m.swingHand();
            if (swing > 0) {
                if (hand == IndustrialMech.HAND_LEFT) {
                    float p = 1.0f - Mth.clamp(swing / 10.0f, 0f, 1f);
                    float strike = Mth.sin(p * Mth.PI);
                    leftArm.xRot = Mth.lerp(strike, leftArm.xRot, -1.12f + aim);
                    leftArm.yRot = strike * 0.42f;
                    leftArm.z = -strike * 2.8f;
                } else if (hand == IndustrialMech.HAND_BOTH) {
                    float p = 1.0f - Mth.clamp(swing / 12.0f, 0f, 1f);
                    float slam = Mth.sin(p * Mth.PI);
                    rightArm.xRot = Mth.lerp(slam, rightArm.xRot, -0.78f);
                    leftArm.xRot = Mth.lerp(slam, leftArm.xRot, -0.78f);
                    rightArm.zRot = -slam * 0.45f;
                    leftArm.zRot = slam * 0.45f;
                    rightArm.z = -slam * 1.8f;
                    leftArm.z = -slam * 1.8f;
                }
            }

            // Right-click utility / magnet / sonar pulse action on left utility arm
            int rightAct = m.rightTick();
            if (rightAct > 0 && hand != IndustrialMech.HAND_LEFT && hand != IndustrialMech.HAND_BOTH) {
                float p = 1.0f - Mth.clamp(rightAct / 10.0f, 0f, 1f);
                float lift = Mth.sin(p * Mth.PI);
                leftArm.xRot = Mth.lerp(lift, leftArm.xRot, -0.72f + aim);
                leftArm.z = -lift * 1.5f;
            }
        }

        @Override public void renderToBuffer(PoseStack pose, VertexConsumer buf, int light, int overlay, int color) {
            renderRecursive(root, pose, buf, light, overlay);
        }

        private void renderRecursive(ModelPart part, PoseStack pose, VertexConsumer buf, int light, int overlay) {
            if (!part.visible) return;
            pose.pushPose();
            part.translateAndRotate(pose);
            for (var entry : childMaterials(part)) {
                var child = entry.part();
                if (!child.visible) continue;
                int tint = entry.color();
                int packedLight = entry.glow() ? LightTexture.FULL_BRIGHT : light;
                child.render(pose, buf, packedLight, overlay, tint);
            }
            if (part == root) {
                renderRecursive(body, pose, buf, light, overlay);
                renderRecursive(leftLeg, pose, buf, light, overlay);
                renderRecursive(rightLeg, pose, buf, light, overlay);
            } else if (part == body) {
                renderRecursive(body.getChild("cowl"), pose, buf, light, overlay);
                renderRecursive(canopy, pose, buf, light, overlay);
                renderRecursive(rightArm, pose, buf, light, overlay);
                renderRecursive(leftArm, pose, buf, light, overlay);
            } else if (part == rightArm) {
                renderRecursive(drill, pose, buf, light, overlay);
                renderRecursive(phaseEmitter, pose, buf, light, overlay);
                renderRecursive(excavator, pose, buf, light, overlay);
            } else if (part == phaseEmitter) {
                renderRecursive(heavyPhase, pose, buf, light, overlay);
            }
            pose.popPose();
        }

        private record Piece(ModelPart part, int color, boolean glow) {}

        private java.util.List<Piece> childMaterials(ModelPart part) {
            if (part == body) return java.util.List.of(
                    new Piece(body.getChild("chassis_base"), GRAPHITE.color, false),
                    new Piece(body.getChild("side_l"), YELLOW.color, false),
                    new Piece(body.getChild("side_r"), YELLOW.color, false),
                    new Piece(body.getChild("side_trim_l"), GRAPHITE.color, false),
                    new Piece(body.getChild("side_trim_r"), GRAPHITE.color, false),
                    new Piece(body.getChild("back_frame"), GRAPHITE.color, false),
                    new Piece(body.getChild("back_cap"), YELLOW.color, false),
                    new Piece(body.getChild("core_slot"), BLACK.color, false),
                    new Piece(coreGlow, powered ? CYAN_LAMP.color : GRAPHITE.color, powered),
                    new Piece(smeltL, smelting ? AMBER_LAMP.color : GRAPHITE.color, smelting),
                    new Piece(smeltR, smelting ? AMBER_LAMP.color : GRAPHITE.color, smelting),
                    new Piece(body.getChild("pannier_l"), NAVY.color, false),
                    new Piece(body.getChild("pannier_r"), NAVY.color, false),
                    new Piece(body.getChild("pannier_latch_l"), SILVER.color, false),
                    new Piece(body.getChild("pannier_latch_r"), SILVER.color, false));
            if (part == body.getChild("cowl")) return java.util.List.of(
                    new Piece(part.getChild("cowl_plate"), YELLOW.color, false),
                    new Piece(part.getChild("cowl_bumper"), BLACK.color, false),
                    new Piece(part.getChild("cowl_visor_bg"), BLACK.color, false),
                    new Piece(part.getChild("cowl_visor"), GLASS.color, false),
                    new Piece(cowlEye, powered ? CYAN_LAMP.color : GRAPHITE.color, powered));
            if (part == canopy) return java.util.List.of(
                    new Piece(canopy.getChild("pillar_l"), GRAPHITE.color, false),
                    new Piece(canopy.getChild("pillar_r"), GRAPHITE.color, false),
                    new Piece(canopy.getChild("roof_bar"), YELLOW.color, false),
                    new Piece(canopy.getChild("roof_rail"), STEEL.color, false),
                    new Piece(canopy.getChild("lamp_housing_l"), BLACK.color, false),
                    new Piece(canopy.getChild("lamp_housing_r"), BLACK.color, false),
                    new Piece(headlampL, lampOn ? AMBER_LAMP.color : GLASS.color, lampOn),
                    new Piece(headlampR, lampOn ? AMBER_LAMP.color : GLASS.color, lampOn));
            if (part == leftLeg || part == rightLeg) return java.util.List.of(
                    new Piece(part.getChild("hip"), BLACK.color, false),
                    new Piece(part.getChild("piston"), SILVER.color, false),
                    new Piece(part.getChild("shin"), YELLOW.color, false),
                    new Piece(part.getChild("knee_pad"), GRAPHITE.color, false),
                    new Piece(part.getChild("foot"), RUBBER.color, false),
                    new Piece(part.getChild("toe"), STEEL.color, false));
            if (part == rightArm) return java.util.List.of(
                    new Piece(rightArm.getChild("r_shoulder"), YELLOW.color, false),
                    new Piece(rightArm.getChild("r_joint"), STEEL.color, false),
                    new Piece(rightArm.getChild("r_forearm"), GRAPHITE.color, false),
                    new Piece(rightArm.getChild("r_guard"), YELLOW.color, false));
            if (part == drill) return java.util.List.of(
                    new Piece(drill.getChild("drill_base"), STEEL.color, false),
                    new Piece(drill.getChild("drill_mid"), SILVER.color, false),
                    new Piece(drill.getChild("drill_tip"), STEEL.color, false),
                    new Piece(drill.getChild("drill_flute_a"), GRAPHITE.color, false),
                    new Piece(drill.getChild("drill_flute_b"), GRAPHITE.color, false));
            if (part == phaseEmitter) {
                int phaseGlow = drilling ? 0xffffffff : powered ? CYAN_LAMP.color : GLASS.color;
                boolean glow = powered || drilling;
                return java.util.List.of(
                        new Piece(phaseEmitter.getChild("phase_shroud"), NAVY.color, false),
                        new Piece(phaseEmitter.getChild("phase_collar"), GRAPHITE.color, false),
                        new Piece(phaseCore, phaseGlow, glow),
                        new Piece(phaseRing, powered ? CYAN_LAMP.color : STEEL.color, glow),
                        new Piece(phaseEmitter.getChild("phase_prong_l"), SILVER.color, false),
                        new Piece(phaseEmitter.getChild("phase_prong_r"), SILVER.color, false),
                        new Piece(phaseTipL, phaseGlow, glow),
                        new Piece(phaseTipR, phaseGlow, glow));
            }
            if (part == heavyPhase) return java.util.List.of(
                    new Piece(heavyPhase.getChild("heavy_rail_t"), YELLOW.color, false),
                    new Piece(heavyPhase.getChild("heavy_rail_b"), STEEL.color, false),
                    new Piece(heavyPhase.getChild("heavy_cap_l"), drilling ? 0xffffffff : AMBER_LAMP.color, powered || drilling),
                    new Piece(heavyPhase.getChild("heavy_cap_r"), drilling ? 0xffffffff : AMBER_LAMP.color, powered || drilling));
            if (part == excavator) return java.util.List.of(
                    new Piece(excavator.getChild("scoop_back"), GRAPHITE.color, false),
                    new Piece(excavator.getChild("scoop_bot"), YELLOW.color, false),
                    new Piece(excavator.getChild("scoop_side_l"), YELLOW.color, false),
                    new Piece(excavator.getChild("scoop_side_r"), YELLOW.color, false),
                    new Piece(excavator.getChild("scoop_teeth"), SILVER.color, false));
            if (part == leftArm) return java.util.List.of(
                    new Piece(leftArm.getChild("l_shoulder"), YELLOW.color, false),
                    new Piece(leftArm.getChild("l_joint"), STEEL.color, false),
                    new Piece(leftArm.getChild("l_forearm"), GRAPHITE.color, false),
                    new Piece(leftArm.getChild("l_claw_top"), SILVER.color, false),
                    new Piece(leftArm.getChild("l_claw_bot"), STEEL.color, false),
                    new Piece(leftArm.getChild("sonar_pod"), NAVY.color, false),
                    new Piece(sonarLens, scanning ? 0xffffffff : powered ? CYAN_LAMP.color : GLASS.color, powered || scanning));
            return java.util.List.of();
        }
    }
}
