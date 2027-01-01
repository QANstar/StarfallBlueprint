package cn.starfall.blueprint.mixin.client;

import cn.starfall.blueprint.client.KatanaMotion;
import cn.starfall.blueprint.client.FireControlMotion;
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
        if(entity instanceof cn.starfall.blueprint.PhaseEcho) KatanaMotion.thirdPerson((HumanoidModel<?>)(Object)this,entity,age);
        if (entity instanceof Player p) {
            var model=(HumanoidModel<?>)(Object)this;
            KatanaMotion.thirdPerson(model,p,age);
            FireControlMotion.pose(model,p,age-p.tickCount);
        }
    }
}
