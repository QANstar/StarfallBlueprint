package cn.starfall.blueprint.mixin.client;

import cn.starfall.blueprint.NightKatana;
import cn.starfall.blueprint.client.KatanaMotion;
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
        if (entity instanceof Player p && item.is(NightKatana.SWORD.get())
                && KatanaMotion.thirdPersonItem(p,arm,stack,buffers,light)) ci.cancel();
    }
}
