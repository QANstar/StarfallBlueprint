package cn.starfall.blueprint.mixin;

import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.ShieldFire;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Filter candidates before nearest-hit selection: never lose another collision in the same tick. */
@Mixin(Projectile.class)
abstract class ProjectileShieldMixin {
    @Inject(method="canHitEntity",at=@At("HEAD"),cancellable=true)
    private void starfall$skipFriendlyShield(Entity candidate, CallbackInfoReturnable<Boolean> result) {
        if (!(candidate.getRootVehicle() instanceof BestMechEntity)) return;
        Projectile shot=(Projectile)(Object)this;
        if (ShieldFire.passes(candidate,shot.getOwner(),shot.position(),shot.position().add(shot.getDeltaMovement())))
            result.setReturnValue(false);
    }
}
