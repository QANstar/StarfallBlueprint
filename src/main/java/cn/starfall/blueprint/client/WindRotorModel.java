package cn.starfall.blueprint.client;

import cn.starfall.blueprint.IndustryBlock;
import cn.starfall.blueprint.IndustryBlockEntity;
import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** Three solid, tapered blades, shared by the existing industrial BE renderer. */
final class WindRotorModel {
    private final ModelPart rotor;

    WindRotorModel() {
        MeshDefinition mesh = new MeshDefinition();
        for (int blade = 0; blade < 3; blade++) {
            mesh.getRoot().addOrReplaceChild("blade_" + blade, CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-.55f, .6f, -.35f, 1.1f, 2f, .7f)
                    .texOffs(0, 5).addBox(-.9f, 2.6f, -.3f, 1.8f, 3f, .6f)
                    .texOffs(8, 5).addBox(-.65f, 5.6f, -.25f, 1.3f, 2.5f, .5f)
                    .texOffs(16, 5).addBox(-.4f, 8.1f, -.2f, .8f, 1.4f, .4f)
                    .texOffs(24, 5).addBox(-.3f, 9.5f, -.2f, .6f, .4f, .4f),
                    PartPose.rotation(0, 0, (float) (blade * Math.PI * 2 / 3)));
        }
        rotor = LayerDefinition.create(mesh, 32, 32).bakeRoot();
    }

    void render(IndustryBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null) return;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        // Local north is the nacelle front, matching the four JSON block rotations.
        pose.mulPose(Axis.YP.rotationDegrees(180 - be.facing().toYRot()));
        pose.translate(0, 22.0 / 16, (3.65 - 8) / 16);
        // World time keeps rotation continuous across unloads and avoids per-frame state.
        double time = (be.getLevel().getGameTime() % 24000) + partial;
        rotor.zRot = be.getBlockState().getValue(IndustryBlock.ACTIVE)
                ? (float) Math.toRadians((time * 3) % 360) : 0;
        rotor.render(pose, buffers.getBuffer(RenderType.entitySolid(
                StarfallBlueprint.id("textures/block/industrial/wind_blade.png"))), light, overlay);
        pose.popPose();
    }
}
