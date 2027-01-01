package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;

final class PhaseRenderer<T extends Mob> extends HumanoidMobRenderer<T,HumanoidModel<T>> {
    PhaseRenderer(EntityRendererProvider.Context context) {
        super(context,new net.minecraft.client.model.PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER),false),.35f);
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
    }
    @Override public void render(T entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        var arms=getModel();
        arms.rightArmPose=arms.leftArmPose=HumanoidModel.ArmPose.EMPTY;
        if (entity instanceof PhaseEcho echo) {
            var arm=echo.getMainArm();
            var action=HumanoidModel.ArmPose.EMPTY;
            if (echo.isUsingItem()) {
                if (echo.getUsedItemHand()==InteractionHand.OFF_HAND) arm=arm.getOpposite();
                if (echo.getUseItem().getItem() instanceof BowItem) action=HumanoidModel.ArmPose.BOW_AND_ARROW;
                if (echo.getUseItem().getItem() instanceof CrossbowItem) action=HumanoidModel.ArmPose.CROSSBOW_CHARGE;
            } else if (CrossbowItem.isCharged(echo.getMainHandItem())) action=HumanoidModel.ArmPose.CROSSBOW_HOLD;
            if (arm==HumanoidArm.RIGHT) arms.rightArmPose=action;
            else arms.leftArmPose=action;
        }
        super.render(entity,yaw,partial,pose,buffers,light);
        if(entity instanceof RunawayEsper boss && boss.isAlive() && !boss.isInvisible())
            PhaseGeometry.rampage(pose,buffers,boss.tickCount+partial,boss.getHealth()<=boss.getMaxHealth()*.5f);
    }
    @Override public ResourceLocation getTextureLocation(T entity) {
        if (entity instanceof PhaseEcho echo && echo.level().getEntity(echo.ownerId()) instanceof AbstractClientPlayer owner)
            return owner.getSkin().texture();
        return StarfallBlueprint.id("textures/entity/runaway_esper.png");
    }
}
