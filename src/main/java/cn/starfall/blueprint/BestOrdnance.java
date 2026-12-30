package cn.starfall.blueprint;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

@EventBusSubscriber(modid=StarfallBlueprint.ID)
public final class BestOrdnance {
    enum Profile {
        STANDARD(.8f,1), SNIPER(.65f,2), MISSILE(.7f,2.25f), RAIL(.7f,2.5f), OVERLOAD(.7f,3), BLAST(.65f,1.5f);
        final float absorption,efficiency;
        Profile(float absorption,float efficiency) { this.absorption=absorption; this.efficiency=efficiency; }
    }
    private static final class Shot extends DamageSource {
        final LivingEntity target;
        final Vec3 from,to;
        final Profile profile;
        BestLegionArmor.Result result;
        Shot(net.minecraft.core.Holder<DamageType> type, Player pilot,LivingEntity target,Vec3 from,Vec3 to,Profile profile) {
            super(type,pilot);
            this.target=target; this.from=from; this.to=to; this.profile=profile;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void interceptPlate(LivingIncomingDamageEvent event) {
        var target=event.getEntity();var source=event.getSource();
        if (target.level().isClientSide || event.getAmount()<=0 || !(target instanceof BestLegion || target instanceof FurnaceRepairDrone)) return;
        Vec3 from,to;Profile profile;
        if (source instanceof Shot shot && shot.target==target) {
            from=shot.from;to=shot.to;profile=shot.profile;
        } else if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            from=target instanceof BestLegion u && u.incomingBlast!=null && u.blastTick==u.level().getGameTime()?u.incomingBlast:source.getSourcePosition();
            if (from==null) return;
            to=target.getBoundingBox().getCenter();profile=Profile.BLAST;
        } else if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile p) {
            Vec3 ray=p.getDeltaMovement().normalize();from=p.position().subtract(ray.scale(3));to=p.position().add(ray.scale(8));profile=Profile.STANDARD;
        } else if (source.getDirectEntity() instanceof Player p) {
            from=p.getEyePosition();to=from.add(p.getLookAngle().scale(from.distanceTo(target.position())+3));profile=Profile.STANDARD;
        } else return;
        if (profile==Profile.STANDARD && source.getEntity() instanceof Player pilot && (source instanceof Shot || source.getDirectEntity()!=pilot)
                && (target instanceof BestLegion r && r.kind()==BestLegion.Kind.RIVET_GUARD || target instanceof FurnaceRepairDrone drone && drone.owner==null)) {
            var shield=BestLegionArmor.cover((net.minecraft.world.entity.Mob)target,from,to);
            if (shield!=null && hit(pilot,shield,event.getAmount(),profile,from,to)) { event.setCanceled(true);return; }
        }
        if (!(target instanceof BestLegion unit) || unit.special==null && unit.commander==null && !(source instanceof Shot)) return;
        var result=unit.plates.resolve(from,to,profile,event.getAmount());
        if (source instanceof Shot shot) shot.result=result;
        else unit.pendingPlate=result;
        event.setAmount(result.hull());
    }
    private static final ResourceKey<DamageType> FIRE = key("mech_fire"), AP = key("mech_penetrator");
    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.fromNamespaceAndPath(StarfallBlueprint.ID,name));
    }
    @SubscribeEvent public static void penetration(LivingIncomingDamageEvent event) {
        if (event.getSource().is(AP))
            event.addReductionModifier(DamageContainer.Reduction.ARMOR,(container,reduction)->reduction*.5f);
    }

    static boolean light(LivingEntity e) {
        return e instanceof FurnaceRepairDrone || e instanceof BestLegion unit && switch(unit.kind()) {
            case SAW_SPIDER, THUNDER_MINE, RECON_WING, RIVET_GUARD -> true;
            default -> false;
        };
    }
    static Vec3 origin(DamageSource source) {
        return source instanceof Shot shot ? shot.from : source.getSourcePosition();
    }
    static boolean coreHit(LivingEntity target,DamageSource source) {
        var box=target.getBoundingBox();
        var core=box.deflate(target.getBbWidth()*.23,target.getBbHeight()*.27,target.getBbWidth()*.23);
        if (source instanceof Shot shot) {
            if (shot.profile==Profile.BLAST) return false;
            Vec3 ray=shot.to.subtract(shot.from).normalize();
            return core.clip(shot.from,shot.to.add(ray.scale(target.getBbWidth()))).isPresent();
        }
        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile shot) {
            var ray=shot.getDeltaMovement().normalize();
            return core.clip(shot.position().subtract(ray),shot.position().add(ray.scale(8))).isPresent();
        }
        return source.getDirectEntity() instanceof Player p && core.clip(p.getEyePosition(),p.getEyePosition().add(p.getLookAngle().scale(5))).isPresent();
    }
    static boolean armored(LivingEntity e) {
        return e instanceof FurnaceTurret || e instanceof FurnaceWarden || e instanceof BestLegion && !light(e);
    }

    // One independent rate limit per defending player, including attacks routed via the hull.
    private static final java.util.Map<Player,Long> NEXT = new java.util.WeakHashMap<>();
    static boolean hit(Player pilot,LivingEntity victim,float damage,Profile profile,Vec3 from,Vec3 to) {
        boolean rail=profile==Profile.RAIL || profile==Profile.OVERLOAD;
        boolean piercing=profile==Profile.SNIPER || profile==Profile.MISSILE || rail && armored(victim);
        Player defender = victim instanceof Player p ? p : victim.getControllingPassenger() instanceof Player rider ? rider : null;
        long now = pilot.level().getGameTime();
        if (defender!=null && (!pilot.canHarmPlayer(defender) || defender.isCreative() || defender.isSpectator()
                || now<NEXT.getOrDefault(defender,Long.MIN_VALUE))) return false;
        var type=pilot.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(piercing?AP:FIRE);
        Shot shot=new Shot(type,pilot,victim,from,to,profile);
        if (!victim.hurt(shot,damage)) return false;
        if (BestSquad.participant(victim)) {
            if (rail) BestSquad.impact(victim,100);
            else if (profile==Profile.BLAST) BestSquad.impact(victim,35);
            else if ((profile==Profile.SNIPER || profile==Profile.MISSILE) && coreHit(victim,shot)) BestSquad.impact(victim,65);
        }
        // Commit only after all incoming-damage listeners have accepted the hit.
        if (victim instanceof BestLegion unit && shot.result!=null) {
            unit.plates.commit(shot.result);
            if (rail && shot.result.stopped()) return false;
        }
        if (defender!=null) NEXT.put(defender,now+10);
        return true;
    }
}
