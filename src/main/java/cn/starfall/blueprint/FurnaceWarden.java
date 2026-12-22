package cn.starfall.blueprint;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;

public final class FurnaceWarden extends Monster {
    public static final DeferredHolder<EntityType<?>, EntityType<FurnaceWarden>> TYPE = BestMechs.TYPES.register("furnace_warden",
            () -> EntityType.Builder.of(FurnaceWarden::new, MobCategory.MONSTER).sized(4.5f, 9f)
                    .updateInterval(1).clientTrackingRange(12).fireImmune().build(StarfallBlueprint.id("furnace_warden").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<FurnaceRepairDrone>> DRONE = BestMechs.TYPES.register("furnace_repair_drone",
            () -> EntityType.Builder.of(FurnaceRepairDrone::new, MobCategory.MISC).sized(1.1f, .85f)
                    .clientTrackingRange(8).build(StarfallBlueprint.id("furnace_repair_drone").toString()));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> CORE = FusionPlant.items.get(FusionPlant.Part.CORE);
    public static final DeferredHolder<EntityType<?>, EntityType<FurnaceTurret>> TURRET = BestMechs.TYPES.register("furnace_turret",
            () -> EntityType.Builder.of(FurnaceTurret::new, MobCategory.MISC).sized(1.6f, 1.45f)
                    .clientTrackingRange(8).fireImmune().build(StarfallBlueprint.id("furnace_turret").toString()));
    final FurnaceBattle battle = new FurnaceBattle(this);
    public static final DeferredItem<DeferredSpawnEggItem> EGG = StarfallBlueprint.ITEMS.registerItem("furnace_warden_spawn_egg",
            properties -> new DeferredSpawnEggItem(TYPE, 0x36434a, 0xff9d38, properties));

    public FurnaceWarden(EntityType<? extends FurnaceWarden> type, Level level) {
        super(type, level);
    }

    @Override public SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData group) {
        var result = super.finalizeSpawn(level, difficulty, reason, group);
        if (reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.COMMAND)
            battle.dropAt(position());
        return result;
    }

    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(FurnaceWarden.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> ACTION_END = SynchedEntityData.defineId(FurnaceWarden.class, EntityDataSerializers.LONG);
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, FurnaceBattle.Move.READY.ordinal());
        builder.define(ACTION_END, 0L);
    }
    void syncPose(FurnaceBattle.Move move, int ticks) {
        entityData.set(ACTION, move.ordinal());
        entityData.set(ACTION_END, level().getGameTime() + ticks);
    }
    public FurnaceBattle.Move action() { return FurnaceBattle.Move.values()[entityData.get(ACTION)]; }
    public float actionRemaining(float partial) { return Math.max(0, entityData.get(ACTION_END) - level().getGameTime() - partial); }
    private int lastFootfall;

    @Override public void tick() {
        if (isAlive() && battle.site != null && level() instanceof net.minecraft.server.level.ServerLevel server
                && !FusionEncounter.get(server).owns(battle.site, getUUID())) {
            withdraw(server);
            return;
        }
        float previousHull = yBodyRot;
        super.tick();
        if (isAlive()) {
            float desired = getYRot();
            if (!level().isClientSide) {
                desired = previousHull;
                var focus = battle.move == FurnaceBattle.Move.READY && getTarget() != null ? getTarget().position() :
                    switch (battle.move) { case SWEEP, CANNON, LEAP, BARRAGE, HOVER -> battle.aim; default -> null; };
                if (focus != null && Math.hypot(focus.x-getX(), focus.z-getZ()) > .8)
                    desired = (float)Math.toDegrees(Math.atan2(focus.z-getZ(), focus.x-getX())) - 90;
                setYRot(Mth.approachDegrees(previousHull, desired, 15));
            }
            yBodyRotO = previousHull;
            yBodyRot = Mth.approachDegrees(previousHull, getYRot(), 15);
            setYHeadRot(yBodyRot);
        }
        if (level() instanceof net.minecraft.server.level.ServerLevel server && isAlive() && !isRemoved()) battle.tick(server);
        if (!level().isClientSide || !isAlive() || level().getNearestPlayer(this, 48) == null) return;
        double yaw = Math.toRadians(yBodyRot);
        double rightX = Math.cos(yaw), rightZ = Math.sin(yaw);
        int footfall = (int) Math.floor(walkAnimation.position() * 0.55 / Math.PI);
        if (footfall != lastFootfall && onGround() && walkAnimation.speed() > 0.12f) {
            double side = (footfall % 2 == 0 ? 1 : -1) * 0.95;
            for (int i = 0; i < 4; i++) level().addParticle(net.minecraft.core.particles.ParticleTypes.POOF,
                    getX() + rightX * side, getY() + 0.12, getZ() + rightZ * side,
                    (random.nextDouble() - 0.5) * 0.24, 0.05, (random.nextDouble() - 0.5) * 0.24);
        }
        lastFootfall = footfall;
        // Alternate the exhausts and increase the vent frequency as the hull heats up.
        int interval = getHealth() < getMaxHealth() * 0.5f ? 5 : 10;
        if ((tickCount + getId()) % interval == 0) {
            double side = ((tickCount + getId()) / interval % 2 == 0 ? 1 : -1) * 0.95;
            level().addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD,
                    getX() + rightX * side + rightZ * 1.35, getY() + 4.9, getZ() + rightZ * side - rightX * 1.35,
                    rightZ * 0.06, -0.04, -rightX * 0.06);
        }
        if (swinging && swingTime == 2) {
            for (int i = 0; i < 7; i++) level().addParticle(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                    getX() + rightX * 1.5 - rightZ * 2, getY() + 4.2, getZ() + rightZ * 1.5 + rightX * 2,
                    (random.nextDouble() - 0.5) * 0.65, random.nextDouble() * 0.25, (random.nextDouble() - 0.5) * 0.65);
        }
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.12, true));
        // FurnaceBattle owns target selection at both ground and hover ranges.
    }

    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (battle.move == FurnaceBattle.Move.DROP && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (battle.move == FurnaceBattle.Move.EXPOSED) amount *= 1.75f;
        else if (!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_RESISTANCE)) amount *= battle.incomingMultiplier();
        return super.hurt(source, amount);
    }
    @Override public void startSeenByPlayer(net.minecraft.server.level.ServerPlayer player) { super.startSeenByPlayer(player); battle.bar.addPlayer(player); }
    @Override public void stopSeenByPlayer(net.minecraft.server.level.ServerPlayer player) { super.stopSeenByPlayer(player); battle.bar.removePlayer(player); }
    void withdraw(net.minecraft.server.level.ServerLevel level) {
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, getX(), getY()+2, getZ(), 32, 1.5, 1, 1.5, .12);
        playSound(net.minecraft.sounds.SoundEvents.BEACON_DEACTIVATE, 2, .75f);
        for (var drone : level.getEntitiesOfClass(FurnaceRepairDrone.class, getBoundingBox().inflate(16), d -> getUUID().equals(d.owner))) drone.discard();
        battle.clearTurrets(level);
        battle.bar.removeAllPlayers();
        discard();
    }

    public static final int SHUTDOWN_TICKS = 60;
    @Override protected void tickDeath() {
        deathTime++;
        if (!(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        if (deathTime <= 20 && deathTime % 4 == 0) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, getX(), getY()+5, getZ(), 10, 1, .6, 1, .16);
        }
        if (deathTime == 14 || deathTime == 24 || deathTime == 44) {
            double side = deathTime == 24 ? -1.6 : 1.6;
            double yaw = Math.toRadians(yBodyRot);
            double x = getX()+side*Math.cos(yaw), z = getZ()+side*Math.sin(yaw);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, x,getY()+4,z,3,.3,.4,.3,0);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME, x,getY()+4,z,32,.4,.7,.4,.18);
            playSound(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), 2, 1.3f-deathTime*.012f);
        }
        if (deathTime == 28) {
            playSound(net.minecraft.sounds.SoundEvents.IRON_GOLEM_DEATH, 2, .7f);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, getX(), getY()+.2, getZ(), 35, 1.6, .15, 1.6, .08);
        }
        if (deathTime >= 36 && deathTime % 6 == 0) server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, getX(), getY()+3, getZ(), 8, .8, .4, .8, .06);
        if (deathTime >= 32 && deathTime < SHUTDOWN_TICKS && deathTime % 5 == 0)
            FurnaceBattle.ring(server,position().add(0,3,0),(SHUTDOWN_TICKS-deathTime)*.25,net.minecraft.core.particles.ParticleTypes.END_ROD);
        if (deathTime >= SHUTDOWN_TICKS) {
            FurnaceBattle.eruption(server,position(),9);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, getX(),getY()+2,getZ(),1,0,0,0,0);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(),getY()+1,getZ(),55,2,.4,2,.14);
            playSound(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), 3, .55f);
            server.broadcastEntityEvent(this, (byte)60);
            remove(RemovalReason.KILLED);
        }
    }
    @Override public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (isDeadOrDying()) { battle.bar.setVisible(false); setNoGravity(false); }
        if (isDeadOrDying() && level() instanceof net.minecraft.server.level.ServerLevel world) battle.clearTurrets(world);
        if (isDeadOrDying() && battle.site != null && level() instanceof net.minecraft.server.level.ServerLevel server) FusionEncounter.get(server).victory(server,battle.site,getUUID(),position());
    }
    @Override public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && battle.site != null && level() instanceof net.minecraft.server.level.ServerLevel server) FusionEncounter.get(server).abandon(battle.site,getUUID());
        super.remove(reason);
    }
    @Override public boolean canChangeDimensions(Level from, Level to) { return battle.site == null && super.canChangeDimensions(from,to); }
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) { super.addAdditionalSaveData(tag); battle.save(tag); }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) { super.readAdditionalSaveData(tag); battle.load(tag); }

    public static void register(IEventBus bus) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(FusionEncounter::playerTick);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(DRONE.get(), Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 10).build()));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(FusionEncounter::levelTick);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(TURRET.get(), Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 80).add(Attributes.KNOCKBACK_RESISTANCE, 1).build()));
        FusionTestSite.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(TYPE.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 900).add(Attributes.MOVEMENT_SPEED, 0.37)
                .add(Attributes.ATTACK_DAMAGE, FurnaceBattle.MELEE_DAMAGE).add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 2).add(Attributes.KNOCKBACK_RESISTANCE, 1).build()));
    }
}
