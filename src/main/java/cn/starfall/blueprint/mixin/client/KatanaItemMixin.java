package cn.starfall.blueprint.mixin.client;

import cn.starfall.blueprint.NightKatana;
import cn.starfall.blueprint.client.KatanaMotion;
import cn.starfall.blueprint.client.FireControlMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
public abstract class KatanaItemMixin {
    @Inject(method="renderArmWithItem",at=@At("HEAD"),cancellable=true)
    private void starfall$katanaItem(LivingEntity entity,ItemStack item,ItemDisplayContext context,HumanoidArm arm,
                                      PoseStack stack,MultiBufferSource buffers,int light,CallbackInfo ci) {
        if ((entity instanceof Player || entity instanceof cn.starfall.blueprint.PhaseEcho) && item.is(NightKatana.SWORD.get())
                && KatanaMotion.thirdPersonItem(entity,arm,stack,buffers,light)) ci.cancel();
        if(entity instanceof Player p && item.getItem() instanceof cn.starfall.blueprint.BlackDogArmor.FireControl
                && ((ItemInHandLayer<?,?>)(Object)this).getParentModel() instanceof net.minecraft.client.model.ArmedModel model){
            stack.pushPose();
            model.translateToHand(arm,stack);
            stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90));
            stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
            stack.translate(arm==HumanoidArm.RIGHT?.0625:-.0625,.125,-.625);
            FireControlMotion.render(p,arm,item,stack,buffers,light,false);
            stack.popPose();
            ci.cancel();
        }
    }
}
