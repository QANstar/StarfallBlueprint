package cn.starfall.blueprint;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class FroststringArrow extends Arrow {
    private static final EntityDataAccessor<Float> DRAW =
            SynchedEntityData.defineId(FroststringArrow.class, EntityDataSerializers.FLOAT);
    private double distanceFlown;

    public FroststringArrow(EntityType<? extends Arrow> type, Level level) {
        super(type, level);
    }

    FroststringArrow(ServerLevel level, LivingEntity owner, float charge) {
        super(WandererWeapons.ARROW.get(), level);
        setPos(owner.getX(), owner.getEyeY() - 0.1, owner.getZ());
        setOwner(owner);
        pickup = AbstractArrow.Pickup.DISALLOWED;
        setBaseDamage((charge == 1 ? 42 : 6 + 19 * charge * charge) / FroststringBow.launchSpeed(charge));
        entityData.set(DRAW, charge);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DRAW, 0F);
    }

    public float draw() { return entityData.get(DRAW); }

    @Override
    protected double getDefaultGravity() {
        return draw() >= 1 && distanceFlown < 160 ? 0 : 0.014;
    }

    @Override
    public void tick() {
        Vec3 from = position();
        super.tick();
        distanceFlown += from.distanceTo(position());
        if (!level().isClientSide && (inGround || distanceFlown >= 260 || tickCount > 100)) discard();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        Vec3 wake = getDeltaMovement().normalize().scale(-14);
        return new AABB(position(), position().add(wake)).inflate(1.5);
    }

    @Override
    protected void onHit(HitResult hit) {
        Vec3 incoming = getDeltaMovement().normalize();
        super.onHit(hit);
        if (level() instanceof ServerLevel server) {
            Vec3 impact = hit.getLocation().subtract(incoming.scale(0.18));
            WandererBurst.show(server, WandererBurst.Kind.BOW_IMPACT, impact, incoming, draw());
            if (draw() >= 1) {
                server.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_SONIC_BOOM,
                        SoundSource.PLAYERS, 0.9F, 1.35F);
            }
            discard();
        }
    }
}
