package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class BestMechRenderer extends MobRenderer<BestMechEntity, BestMechModel> {
    public BestMechRenderer(EntityRendererProvider.Context context) {
        super(context, new BestMechModel(context.bakeLayer(BestMechModel.LAYER)), .85f);
    }

    @Override public void render(BestMechEntity m, float yaw, float partial, PoseStack pose,
                                 net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        super.render(m, yaw, partial, pose, buffers, light);
        if (!m.shieldSelected() || m.energy() <= 0) return;
        pose.pushPose();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-net.minecraft.util.Mth.rotLerp(partial,m.yRotO,m.getYRot())));
        float w = m.getBbWidth(), h = m.getBbHeight();
        var renderer = net.minecraft.client.Minecraft.getInstance().getBlockRenderer();
        for (int i=-2; i<=2; i++) {
            pose.pushPose();
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(i*32));
            pose.translate(-w*.19, h*(.04+.03*Math.abs(i)), w*.65);
            pose.scale(w*.38f,h*(.92f-.06f*Math.abs(i)),.045f);
            renderer.renderSingleBlock(net.minecraft.world.level.block.Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(),
                    pose,buffers,0xf000f0,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    protected void scale(BestMechEntity entity, PoseStack pose, float partialTick) {
        float scale = cn.starfall.blueprint.BestMechSize.SCALE;
        pose.scale(scale, scale, scale);
        shadowRadius = entity.getBbWidth() * .47f;
    }

    @Override
    public ResourceLocation getTextureLocation(BestMechEntity entity) {
        return BestMechModel.PALETTE_TEXTURE;
    }
}
