package cn.starfall.blueprint;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Shared rules for the first squad. No global target list and no chunk tickets. */
@EventBusSubscriber(modid=StarfallBlueprint.ID)
public final class BestSquad {
    private BestSquad() {}
    static final String RIVET="BestSquadRivet";
    private static final String GROUP="BestSquadId", HOME="BestSquadHome", DIMENSION="BestSquadDimension";
    private static final String POISE="BestSquadPoise", DECAY="BestSquadDecay", RESIST="BestSquadResist", STUN="BestStaggerUntil";
    static boolean hammer(Entity e) { return e instanceof VaultGuard && e.getType()==VaultGuard.HAMMER.get(); }
    static boolean sapper(Entity e) { return e instanceof SalvageBot bot && !bot.sentry(); }
    static boolean member(Entity e) { return e instanceof BestLegion unit && unit.squad!=null || hammer(e) || sapper(e); }
    static boolean participant(Entity e) { return member(e) || e instanceof BestLegion unit && unit.special!=null; }
    static void breakdown(BestLegion unit) {
        unit.getPersistentData().putInt(POISE,0);
        unit.getPersistentData().putLong(RESIST,unit.level().getGameTime()+120);
        unit.stagger(60);
    }
    static boolean friendly(Entity e) {
        return e instanceof BestLegion || e instanceof FurnaceWarden || e instanceof FurnaceRepairDrone || e instanceof FurnaceTurret || hammer(e) || sapper(e);
    }
    static void assign(Mob unit,UUID id,Vec3 slot) {
        var data=unit.getPersistentData();data.putUUID(GROUP,id);data.putLong(HOME,BlockPos.containing(slot).asLong());
        data.putString(DIMENSION,unit.level().dimension().location().toString());
    }
    static Vec3 anchor(Mob unit) {
        var data=unit.getPersistentData();
        return data.hasUUID(GROUP) && data.getString(DIMENSION).equals(unit.level().dimension().location().toString())
                ? Vec3.atBottomCenterOf(BlockPos.of(data.getLong(HOME))):null;
    }
    static boolean sameGroup(Mob a,Mob b) {
        var x=a.getPersistentData();var y=b.getPersistentData();
        return x.hasUUID(GROUP)?y.hasUUID(GROUP) && x.getUUID(GROUP).equals(y.getUUID(GROUP)):!y.hasUUID(GROUP);
    }
    static LivingEntity body(LivingEntity e) {
        if (e instanceof Player && e.getVehicle() instanceof LivingEntity mount && (mount instanceof BestMechEntity || mount instanceof IndustrialMech)) return mount;
        return e;
    }
    static boolean valid(Mob mob,LivingEntity e) {
        if (e==null || friendly(e) || e.level()!=mob.level() || !e.isAlive() || e.isRemoved() || e.isSpectator()
                || !e.isAttackable() || e.isInvulnerable() || mob.isAlliedTo(e) || !mob.level().hasChunkAt(e.blockPosition())
                || !BestAssault.allowed(mob,e)) return false;
        if (e instanceof BestMechEntity || e instanceof IndustrialMech) {
            if (e instanceof BestMechEntity m && m.wrecked() || e instanceof IndustrialMech light && light.wrecked()) return false;
            return e.getControllingPassenger() instanceof Player p && CombatTargets.allowed(mob,p);
        }
        return CombatTargets.allowed(mob,e);
    }
    static boolean clear(Entity observer,Vec3 from,Vec3 to) {
        return BestMechMissile.chunksLoaded(observer.level(),from,to) && observer.level().clip(new ClipContext(from,to,
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,observer)).getType()==HitResult.Type.MISS;
    }
    static boolean stunned(LivingEntity unit) {
        return unit instanceof BestLegion legion ? legion.staggered() : unit.level().getGameTime()<unit.getPersistentData().getLong(STUN);
    }
    static void shield(LivingEntity unit,boolean rush) {
        if (unit.level().getGameTime()<unit.getPersistentData().getLong(RESIST) || stunned(unit)) return;
        impact(unit,rush?100:55);
        if (!stunned(unit)) interrupt(unit,14);
    }
    private static void interrupt(LivingEntity unit,int ticks) {
        if (unit instanceof BestLegion legion) legion.stagger(ticks);
        else {
            unit.getPersistentData().putLong(STUN,unit.level().getGameTime()+ticks);
            if (unit instanceof VaultGuard guard) guard.interruptHammer();
            if (unit instanceof Mob mob) { mob.setTarget(null);mob.getNavigation().stop(); }
        }
    }
    static void impact(LivingEntity unit,int points) {
        if (!participant(unit) || !(unit.level() instanceof ServerLevel level) || !unit.isAlive()) return;
        var data=unit.getPersistentData();long now=level.getGameTime();
        if (now<data.getLong(RESIST) || stunned(unit)) return;
        int total=points+(now<data.getLong(DECAY)?data.getInt(POISE):0);
        data.putLong(DECAY,now+80);
        if (total<100) { data.putInt(POISE,total);return; }
        int ticks=hammer(unit)?40:unit instanceof BestLegion u && u.kind()==BestLegion.Kind.SAW_SPIDER?60:48;
        data.putInt(POISE,0);data.putLong(RESIST,now+ticks+60);
        interrupt(unit,ticks);
        unit.playSound(net.minecraft.sounds.SoundEvents.IRON_GOLEM_HURT,.9f,1.45f);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,unit.getX(),unit.getY()+unit.getBbHeight()*.55,unit.getZ(),14,.3,.3,.3,.08);
    }
    // Signals carry only a frozen position. Hidden actors are never handed to the target selector.
    static void noise(ServerLevel level,Vec3 point,int radius,int life,LivingEntity source) {
        if (source instanceof Player p && (p.isCreative() || p.isSpectator())) return;
        for (var wing:level.getEntitiesOfClass(BestLegion.class,new AABB(point,point).inflate(radius),
                u->u.kind()==BestLegion.Kind.RECON_WING && u.squad!=null && u.distanceToSqr(point)<=radius*radius)) {
            if (source!=null && wing.isAlliedTo(source)) continue;
            if (clear(wing,wing.getEyePosition(),point)) wing.squad.signal(point,life);
        }
    }
    @SubscribeEvent public static void explosion(ExplosionEvent.Detonate event) {
        var blast=event.getExplosion();
        for (var e:event.getAffectedEntities()) if (e instanceof BestLegion unit && (unit.special!=null || unit.commander!=null)) {
            unit.incomingBlast=blast.center();unit.blastTick=unit.level().getGameTime();
        }
        if (event.getLevel() instanceof ServerLevel level && blast.radius()>=3 && !friendly(blast.getIndirectSourceEntity()))
            noise(level,blast.center(),24,36,blast.getIndirectSourceEntity());
    }
    // Map 1200 effective hull points to vanilla's 1024 attribute ceiling after armor reductions.
    @SubscribeEvent public static void delugeHealth(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof BestLegion u && u.commander!=null && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            event.setNewDamage(event.getNewDamage()*u.hullScale());
    }
    @SubscribeEvent public static void attacked(LivingDamageEvent.Post event) {
        var victim=event.getEntity();
        if (!participant(victim) || !(victim.level() instanceof ServerLevel level) || event.getNewDamage()<=0) return;
        var source=event.getSource();
        if (source.is(DamageTypeTags.IS_EXPLOSION)) impact(victim,65);
        if (!(source.getEntity() instanceof LivingEntity attacker) || friendly(attacker)) return;
        var data=victim.getPersistentData();long now=level.getGameTime();
        boolean repeat=data.hasUUID("SquadAttacker") && attacker.getUUID().equals(data.getUUID("SquadAttacker")) && now<data.getLong("SquadRepeat");
        data.putUUID("SquadAttacker",attacker.getUUID());data.putLong("SquadRepeat",now+60);
        if (attacker.isInvisible() && !repeat && attacker.distanceToSqr(victim)>144) return;
        if (now<data.getLong("SquadAlert")) return;
        data.putLong("SquadAlert",now+8);
        noise(level,attacker.getEyePosition(),repeat?32:16,32,attacker);
    }
    @SubscribeEvent public static void exposed(LivingIncomingDamageEvent event) {
        var victim=event.getEntity();
        if (participant(victim) && stunned(victim) && victim.getPersistentData().getLong(RESIST)>victim.level().getGameTime()
                && event.getSource().getEntity() instanceof Player && BestOrdnance.coreHit(victim,event.getSource()))
            event.setAmount(event.getAmount()*1.25f);
    }
    private static boolean rivet(Entity e) { return e instanceof Arrow && e.getPersistentData().getBoolean(RIVET); }
    @SubscribeEvent public static void projectile(EntityTickEvent.Pre event) {
        var e=event.getEntity();
        if (!(e.level() instanceof ServerLevel) || !rivet(e)) return;
        if (e.tickCount>=13 || e.getDeltaMovement().lengthSqr()<.01 || !BestMechMissile.chunksLoaded(e.level(),e.position(),e.position().add(e.getDeltaMovement()))) {
            e.discard(); event.setCanceled(true);
        }
    }
    @SubscribeEvent public static void collision(ProjectileImpactEvent event) {
        var shot=event.getProjectile();
        if (shot.level().isClientSide || !rivet(shot)) return;
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity target)
                || !(shot.getOwner() instanceof BestLegion gunner) || !valid(gunner,body(target))) {
            event.setCanceled(true);shot.discard();
        }
    }
}
