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
        if (!(event.getSource() instanceof Shot shot) || !(event.getEntity() instanceof BestLegion unit)
                || unit!=shot.target || event.getAmount()<=0) return;
        shot.result=unit.plates.resolve(shot.from,shot.to,shot.profile,event.getAmount());
        event.setAmount(shot.result.hull());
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
        // Commit only after all incoming-damage listeners have accepted the hit.
        if (victim instanceof BestLegion unit && shot.result!=null) {
            unit.plates.commit(shot.result);
            if (rail && shot.result.stopped()) return false;
        }
        if (defender!=null) NEXT.put(defender,now+10);
        return true;
    }
}
