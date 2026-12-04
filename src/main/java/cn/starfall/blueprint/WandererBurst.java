package cn.starfall.blueprint;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class WandererBurst extends Entity {
    public enum Kind {
        BOW_RELEASE(12), BOW_IMPACT(24), SWORD_BEAM(26), SWORD_IMPACT(30), DAGGER_DASH(20), DAGGER_CUT(17);

        private final int duration;

        Kind(int duration) {
            this.duration = duration;
        }
    }

    private static final EntityDataAccessor<Vector3f> VECTOR =
            SynchedEntityData.defineId(WandererBurst.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> KIND =
            SynchedEntityData.defineId(WandererBurst.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> POWER =
            SynchedEntityData.defineId(WandererBurst.class, EntityDataSerializers.FLOAT);

    public WandererBurst(EntityType<? extends WandererBurst> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    static void show(ServerLevel level, Kind kind, Vec3 origin, Vec3 vector, float power) {
        WandererBurst effect = new WandererBurst(WandererWeapons.BURST.get(), level);
        effect.setPos(origin);
        effect.entityData.set(VECTOR, vector.toVector3f());
        effect.entityData.set(KIND, kind.ordinal());
        effect.entityData.set(POWER, power);
        level.addFreshEntity(effect);
    }

    public Vec3 vector() { return new Vec3(entityData.get(VECTOR)); }
    public Kind kind() { return Kind.values()[entityData.get(KIND)]; }
    public float power() { return entityData.get(POWER); }
    public int duration() { return kind().duration; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(VECTOR, new Vector3f()).define(KIND, 0).define(POWER, 0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount >= duration()) discard();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return new AABB(position(), position().add(vector())).inflate(9);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160 * 160;
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
