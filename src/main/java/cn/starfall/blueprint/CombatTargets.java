package cn.starfall.blueprint;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/** Shared by hostile AI, Warden abilities and its deployed guns. */
final class CombatTargets {
    private static final TagKey<EntityType<?>> DEFENDERS = TagKey.create(Registries.ENTITY_TYPE,
            StarfallBlueprint.id("defenders"));

    static boolean allowed(Mob attacker, LivingEntity target) {
        if (target == null || target == attacker || target.level()!=attacker.level() || !target.isAlive()
                || target.isSpectator() || target.isInvulnerable() || !target.isAttackable() || attacker.isAlliedTo(target)
                || target instanceof FurnaceWarden || target instanceof FurnaceTurret || target instanceof FurnaceRepairDrone
                || ((attacker instanceof BestLegion || attacker instanceof FurnaceWarden || attacker instanceof FurnaceTurret)
                        && target instanceof BestLegion))
            return false;
        if (target instanceof Player p) return !p.isCreative();
        // Shulkers also extend AbstractGolem. Don't start fights with other hostile mobs.
        if ((target instanceof AbstractGolem && !(target instanceof Enemy)) || target.getType().is(DEFENDERS)) return true;
        // Other guards and pets become combatants once they engage, not merely by being nearby.
        return target instanceof Mob mob && (mob.getTarget()==attacker || attacker.getLastHurtByMob()==mob);
    }

    static LivingEntity nearest(ServerLevel level, Mob attacker, LivingEntity sensor, double range, boolean requireSight) {
        LivingEntity best=null;
        double closest=range*range;
        for (var candidate : level.getEntitiesOfClass(LivingEntity.class,sensor.getBoundingBox().inflate(range),
                e -> allowed(attacker,e))) {
            double d=sensor.distanceToSqr(candidate);
            if (d>closest || requireSight && !sensor.hasLineOfSight(candidate)) continue;
            closest=d;
            best=candidate;
        }
        return best;
    }

    private CombatTargets() {}
}
