package cn.starfall.blueprint;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration and server-side launch boundary for the mech explosive launcher. */
public final class BestMechMissiles {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, StarfallBlueprint.ID);
    public static final DeferredHolder<EntityType<?>, EntityType<BestMechMissile>> TYPE = TYPES.register("best_mech_missile",
            () -> EntityType.Builder.<BestMechMissile>of(BestMechMissile::new, MobCategory.MISC)
                    .sized(.25f, .25f).noSave().clientTrackingRange(12).updateInterval(1).build("best_mech_missile"));
    public static final DeferredHolder<EntityType<?>,EntityType<FestivalVolley>> VOLLEY=TYPES.register("festival_volley",
            ()->EntityType.Builder.<FestivalVolley>of(FestivalVolley::new,MobCategory.MISC)
                    .sized(.1f,.1f).noSave().noSummon().fireImmune().clientTrackingRange(14).build("festival_volley"));
    public static void register(IEventBus bus) { TYPES.register(bus); }
    /** Returns false without changing ammunition, power or cooldown when spawning fails. */
    public static boolean launch(ServerPlayer pilot, BestMechEntity mech, Vec3 start, Vec3 direction,
                                 double range, boolean tianpu, boolean friendlyFire, boolean terrainDamage, boolean fireControl,
                                 net.minecraft.world.entity.LivingEntity lock) {
        return launch(pilot, mech, start, direction, start.add(direction.normalize().scale(Math.min(range, 36))),
                range, 0.0, tianpu, friendlyFire, terrainDamage, fireControl, lock);
    }

    public static boolean launch(ServerPlayer pilot, BestMechEntity mech, Vec3 start, Vec3 direction, Vec3 aimPoint,
                                 double range, double extraLoft, boolean tianpu, boolean friendlyFire, boolean terrainDamage, boolean fireControl,
                                 net.minecraft.world.entity.LivingEntity lock) {
        return launch(pilot,mech,start,direction,aimPoint,range,extraLoft,tianpu,friendlyFire,terrainDamage,fireControl,lock,new BestMechMissile.Volley());
    }

    static boolean launch(ServerPlayer pilot, BestMechEntity mech, Vec3 start, Vec3 direction, Vec3 aimPoint,
                          double range, double extraLoft, boolean tianpu, boolean friendlyFire, boolean terrainDamage,
                          boolean fireControl, net.minecraft.world.entity.LivingEntity lock, BestMechMissile.Volley volley) {
        if (pilot.level().isClientSide || mech.level() != pilot.level() || !pilot.isAlive() || pilot.isSpectator()
                || !mech.isAlive() || !mech.qualifiedFor(pilot) || mech.getControllingPassenger() != pilot
                || !Double.isFinite(range) || range <= 0 || !Double.isFinite(direction.lengthSqr()) || direction.lengthSqr() < 1.0e-8
                || !Double.isFinite(start.x) || !Double.isFinite(start.y) || !Double.isFinite(start.z)
                || !pilot.level().hasChunkAt(net.minecraft.core.BlockPos.containing(start))
                || !pilot.level().getWorldBorder().isWithinBounds(net.minecraft.core.BlockPos.containing(start))
                || !pilot.level().mayInteract(pilot, net.minecraft.core.BlockPos.containing(start))) return false;
        var mode = mech.combatSystems().missiles();
        if(mode.round()==BestMissileMode.Round.FIREWORK)
            return FestivalVolley.shell(pilot.level(),start,aimPoint);
        var missile = TYPE.get().create(pilot.level());
        if (missile == null) return false;
        missile.configure(pilot, mech, Math.min(range * 1.45, 130), tianpu, friendlyFire, terrainDamage, fireControl);
        missile.setMode(mode, lock);
        missile.volley=volley;
        missile.setPos(start);

        Vec3 dest = lock != null ? BestLegionArmor.aimPoint(lock,start,mode.round()==BestMissileMode.Round.AP) : aimPoint;
        Vec3 delta = dest.subtract(start);
        double dist = Math.max(1.0, delta.length());
        double speed = switch (mode.round()) { case AP -> 2.4; case BLAST -> 1.95; case CLUSTER -> 1.32; case PULSE -> 1.65; case FIREWORK -> throw new IllegalStateException(); };
        double flightTicks = dist / speed;
        double grav = mode.cruise() ? BestMechMissile.CRUISE_GRAVITY : BestMechMissile.GRAVITY;
        double loft = .5 * grav * (flightTicks + 1) + extraLoft;
        if (mode.cruise() && dist > 10.0) {
            loft = Math.min(0.90, loft + Math.min(0.28, (dist - 10.0) * 0.014));
        }
        Vec3 motion = delta.scale(1.0 / Math.max(0.5, flightTicks)).add(0, loft, 0);
        if (!Double.isFinite(motion.lengthSqr()) || motion.lengthSqr() < 1e-4) {
            motion = direction.normalize().scale(speed);
        }
        missile.setCourse(dest, motion);
        // Leave the inclined rack before diving. Limit rise under a low ceiling.
        Vec3 up = start.add(0,.85,0);
        var roof = mech.level().clip(new net.minecraft.world.level.ClipContext(start,up,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,mech));
        double rise = Math.max(.55,motion.y);
        if (roof.getType() != net.minecraft.world.phys.HitResult.Type.MISS)
            rise = Math.min(rise,Math.max(0,roof.getLocation().y-start.y-.16));
        if (mode.cruise() && lock != null && dist < 13) {
            Vec3 exit = delta.multiply(1,0,1).normalize().scale(Math.min(1.35,delta.horizontalDistance()*.45));
            Vec3 lateral = Vec3.directionFromRotation(0,mech.yBodyRot-90);
            motion = exit.add(lateral.scale(Math.clamp(delta.dot(lateral),-1.3,1.3)-exit.dot(lateral))).add(0,rise,0);
        } else if (!mode.cruise()) motion = new Vec3(motion.x,rise,motion.z);
        missile.setDeltaMovement(motion);
        missile.setYRot((float)Math.toDegrees(Math.atan2(-motion.x,motion.z)));
        missile.setXRot((float)-Math.toDegrees(Math.atan2(motion.y,motion.horizontalDistance())));
        if (!pilot.level().addFreshEntity(missile)) return false;
        pilot.level().playSound(null, pilot.blockPosition(), net.minecraft.sounds.SoundEvents.PISTON_EXTEND, net.minecraft.sounds.SoundSource.PLAYERS, .65f, .58f);
        pilot.level().playSound(null, pilot.blockPosition(), net.minecraft.sounds.SoundEvents.BLAZE_SHOOT, net.minecraft.sounds.SoundSource.PLAYERS, .95f, .62f);
        pilot.level().playSound(null, pilot.blockPosition(), net.minecraft.sounds.SoundEvents.BREEZE_SHOOT, net.minecraft.sounds.SoundSource.PLAYERS, .55f, .68f);
        return true;
    }
    private BestMechMissiles() {}
}
