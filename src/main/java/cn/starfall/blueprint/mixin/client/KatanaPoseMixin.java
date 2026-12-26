package cn.starfall.blueprint.mixin.client;

import cn.starfall.blueprint.client.KatanaMotion;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class KatanaPoseMixin {
    @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
    private void starfall$katana(LivingEntity entity,float walk,float speed,float age,float yaw,float pitch,CallbackInfo ci) {
        if (entity instanceof Player p) KatanaMotion.thirdPerson((HumanoidModel<?>)(Object)this,p,age);
    }
}
