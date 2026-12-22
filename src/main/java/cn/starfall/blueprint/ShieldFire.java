package cn.starfall.blueprint;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Only the raised hull and its crew let allied outbound shots through. Never skip a block hit. */
public final class ShieldFire {
    private ShieldFire() {}

    public static boolean passes(Entity body, Entity shooter, Vec3 from, Vec3 to) {
        if (!(body.getRootVehicle() instanceof BestMechEntity shield) || !shield.shieldRaised()
                || !(shield.getControllingPassenger() instanceof Player pilot) || shooter == null) return false;
        if (!shield.level().isClientSide && !shield.shielding()) return false;
        if (shooter instanceof TamableAnimal pet) shooter = pet.getOwner();
        if (shooter instanceof BestMechEntity mech) shooter = mech.getControllingPassenger();
        if (shooter == null || shooter.isSpectator()) return false;
        boolean cooperative = shooter instanceof Player && shooter.getTeam() == null && pilot.getTeam() == null
                && !shield.shieldTeamOnly() && !(shield.level().isClientSide ? shield.friendlyFireSynced() : shield.combatSystems().friendlyFire());
        if (shooter != pilot && !pilot.isAlliedTo(shooter) && !cooperative) return false;
        Vec3 forward = Vec3.directionFromRotation(0, shield.getYRot());
        double front = shield.getBbWidth() * 1.22;
        return to.subtract(from).dot(forward) > 1e-5 && from.subtract(shield.position()).dot(forward) < front
                && shooter.position().subtract(shield.position()).dot(forward) < front;
    }

}
