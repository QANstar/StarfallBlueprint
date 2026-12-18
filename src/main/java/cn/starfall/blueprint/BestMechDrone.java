package cn.starfall.blueprint;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A network-tracked, non-saving chassis attachment. It owns no items, energy or effects. */
public final class BestMechDrone extends Entity {
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(BestMechDrone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(BestMechDrone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FORMATION = SynchedEntityData.defineId(BestMechDrone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> TASK_ACTIVE = SynchedEntityData.defineId(BestMechDrone.class, EntityDataSerializers.BOOLEAN);
    private UUID ownerUuid;
    private int formationIndex;
    private Vec3 taskPos;
    private int taskTicks;
    private float taskYaw;
    private Vec3 smoothPos, prevSmoothPos;
    private float smoothYaw, prevSmoothYaw;

    public BestMechDrone(EntityType<? extends BestMechDrone> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, -1);
        builder.define(KIND, 0);
        builder.define(FORMATION, 0);
        builder.define(TASK_ACTIVE, false);
    }

    void configure(BestMechEntity owner, BestMechDrones.Kind kind, int index) {
        formationIndex = index;
        ownerUuid = owner.getUUID();
        entityData.set(OWNER, owner.getId());
        entityData.set(KIND, kind.ordinal());
        entityData.set(FORMATION, index);
        entityData.set(TASK_ACTIVE, false);
    }

    boolean isBusy() { return taskTicks > 0; }

    void assignTask(Vec3 destination, int durationTicks, float faceYaw) {
        this.taskPos = destination;
        this.taskTicks = Math.max(1, durationTicks);
        this.taskYaw = faceYaw;
        entityData.set(TASK_ACTIVE, true);
    }

    public int ownerId() { return entityData.get(OWNER); }
    public BestMechDrones.Kind kind() {
        int value = entityData.get(KIND);
        var kinds = BestMechDrones.Kind.values();
        return value >= 0 && value < kinds.length ? kinds[value] : BestMechDrones.Kind.ATTACK;
    }

    /** Calm rear-dorsal escort formation hovering behind and above the mech's shoulders. */
    public Vec3 anchor(BestMechEntity owner) {
        Vec3 normal = anchorAt(owner.position(), owner.yBodyRot, owner.getBbHeight(), owner.tickCount, entityData.get(FORMATION));
        Vec3 dock = owner.position().add(0,owner.getBbHeight()*.79,0);
        Vec3 forward = Vec3.directionFromRotation(0, owner.yBodyRot);
        if (owner.getControllingPassenger() == null || owner.isolated()) return dock.lerp(normal,.32);
        if (owner.flying()) return normal.subtract(forward.scale(1.2)).add(0,-.85,0);
        if (owner.getDeltaMovement().horizontalDistance() > .31) return dock.lerp(normal,.61).subtract(forward.scale(1.4));
        if (owner.weaponOut() && kind() == BestMechDrones.Kind.ATTACK) return normal.add(forward.scale(3.45));
        if (owner.repairBeaming() && kind() == BestMechDrones.Kind.MAINTENANCE) return normal.lerp(owner.repairEnd(),.7);
        return normal;
    }

    private Vec3 anchorAt(Vec3 basePos, float bodyYawDeg, float height, double timeTicks, int slotIdx) {
        float yaw = bodyYawDeg * net.minecraft.util.Mth.DEG_TO_RAD;
        double backX = Math.sin(yaw), backZ = -Math.cos(yaw);
        double rightX = -Math.cos(yaw), rightZ = -Math.sin(yaw);
        int k = kind().ordinal();
        int side = ((slotIdx + k) % 2 == 0) ? 1 : -1;
        int tier = slotIdx / 2;
        boolean combatRole = k < 2;
        double backDist = (combatRole ? 1.85 : 1.45) + (k % 2) * 0.45 + tier * 0.55;
        double sideDist = (combatRole ? 1.15 : 0.75) + (k % 2) * 0.35 + tier * 0.62;
        double baseHeight = height + (combatRole ? 0.55 : 0.25) + (k % 2) * 0.22 + tier * 0.32;
        double bob = Math.sin((timeTicks + slotIdx * 11 + k * 7) * 0.08) * 0.14;
        return basePos.add(
                backX * backDist + rightX * (side * sideDist),
                baseHeight + bob,
                backZ * backDist + rightZ * (side * sideDist)
        );
    }

    public Vec3 renderPosition(float partial) {
        if (smoothPos != null && prevSmoothPos != null) {
            return prevSmoothPos.lerp(smoothPos, partial);
        }
        return getPosition(partial);
    }

    public float renderYaw(float partial) {
        if (smoothPos != null) {
            return net.minecraft.util.Mth.rotLerp(partial, prevSmoothYaw, smoothYaw);
        }
        return net.minecraft.util.Mth.rotLerp(partial, yRotO, getYRot());
    }

    @Override public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        setPos(x, y, z);
        setRot(yRot, xRot);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            Entity cand = level().getEntity(ownerId());
            BestMechEntity owner = cand instanceof BestMechEntity m && m.isAlive() ? m : null;
            boolean task = entityData.get(TASK_ACTIVE);
            Vec3 target = position();
            float targetYaw = (!task && owner != null) ? owner.yBodyRot : getYRot();
            if (smoothPos == null || smoothPos.distanceToSqr(target) > 324.0) {
                smoothPos = prevSmoothPos = target;
                smoothYaw = prevSmoothYaw = targetYaw;
            } else {
                prevSmoothPos = smoothPos;
                prevSmoothYaw = smoothYaw;
                smoothPos = smoothPos.lerp(target, task ? 0.32 : 0.24);
                smoothYaw = net.minecraft.util.Mth.rotLerp(0.24f, smoothYaw, targetYaw);
            }
            return;
        }
        if (!(level() instanceof ServerLevel level)) return;
        Entity candidate = ownerUuid == null ? null : level.getEntity(ownerUuid);
        if (!(candidate instanceof BestMechEntity owner) || owner.isRemoved() || !owner.isAlive()
                || formationIndex >= BestMechDrones.count(owner, kind())) {
            discard();
            return;
        }
        Vec3 desired;
        float desiredYaw;
        double lerpRate;
        if (taskTicks > 0 && taskPos != null) {
            taskTicks--;
            if (taskTicks == 0) entityData.set(TASK_ACTIVE, false);
            double bob = Math.sin((tickCount + formationIndex * 9) * 0.18) * 0.10;
            desired = taskPos.add(0, bob, 0);
            desiredYaw = taskYaw;
            lerpRate = 0.28;
        } else {
            taskPos = null;
            if (entityData.get(TASK_ACTIVE)) entityData.set(TASK_ACTIVE, false);
            desired = anchor(owner);
            desiredYaw = owner.yBodyRot;
            lerpRate = 0.22;
        }
        Vec3 dock = owner.position().add(0,owner.getBbHeight()*.78,0);
        desired = clearPath(level,dock,desired);
        Vec3 current = position();
        Vec3 next = current.distanceToSqr(desired) > 324.0 ? desired : current.lerp(desired, lerpRate);
        if (current.distanceToSqr(desired) <= 324 && clearPath(level,current,next).distanceToSqr(next) > .001)
            next = clearPath(level,current,dock);
        if (level.noCollision(this,getBoundingBox().move(next.subtract(current)))) setPos(next);
        else setPos(dock);
        setYRot(net.minecraft.util.Mth.rotLerp(0.25f, getYRot(), desiredYaw));
    }

    private Vec3 clearPath(ServerLevel level, Vec3 from, Vec3 to) {
        if (!BestMechMissile.chunksLoaded(level, from, to)) return from;
        var hit = level.clip(new net.minecraft.world.level.ClipContext(from, to,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return to;
        return from.add(to.subtract(from).normalize().scale(Math.max(0,from.distanceTo(hit.getLocation()) - .48)));
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    // The registered type is noSave: the sole durable source is the mech's component state.
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
