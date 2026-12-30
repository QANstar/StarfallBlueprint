package cn.starfall.blueprint;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Only the raised hull and its crew let outbound player shots through when friendly fire is off. Never skip a block hit. */
public final class ShieldFire {
    private ShieldFire() {}

    public static boolean passes(Entity body, Entity shooter, Vec3 from, Vec3 to) {
        if (!(body.getRootVehicle() instanceof BestMechEntity shield) || !shield.shieldRaised()
                || !(shield.getControllingPassenger() instanceof Player pilot) || shooter == null) return false;
        if (!shield.level().isClientSide && !shield.shielding()) return false;
        if (shooter instanceof TamableAnimal pet) shooter = pet.getOwner();
        if (shooter instanceof BestMechEntity mech) shooter = mech.getControllingPassenger();
        if (shooter == null || shooter.isSpectator()) return false;
        boolean friendlyFire = shield.level().isClientSide ? shield.friendlyFireSynced() : shield.combatSystems().friendlyFire();
        if (shooter != pilot && (!(shooter instanceof Player) || friendlyFire || !shield.allowsOtherShooters())) return false;
        if (shooter!=pilot && (!pilot.isAlliedTo(shooter) || pilot.getTeam()==null
                || shooter.distanceToSqr(shield)>64 || from.distanceToSqr(shield.getBoundingBox().getCenter())>64)) return false;
        Vec3 forward = Vec3.directionFromRotation(0, shield.getYRot());
        double front = shield.getBbWidth() * 1.22;
        return to.subtract(from).dot(forward) > 1e-5 && from.subtract(shield.position()).dot(forward) < front
                && shooter.position().subtract(shield.position()).dot(forward) < front;
    }

}
