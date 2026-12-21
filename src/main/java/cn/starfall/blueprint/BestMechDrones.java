package cn.starfall.blueprint;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Server-side visual attachments. The mech component state remains authoritative. */
@EventBusSubscriber(modid = StarfallBlueprint.ID)
public final class BestMechDrones {
    public static final int LIMIT = 8;
    static boolean supportDrone(String key) {
        return BestMechSupport.MAINTENANCE_DRONE.equals(key) || BestMechSupport.HEALING_DRONE.equals(key);
    }
    static int count(BestMechEntity mech, Kind kind) {
        return mech.isDroneEnabled(kind) ? mech.droneCountOf(kind) : 0;
    }
    public enum Kind { ATTACK, DEFENSE, MAINTENANCE, HEALING }

    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, StarfallBlueprint.ID);
    public static final DeferredHolder<EntityType<?>, EntityType<BestMechDrone>> TYPE = TYPES.register("best_mech_drone", () -> EntityType.Builder
            .<BestMechDrone>of(BestMechDrone::new, MobCategory.MISC)
            .sized(.65f, .3f).noSave().clientTrackingRange(12).updateInterval(1)
            .build(StarfallBlueprint.id("best_mech_drone").toString()));

    public static void register(IEventBus bus) { TYPES.register(bus); }

    // Entries are explicitly cleared when the owner leaves its level.
    private static final Map<BestMechEntity, BestMechDrone[]> DRONES = new WeakHashMap<>();

    public static boolean installed(BestMechEntity mech, Kind kind) {
        return count(mech, kind) > 0;
    }

    /** Sends an available drone of the given role to fly out to a task position, then return to escort formation. */
    static BestMechDrone dispatch(BestMechEntity mech, Kind kind, net.minecraft.world.phys.Vec3 taskPos, int durationTicks) {
        if (mech.level().isClientSide || taskPos == null) return null;
        BestMechDrone[] drones = DRONES.get(mech);
        if (drones == null) return null;
        int base = kind.ordinal() * (LIMIT + 1);
        int total = count(mech, kind);
        BestMechDrone chosen = null;
        for (int i = 0; i < total; i++) {
            BestMechDrone candidate = drones[base + i];
            if (candidate == null || candidate.isRemoved()) continue;
            if (!candidate.isBusy()) { chosen = candidate; break; }
            if (chosen == null) chosen = candidate;
        }
        if (chosen != null) {
            var delta = taskPos.subtract(mech.position());
            float faceYaw = delta.horizontalDistanceSqr() > 1e-4
                    ? (float) Math.toDegrees(Math.atan2(-delta.x, delta.z))
                    : mech.yBodyRot;
            chosen.assignTask(taskPos, durationTicks, faceYaw);
        }
        return chosen;
    }

    @SubscribeEvent public static void onTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof BestMechEntity mech && !mech.level().isClientSide) reconcile(mech);
    }

    /** Called after the server mech tick, including after component changes or world loading. */
    public static void reconcile(BestMechEntity mech) {
        if (mech.level().isClientSide) return;
        if (mech.isRemoved() || !mech.isAlive()) { clear(mech); return; }
        BestMechDrone[] drones = DRONES.computeIfAbsent(mech, ignored -> new BestMechDrone[Kind.values().length * (LIMIT + 1)]);
        for (Kind kind : Kind.values()) {
            int count = count(mech, kind);
            for (int i = 0; i <= LIMIT; i++) {
                int index = kind.ordinal() * (LIMIT + 1) + i;
                BestMechDrone drone = drones[index];
                if (i >= count) {
                    if (drone != null) drone.discard();
                    drones[index] = null;
                    continue;
                }
                if (drone != null && !drone.isRemoved() && drone.level() == mech.level()) continue;
                drone = TYPE.get().create(mech.level());
                if (drone == null) { drones[index] = null; continue; }
                drone.configure(mech, kind, i);
                drone.setPos(drone.anchor(mech));
                drones[index] = mech.level().addFreshEntity(drone) ? drone : null;
            }
        }
    }

    @SubscribeEvent public static void onLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof BestMechEntity mech) clear(mech);
    }

    private static void clear(BestMechEntity mech) {
        BestMechDrone[] drones = DRONES.remove(mech);
        if (drones != null) for (BestMechDrone drone : drones) if (drone != null) drone.discard();
    }

    private BestMechDrones() {}
}
