package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BlackDogSoldier;
import cn.starfall.blueprint.BlackFinger;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

final class BlackDogTrooperRenderer<T extends BlackDogSoldier> extends HumanoidMobRenderer<T,HumanoidModel<T>> {
    private static final ResourceLocation LINER=ResourceLocation.withDefaultNamespace("textures/block/black_concrete.png");
    BlackDogTrooperRenderer(EntityRendererProvider.Context context) {
        super(context,new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)),.5f);
        addLayer(new HumanoidArmorLayer<>(this,new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
    }
    @Override public ResourceLocation getTextureLocation(T e) { return LINER; }
    @Override protected float getFlipDegrees(T e) { return e instanceof BlackFinger ? 0:super.getFlipDegrees(e); }
    @Override protected void scale(T e,PoseStack pose,float partial) {
        if (e instanceof BlackFinger) pose.scale(1.16f,1.16f,1.16f);
    }
    @Override public void render(T e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (!e.isInvisible()) super.render(e,yaw,partial,pose,buffers,light);
    }
}
