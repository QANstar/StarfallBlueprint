package cn.starfall.blueprint;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageTypes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/** A mounted pilot occupies the hull. Protection follows the live passenger relationship. */
@EventBusSubscriber(modid = StarfallBlueprint.ID)
public final class BestMechCockpit {
    static final class Impacts {
        // Area effects may enumerate both occupants of the same space in either order.
        // Pair only opposite routes in the same tick. Repeated hits on one route remain independent.
        private record Impact(net.minecraft.world.damagesource.DamageType type, int direct, int attacker, Vec3 origin) {}
        private final java.util.Map<Impact, Integer> cockpitHits = new java.util.HashMap<>();
        private long impactTick = Long.MIN_VALUE;
        boolean duplicate(long now, DamageSource source, boolean viaPilot) {
            if (impactTick != now) {
                cockpitHits.clear();
                impactTick = now;
            }
            var direct = source.getDirectEntity();
            var attacker = source.getEntity();
            var impact = new Impact(source.type(), direct == null ? -1 : direct.getId(),
                    attacker == null ? -1 : attacker.getId(), source.getSourcePosition());
            int old = cockpitHits.getOrDefault(impact, 0);
            int direction = viaPilot ? 1 : -1;
            int balance = old + direction;
            if (balance == 0) cockpitHits.remove(impact);
            else cockpitHits.put(impact, balance);
            return old * direction < 0;
        }
    }

    private static BestMechEntity occupiedHull(Entity target) {
        return target instanceof Player && target.getVehicle() instanceof BestMechEntity hull
                && !hull.wrecked() && hull.isAlive() && hull.getControllingPassenger() == target ? hull : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void intercept(LivingIncomingDamageEvent event) {
        var entity = event.getEntity();
        var source = event.getSource();
        if (entity instanceof Player && entity.getVehicle() instanceof IndustrialMech light
                && light.isAlive() && !light.wrecked() && !light.level().isClientSide && light.getControllingPassenger() == entity) {
            if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING)
                    || source.is(DamageTypes.FALL) || source.is(DamageTypes.FLY_INTO_WALL)) {
                event.setCanceled(true);
            } else if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                    && (source.getEntity() != null || source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION))) {
                if (light.sharePilotHit(source, event.getAmount() * .60f)) event.setAmount(event.getAmount() * .40f);
                else event.setCanceled(true);
            }
            return;
        }
        var hull = occupiedHull(entity);
        if (hull == null || hull.level().isClientSide || source.is(DamageTypes.GENERIC_KILL)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.STARVE)) return;
        event.setCanceled(true);
        hull.hurtOccupant(source, event.getAmount());
    }

    @SubscribeEvent
    public static void explosion(ExplosionEvent.Detonate event) {
        // Exclude the passenger before both damage and knockback, including blasts that destroy the hull.
        var targets = event.getAffectedEntities();
        for (var target:targets) if (target instanceof BestMechEntity hull) {
            hull.incomingBlast=event.getExplosion();
            hull.blockedBlast=null;
            hull.blastTick=hull.level().getGameTime();
        }
        targets.removeIf(entity -> {
            if (entity instanceof Player && entity.getVehicle() instanceof IndustrialMech light
                    && light.isAlive() && !light.wrecked() && light.getControllingPassenger() == entity) return targets.contains(light);
            var hull = occupiedHull(entity);
            return hull != null && targets.contains(hull);
        });
    }

    @SubscribeEvent
    public static void impulse(net.neoforged.neoforge.event.level.ExplosionKnockbackEvent event) {
        if (event.getAffectedEntity() instanceof BestMechEntity hull && hull.incomingBlast==event.getExplosion()) {
            if (hull.blockedBlast==event.getExplosion()) event.setKnockbackVelocity(event.getKnockbackVelocity().scale(.1));
            hull.incomingBlast=hull.blockedBlast=null;
        }
    }
    private BestMechCockpit() {}
}
