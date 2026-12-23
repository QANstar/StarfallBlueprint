package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** A manually driven industrial vehicle. No goals, targeting, or autonomous work. */
public final class BestMechEntity extends PathfinderMob {
    private final BestMechPowerSystems powerSystems = new BestMechPowerSystems();
    public BestMechPowerSystems powerSystems() { return powerSystems; }
    private final BestMechCombatSystems combatSystems = new BestMechCombatSystems(this);
    public BestMechCombatSystems combatSystems() { return combatSystems; }
    public void spendSystems(int energy, int heat, int wear) { spend(energy, heat, wear); }
    public boolean consumeSupportEnergy(int cost) {
        if(level().isClientSide || !ready(cost)) return false;
        spend(cost, 2, 0); return true;
    }
    public static final int CAPACITY = 20_000_000, MAX_HEAT = 1000, RECOVER_HEAT = 400, MAX_WEAR = 2400;
    public static final int INPUT_JUMP = 1, INPUT_SPRINT = 2, INPUT_PRIMARY = 4, INPUT_SECONDARY = 8, INPUT_DESCEND = 16, INPUT_ALT_FIRE = 32;
    public static final int RACK_SIZE = 16;
    public static final int RACK_ATTACK_DRONE = 0, RACK_DEFENSE_DRONE = 1, RACK_MAINT_DRONE = 2, RACK_HEAL_DRONE = 3,
            RACK_RADIATOR = 4, RACK_DRIVE = 5,
            RACK_DRILL = 6, RACK_EXCAVATOR = 7, RACK_HEAVY_DRILL = 8, RACK_HEAVY_EXCAVATOR = 9,
            RACK_MELEE = 10, RACK_MACHINE_GUN = 11, RACK_SNIPER = 12, RACK_LASER = 13, RACK_EXPLOSIVE = 14, RACK_SHIELD = 15;
    private static final EntityDataAccessor<Integer> ENERGY = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HEAT = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> WEAR = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ISOLATED = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WRECKED = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LOCKED = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SUPPORT_DEPLOYED = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> CHAIN_MODE = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DIG_WIDTH = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DIG_LENGTH = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SILK_COLLECTION = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    // Presentation snapshot of the actual operator; player persistent knowledge is not synced to clients.
    private static final EntityDataAccessor<Boolean> OPERATOR_QUALIFIED = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ACTIVE_GEAR = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> AVAILABLE_GEAR = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> PILOT_LAYOUT = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private int pilotSlot = -1;
    private int[] layout = BestPilotLayout.defaults();
    private CompoundTag cachedLayout;
    private static final EntityDataAccessor<String> BODY = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> CORE = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> CORE_FUEL_TICKS = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> LEGS = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.STRING);
    private static final net.minecraft.resources.ResourceLocation CRUISE_STEP = StarfallBlueprint.id("best_mech_cruise_step");
    private static final EntityDataAccessor<Integer> UPGRADES = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RACK_MASK = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> VISUAL_WIRELESS = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DRILL_COOLDOWN_SYNC = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> WEAPON_COOLDOWN_SYNC = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SHOT_SEQUENCE = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BOOSTING = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> AMMO_COUNT = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MISSILE_MODE = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> WEAPON_MODES = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> LOCKS = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> LIFT_TARGET = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FRIENDLY_FIRE_SYNC = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> TERRAIN_DAMAGE_SYNC = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CHANGCHUAN_SYNC = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DRONE_TOGGLES = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HAND_SWING = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LASER_BEAMING = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<org.joml.Vector3f> LASER_END = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> RAILGUN_CHARGE = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SHIELD_ENABLED = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SHIELD_CHARGE = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SHIELD_PULSE = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> PUBLIC_SHIELD = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    public boolean allowsOtherShooters() { return entityData.get(PUBLIC_SHIELD); }
    public void togglePublicShield() { entityData.set(PUBLIC_SHIELD, !allowsOtherShooters()); }
    private static final EntityDataAccessor<Integer> SHIELD_HIT = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> REPAIR_BEAMING = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<org.joml.Vector3f> REPAIR_END = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> REPAIR_TARGET = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RAIL_DELAY = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TUBES = SynchedEntityData.defineId(BestMechEntity.class, EntityDataSerializers.INT);
    public int firedTubes() { return entityData.get(TUBES); }
    void firedTubes(int mask) { entityData.set(TUBES, mask); }
    int steelPulses;
    public int repairTarget() { return entityData.get(REPAIR_TARGET); }
    void trackRepair(int id) { entityData.set(REPAIR_TARGET, id); }
    void railDelay(int ticks) { entityData.set(RAIL_DELAY, ticks); }
    public int railDelay() { return entityData.get(RAIL_DELAY); }
    private int weaponCooldown, pilotInput, lastPilotInputTick = Integer.MIN_VALUE, jumpCooldown, feedbackTick = Integer.MIN_VALUE, stepSoundTicks;
    private int shieldChargeTicks, shieldRushTicks, shieldRushMax, shieldBashCooldown, shieldStallTicks;
    private boolean shieldPrevLeft, shieldPrevRight, shieldWaitRightRelease;
    private final java.util.Map<Integer, Integer> shieldRushHits = new java.util.HashMap<>();
    private java.util.UUID mechId=java.util.UUID.randomUUID(), engineeringSource, combatSource;
    public String platformType() { return getType()==BestMechs.COMBAT_TYPE.get()?BestMechProgression.COMBAT:getType()==BestMechs.UNIVERSAL_TYPE.get()?BestMechProgression.UNIVERSAL:BestMechProgression.ENGINEERING; }
    public int upgradeMask() { return entityData.get(UPGRADES); }
    public boolean hasUpgrade(int bit) { return (upgradeMask()&bit)!=0; }
    public boolean engineeringCapable() { return !BestMechProgression.COMBAT.equals(platformType()); }
    private boolean enhancedDigging() {
        return engineeringCapable() && (hasUpgrade(BestMechProgression.ENGINEERING_EXTENSION)
                || hasUpgrade(BestMechProgression.ZHENYUAN) || (supportsAreaTools() && (rackMask() & (1<<RACK_SIZE))!=0));
    }
    final SimpleContainer optics = new SimpleContainer(1);
    int chainMode() { return entityData.get(CHAIN_MODE); }
    void chainMode(int mode) { entityData.set(CHAIN_MODE,mode); }
    public int digLimit() { return enhancedDigging() ? 9 : 3; }
    public int digWidth() { return Math.min(digLimit(), entityData.get(DIG_WIDTH)); }
    public int digLength() { return Math.min(digLimit(), entityData.get(DIG_LENGTH)); }
    void cycleDigSize(boolean width) {
        int value = width ? digWidth() : digLength();
        entityData.set(width ? DIG_WIDTH : DIG_LENGTH, value % digLimit() + 1);
    }
    public Iterable<BlockPos> digPlane(Player player, BlockHitResult hit) {
        if (chainTarget(player, hit.getBlockPos())) return java.util.List.of(hit.getBlockPos());
        return MechHarvest.plane(player, hit, digWidth(), digLength());
    }
    private boolean chainTarget(Player player, BlockPos pos) {
        return entityData.get(CHAIN_MODE) == MechHarvest.ON && !player.isShiftKeyDown()
                && MechHarvest.chainable(level().getBlockState(pos));
    }

    public boolean combatCapable() { return !BestMechProgression.ENGINEERING.equals(platformType()); }
    private CompoundTag capabilityState() { CompoundTag tag=new CompoundTag(); tag.putInt(BestMechProgression.STATE,upgradeMask()); tag.putString(BestMechBodies.STATE,bodyKey()); return tag; }
    private int coreWorkTicks;
    // Keep one container for the entity's entire lifetime so open menus never retain a replaced inventory.
    private final SimpleContainer cargo = new SimpleContainer(BestMechBodies.EXPANDED_CARGO) {
        @Override public boolean canPlaceItem(int slot, ItemStack stack) {
            return slot >= 0 && slot < cargoSlots() && !(stack.getItem() instanceof BestMechItem);
        }
    };
    private final SimpleContainer rack = new SimpleContainer(RACK_SIZE);
    public SimpleContainer rack() { return rack; }
    private int workTicks, drillCooldown, chargeUsed;
    private long chargeTick = Long.MIN_VALUE;
    private boolean packed;
    private boolean workbenchServiceRequest, workbenchServiceCommit;
    public BestMechEntity(EntityType<? extends BestMechEntity> type, Level level) {
        super(type, level); setNoAi(true); setPersistenceRequired(); setHealth(getMaxHealth());
    }
    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, 0.22)
                .add(Attributes.STEP_HEIGHT, 1.25).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder); builder.define(UPGRADES,0); builder.define(ENERGY, 0); builder.define(HEAT, 0); builder.define(WEAR, 0);
        builder.define(WRECKED, false);
        builder.define(ISOLATED, false); builder.define(LOCKED, false); builder.define(SUPPORT_DEPLOYED, false); builder.define(SILK_COLLECTION, false); builder.define(OPERATOR_QUALIFIED, false);
        builder.define(CHAIN_MODE, 0);
        builder.define(DIG_WIDTH, 3); builder.define(DIG_LENGTH, 3);
        builder.define(ACTIVE_GEAR, 0);
        builder.define(AVAILABLE_GEAR, 0);
        builder.define(PILOT_LAYOUT, new CompoundTag());
        builder.define(BODY, "");
        builder.define(CORE, ""); builder.define(CORE_FUEL_TICKS, 0); builder.define(LEGS, "");
        builder.define(RACK_MASK, 0);
        builder.define(VISUAL_WIRELESS, false);
        builder.define(DRILL_COOLDOWN_SYNC, 0);
        builder.define(WEAPON_COOLDOWN_SYNC, 0);
        builder.define(SHOT_SEQUENCE, 0);
        builder.define(BOOSTING, false);
        builder.define(FLYING, false);
        builder.define(AMMO_COUNT, -1);
        builder.define(MISSILE_MODE, 0);
        builder.define(WEAPON_MODES, 0);
        builder.define(LOCKS,new CompoundTag());
        builder.define(LIFT_TARGET, -1);
        builder.define(FRIENDLY_FIRE_SYNC, false);
        builder.define(TERRAIN_DAMAGE_SYNC, false);
        builder.define(CHANGCHUAN_SYNC, true);
        builder.define(DRONE_TOGGLES, 15);
        builder.define(HAND_SWING, 0);
        builder.define(LASER_BEAMING, false);
        builder.define(LASER_END, new org.joml.Vector3f());
        builder.define(RAILGUN_CHARGE, 0);
        builder.define(SHIELD_ENABLED, true);
        builder.define(SHIELD_CHARGE, 0);
        builder.define(SHIELD_PULSE, 0);
        builder.define(PUBLIC_SHIELD, false);
        builder.define(SHIELD_HIT, 0);
        builder.define(REPAIR_TARGET, -1);
        builder.define(TUBES, 0);
        builder.define(RAIL_DELAY, 38);
        builder.define(REPAIR_BEAMING, false);
        builder.define(REPAIR_END, new org.joml.Vector3f());
    }
    public int drillCooldown() { return entityData.get(DRILL_COOLDOWN_SYNC); }
    public int weaponCooldownSynced() { return entityData.get(WEAPON_COOLDOWN_SYNC); }
    public int shotSequence() { return entityData.get(SHOT_SEQUENCE); }
    public int handSwingSynced() { return entityData.get(HAND_SWING); }
    public boolean laserBeaming() { return entityData.get(LASER_BEAMING); }
    public Vec3 laserEnd() { var v = entityData.get(LASER_END); return new Vec3(v.x, v.y, v.z); }
    void setLaserBeam(boolean active, Vec3 end) {
        entityData.set(LASER_BEAMING, active);
        if (end != null) entityData.set(LASER_END, end.toVector3f());
    }
    public int railgunChargeSynced() { return entityData.get(RAILGUN_CHARGE); }
    public boolean railgunCharging() { return railgunChargeSynced() > 0; }
    void setRailgunCharge(int value) { entityData.set(RAILGUN_CHARGE, value); }
    public boolean repairBeaming() { return entityData.get(REPAIR_BEAMING); }
    public Vec3 repairEnd() { var v = entityData.get(REPAIR_END); return new Vec3(v.x, v.y, v.z); }
    void setRepairBeam(boolean active, Vec3 end) {
        entityData.set(REPAIR_BEAMING, active);
        if (end != null) entityData.set(REPAIR_END, end.toVector3f());
    }
    void bumpShotSequence() { entityData.set(SHOT_SEQUENCE, shotSequence() + 1); }
    private void triggerHandSwing() { entityData.set(HAND_SWING, entityData.get(HAND_SWING) + 1); }
    public boolean boosting() { return entityData.get(BOOSTING); }
    public boolean flying() { return entityData.get(FLYING); }

    private boolean flightLeftGround;
    private int flightCost() { return movementCost() * 9 / 4; }

    public boolean toggleFlight(Player player) {
        if (level().isClientSide || player != getControllingPassenger() || !qualifiedFor(player)) return false;
        if (flying()) {
            entityData.set(FLYING, false);
            return true;
        }
        if (wrecked() || supportDeployed() || isolated() || isInWater() || isInLava() || !isAlive()
                || (!player.isCreative() && !ready(flightCost()))) {
            notifyPilot(player, Component.translatable("message.starfall_blueprint.mech_flight_unavailable"));
            return false;
        }
        flightLeftGround = !onGround();
        entityData.set(FLYING, true);
        BestMechSounds.jump(this);
        return true;
    }

    @Override protected void removePassenger(Entity passenger) {
        boolean airborne = flying() && !onGround();
        if (!level().isClientSide && passenger == getControllingPassenger()) { pilotSlot = -1; entityData.set(ACTIVE_GEAR, 0); }
        if (!level().isClientSide) resetDig();
        super.removePassenger(passenger);
        entityData.set(FLYING, false);
        pilotInput = 0;
        lastPilotInputTick = Integer.MIN_VALUE;
        if (!level().isClientSide && airborne && passenger instanceof ServerPlayer pilot
                && !pilot.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING)) {
            pilot.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 300, 0));
        }
    }

    public int syncedAmmo() { return entityData.get(AMMO_COUNT); }
    public BestMissileMode missileMode() { return BestMissileMode.decode(entityData.get(MISSILE_MODE)); }
    public int weaponModes() { return level().isClientSide ? entityData.get(WEAPON_MODES) : combatSystems.weaponModes(); }
    public boolean isWeaponAltMode(String key) { int b = BestMechCombatSystems.modeBit(key); return b != 0 && (weaponModes() & b) != 0; }
    public boolean toggleWeaponMode(Player player) {
        if (wrecked() || level().isClientSide || !isAlive() || getControllingPassenger() != player || !qualifiedFor(player)) return false;
        if (shieldSelected()) {
            boolean next = !shieldEnabled();
            entityData.set(SHIELD_ENABLED, next);
            if (!next) cancelShieldRush(false);
            level().playSound(null, blockPosition(),
                    next ? net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE : net.minecraft.sounds.SoundEvents.BEACON_DEACTIVATE,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.7f, next ? 1.65f : 1.35f);
            return true;
        }
        if (!combatSystems.toggleWeaponMode(player)) return false;
        entityData.set(WEAPON_MODES, combatSystems.weaponModes());
        return true;
    }
    public int[] missileLocks() { return entityData.get(LOCKS).getIntArray("Ids"); }
    private void syncMissileLocks(Player pilot) {
        if (pilot==null || !weaponOut() || !combatSystems.missiles().cruise() || !BestMechCombatSystems.EXPLOSIVE.equals(visualWeaponKey())) {
            if (!entityData.get(LOCKS).isEmpty()) entityData.set(LOCKS,new CompoundTag());
        } else if ((tickCount&1)==0) {
            var data=new CompoundTag();
            data.putIntArray("Ids",combatSystems.cruiseTargets(pilot).stream().limit(6).mapToInt(e->e.getId()).toArray());
            entityData.set(LOCKS,data);
        }
    }
    public int liftTargetId() { return entityData.get(LIFT_TARGET); }
    public boolean friendlyFireSynced() { return entityData.get(FRIENDLY_FIRE_SYNC); }
    public boolean terrainDamageSynced() { return entityData.get(TERRAIN_DAMAGE_SYNC); }
    public boolean changchuanSynced() { return entityData.get(CHANGCHUAN_SYNC); }
    public int droneToggles() { return entityData.get(DRONE_TOGGLES) & 15; }
    public boolean isDroneEnabled(BestMechDrones.Kind kind) { return (droneToggles() & (1 << kind.ordinal())) != 0; }
    public void toggleDrone(BestMechDrones.Kind kind) {
        if (level().isClientSide) return;
        entityData.set(DRONE_TOGGLES, droneToggles() ^ (1 << kind.ordinal()));
        BestMechDrones.reconcile(this);
    }
    public void setPilotInput(ServerPlayer player, int bits) {
        if (!wrecked() && isAlive() && getControllingPassenger() == player && qualifiedFor(player)) {
            pilotInput = bits & 63;
            lastPilotInputTick = tickCount;
        }
    }
    private int activeInput(Player pilot) {
        return pilot != null && lastPilotInputTick != Integer.MIN_VALUE && tickCount - lastPilotInputTick <= 10 ? pilotInput : 0;
    }
    void notifyPilot(Player player, Component message) {
        if (!level().isClientSide && player != null && (feedbackTick == Integer.MIN_VALUE || tickCount - feedbackTick >= 20)) {
            feedbackTick = tickCount;
            player.displayClientMessage(message, true);
        }
    }
    public double workReach() {
        return BestMechProgression.UNIVERSAL.equals(platformType()) ? 13.0 : 10.5;
    }
    public int maxWeaponCooldown() {
        String w = visualWeaponKey();
        boolean tianpu = hasUpgrade(BestMechProgression.TIANPU);
        boolean sustained = hasUpgrade(BestMechProgression.SUSTAINED_FIRE);
        return BestMechCombatSystems.LASER.equals(w) ? (tianpu ? 8 : sustained ? 10 : 14)
                : BestMechCombatSystems.MACHINE_GUN.equals(w) ? (tianpu ? 4 : 5)
                : BestMechCombatSystems.SNIPER.equals(w) ? (tianpu ? 28 : 38)
                : BestMechCombatSystems.EXPLOSIVE.equals(w) ? (firedTubes() > 1 ? (tianpu ? 32 : 42) : (tianpu ? 24 : 30))
                : BestMechCombatSystems.RAILGUN.equals(w) ? railDelay()
                : (tianpu ? 14 : 18);
    }
    public boolean visualWirelessInstalled() { return entityData.get(VISUAL_WIRELESS); }
    public int rackMask() {
        if (level().isClientSide) return entityData.get(RACK_MASK);
        int mask = 0;
        for (int i = 0; i < RACK_SIZE; i++) if (!rack.getItem(i).isEmpty()) mask |= (1 << i);
        if(BestMechArms.areaWork(BestMechArms.key(rack.getItem(RACK_DRILL)))) mask |= 1<<RACK_SIZE;
        return mask;
    }
    public boolean hasRack(int slot) { return slot >= 0 && slot < RACK_SIZE && (rackMask() & (1 << slot)) != 0; }
    private void syncRackMask() {
        if (!level().isClientSide) entityData.set(RACK_MASK, rackMask());
    }
    public String visualWeaponKey() {
        return weaponOut() ? BestPilotLayout.key(entityData.get(ACTIVE_GEAR)) : baseWeapon();
    }
    public String baseWeapon() {
        if (!combatCapable()) return hasRack(RACK_MACHINE_GUN) ? BestMechCombatSystems.MACHINE_GUN
                : hasRack(RACK_MELEE) ? BestMechCombatSystems.MELEE : "";
        if (hasRack(RACK_LASER)) return BestMechCombatSystems.LASER;
        if (hasRack(RACK_SNIPER)) return BestMechCombatSystems.SNIPER;
        if (hasRack(RACK_EXPLOSIVE)) return BestMechCombatSystems.EXPLOSIVE;
        if (hasRack(RACK_MACHINE_GUN)) return BestMechCombatSystems.MACHINE_GUN;
        if (hasRack(RACK_MELEE)) return BestMechCombatSystems.MELEE;
        return BestMechCombatSystems.LASER;
    }
    public int energy() { return entityData.get(ENERGY); }
    public int heat() { return entityData.get(HEAT); }
    public int wear() { return entityData.get(WEAR); }
    public boolean wrecked() { return entityData.get(WRECKED); }
    public float hullHealth() { return wrecked() ? 0 : getHealth(); }

    // Keep one vanilla health point so the chassis remains a rideable, persistent entity.
    @Override public void setHealth(float health) {
        if (!level().isClientSide && (health <= 0 || wrecked())) {
            super.setHealth(1);
            if (!wrecked()) {
                entityData.set(WRECKED, true);
                entityData.set(FLYING, false);
                entityData.set(BOOSTING, false);
                entityData.set(ACTIVE_GEAR, 0);
                entityData.set(SUPPORT_DEPLOYED, false);
                pilotSlot = -1;
                pilotInput = 0;
                resetDig();
                setLaserBeam(false, null);
                setRepairBeam(false, null);
                trackRepair(-1);
                combatSystems.resetRailgunCharge();
                BestMechLifting.tick(this);
                entityData.set(LIFT_TARGET, -1);
                setDeltaMovement(Vec3.ZERO);
                if (getFirstPassenger() instanceof Player pilot) pilot.displayClientMessage(repairHint(), true);
            }
            return;
        }
        super.setHealth(health);
    }
    static Component repairHint() { return Component.literal("机体损坏 · 下机后在 6 格内用贝斯特装配台整备，需普通钢"); }
    public boolean isolated() { return entityData.get(ISOLATED); }
    public boolean thermalLocked() { return entityData.get(LOCKED); }
    public boolean supportDeployed() { return !hasUpgrade(BestMechProgression.ZHENYUAN) && supportsParkingSupport() && entityData.get(SUPPORT_DEPLOYED); }
    /** Synchronized collection selection; false means Fortune III, true means Silk Touch. */
    public boolean silkCollection() { return entityData.get(SILK_COLLECTION); }
    /** Only the qualified controlling pilot can change Zhenyuan's selection on the server. */
    public boolean toggleCollectionMode(Player player) {
        if(wrecked() || level().isClientSide || !isAlive() || !hasUpgrade(BestMechProgression.ZHENYUAN)
                || player == null || player.getVehicle() != this || getControllingPassenger() != player || !qualifiedFor(player)) return false;
        entityData.set(SILK_COLLECTION, !silkCollection()); return true;
    }
    public boolean operatorQualified() { return entityData.get(OPERATOR_QUALIFIED); }
    public boolean maintenanceAuthorized(Player owner) {
        if(wrecked() || owner == null || !owner.isAlive() || owner.isSpectator() || !isAlive() || !qualifiedFor(owner)) return false;
        if(getControllingPassenger() instanceof Player driver)
            return driver == owner || owner.getTeam() != null && owner.isAlliedTo(driver);
        return getPassengers().isEmpty() && getPersistentData().hasUUID("BestSupportPilot")
                && owner.getUUID().equals(getPersistentData().getUUID("BestSupportPilot"));
    }
    public boolean repairFromBeam(float hp, int wearReduction, int heatReduction, int energyGain) {
        if (wrecked() || level().isClientSide || !isAlive()) return false;
        boolean needed = getHealth() < getMaxHealth() || wear() > 0 || heat() > 0 || (energyGain > 0 && energy() < capacity());
        if (!needed) return false;
        if (hp > 0) setHealth(Math.min(getMaxHealth(), getHealth() + hp));
        if (wearReduction > 0) entityData.set(WEAR, Math.max(0, wear() - wearReduction));
        if (heatReduction > 0) {
            entityData.set(HEAT, Math.max(0, heat() - heatReduction));
            if (heat() <= RECOVER_HEAT) entityData.set(LOCKED, false);
        }
        if (energyGain > 0 && energy() < capacity()) {
            entityData.set(ENERGY, Math.min(capacity(), energy() + energyGain));
        }
        return true;
    }

    public boolean repairFromMaintenancePlatform() {
        if(level().isClientSide || !isAlive() || wrecked() || wear() == 0 && getHealth() >= getMaxHealth()) return false;
        entityData.set(WEAR, Math.max(0, wear()-200)); setHealth(Math.min(getMaxHealth(),getHealth()+5)); return true;
    }
    public int rackCount(int slot) {
        return slot >= 0 && slot < RACK_SIZE ? rack.getItem(slot).getCount() : 0;
    }
    public int droneCountOf(BestMechDrones.Kind kind) {
        return switch (kind) {
            case ATTACK -> {
                if (!combatCapable()) yield 0;
                int builtin = BestMechProgression.UNIVERSAL.equals(platformType()) ? 1 : 0;
                yield Math.min(BestMechDrones.LIMIT + builtin, rackCount(RACK_ATTACK_DRONE) + builtin);
            }
            case DEFENSE -> {
                if (!combatCapable()) yield 0;
                int builtin = BestMechProgression.UNIVERSAL.equals(platformType()) ? 1 : 0;
                yield Math.min(BestMechDrones.LIMIT + builtin, rackCount(RACK_DEFENSE_DRONE) + builtin);
            }
            case MAINTENANCE -> engineeringCapable() ? Math.min(BestMechDrones.LIMIT, rackCount(RACK_MAINT_DRONE)) : 0;
            case HEALING -> engineeringCapable() ? Math.min(BestMechDrones.LIMIT, rackCount(RACK_HEAL_DRONE)) : 0;
        };
    }
    public int radiatorCount() {
        return Math.min(4, rackCount(RACK_RADIATOR));
    }
    public int driveCount() {
        return Math.min(2, rackCount(RACK_DRIVE));
    }
    public int effectiveArmTier() {
        int best = hasUpgrade(BestMechProgression.ZHENYUAN) ? ToolTierUpgrades.NETHERITE : enhancedDigging() ? ToolTierUpgrades.DIAMOND : ToolTierUpgrades.IRON;
        var stack = rack.getItem(RACK_DRILL);
        if (!BestMechArms.key(stack).isEmpty()) best = Math.max(best, ToolTierUpgrades.tier(stack));
        return best;
    }
    public boolean handToolsOut() { return entityData.get(ACTIVE_GEAR) >= 9; }
    public boolean weaponOut() { int g = entityData.get(ACTIVE_GEAR); return g >= 13 && g <= 18 || g == BestPilotLayout.SHIELD; }
    public boolean railgunOut() { return entityData.get(ACTIVE_GEAR) == 18; }
    public boolean repairBeamOut() { return entityData.get(ACTIVE_GEAR) == 19; }
    public boolean armOut() { return entityData.get(ACTIVE_GEAR) == 9; }
    public int availableGear() { return entityData.get(AVAILABLE_GEAR); }
    public int pilotMask(int slot) {
        CompoundTag current = entityData.get(PILOT_LAYOUT);
        if (current != cachedLayout) {
            cachedLayout = current;
            layout = BestPilotLayout.load(current.getIntArray("Slots"));
        }
        return layout[slot];
    }
    public int pilotOptions(int slot) { return BestPilotLayout.options(pilotMask(slot), availableGear()); }
    void editPilotSlot(Player player, int slot, int id) {
        if (!canEditHardware(player) || slot < 0 || slot >= 9 || id < 0 || id > BestPilotLayout.RESET_ID || id == 3 || id == 7 || id == 8) return;
        int old = pilotMask(slot), bit = 1 << id;
        if (id >= 9 && id < BestPilotLayout.EMPTY_ID && (bit & (old | BestPilotLayout.available(this))) == 0) return;
        layout[slot] = id == BestPilotLayout.RESET_ID ? BestPilotLayout.defaults()[slot] : id == BestPilotLayout.EMPTY_ID ? 0 : id < 9 ? bit : (old & BestPilotLayout.group(id)) ^ bit;
        CompoundTag updated = new CompoundTag();
        updated.putIntArray("Slots", layout.clone());
        entityData.set(PILOT_LAYOUT, updated);
    }
    public void selectGear(Player player, int slot, int id) {
        if (wrecked() || getControllingPassenger() != player || !isAlive() || !qualifiedFor(player) || slot < 0 || slot >= 9 || id < 0 || id > BestPilotLayout.EMPTY_ID) return;
        int available = BestPilotLayout.available(this);
        entityData.set(AVAILABLE_GEAR, available);
        int options = BestPilotLayout.options(pilotMask(slot), available);
        if (id != BestPilotLayout.EMPTY_ID && (options & (1 << id)) == 0) return;
        pilotSlot = slot;
        int nextGear = id >= 9 && id < BestPilotLayout.EMPTY_ID ? id : 0;
        if (nextGear != BestPilotLayout.SHIELD) cancelShieldRush(false);
        entityData.set(ACTIVE_GEAR, nextGear);
        resetDig();
    }
    public String bodyKey() { return entityData.get(BODY); }
    public String coreKey() { return entityData.get(CORE); }
    public int coreFuelTicks() { return entityData.get(CORE_FUEL_TICKS); }
    public String legsKey() { return entityData.get(LEGS); }
    private void syncLegs(String key) {
        entityData.set(LEGS, BestMechLegs.sanitize(key));
        if(!level().isClientSide) {
            var step = getAttribute(Attributes.STEP_HEIGHT);
            step.removeModifier(CRUISE_STEP);
            if(!legsKey().isEmpty()) step.addTransientModifier(new AttributeModifier(CRUISE_STEP, .50, AttributeModifier.Operation.ADD_VALUE));
        }
    }
    public boolean installLegs(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if(hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !canServiceModule(player)
                || !legsKey().isEmpty() || BestMechLegs.key(held).isEmpty()) return false;
        syncLegs(BestMechLegs.CRUISE); held.shrink(1); player.getInventory().setChanged(); return true;
    }
    public boolean removeLegs(Player player) {
        if(!canServiceModule(player) || legsKey().isEmpty()) return false;
        int slot = player.getInventory().getFreeSlot(); if(slot < 0) return false;
        player.getInventory().setItem(slot, CatalogueContent.stack(legsKey(), 1)); syncLegs("");
        player.getInventory().setChanged(); return true;
    }
    public boolean installCore(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if(hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !canServiceModule(player)
                || !coreKey().isEmpty() || BestMechCores.key(held).isEmpty()) return false;
        if(BestMechCores.FUSION.equals(BestMechCores.key(held)) && !BestMechProgression.UNIVERSAL.equals(platformType())) return false;
        entityData.set(CORE, BestMechCores.key(held)); held.shrink(1); player.getInventory().setChanged(); return true;
    }
    public boolean removeCore(Player player) {
        if(!canServiceModule(player) || coreKey().isEmpty() || coreFuelTicks() > 0 || !powerSystems.fusionCanRemove()) return false;
        int slot = player.getInventory().getFreeSlot(); if(slot < 0) return false;
        player.getInventory().setItem(slot, CatalogueContent.stack(coreKey(), 1)); entityData.set(CORE, "");
        player.getInventory().setChanged(); return true;
    }
    /** Internal generation follows cooling and latch recovery, before vanilla movement. */
    private void tickCore() {
        if(level().isClientSide || !BestMechCores.GENERATOR.equals(coreKey()) || !ready(0) || capacity() - energy() < coreOutput()) return;
        if(coreFuelTicks() == 0) {
            for(int slot = 0; slot < cargoSlots(); slot++) {
                ItemStack fuel = cargo.getItem(slot);
                if(fuel.isEmpty() || fuel.hasCraftingRemainingItem()) continue;
                int ticks = fuel.getBurnTime(RecipeType.SMELTING);
                if(ticks <= 0 || ticks > BestMechCores.MAX_FUEL_TICKS) continue;
                fuel.shrink(1); cargo.setChanged();
                entityData.set(CORE_FUEL_TICKS, ticks); break;
            }
        }
        if(coreFuelTicks() == 0) return;
        entityData.set(ENERGY, energy() + coreOutput());
        entityData.set(CORE_FUEL_TICKS, coreFuelTicks() - 1);
        int wear = ++coreWorkTicks >= 1000 ? 1 : 0;
        if(wear != 0) coreWorkTicks = 0;
        spend(0, 2, wear);
    }
    /** Tool and support capabilities come from the current platform and installed components. */
    public boolean supportsAreaTools() { return engineeringCapable() && (BestMechProgression.UNIVERSAL.equals(platformType()) || hasUpgrade(BestMechProgression.ENGINEERING_EXTENSION)); }
    public boolean supportsParkingSupport() { return false; }
    public boolean hasExpandedCargo() { return supportsAreaTools(); }
    public int coreOutput() { return supportsAreaTools() ? 2000 : 1000; }
    public int capacity() { return BestMechProgression.capacity(platformType(),capabilityState()); }
    public int cargoSlots() { return hasExpandedCargo() ? BestMechBodies.EXPANDED_CARGO : BestMechBodies.cargoSlots(bodyKey()); }
    public SimpleContainer cargo() { return cargo; }
    public boolean canAccessCargo(Player player) { return canServiceModule(player) && distanceToSqr(player) <= 64; }
    public boolean canAccessLoadout(Player player) {
        return !level().isClientSide && isAlive() && qualifiedFor(player)
                && (player.getVehicle() == this || distanceToSqr(player) <= 64);
    }
    public boolean canEditHardware(Player player) {
        return canAccessLoadout(player) && (!isVehicle() || getControllingPassenger()==player)
                && !player.isSpectator() && player.mayBuild() && !workbenchServiceCommit && level().mayInteract(player, blockPosition());
    }
    void guiSetHardwareSlot(int slot, String key, int count, Player player) {
        if (!canEditHardware(player)) return;
        if (slot >= BestMechLoadoutMenu.SLOT_FIRST_UPGRADE && slot < BestMechLoadoutMenu.HARDWARE_SLOTS) {
            changeUpgrade(upgradeIndex(slot), !key.isEmpty());
            return;
        }
        switch (slot) {
            case BestMechLoadoutMenu.SLOT_BODY -> {
                if (!supportsBody()) return;
                float hp = getHealth();
                syncBody(key);
                setHealth(Math.min(hp, getMaxHealth()));
            }
            case BestMechLoadoutMenu.SLOT_CORE -> {
                if (key.isEmpty()) {
                    if (coreFuelTicks() == 0 && powerSystems.fusionCanRemove()) entityData.set(CORE, "");
                } else if (!BestMechCores.FUSION.equals(key) || BestMechProgression.UNIVERSAL.equals(platformType())) {
                    entityData.set(CORE, BestMechCores.sanitize(key));
                }
            }
            case BestMechLoadoutMenu.SLOT_LEGS -> syncLegs(key);
            case BestMechLoadoutMenu.SLOT_WIRELESS -> {
                if (key.isEmpty()) {
                    if (powerSystems.removeWireless()) entityData.set(VISUAL_WIRELESS, false);
                } else if (powerSystems.installWireless()) {
                    entityData.set(VISUAL_WIRELESS, true);
                }
            }
        }
    }
    public enum ServiceResult {
        WRECK(false,"机体损坏：请在 6 格内用贝斯特装配台整备"),
        UNQUALIFIED(false,"尚未掌握该机型的驾驶技术"),
        OCCUPIED(false,"请所有乘员下车，再点击维修"),
        MOVING(false,"请将机甲停稳在干燥地面上"),
        READY(false,"机体完好，无需维修或降温"),
        STEEL(false,"背包缺少普通钢 ×1"), WATER(false,"背包需要水桶 ×1，并需能收回空桶"),
        BOTH(false,"请在背包放入普通钢和水桶，各需 1 个"),
        REPAIRED(true,"已维修 · 消耗普通钢 ×1"), COOLED(true,"已水冷 · 已返还空桶"),
        PART_REPAIR(true,"已维修 · 需要水桶才能降温"), PART_COOL(true,"已水冷 · 缺普通钢，未修复"),
        COMPLETE(true,"维修和水冷完成 · 已返还空桶");
        public final boolean success;
        public final String message;
        ServiceResult(boolean success,String message) { this.success=success; this.message=message; }
    }
    ServiceResult quickServiceFromPlayer(ServerPlayer player) {
        if (wrecked()) return ServiceResult.WRECK;
        if (!qualifiedFor(player)) return ServiceResult.UNQUALIFIED;
        if (!getPassengers().isEmpty()) return ServiceResult.OCCUPIED;
        if (!canServiceAtRest(player)) return ServiceResult.MOVING;
        var inventory = player.getInventory();
        java.util.List<ItemStack> plan = new java.util.ArrayList<>();
        for (int i = 0; i < 36; i++) plan.add(inventory.getItem(i).copy());
        boolean repairNeeded = wear() > 0 || getHealth() < getMaxHealth();
        boolean coolNeeded = heat() > 0;
        boolean repaired = false, cooled = false;
        if (repairNeeded) {
            for (ItemStack s : plan) if (s.is(CatalogueContent.item("steel"))) { s.shrink(1); repaired = true; break; }
        }
        if (coolNeeded) {
            for (int i = 0; i < 36; i++) if (plan.get(i).is(Items.WATER_BUCKET)) {
                java.util.List<ItemStack> copy = new java.util.ArrayList<>();
                for (ItemStack s : plan) copy.add(s.copy());
                copy.get(i).shrink(1);
                ItemStack bucket = new ItemStack(Items.BUCKET);
                for (ItemStack s : copy) if (ItemStack.isSameItemSameComponents(s, bucket) && s.getCount() < s.getMaxStackSize()) {
                    s.grow(1); cooled = true; break;
                }
                if (!cooled) for (int j = 0; j < 36; j++) if (copy.get(j).isEmpty()) { copy.set(j, bucket); cooled = true; break; }
                if (cooled) plan = copy;
                break;
            }
        }
        if (!repaired && !cooled) {
            if (repairNeeded) return coolNeeded ? ServiceResult.BOTH : ServiceResult.STEEL;
            return coolNeeded ? ServiceResult.WATER : ServiceResult.READY;
        }
        for (int i = 0; i < 36; i++) inventory.setItem(i, plan.get(i));
        if (cooled) {
            entityData.set(HEAT, Math.max(0, heat() - 400));
            if (heat() <= RECOVER_HEAT) entityData.set(LOCKED, false);
        }
        if (repaired) {
            entityData.set(WEAR, Math.max(0, wear() - 200));
            setHealth(Math.min(getMaxHealth(), getHealth() + 5));
        }
        inventory.setChanged();
        if (repaired && cooled) return ServiceResult.COMPLETE;
        if (repaired) return coolNeeded ? ServiceResult.PART_REPAIR : ServiceResult.REPAIRED;
        return repairNeeded ? ServiceResult.PART_COOL : ServiceResult.COOLED;
    }
    int upgradeIndex(int slot) {
        int base = switch (platformType()) { case BestMechProgression.COMBAT -> 3; case BestMechProgression.UNIVERSAL -> 6; default -> 0; };
        return base + slot - BestMechLoadoutMenu.SLOT_FIRST_UPGRADE;
    }
    boolean canRemoveUpgrade(int index, Player player) {
        int bit = 1 << index;
            int newMask = upgradeMask() & ~bit;
            CompoundTag nextCap = new CompoundTag();
            nextCap.putInt(BestMechProgression.STATE, newMask);
            nextCap.putString(BestMechBodies.STATE, bodyKey());
            int nextCapEnergy = BestMechProgression.capacity(platformType(), nextCap);
            if (energy() > nextCapEnergy) {
                player.displayClientMessage(Component.literal("当前电量超出拆卸后上限，请先消耗部分电量"), true);
                return false;
            }
            int nextCargo = (BestMechProgression.UNIVERSAL.equals(platformType()) || (newMask & BestMechProgression.ENGINEERING_EXTENSION) != 0)
                    ? BestMechBodies.EXPANDED_CARGO : BestMechBodies.cargoSlots(bodyKey());
            for (int i = nextCargo; i < cargo.getContainerSize(); i++) {
                if (!cargo.getItem(i).isEmpty()) {
                    player.displayClientMessage(Component.literal("请先清空超出货舱容量的物品（槽位 " + (i + 1) + "）"), true);
                    return false;
                }
            }
        return true;
    }
    private void changeUpgrade(int index, boolean installed) {
        int bit = 1 << index;
        float oldMax = getMaxHealth();
        entityData.set(UPGRADES, installed ? upgradeMask() | bit : upgradeMask() & ~bit);
        float newMax = BestMechProgression.maxHealth(platformType(), capabilityState());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(newMax);
        setHealth(Math.min(newMax, getHealth() * newMax / oldMax));
        if (!level().isClientSide) {
            entityData.set(AVAILABLE_GEAR, BestPilotLayout.available(this));
            if (installed && bit == BestMechProgression.TIANPU && BestMechProgression.UNIVERSAL.equals(platformType())) {
                int railBit = BestPilotLayout.bit(BestMechCombatSystems.RAILGUN);
                pilotMask(0);
                boolean hasDedicated = false;
                for (int i = 0; i < 9; i++) if ((layout[i] & railBit) != 0) { hasDedicated = true; break; }
                if (!hasDedicated) {
                    for (int i = 0; i < 9; i++) if (layout[i] == 0) {
                        layout[i] = railBit;
                        CompoundTag updated = new CompoundTag();
                        updated.putIntArray("Slots", layout.clone());
                        entityData.set(PILOT_LAYOUT, updated);
                        break;
                    }
                }
            }
        }
    }
    public boolean supportsBody() { return BestMechProgression.ENGINEERING.equals(platformType()); }
    private void syncBody(String key) {
        entityData.set(BODY, supportsBody() ? BestMechBodies.sanitize(key) : "");
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(BestMechProgression.maxHealth(platformType(),capabilityState()));
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(supportsAreaTools() ? .26 : bodyKey().isEmpty() ? .22 : .18);
    }
    public boolean installBody(Player player, InteractionHand hand) {
        if(!supportsBody()) return false;
        ItemStack held = player.getItemInHand(hand);
        if(hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !canServiceModule(player)
                || !bodyKey().isEmpty() || BestMechBodies.key(held).isEmpty()) return false;
        float health = getHealth(); syncBody(BestMechBodies.REINFORCED); setHealth(health);
        held.shrink(1); player.getInventory().setChanged(); return true;
    }
    public boolean removeBody(Player player) {
        if(!supportsBody()) return false;
        if(!canServiceModule(player) || bodyKey().isEmpty() || energy() > CAPACITY || getHealth() > 100) return false;
        for(int i = hasExpandedCargo() ? cargoSlots() : BestMechBodies.BASE_CARGO; i < cargoSlots(); i++) if(!cargo.getItem(i).isEmpty()) return false;
        int slot = player.getInventory().getFreeSlot(); if(slot < 0) return false;
        float health = getHealth(); syncBody(""); setHealth(health);
        player.getInventory().setItem(slot, CatalogueContent.stack(BestMechBodies.REINFORCED, 1));
        player.getInventory().setChanged(); return true;
    }
    public boolean armCompatible() { return true; }
    public String workArmKey() { return baseArm(); }
    private String effectiveArm() { return baseArm(); }
    public String baseArm() { return BestMechArms.DRILL; }
    public int workCost() { int cost=BestMechArms.workCost(effectiveArm()); return hasUpgrade(BestMechProgression.ZHENYUAN)?Math.max(1,cost*3/4):cost; }
    public int workHeat() {
        int heat = BestMechArms.workHeat(effectiveArm());
        if (hasUpgrade(BestMechProgression.ZHENYUAN)) heat = Math.max(1, heat * 3 / 4);
        // A cold chassis can finish one full rectangle. Existing heat can still interrupt the cut.
        return Math.min(heat, MAX_HEAT / (digWidth() * digLength()));
    }
    public int workCooldown() { int cooldown=BestMechArms.cooldown(effectiveArm()); return hasUpgrade(BestMechProgression.ZHENYUAN)?Math.max(1,cooldown*3/4):cooldown; }
    public float movementSpeed() {
        int drives = driveCount();
        float base = supportsAreaTools() ? (drives > 0 ? .34f : .26f) : bodyKey().isEmpty() ? (drives > 0 ? .28f : .22f) : drives > 0 ? .23f : .18f;
        if (drives > 1) base *= 1.12f;
        if (combatCapable()) base = Math.max(base, .28f);
        if (BestMechProgression.COMBAT.equals(platformType())) base *= 1.25f;
        if (hasUpgrade(BestMechProgression.MOBILITY) || hasUpgrade(BestMechProgression.CHANGCHUAN)) base *= 1.3f;
        return legsKey().isEmpty() ? base : base * 1.25f;
    }
    public int movementCost() {
        boolean hasDrive = driveCount() > 0;
        int base = supportsAreaTools() ? (hasDrive ? 2400 : 1600) : bodyKey().isEmpty() ? (hasDrive ? 600 : 400) : hasDrive ? 900 : 600;
        return legsKey().isEmpty() ? base : base * 3 / 4;
    }
    public int movementHeat() {
        boolean hasDrive = driveCount() > 0;
        int base = supportsAreaTools() ? (hasDrive ? 3 : 2) : bodyKey().isEmpty() ? (hasDrive ? 2 : 1) : hasDrive ? 2 : 1;
        return legsKey().isEmpty() ? base : Math.max(1, base - 1);
    }
    public int coolingRate() {
        return (hasUpgrade(BestMechProgression.ENDURANCE) || hasUpgrade(BestMechProgression.SUSTAINED_FIRE) ? 3 : 0)
                + (hasUpgrade(BestMechProgression.TIANPU) || hasUpgrade(BestMechProgression.CHANGCHUAN) ? 5 : 0)
                + 3 + radiatorCount() * 3
                + (supportsAreaTools() ? 2 : 0) + (supportDeployed() ? 2 : 0);
    }
    public boolean toggleSupport(Player player) {
        if(level().isClientSide || hasUpgrade(BestMechProgression.ZHENYUAN) || !supportsParkingSupport() || player.getVehicle() != this || getControllingPassenger() != player || !qualifiedFor(player)) return false;
        if(supportDeployed()) { entityData.set(SUPPORT_DEPLOYED, false); return true; }
        if(!isAlive() || !onGround() || isInWater() || isInLava()
                || getDeltaMovement().horizontalDistanceSqr() > 0.001 || Math.abs(getDeltaMovement().y) > 0.1) return false;
        entityData.set(SUPPORT_DEPLOYED, true); stopHorizontal(); return true;
    }
    private boolean canServiceModule(Player player) {
        return canEditHardware(player);
    }
    private boolean canServiceAtRest(Player player) {
        return !level().isClientSide && qualifiedFor(player) && isAlive() && getPassengers().isEmpty()
                && onGround() && getDeltaMovement().horizontalDistanceSqr() <= 0.001
                && Math.abs(getDeltaMovement().y) <= 0.1 && !isInWater() && !isInLava();
    }
    /** Manually service one unambiguous nearby mech from the workbench menu. */
    static boolean serviceAtWorkbench(ServerPlayer player, BlockPos station) {
        if(player instanceof net.neoforged.neoforge.common.util.FakePlayer
                || player.server.getPlayerList().getPlayer(player.getUUID()) != player) return false;
        if(!(player.containerMenu instanceof BestWorkbenchMenu menu) || !menu.stillValid(player)) return false;
        var level = player.serverLevel();
        Vec3 center = Vec3.atCenterOf(station);
        var targets = level.getEntitiesOfClass(BestMechEntity.class, new net.minecraft.world.phys.AABB(center, center).inflate(6),
                mech -> !mech.isRemoved() && mech.position().distanceToSqr(center) <= 36);
        if(targets.size() != 1) return serviceMessage(player, targets.isEmpty() ? "no_target" : "multiple");
        BestMechEntity mech = targets.getFirst();
        if(mech.workbenchServiceRequest || !mech.validWorkbenchService(player, station)) return serviceMessage(player, "unsafe");
        mech.workbenchServiceRequest = true;
        try {
        var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, mech);
        if(net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) return serviceMessage(player, "unsafe");
        targets = level.getEntitiesOfClass(BestMechEntity.class, new net.minecraft.world.phys.AABB(center, center).inflate(6),
                candidate -> !candidate.isRemoved() && candidate.position().distanceToSqr(center) <= 36);
        if(player.containerMenu != menu || !menu.stillValid(player) || targets.size() != 1
                || targets.getFirst() != mech || !mech.validWorkbenchService(player, station))
            return serviceMessage(player, "unsafe");
        var inventory = player.getInventory();
        java.util.List<ItemStack> plan = new java.util.ArrayList<>();
        for(int i = 0; i < 36; i++) plan.add(inventory.getItem(i).copy());
        boolean repairNeeded = mech.wear() > 0 || mech.getHealth() < mech.getMaxHealth();
        boolean coolNeeded = mech.heat() > 0;
        boolean repaired = false, cooled = false;
        if(repairNeeded) for(ItemStack stack : plan) if(stack.is(CatalogueContent.item("steel"))) {
            stack.shrink(1); repaired = true; break;
        }
        if(coolNeeded) for(int i = 0; i < 36; i++) if(plan.get(i).is(Items.WATER_BUCKET)) {
            java.util.List<ItemStack> cooling = new java.util.ArrayList<>();
            for(ItemStack stack : plan) cooling.add(stack.copy());
            cooling.get(i).shrink(1);
            ItemStack bucket = new ItemStack(Items.BUCKET);
            for(ItemStack stack : cooling) if(ItemStack.isSameItemSameComponents(stack, bucket) && stack.getCount() < stack.getMaxStackSize()) {
                stack.grow(1); cooled = true; break;
            }
            if(!cooled) for(int j = 0; j < 36; j++) if(cooling.get(j).isEmpty()) {
                cooling.set(j, bucket); cooled = true; break;
            }
            if(cooled) plan = cooling;
            break;
        }
        if(!repaired && !cooled) return serviceMessage(player, "nothing");
        mech.workbenchServiceCommit = true;
        try {
            for(int i = 0; i < 36; i++) inventory.setItem(i, plan.get(i));
            if(cooled) {
                mech.entityData.set(HEAT, Math.max(0, mech.heat() - 400));
                if(mech.heat() <= RECOVER_HEAT) mech.entityData.set(LOCKED, false);
            }
            if(repaired) {
                mech.entityData.set(WEAR, Math.max(0, mech.wear() - 200));
                float repairedHealth = mech.hullHealth() + 5;
                mech.entityData.set(WRECKED, false);
                mech.setHealth(Math.min(mech.getMaxHealth(), repairedHealth));
            }
        } finally { mech.workbenchServiceCommit = false; }
        inventory.setChanged(); player.inventoryMenu.broadcastChanges(); player.containerMenu.broadcastChanges();
        player.displayClientMessage(Component.translatable("message.starfall_blueprint.mech_service_"
                + (repaired && cooled ? "both" : repaired ? (coolNeeded ? "repair_partial" : "repair") : (repairNeeded ? "cool_partial" : "cool"))), true);
        return true;
        } finally { mech.workbenchServiceRequest = false; }
    }
    private static boolean serviceMessage(ServerPlayer player, String reason) {
        player.displayClientMessage(Component.translatable("message.starfall_blueprint.mech_service_" + reason), true);
        return false;
    }
    private boolean validWorkbenchService(ServerPlayer player, BlockPos station) {
        return !isRemoved() && player.server.getPlayerList().getPlayer(player.getUUID()) == player
                && player.level() == level() && level().getBlockState(station).is(BestEngineering.WORKBENCH.get())
                && level().mayInteract(player, station) && level().mayInteract(player, blockPosition())
                && player.distanceToSqr(Vec3.atCenterOf(station)) <= 64 && distanceToSqr(player) <= 64
                && position().distanceToSqr(Vec3.atCenterOf(station)) <= 36 && canServiceAtRest(player);
    }
    public void setIsolated(boolean value) { entityData.set(ISOLATED, value); if(value) stopHorizontal(); }
    public boolean ready(int cost) { return !wrecked() && isAlive() && !isolated() && !workbenchServiceCommit && !entityData.get(LOCKED) && heat() < MAX_HEAT && wear() < MAX_WEAR && energy() >= actionEnergy(cost); }
    public boolean qualifiedFor(Player player) { return qualifiedFor(player,platformType()); }
    public static boolean qualifiedFor(Player player,String type) {
        if(!player.isAlive() || player.isSpectator()) return false;
        if(player.isCreative()) return true;
        if(BestMechProgression.COMBAT.equals(type)) return Progression.isLearned(player,"best:combat_operation");
        if(BestMechProgression.UNIVERSAL.equals(type)) return Progression.isLearned(player,"best:confluence");
        return qualified(player);
    }
    public static boolean qualified(Player player) {
        return player.isAlive() && !player.isSpectator() && BestEngineering.hasMechOperation(player)
                && BestEngineering.researchLevel(player) >= 3 && BestEngineering.hasDiagnostics(player) && BestEngineering.hasLightMobility(player);
    }
    private void stopHorizontal() { Vec3 v = getDeltaMovement(); setDeltaMovement(0, v.y, 0); }
    // All action costs use the same conversion for admission and billing. Charging stays 1:1.
    public static int actionEnergy(int cost) { return cost <= 0 ? 0 : cost - cost / 5; }
    private void spend(int cost, int heat, int wear) {
        spendExact(actionEnergy(cost), heat, wear);
    }
    void spendRepairPulse(int cost, int transferred) {
        spendExact(actionEnergy(cost) + transferred, 2, 0);
    }
    private void spendExact(int amount, int heat, int wear) {
        boolean wasLocked = entityData.get(LOCKED);
        entityData.set(ENERGY, Math.max(0, energy() - amount));
        entityData.set(HEAT, Math.min(MAX_HEAT, heat() + heat));
        entityData.set(WEAR, Math.min(MAX_WEAR, wear() + wear));
        if(heat() >= MAX_HEAT) {
            entityData.set(LOCKED, true);
            if(!wasLocked) BestMechSounds.overheat(this);
        }
        if(!ready(movementCost())) stopHorizontal();
    }
    @Override public void tick() {
        if (level().isClientSide && wrecked() && tickCount % 8 == 0) {
            level().addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE,
                    getX(), getY() + getBbHeight() * .65, getZ(), 0, .06, 0);
        }
        if(!level().isClientSide) {
            Player pilot = !wrecked() && getControllingPassenger() instanceof Player operator && qualifiedFor(operator) ? operator : null;
            entityData.set(OPERATOR_QUALIFIED, pilot != null);
            if(pilot == null) pilotInput = 0;
            if (pilot != null || handToolsOut() || tickCount % 5 == 0) entityData.set(AVAILABLE_GEAR, BestPilotLayout.available(this));
            if (handToolsOut() && (pilot == null || pilotSlot < 0 || (pilotOptions(pilotSlot) & (1 << entityData.get(ACTIVE_GEAR))) == 0))
                entityData.set(ACTIVE_GEAR, 0);
            if(drillCooldown > 0) drillCooldown--; if(weaponCooldown>0) weaponCooldown--;
            if(jumpCooldown > 0) jumpCooldown--;
            if(shieldBashCooldown > 0) shieldBashCooldown--;
            int sp = entityData.get(SHIELD_PULSE);
            if (sp > 0) entityData.set(SHIELD_PULSE, sp - 1);
            else if (sp < 0) entityData.set(SHIELD_PULSE, sp + 1);
            entityData.set(HEAT, Math.max(0, heat() - coolingRate()));
            if(heat() <= RECOVER_HEAT) entityData.set(LOCKED, false);
            if(isInLava() && isAlive()) spend(0, 10, 0);
            if (!wrecked()) {
                powerSystems.tickFusion(this, n -> entityData.set(ENERGY, energy()+n));
                java.util.UUID powerOwner=pilot!=null?pilot.getUUID():getPersistentData().hasUUID("BestSupportPilot")?getPersistentData().getUUID("BestSupportPilot"):null;
                if(powerOwner!=null) powerSystems.tickWireless(this,powerOwner);
                tickCore();
                BestMechLifting.tick(this);
                BestMechSupport.tick(this);
                combatSystems.tick();
            }
            boolean beaming = false;
            boolean repairing = false;
            boolean railCharging = false;
            if(pilot != null) {
                int bits = activeInput(pilot);
                boolean prim = (bits & INPUT_PRIMARY) != 0;
                boolean primFire = (bits & INPUT_SECONDARY) != 0;
                boolean altFire = (bits & INPUT_ALT_FIRE) != 0;
                if (engineeringCapable() && repairBeamOut()) {
                    resetDig();
                    if (prim) repairing = BestMechSupport.sustainRepairBeam(this, pilot, false);
                    else if (altFire) repairing = BestMechSupport.sustainRepairBeam(this, pilot, true);
                } else {
                    if (prim) primaryAction(pilot);
                    else resetDig();
                }
                if (shieldSelected()) {
                    tickShield(pilot, primFire, altFire);
                } else {
                    if (shieldChargeTicks > 0 || shieldRushTicks > 0) cancelShieldRush(false);
                    shieldPrevLeft = shieldPrevRight = shieldWaitRightRelease = false;
                    if (combatCapable() || weaponOut()) {
                    String activeWep = combatSystems.weapon();
                    if (railgunOut()) {
                        boolean over = combatSystems.isAltMode(BestMechCombatSystems.RAILGUN);
                        railCharging = combatSystems.tickRailgunCharge(pilot, primFire && !over, primFire && over);
                    } else if (weaponOut() && BestMechCombatSystems.MELEE.equals(activeWep)) {
                        if (primFire) fireWeapon(pilot, false, altFire);
                        else if (altFire) fireWeapon(pilot, true, true);
                    } else if (weaponOut() && BestMechCombatSystems.LASER.equals(activeWep) && combatSystems.isAltMode(BestMechCombatSystems.LASER)) {
                        if (primFire) beaming = combatSystems.sustainLaser(pilot);
                    } else if (primFire) {
                        // For all ranged weapons, left-click fires the selected mode (R toggles); right-click (altFire) acts as aim/zoom.
                        fireWeapon(pilot, combatSystems.isAltMode(activeWep), altFire);
                    }
                    }
                }
            } else if (shieldChargeTicks > 0 || shieldRushTicks > 0) {
                cancelShieldRush(false);
                shieldPrevLeft = shieldPrevRight = shieldWaitRightRelease = false;
            }
            if (!beaming && laserBeaming()) setLaserBeam(false, null);
            if (!repairing && repairBeaming()) { setRepairBeam(false, null); trackRepair(-1); }
            if (!railCharging && railgunCharging()) combatSystems.resetRailgunCharge();
            if(supportDeployed() || pilot == null || (!pilot.isCreative() && !ready(movementCost()))) {
                stopHorizontal();
                entityData.set(BOOSTING, false);
            }
            entityData.set(DRILL_COOLDOWN_SYNC, drillCooldown);
            entityData.set(WEAPON_COOLDOWN_SYNC, shieldSelected() ? Math.max(combatSystems.cooldown(), shieldBashCooldown) : combatSystems.cooldown());
            entityData.set(AMMO_COUNT, repairBeamOut() ? cargo().countItem(CatalogueContent.item("steel")) : combatSystems.currentAmmoCount());
            entityData.set(MISSILE_MODE, combatSystems.missiles().code());
            entityData.set(WEAPON_MODES, combatSystems.weaponModes());
            syncMissileLocks(pilot);
            entityData.set(LIFT_TARGET, BestMechLifting.heldEntityId(this));
            entityData.set(FRIENDLY_FIRE_SYNC, combatSystems.friendlyFire());
            entityData.set(TERRAIN_DAMAGE_SYNC, combatSystems.terrainDamage());
            entityData.set(CHANGCHUAN_SYNC, BestMechSupport.isChangchuanEnabled(this));
            syncRackMask();
        }
        super.tick();
    }
    public double cockpitEyeHeight() {
        return BestMechSize.of(platformType()).seatHeight() + 1.62;
    }
    @Override protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        if (passenger instanceof Player) {
            float yaw = yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD;
            double offset = BestMechSize.CABIN_FORWARD * BestMechSize.PIXEL;
            move.accept(passenger, getX() - Math.sin(yaw) * offset,
                    getY() + cockpitEyeHeight() - passenger.getEyeHeight(), getZ() + Math.cos(yaw) * offset);
        } else {
            super.positionRider(passenger, move);
        }
    }
    @Override public LivingEntity getControllingPassenger() { return getFirstPassenger() instanceof Player p ? p : null; }
    @Override protected boolean canAddPassenger(Entity passenger) { return getPassengers().isEmpty() && passenger instanceof Player; }
    /** The server runs riding physics, collision and gravity; clients interpolate tracking updates. */
    @Override public boolean isControlledByLocalInstance() { return !level().isClientSide; }
    @Override protected Vec3 getRiddenInput(Player player, Vec3 input) {
        return !wrecked() && !supportDeployed() && qualifiedFor(player) && (player.isCreative() || ready(movementCost()))
                ? new Vec3(player.xxa * 0.92, 0, player.zza * (player.zza < 0 ? 0.82 : 1.0)) : Vec3.ZERO;
    }
    @Override protected void tickRidden(Player player, Vec3 input) {
        if(!wrecked() && !level().isClientSide && qualifiedFor(player) && (player.isCreative() || ready(0))) {
            setYRot(player.getYRot()); setXRot(0); yBodyRot = getYRot(); yHeadRot = getYRot();
        }
        setJumping(false);
    }
    @Override protected float getRiddenSpeed(Player player) {
        return movementSpeed();
    }
    @Override public void travel(Vec3 input) {
        if (level().isClientSide) {
            super.travel(Vec3.ZERO);
            return;
        }
        Player pilot = !wrecked() && getControllingPassenger() instanceof Player p && qualifiedFor(p) ? p : null;
        boolean creative = pilot != null && pilot.isCreative();
        int bits = activeInput(pilot);
        boolean jumpHeld = (bits & INPUT_JUMP) != 0;
        boolean sprintReq = (bits & INPUT_SPRINT) != 0 && input.horizontalDistanceSqr() > 1.0E-6;
        boolean operational = pilot != null && !supportDeployed() && (creative || ready(movementCost()));
        if (pilot != null && !creative && !operational && !supportDeployed()
                && (Math.abs(pilot.xxa) > 1.0E-3f || Math.abs(pilot.zza) > 1.0E-3f) && tickCount % 40 == 0) {
            if (thermalLocked() || heat() >= MAX_HEAT) notifyPilot(pilot, Component.literal("机甲过热锁定，冷却至 400 后恢复"));
            else if (wear() >= MAX_WEAR) notifyPilot(pilot, Component.literal("机甲磨损耗尽，请先在终端或装配台维修"));
            else if (energy() < actionEnergy(movementCost())) notifyPilot(pilot, Component.literal("机甲电量不足，请潜行按住右键瞄准发电机、放入充能槽或停在整备平台充能"));
        }
        boolean sprint = operational && sprintReq && (creative || ready(movementCost() * 3 / 2));
        boolean commanded = operational && input.horizontalDistanceSqr() > 1.0E-6;
        boolean boostingNow = sprint;

        Vec3 vel = getDeltaMovement();
        double vx = vel.x, vy = vel.y, vz = vel.z;
        boolean flight = flying() && operational && !isolated() && !isInWater() && !isInLava()
                && (creative || ready(flightCost()));
        boolean descending = (bits & INPUT_DESCEND) != 0;
        if (flight) {
            if (!onGround()) flightLeftGround = true;
            if (flightLeftGround && onGround()) {
                flight = false;
            } else {
                double verticalTarget = descending ? -0.44 : jumpHeld ? 0.62 : onGround() ? 0.38 : 0;
                vy = Math.abs(verticalTarget - vy) < 0.012 ? verticalTarget
                        : net.minecraft.util.Mth.lerp(0.55, vy, verticalTarget);
                double ceiling = level().getMaxBuildHeight() - getBoundingBox().maxY;
                if (vy > 0) vy = Math.min(vy, Math.max(0, ceiling));
                resetFallDistance();
                if (!creative) spend(flightCost(), sprint ? 4 : 1, 0);
                if (tickCount % 12 == 0) BestMechSounds.thruster(this);
            }
        } else if (operational && jumpHeld) {
            if (isInWater() && (creative || ready(400))) {
                vy = Math.max(vy + 0.14, 0.26);
                if (!creative) spend(400, 2, 0);
                boostingNow = true;
            } else if (onGround() && jumpCooldown == 0 && (creative || ready(2000))) {
                vy = 0.72;
                jumpCooldown = 8;
                hasImpulse = true;
                if (!creative) spend(2000, 15, 0);
                BestMechSounds.jump(this);
                boostingNow = true;
            }
        }
        entityData.set(FLYING, flight);

        entityData.set(BOOSTING, boostingNow);

        boolean rushing = shieldRushTicks > 0 && operational && shielding();
        if (rushing) {
            Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
            double rushSpeed = 1.05 * (isInWater() ? 0.80 : isInLava() ? 0.65 : 1.0);
            vx = fwd.x * rushSpeed;
            vz = fwd.z * rushSpeed;
            boostingNow = true;
            entityData.set(BOOSTING, true);
        } else if (commanded) {
            float waterMult = isInWater() ? (engineeringCapable() ? 0.85f : 0.65f) : isInLava() ? 0.5f : 1.0f;
            float airMult = flight ? 1.42f : 1.0f;
            float chargeMult = shieldChargeTicks > 0 ? 0.45f : 1.0f;
            float targetSpeed = movementSpeed() * 1.85f * (sprint ? 1.50f : 1.0f) * waterMult * airMult * chargeMult;
            double len = input.horizontalDistance();
            double normX = len > 1.0 ? input.x / len : input.x;
            double normZ = len > 1.0 ? input.z / len : input.z;
            float rad = getYRot() * ((float) Math.PI / 180f);
            float sin = net.minecraft.util.Mth.sin(rad), cos = net.minecraft.util.Mth.cos(rad);
            double wishX = (normX * cos - normZ * sin) * targetSpeed;
            double wishZ = (normZ * cos + normX * sin) * targetSpeed;
            double accel = onGround() ? 0.72 : isInWater() ? 0.52 : 0.60;
            vx = net.minecraft.util.Mth.lerp(accel, vx, wishX);
            vz = net.minecraft.util.Mth.lerp(accel, vz, wishZ);
        } else if (!operational) {
            vx = 0; vz = 0;
        } else {
            double damp = onGround() ? 0.17 : 0.34;
            vx *= damp; vz *= damp;
            if (vx * vx + vz * vz < 0.0025) { vx = 0; vz = 0; }
        }

        if (!flight && !isNoGravity()) {
            double gravity = isInWater() ? 0.025 : 0.08;
            vy = Math.max(-1.2, (vy - gravity) * (isInWater() ? 0.88 : 0.98));
        }
        setDeltaMovement(vx, vy, vz);

        double beforeX = getX(), beforeZ = getZ();
        move(MoverType.SELF, getDeltaMovement());
        calculateEntityAnimation(false);

        if (rushing) {
            if (pilot != null) rushSweep(pilot);
            double moved = Math.hypot(getX() - beforeX, getZ() - beforeZ);
            if (moved < 0.08) {
                if (++shieldStallTicks >= 6) {
                    if (pilot != null) shieldWallSlam(pilot);
                    cancelShieldRush(false);
                }
            } else {
                shieldStallTicks = 0;
            }
        }

        if (flight && flightLeftGround && onGround()) entityData.set(FLYING, false);
        if (!flight && commanded && Math.abs(getX() - beforeX) + Math.abs(getZ() - beforeZ) > 1.0E-5) {
            int stepCost = sprint ? movementCost() * 3 / 2 : movementCost();
            int stepHeat = movementHeat() + (sprint ? 4 : 0);
            if (!creative) {
                spend(stepCost, stepHeat, 0);
                if (++workTicks >= 100) { workTicks = 0; entityData.set(WEAR, Math.min(MAX_WEAR, wear() + 1)); }
            }
            if (onGround() && ++stepSoundTicks >= (sprint ? 6 : 9)) {
                stepSoundTicks = 0;
                BestMechSounds.footstep(this);
            }
        }
        if (!operational || (!creative && !ready(movementCost()))) {
            stopHorizontal();
            entityData.set(BOOSTING, false);
        }
    }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type) { return false; }
    @Override public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        if (fallDistance > 2.0f && level() instanceof net.minecraft.server.level.ServerLevel server) {
            float power = net.minecraft.util.Mth.clamp((fallDistance - 2.0f) / 14.0f, 0.2f, 1.0f);
            var floor = getBlockStateOn();
            double baseRadius = getBbWidth() * 0.45;
            if (!floor.isAir()) {
                var debris = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, floor);
                int debrisRing = fallDistance > 6.5f ? 16 : 10;
                for (int i = 0; i < debrisRing; i++) {
                    double angle = i * Math.PI * 2 / debrisRing;
                    server.sendParticles(debris, getX() + Math.cos(angle) * baseRadius, getY() + .09, getZ() + Math.sin(angle) * baseRadius,
                            fallDistance > 6.5f ? 4 : 2, .22, .10, .22, .12 + power * .10);
                }
            }
            // Radial expanding ground landing smoke & dust shockwave ring.
            int puffs = 14 + (int) (power * 18);
            double outwardSpeed = 0.16 + power * 0.28;
            for (int i = 0; i < puffs; i++) {
                double angle = i * Math.PI * 2 / puffs;
                double dx = Math.cos(angle), dz = Math.sin(angle);
                double sx = getX() + dx * baseRadius;
                double sz = getZ() + dz * baseRadius;
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        sx, getY() + 0.14, sz, 0, dx * outwardSpeed * 0.55, 0.04 + power * 0.05, dz * outwardSpeed * 0.55, 1.0);
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                        sx, getY() + 0.18, sz, 0, dx * outwardSpeed, 0.06 + power * 0.07, dz * outwardSpeed, 1.0);
                if (fallDistance > 6.0f && (i & 1) == 0) {
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                            sx, getY() + 0.22, sz, 0, dx * outwardSpeed * 1.15, 0.03, dz * outwardSpeed * 1.15, 1.0);
                }
            }
            BestMechSounds.footstep(this);
            if (fallDistance > 6.0f) {
                server.playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.MACE_SMASH_GROUND,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.7f + power * 0.8f, 0.72f - power * 0.14f);
            }
        }
        return false;
    }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean onClimbable() { return false; }
    @Override public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) { return false; }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        // Never gate dismount on power, knowledge, isolation or cooldown.
        BlockPos base = blockPosition();
        for(int radius = 2; radius <= 5; radius++) for(int dy = 1; dy >= -2; dy--)
            for(int dx = -radius; dx <= radius; dx++) for(int dz = -radius; dz <= radius; dz++) {
                if(Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                BlockPos pos = base.offset(dx, dy, dz);
                if(!level().hasChunkAt(pos) || !level().getFluidState(pos).isEmpty()) continue;
                Vec3 safe = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), pos, true);
                if(safe != null && level().noCollision(passenger, passenger.getType().getDimensions().makeBoundingBox(safe))) return safe;
            }
        // Enclosed vehicle: roof exit is collision checked, then vanilla emergency fallback.
        for(int rise = 0; rise <= 16; rise++) {
            Vec3 roof = new Vec3(getX(), getBoundingBox().maxY + 0.01 + rise, getZ());
            if(roof.y + passenger.getBbHeight() >= level().getMaxBuildHeight()) break;
            if(DismountHelper.canDismountTo(level(), roof, passenger, Pose.STANDING)
                    && level().getFluidState(BlockPos.containing(roof)).isEmpty()) return roof;
        }
        return super.getDismountLocationForPassenger(passenger);
    }
    public int receiveMaintenanceEnergy(int max, boolean simulate) {
        if(level().isClientSide || !isAlive() || workbenchServiceCommit) return 0;
        long now=level().getGameTime(); int used=chargeTick==now?chargeUsed:0;
        int n=Math.max(0,Math.min(Math.min(max,100_000-used),capacity()-energy()));
        if(!simulate && n>0){entityData.set(ENERGY,energy()+n);chargeTick=now;chargeUsed=used+n;}
        return n;
    }
    public IEnergyStorage energyPort() { return new IEnergyStorage() {
        public int receiveEnergy(int max, boolean simulate) {
            if(level().isClientSide || isolated() || workbenchServiceCommit || !isAlive()) return 0;
            long now = level().getGameTime(); int used = chargeTick == now ? chargeUsed : 0;
            int n = Math.max(0, Math.min(Math.min(max, 20_000 - used), capacity() - energy()));
            if(!simulate && n > 0) { entityData.set(ENERGY, energy() + n); chargeTick = now; chargeUsed = used + n; }
            return n;
        }
        public int extractEnergy(int max, boolean simulate) { return 0; }
        public int getEnergyStored() { return energy(); }
        public int getMaxEnergyStored() { return capacity(); }
        public boolean canExtract() { return false; }
        public boolean canReceive() { return !isolated() && !workbenchServiceCommit && isAlive(); }
    }; }
    public CompoundTag stateTag() {
        CompoundTag tag = new CompoundTag(); tag.putInt(BestMechProgression.STATE,upgradeMask()); tag.putInt("WeaponCooldown",combatSystems.cooldown()); tag.putInt("Energy", energy()); tag.putInt("Heat", heat()); tag.putInt("Wear", wear());
        tag.putBoolean("Isolated", isolated()); tag.putBoolean("ThermalLock", entityData.get(LOCKED)); tag.putBoolean("SupportDeployed", supportDeployed());
        tag.putInt("ChainMode", chainMode());
        tag.put("HarvestBook", optics.getItem(0).saveOptional(registryAccess()));
        tag.putInt("DigWidth", entityData.get(DIG_WIDTH));
        tag.putInt("DigLength", entityData.get(DIG_LENGTH));
        tag.putBoolean("SilkCollection", silkCollection());
        tag.putInt("DroneToggles", droneToggles());
        tag.put("PilotLayout", entityData.get(PILOT_LAYOUT).copy());
        BestMechSupport.writeChangchuanState(this, tag);
        tag.putInt("WorkTicks", workTicks); tag.putInt("DrillCooldown", drillCooldown); tag.putFloat("Health", hullHealth());
        tag.putLong("ChargeTick", chargeTick); tag.putInt("ChargeUsed", chargeUsed);
        tag.putString(BestMechBodies.STATE, bodyKey());
        tag.putString(BestMechCores.STATE, coreKey()); tag.putInt("CoreFuelTicks", coreFuelTicks()); tag.putInt("CoreWorkTicks", coreWorkTicks);
        tag.putString(BestMechLegs.STATE, legsKey());
        ListTag rackItems = new ListTag();
        for (int i = 0; i < RACK_SIZE; i++) if (!rack.getItem(i).isEmpty()) {
            CompoundTag entry = new CompoundTag(); entry.putInt("Slot", i);
            entry.put("Item", rack.getItem(i).save(registryAccess())); rackItems.add(entry);
        }
        tag.put("Rack", rackItems);
        ListTag items = new ListTag();
        for(int i = 0; i < cargoSlots(); i++) if(!cargo.getItem(i).isEmpty()) {
            CompoundTag entry = new CompoundTag(); entry.putInt("Slot", i);
            entry.put("Item", cargo.getItem(i).save(registryAccess())); items.add(entry);
        }
        tag.put("Cargo", items);
        tag.putBoolean("PublicShield", allowsOtherShooters());
        tag.putBoolean("UnifiedCollector",true);
        tag.putUUID("MechId",mechId);
        if(engineeringSource!=null) tag.putUUID("EngineeringSource",engineeringSource);
        if(combatSource!=null) tag.putUUID("CombatSource",combatSource);
        if(hasCustomName()) tag.putString("Name", Component.Serializer.toJson(getCustomName(), registryAccess()));
        combatSystems.save(tag);
        tag.putInt("SteelPulses", steelPulses);
        tag.putInt("RailDelay", railDelay());
        powerSystems.save(tag);
        if(getControllingPassenger() instanceof Player pilot && qualifiedFor(pilot)) tag.putUUID("BestSupportPilot",pilot.getUUID());
        else if(getPersistentData().hasUUID("BestSupportPilot")) tag.putUUID("BestSupportPilot",getPersistentData().getUUID("BestSupportPilot"));
        return tag;
    }
    public void loadState(CompoundTag tag) {
        tag=tag.copy();
        entityData.set(PILOT_LAYOUT, tag.getCompound("PilotLayout"));
        if(tag.hasUUID("MechId")) mechId=tag.getUUID("MechId");
        engineeringSource=tag.hasUUID("EngineeringSource")?tag.getUUID("EngineeringSource"):null;
        combatSource=tag.hasUUID("CombatSource")?tag.getUUID("CombatSource"):null;
        entityData.set(UPGRADES,BestMechProgression.sanitize(platformType(),BestMechProgression.mask(tag)));
        weaponCooldown=Math.clamp(tag.getInt("WeaponCooldown"),0,100);
        rack.clearContent();
        ListTag rackItems = tag.getList("Rack", Tag.TAG_COMPOUND);
        for (int i = 0; i < rackItems.size(); i++) {
            CompoundTag entry = rackItems.getCompound(i); int slot = entry.getInt("Slot");
            ItemStack stack = ItemStack.parseOptional(registryAccess(), entry.getCompound("Item"));
            if (slot >= 0 && slot < RACK_SIZE && !(stack.getItem() instanceof BestMechItem)) rack.setItem(slot, stack);
        }
        syncRackMask();
        syncBody(BestMechBodies.read(tag));
        syncLegs(BestMechLegs.read(tag));
        entityData.set(CORE, BestMechCores.read(tag));
        entityData.set(CORE_FUEL_TICKS, Math.clamp(tag.getInt("CoreFuelTicks"), 0, BestMechCores.MAX_FUEL_TICKS));
        coreWorkTicks = Math.clamp(tag.getInt("CoreWorkTicks"), 0, 999);
        entityData.set(ENERGY, Math.clamp(tag.getInt("Energy"), 0, capacity()));
        cargo.clearContent(); ListTag items = tag.getList("Cargo", Tag.TAG_COMPOUND);
        for(int i = 0; i < items.size(); i++) {
            CompoundTag entry = items.getCompound(i); int slot = entry.getInt("Slot");
            ItemStack stack = ItemStack.parseOptional(registryAccess(), entry.getCompound("Item"));
            // Only active cargo cells belong to this configured platform.
            if(slot >= 0 && slot < cargoSlots() && !(stack.getItem() instanceof BestMechItem)) cargo.setItem(slot, stack);
        }
        entityData.set(PUBLIC_SHIELD, tag.getBoolean("PublicShield"));
        migrateCollector(!tag.getBoolean("UnifiedCollector"));
        entityData.set(HEAT, Math.clamp(tag.getInt("Heat"), 0, MAX_HEAT)); entityData.set(WEAR, Math.clamp(tag.getInt("Wear"), 0, MAX_WEAR));
        entityData.set(ISOLATED, false); entityData.set(LOCKED, tag.getBoolean("ThermalLock") || heat() >= MAX_HEAT);
        entityData.set(SUPPORT_DEPLOYED, !hasUpgrade(BestMechProgression.ZHENYUAN) && supportsParkingSupport() && tag.getBoolean("SupportDeployed"));
        optics.setItem(0, ItemStack.parseOptional(registryAccess(), tag.getCompound("HarvestBook")));
        entityData.set(CHAIN_MODE, Math.clamp(tag.getInt("ChainMode"),0,2));
        entityData.set(DIG_WIDTH, tag.contains("DigWidth") ? Math.clamp(tag.getInt("DigWidth"),1,9) : 3);
        entityData.set(DIG_LENGTH, tag.contains("DigLength") ? Math.clamp(tag.getInt("DigLength"),1,9) : 3);
        entityData.set(SILK_COLLECTION, tag.getBoolean("SilkCollection"));
        entityData.set(DRONE_TOGGLES, tag.contains("DroneToggles") ? (tag.getInt("DroneToggles") & 15) : 15);
        BestMechSupport.readChangchuanState(this, tag);
        workTicks = Math.clamp(tag.getInt("WorkTicks"), 0, 99); drillCooldown = Math.clamp(tag.getInt("DrillCooldown"), 0, 40);
        chargeTick = tag.contains("ChargeTick") ? tag.getLong("ChargeTick") : Long.MIN_VALUE;
        chargeUsed = Math.clamp(tag.getInt("ChargeUsed"), 0, 100_000);
        if(tag.hasUUID("BestSupportPilot")) getPersistentData().putUUID("BestSupportPilot",tag.getUUID("BestSupportPilot"));
        combatSystems.load(tag);
        steelPulses = Math.clamp(tag.getInt("SteelPulses"), 0, 5);
        railDelay(tag.getInt("RailDelay") == 72 ? 72 : 38);
        powerSystems.load(tag);
        if (!level().isClientSide) entityData.set(VISUAL_WIRELESS, powerSystems.wirelessInstalled());
        setHealth(tag.contains("Health") ? Math.clamp(tag.getFloat("Health"), 0, getMaxHealth()) : getMaxHealth());
        if(tag.contains("Name")) { try { setCustomName(Component.Serializer.fromJson(tag.getString("Name"), registryAccess())); } catch(RuntimeException ignored) {} }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); tag.put("BestMech", stateTag()); }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        syncBody(BestMechBodies.read(tag.getCompound("BestMech")));
        super.readAdditionalSaveData(tag);
        if(tag.contains("BestMech")) loadState(tag.getCompound("BestMech"));
        setNoAi(true); setPersistenceRequired();
    }
    private ItemStack packedStack() {
        ItemStack stack = CatalogueContent.stack(BestMechProgression.itemKey(platformType()), 1); BestMechItem.setState(stack, stateTag());
        if(hasCustomName()) stack.set(DataComponents.CUSTOM_NAME, getCustomName()); return stack;
    }
    public boolean pack(Player player) {
        if(level().isClientSide || packed || !isAlive() || !qualifiedFor(player) || !getPassengers().isEmpty()
                || !onGround() || getDeltaMovement().horizontalDistanceSqr() > 0.001
                || Math.abs(getDeltaMovement().y) > 0.1 || isInWater() || isInLava()) return false;
        ItemStack stack = packedStack(); int slot = player.getInventory().getFreeSlot();
        if(slot < 0) return false;
        player.getInventory().setItem(slot, stack); player.getInventory().setChanged(); packed = true; cargo.clearContent(); rack.clearContent(); discard(); return true;
    }
    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        if(packed) return; packed = true;
        // A destroyed chassis remains destroyed when packed; repairs require a live deployed chassis.
        boolean drops = level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)
                && !(source.getEntity() instanceof Player p && p.isCreative());
        for(int i = 0; i < cargo.getContainerSize(); i++) {
            ItemStack stack = cargo.removeItemNoUpdate(i); if(drops && !stack.isEmpty()) spawnAtLocation(stack);
        }
        cargo.clearContent();
        for(int i = 0; i < rack.getContainerSize(); i++) {
            ItemStack stack = rack.removeItemNoUpdate(i); if(drops && !stack.isEmpty()) spawnAtLocation(stack);
        }
        rack.clearContent();
        if(drops) spawnAtLocation(packedStack());
    }
    private BlockPos digging;
    private float digProgress;
    private long nextPunch, nextDigSwing;
    private void resetDig() {
        if (digging != null) level().destroyBlockProgress(getId(), digging, -1);
        digging = null;
        digProgress = 0;
    }
    private void primaryAction(Player player) {
        if (!(player instanceof ServerPlayer pilot) || !qualifiedFor(player)) { resetDig(); return; }
        boolean creative = pilot.isCreative();
        if (!creative && !ready(200)) {
            resetDig();
            if (tickCount % 40 == 0) {
                if (thermalLocked() || heat() >= MAX_HEAT) notifyPilot(pilot, Component.literal("机甲过热锁定，冷却至 400 后恢复"));
                else if (wear() >= MAX_WEAR) notifyPilot(pilot, Component.literal("机甲磨损耗尽，请先维修"));
                else if (energy() < actionEnergy(200)) notifyPilot(pilot, Component.literal("机甲电量不足，机械手无法作业"));
            }
            return;
        }
        double handReach = Math.max(workReach(), Math.max(9.0, pilot.blockInteractionRange()));
        Vec3 eye = pilot.getEyePosition(), end = eye.add(pilot.getLookAngle().scale(handReach));
        var block = level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, pilot));
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(level(), this, eye, block.getLocation(),
                new net.minecraft.world.phys.AABB(eye,end).inflate(1.2), e -> e != pilot && e.isPickable() && !e.isSpectator());
        if (hit != null) {
            resetDig();
            if (level().getGameTime() >= nextPunch) {
                nextPunch = level().getGameTime() + 12;
                triggerHandSwing();
                BestMechSounds.weapon(this, BestMechCombatSystems.MELEE);
                hit.getEntity().hurt(damageSources().playerAttack(pilot), 10f);
                if (!creative) spend(200, 1, 0);
            }
            return;
        }
        if (handToolsOut()) { resetDig(); work(pilot); return; }
        if (block.getType() != HitResult.Type.BLOCK) {
            resetDig();
            if (level().getGameTime() >= nextPunch) {
                nextPunch = level().getGameTime() + 12;
                triggerHandSwing();
            }
            return;
        }
        if (!creative && !ready(1000)) {
            resetDig();
            if (tickCount % 40 == 0) notifyPilot(pilot, Component.literal("机甲电量不足，机械手无法挖掘"));
            return;
        }
        BlockPos pos = block.getBlockPos();
        if (!pilot.mayBuild() || !Outpost.allows(level(),pos) || !level().mayInteract(pilot,pos)) { resetDig(); return; }
        if (!pos.equals(digging)) { resetDig(); digging = pos.immutable(); }
        if (level().getGameTime() >= nextDigSwing) {
            nextDigSwing = level().getGameTime() + 7;
            triggerHandSwing();
        }
        var state = level().getBlockState(pos);
        var tool = new ItemStack(state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE) ? Items.IRON_AXE :
                state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL) ? Items.IRON_SHOVEL : Items.IRON_PICKAXE);
        float hardness = state.getDestroySpeed(level(),pos);
        if (hardness < 0 && !pilot.isCreative()) { resetDig(); return; }
        boolean harvest = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        digProgress += hardness <= 0 || pilot.isCreative() ? 1 : tool.getDestroySpeed(state) / hardness / (harvest ? 30 : 100);
        if (digProgress < 1) { level().destroyBlockProgress(getId(),pos,(int)(digProgress*10)); return; }
        var previous = pilot.getMainHandItem();
        boolean broken = false;
        try {
            pilot.setItemInHand(InteractionHand.MAIN_HAND,tool);
            broken = pilot.gameMode.destroyBlock(pos);
        } finally { pilot.setItemInHand(InteractionHand.MAIN_HAND,previous); resetDig(); }
        if (broken && !creative) spend(1000, 2, 0);
    }
    public boolean drill(Player player) { return work(player); }
    public boolean work(Player player) {
        if (!handToolsOut()) return false;
        if(weaponOut()) return fireWeapon(player);
        if(!armOut()) return false;
        boolean creative = player.isCreative();
        if(wrecked() || effectiveArm().isEmpty() || !armCompatible() || !(player instanceof ServerPlayer server) || player.getVehicle() != this || getControllingPassenger() != player
                || !qualifiedFor(player) || !isAlive() || isolated() || workbenchServiceCommit || drillCooldown > 0
                || (!onGround() && !isInWater()) || isInLava() || !player.mayBuild()) return false;
        if(!creative && !ready(workCost())) {
            if(thermalLocked() || heat() >= MAX_HEAT) notifyPilot(player, Component.literal("机甲过热锁定，冷却至 400 后恢复"));
            else if(wear() >= MAX_WEAR) notifyPilot(player, Component.literal("机甲磨损耗尽，请先维修"));
            else if(energy() < actionEnergy(workCost())) notifyPilot(player, Component.literal("机甲电量不足，无法驱动相位采集器"));
            return false;
        }
        Vec3 from = player.getEyePosition(); double reach = Math.max(workReach(), player.blockInteractionRange());
        BlockHitResult hit = level().clip(new ClipContext(from, from.add(player.getLookAngle().scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if(hit.getType() != HitResult.Type.BLOCK) return false;
        BlockPos center = hit.getBlockPos();
        boolean chain = chainTarget(player, center);
        boolean areaWork = chain || !player.isShiftKeyDown() && (digWidth() > 1 || digLength() > 1);
        var cutMaterial = level().getBlockState(center);
        if(!breakWorkBlock(server, center, from, reach, creative)) return false;
        Vec3 contact = hit.getLocation();
        MechHarvest.pulse(server,contact);
        server.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                contact.x, contact.y, contact.z, areaWork ? 16 : 8, .22, .17, .22, .08);
        server.serverLevel().sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                net.minecraft.core.particles.ParticleTypes.BLOCK, cutMaterial), contact.x, contact.y, contact.z,
                areaWork ? 24 : 12, .24, .16, .24, .11);
        int effectTier = hasUpgrade(BestMechProgression.ZHENYUAN) ? 2 :
                BestMechArms.areaWork(effectiveArm()) || hasUpgrade(BestMechProgression.ENGINEERING_EXTENSION) ? 1 : 0;
        BestMechFlare.rings(server.serverLevel(), contact, Vec3.atLowerCornerOf(hit.getDirection().getNormal()), effectTier);
        BestMechSounds.drill(this, areaWork);
        // Cooldown belongs to the action. Candidate breaks deliberately do not re-enter work().
        drillCooldown = workCooldown();
        if (chain) {
            MechHarvest.chain(level(), center, cutMaterial, 64, () -> creative || ready(workCost()),
                    pos -> breakWorkBlock(server, pos, from, reach, creative));
        } else if(areaWork) {
            for (BlockPos candidate : digPlane(player, hit)) {
                if (candidate.equals(center)) continue;
                if (!creative && !ready(workCost())) break;
                breakWorkBlock(server, candidate.immutable(), from, reach, creative);
            }
        }
        return true;
    }
    /** Server-authoritative direct fire: nearest intersected living target, never through blocks. */
    public boolean fireWeapon(Player player) {
        return fireWeapon(player, false, false);
    }
    public boolean fireWeapon(Player player, boolean altFire, boolean aimed) {
        if (!weaponOut() || !combatSystems.fire(player, altFire, aimed)) return false;
        entityData.set(SHOT_SEQUENCE, shotSequence() + 1);
        return true;
    }
    // Area effects may enumerate both occupants of the same space in either order.
    // Pair only opposite routes in the same tick. Repeated hits on one route remain independent.
    private record Impact(net.minecraft.world.damagesource.DamageType type, int direct, int attacker, Vec3 origin) {}
    private final java.util.Map<Impact, Integer> cockpitHits = new java.util.HashMap<>();
    private long impactTick = Long.MIN_VALUE;
    private boolean duplicateImpact(DamageSource source, boolean viaPilot) {
        long now = level().getGameTime();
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
    @Override public boolean hurt(DamageSource source,float damage) {
        if (getControllingPassenger() != null && duplicateImpact(source, false)) return false;
        return hurtHull(source, damage);
    }
    void hurtOccupant(DamageSource source, float damage) {
        if (!duplicateImpact(source, true)) hurtHull(source, damage);
    }
    /** Preserve components. Overflow remains in legacy slots until there is free cargo space. */
    private void migrateCollector(boolean chooseActive) {
        int strongest=RACK_DRILL, score=-1;
        if(chooseActive) for(int i=RACK_DRILL;i<=RACK_HEAVY_EXCAVATOR;i++) {
            var part=rack.getItem(i);
            String key=BestMechArms.key(part);
            if(key.isEmpty()) continue;
            int rank=ToolTierUpgrades.tier(part)*2+(BestMechArms.areaWork(key)?1:0);
            if(rank>score) { score=rank; strongest=i; }
        }
        if(strongest!=RACK_DRILL) {
            var old=rack.removeItemNoUpdate(RACK_DRILL);
            rack.setItem(RACK_DRILL,rack.removeItemNoUpdate(strongest));
            rack.setItem(strongest,old);
        }
        for(int i=RACK_EXCAVATOR;i<=RACK_HEAVY_EXCAVATOR;i++) {
            if(BestMechArms.key(rack.getItem(i)).isEmpty()) continue;
            for(int j=0;j<cargoSlots();j++) if(cargo.getItem(j).isEmpty()) {
                cargo.setItem(j,rack.removeItemNoUpdate(i)); break;
            }
        }
        syncRackMask();
    }

    public boolean shieldSelected() { return entityData.get(ACTIVE_GEAR) == BestPilotLayout.SHIELD; }
    public boolean shieldEnabled() { return entityData.get(SHIELD_ENABLED); }
    public boolean shieldRaised() {
        boolean hasShield = level().isClientSide
                ? (availableGear() & (1 << BestPilotLayout.SHIELD)) != 0
                : (BestPilotLayout.available(this) & (1 << BestPilotLayout.SHIELD)) != 0;
        return shieldSelected() && shieldEnabled() && hasShield && !wrecked()
                && (energy() > 0 || (getControllingPassenger() instanceof Player p && p.isCreative()));
    }
    public boolean shielding() {
        return shieldRaised() && getControllingPassenger() instanceof Player pilot && qualifiedFor(pilot) && (pilot.isCreative() || ready(0));
    }
    /** 0 = idle, 1..100 = charging percentage, 101..200 = actively rushing (100 + remaining %). */
    public int shieldChargeSynced() { return entityData.get(SHIELD_CHARGE); }
    public boolean shieldCharging() { int s = shieldChargeSynced(); return s > 0 && s <= 100; }
    public boolean shieldRushing() { return shieldChargeSynced() > 100; }
    /** Positive 1..8 = bash lunge animation; negative -6..-1 = block impact flash. */
    public int shieldPulseSynced() { return entityData.get(SHIELD_PULSE); }
    public int shieldHit() { return entityData.get(SHIELD_HIT); }

    private void tickShield(Player pilot, boolean left, boolean right) {
        if (!shielding() || supportDeployed()) {
            cancelShieldRush(false);
            shieldPrevLeft = left;
            shieldPrevRight = right;
            return;
        }
        boolean leftPressed = left && !shieldPrevLeft;
        boolean rightPressed = right && !shieldPrevRight;
        if (!right) shieldWaitRightRelease = false;
        shieldPrevLeft = left;
        shieldPrevRight = right;

        if (shieldRushTicks > 0) {
            if (leftPressed || (rightPressed && !shieldWaitRightRelease) || pilot.zza < -0.15f) {
                cancelShieldRush(true);
                return;
            }
            shieldRushTicks--;
            if (shieldRushTicks <= 0) {
                shieldRushFinishPush(pilot);
                entityData.set(SHIELD_CHARGE, 0);
                shieldRushHits.clear();
                shieldStallTicks = 0;
            } else {
                int rem = Math.clamp((int) Math.round(99.0 * shieldRushTicks / Math.max(1, shieldRushMax)), 0, 99);
                entityData.set(SHIELD_CHARGE, 101 + rem);
            }
            return;
        }

        if (right && !shieldWaitRightRelease) {
            if (shieldChargeTicks == 0 && !pilot.isCreative() && !ready(2000)) return;
            shieldChargeTicks = Math.min(20, shieldChargeTicks + 1);
            int pct = Math.clamp(shieldChargeTicks * 100 / 20, 1, 100);
            entityData.set(SHIELD_CHARGE, pct);
            if (shieldChargeTicks == 1 || shieldChargeTicks % 4 == 0) {
                level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_CHARGE,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.45f, 0.72f + 0.85f * (pct / 100f));
                if (level() instanceof net.minecraft.server.level.ServerLevel server) {
                    Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
                    Vec3 c = position().add(fwd.scale(getBbWidth() * 0.72)).add(0, getBbHeight() * 0.5, 0);
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 3 + pct / 30, .55, .6, .55, .08);
                }
            }
            if (shieldChargeTicks >= 20) {
                startShieldRush(pilot, 76);
                shieldWaitRightRelease = true;
            }
            return;
        } else if (shieldChargeTicks > 0) {
            int charged = shieldChargeTicks;
            shieldChargeTicks = 0;
            entityData.set(SHIELD_CHARGE, 0);
            if (charged >= 7) {
                int duration = 40 + (charged - 7) * 36 / 13;
                startShieldRush(pilot, duration);
            }
            return;
        }

        if (leftPressed && shieldBashCooldown == 0) {
            shieldBash(pilot);
        }
    }

    private boolean canShieldHit(Player pilot, LivingEntity target) {
        if (target.level() != level() || target == this || target == pilot || target.isPassengerOfSameVehicle(this)
                || !target.isAlive() || target.isSpectator() || target.isInvulnerable()) return false;
        if (!level().hasChunkAt(target.blockPosition()) || !level().getWorldBorder().isWithinBounds(target.blockPosition())
                || !level().mayInteract(pilot, target.blockPosition())) return false;
        if (!combatSystems.damageAllowed(pilot,target,true)) return false;
        Vec3 hit = target.getBoundingBox().getCenter();
        Vec3 start = new Vec3(getX(), Math.clamp(hit.y,getY()+.2,getY()+getBbHeight()), getZ());
        return level().clip(new net.minecraft.world.level.ClipContext(start,hit,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this))
                .getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private static double shieldMobility(LivingEntity e) {
        if (e instanceof FurnaceWarden || e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) return 0;
        if (e instanceof BestMechEntity) return .18;
        if (e instanceof net.minecraft.world.entity.boss.wither.WitherBoss) return .08;
        return Math.min(1, 3.0 / Math.max(1,e.getBbWidth()*e.getBbHeight()))
                * (1-Math.clamp(e.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE),0,1));
    }

    private static void shieldPush(LivingEntity target, Vec3 forward, double speed, double lift) {
        double factor = shieldMobility(target);
        if (factor <= 0) return;
        target.push(forward.x*speed*factor,lift*factor,forward.z*speed*factor);
        target.hurtMarked=true;
    }

    public boolean shieldBash(Player pilot) {
        if (level().isClientSide || pilot!=getControllingPassenger() || !shielding() || shieldBashCooldown > 0 || shieldRushTicks > 0) return false;
        boolean creative = pilot.isCreative();
        int cost = creative ? 0 : 1200;
        if (!creative && !ready(cost)) return false;
        if (!creative) spend(cost, 10, 0);
        shieldBashCooldown = 16;
        entityData.set(SHIELD_PULSE, 10);
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot()).normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double w = getBbWidth(), h = getBbHeight();
        double halfW = w * 1.32;
        double maxFwd = w * 1.45 + 3.2;
        Vec3 center = position();
        var box = new net.minecraft.world.phys.AABB(
                center.x - maxFwd - halfW, center.y - 0.6, center.z - maxFwd - halfW,
                center.x + maxFwd + halfW, center.y + h * 1.25, center.z + maxFwd + halfW);
        float dmg = (hasUpgrade(BestMechProgression.TIANPU) || hasUpgrade(BestMechProgression.ZHENYUAN)) ? 26f : combatCapable() ? 20f : 16f;
        for (var e : level().getEntitiesOfClass(LivingEntity.class, box, target -> canShieldHit(pilot, target))) {
            Vec3 delta = e.getBoundingBox().getCenter().subtract(center);
            double ahead = delta.x * fwd.x + delta.z * fwd.z;
            double lateral = Math.abs(delta.x * right.x + delta.z * right.z);
            if (ahead <= 0 || ahead > w*1.22+1.65 + e.getBbWidth() * 0.5 || lateral > halfW + e.getBbWidth() * 0.5) continue;
            e.invulnerableTime = 0;
            e.hurt(damageSources().playerAttack(pilot), dmg);
            shieldPush(e,fwd,1.65,.46);
            e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 36, 1));
        }
        level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.SHIELD_BLOCK,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.3f, 0.52f);
        level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                net.minecraft.sounds.SoundSource.PLAYERS, 0.55f, 1.35f);
        level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.15f, 0.72f);
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            double frontDist = w * 1.18 + 1.3;
            for (int i = -4; i <= 4; i++) {
                double lat = i * (halfW * 0.22);
                Vec3 p = center.add(fwd.scale(frontDist - Math.abs(i) * 0.14)).add(right.scale(lat)).add(0, h * 0.55, 0);
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 6, .4, .75, .4, .28);
                if ((i & 1) == 0) {
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, p.x, p.y - h * 0.25, p.z, 4, .45, .3, .45, .14);
                }
            }
            Vec3 mid = center.add(fwd.scale(frontDist + 0.4)).add(0, h * 0.58, 0);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.SONIC_BOOM, mid.x, mid.y, mid.z, 1, 0, 0, 0, 0);
        }
        return true;
    }

    public boolean startShieldRush(Player pilot, int duration) {
        if (level().isClientSide || pilot!=getControllingPassenger() || !shielding() || supportDeployed() || shieldRushTicks>0) return false;
        boolean creative = pilot.isCreative();
        int cost = creative ? 0 : 2000;
        if (!creative && !ready(cost)) return false;
        if (!creative) spend(cost, 16, 0);
        shieldChargeTicks = 0;
        shieldRushTicks = Math.clamp(duration, 36, 80);
        shieldRushMax = shieldRushTicks;
        shieldStallTicks = 0;
        shieldRushHits.clear();
        entityData.set(SHIELD_CHARGE, 200);
        entityData.set(SHIELD_PULSE, 10);
        level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.SHIELD_BLOCK,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.72f);
        BestMechSounds.jump(this);
        rushSweep(pilot);
        return true;
    }

    public void cancelShieldRush(boolean brake) {
        boolean wasActive = shieldRushTicks > 0 || shieldChargeTicks > 0;
        shieldChargeTicks = 0;
        shieldRushTicks = 0;
        shieldRushMax = 0;
        shieldStallTicks = 0;
        shieldRushHits.clear();
        if (entityData.get(SHIELD_CHARGE) != 0) entityData.set(SHIELD_CHARGE, 0);
        if (brake && wasActive) {
            Vec3 v = getDeltaMovement();
            setDeltaMovement(v.x * 0.25, v.y, v.z * 0.25);
            level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.IRON_GOLEM_STEP,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.35f);
        }
    }

    private void rushSweep(Player pilot) {
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot()).normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double w = getBbWidth(), h = getBbHeight();
        double halfW = w * 1.32;
        double shieldFrontDist = w * 1.24;
        double maxFwd = shieldFrontDist + 3.2;
        Vec3 center = position();
        var sweep = new net.minecraft.world.phys.AABB(
                center.x - maxFwd - halfW, center.y - 1.2, center.z - maxFwd - halfW,
                center.x + maxFwd + halfW, center.y + h * 1.3, center.z + maxFwd + halfW);
        float dmg = (hasUpgrade(BestMechProgression.TIANPU) || hasUpgrade(BestMechProgression.ZHENYUAN)) ? 11f : combatCapable() ? 8.5f : 6.5f;
        Vec3 shieldFront = center.add(fwd.scale(shieldFrontDist));
        double carrySpeed = 1.02 * (isInWater() ? 0.80 : isInLava() ? 0.65 : 1.0);
        for (var e : level().getEntitiesOfClass(LivingEntity.class, sweep, target -> canShieldHit(pilot, target))) {
            Vec3 rel = e.getBoundingBox().getCenter().subtract(center);
            double ahead = rel.x * fwd.x + rel.z * fwd.z;
            double lat = rel.x * right.x + rel.z * right.z;
            double radius=e.getBbWidth()*.5;
            double arc=w*(.86+.36*Math.sqrt(Math.max(0,1-lat*lat/(halfW*halfW))))+.55;
            // Sweep the last movement step as well as the current shield surface.
            if (ahead<=0 || ahead < arc-1.85-radius || ahead > arc+.55+radius || Math.abs(lat)>halfW+radius) continue;
            // Deal continuous contact damage FIRST, then override vanilla knockback so targets stay pinned on the shield instead of flying out of range!
            // The rush countdown decreases once per active tick. A new target takes damage immediately.
            Integer previousRemaining = shieldRushHits.get(e.getId());
            if (previousRemaining == null || previousRemaining - shieldRushTicks >= 3) {
                shieldRushHits.put(e.getId(), shieldRushTicks);
                e.invulnerableTime = 0;
                e.hurt(damageSources().playerAttack(pilot), dmg);
                level().playSound(null, e.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_CRIT,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.9f, 0.85f + random.nextFloat() * 0.25f);
                if (level() instanceof net.minecraft.server.level.ServerLevel server) {
                    Vec3 c = e.getBoundingBox().getCenter();
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 10, .4, .45, .4, .22);
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, c.x, c.y, c.z, 6, .35, .35, .35, .15);
                }
            }
            double mobility=shieldMobility(e);
            if (e.isAlive() && mobility>0) {
                double lateralPull = Math.clamp(-lat * 0.08, -0.22, 0.22);
                double vy = Math.clamp(e.getDeltaMovement().y, -0.15, 0.14);
                e.setDeltaMovement((fwd.x * carrySpeed + right.x * lateralPull)*mobility, vy, (fwd.z * carrySpeed + right.z * lateralPull)*mobility);
                e.hurtMarked = true;
                double targetAhead = arc + e.getBbWidth() * 0.45;
                if (ahead < targetAhead) {
                    double shift = Math.min(targetAhead - ahead, 1.4)*mobility;
                    e.move(MoverType.SHULKER_BOX, fwd.scale(shift).add(0, 0.08*mobility, 0));
                }
            }
        }
        if (tickCount % 2 == 0 && level() instanceof net.minecraft.server.level.ServerLevel server) {
            for (int side : new int[]{-1, 0, 1}) {
                Vec3 p = shieldFront.add(right.scale(side * halfW * 0.65)).add(0, h * 0.48, 0);
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 4, .5, .65, .5, .16);
            }
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                    getX(), getY() + 0.18, getZ(), 4, 1.1, .12, 1.1, .05);
        }
    }

    private void shieldRushFinishPush(Player pilot) {
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot()).normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double w = getBbWidth(), h = getBbHeight(), halfW = w * 1.38, maxFwd = w * 1.24 + 3.2;
        Vec3 center = position();
        var sweep = new net.minecraft.world.phys.AABB(
                center.x - maxFwd - halfW, center.y - 1.2, center.z - maxFwd - halfW,
                center.x + maxFwd + halfW, center.y + h * 1.3, center.z + maxFwd + halfW);
        for (var e : level().getEntitiesOfClass(LivingEntity.class, sweep, target -> canShieldHit(pilot, target))) {
            Vec3 rel = e.getBoundingBox().getCenter().subtract(center);
            double ahead = rel.x * fwd.x + rel.z * fwd.z;
            double lat = Math.abs(rel.x * right.x + rel.z * right.z);
            if (!shieldRushHits.containsKey(e.getId()) || ahead<=0 || ahead > maxFwd || lat > halfW + 0.6) continue;
            shieldPush(e,fwd,1.25,.35);
        }
    }

    private void shieldWallSlam(Player pilot) {
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot()).normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double w = getBbWidth(), h = getBbHeight(), halfW = w * 1.32, maxFwd = w * 1.45 + 2.4;
        Vec3 center = position();
        var box = new net.minecraft.world.phys.AABB(
                center.x - maxFwd - halfW, center.y - 0.6, center.z - maxFwd - halfW,
                center.x + maxFwd + halfW, center.y + h * 1.25, center.z + maxFwd + halfW);
        float dmg = combatCapable() ? 18f : 13f;
        for (var e : level().getEntitiesOfClass(LivingEntity.class, box, target -> canShieldHit(pilot, target))) {
            Vec3 rel = e.position().subtract(center);
            double ahead = rel.x * fwd.x + rel.z * fwd.z;
            double lat = Math.abs(rel.x * right.x + rel.z * right.z);
            if (!shieldRushHits.containsKey(e.getId()) || ahead<=0 || ahead > maxFwd || lat > halfW + 0.6) continue;
            e.invulnerableTime = 0;
            e.hurt(damageSources().playerAttack(pilot), dmg);
            shieldPush(e,fwd,1.1,.42);
        }
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            var ground=server.getBlockState(blockPosition().below());
            for(int i=0;i<12;i++) {
                double a=i*Math.PI/6;
                var point=center.add(Math.cos(a)*3,.25,Math.sin(a)*3);
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,point.x,point.y,point.z,3,.3,.08,.3,.12);
                if(!ground.isAir()) server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                        net.minecraft.core.particles.ParticleTypes.BLOCK,ground),point.x,point.y,point.z,4,.3,.2,.3,.15);
            }
        }
        level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.ANVIL_LAND,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.75f, 0.68f);
    }

    private boolean blocksImpact(DamageSource source, float damage) {
        if (!shielding()) return false;
        var origin = source.getSourcePosition();
        if (origin == null) return false;
        var direction = origin.subtract(position());
        var direct = source.getDirectEntity();
        if (direct instanceof net.minecraft.world.entity.projectile.Projectile && direct.getDeltaMovement().horizontalDistanceSqr() > 1e-6)
            direction = direct.getDeltaMovement().scale(-1);
        if (Vec3.directionFromRotation(0, getYRot()).dot(direction) <= 1e-6) return false;
        if (!level().isClientSide) {
            boolean creative = getControllingPassenger() instanceof Player p && p.isCreative();
            int cost = Math.clamp(Math.round(350 + damage * 40), 350, 3500);
            if (!creative) {
                int heat = Math.clamp(Math.round(damage * 0.2f), 1, 14);
                if (ready(cost)) spend(cost, heat, 0);
                else spendExact(energy(), heat, 0);
            }
            entityData.set(SHIELD_PULSE, -6);
            level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.SHIELD_BLOCK,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 0.95f + random.nextFloat() * 0.2f);
            if (level() instanceof net.minecraft.server.level.ServerLevel server) {
                Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
                Vec3 right=new Vec3(-fwd.z,0,fwd.x);
                Vec3 local=origin.subtract(position());
                double side=Math.clamp(local.dot(right)/(getBbWidth()*1.32),-.95,.95);
                double height=Math.clamp(local.y/getBbHeight(),.12,.98);
                entityData.set(SHIELD_HIT, (int)((side+1)*1000) | ((int)(height*1000)<<11) | (damage>=20 ? 1<<21 : 0));
                Vec3 hitPos = position().add(fwd.scale(getBbWidth()*(.86+.36*Math.sqrt(1-side*side))))
                        .add(right.scale(side*getBbWidth()*1.32)).add(0,height*getBbHeight(),0);
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, hitPos.x, hitPos.y, hitPos.z, 10, .45, .5, .45, .14);
            }
        }
        return true;
    }
    private boolean hurtHull(DamageSource source, float damage) {
        if (source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)
                || source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)) {
            discard();
            return true;
        }
        if (wrecked() || blocksImpact(source, damage)) return false;
        if(hasUpgrade(BestMechProgression.ARMOR)||hasUpgrade(BestMechProgression.ZHENYUAN)) damage*=.75f;
        return super.hurt(source,combatSystems.reduceDamage(source, damage));
    }
    private boolean canDig(ServerPlayer player, BlockPos pos, Vec3 eye, double reach) {
        if (!level().hasChunkAt(pos) || !level().getWorldBorder().isWithinBounds(pos)
                || !Outpost.allows(level(),pos) || !level().mayInteract(player,pos)) return false;
        var state = level().getBlockState(pos);
        return !state.isAir() && !state.hasBlockEntity() && state.getFluidState().isEmpty()
                && state.getDestroySpeed(level(),pos) >= 0 && new net.minecraft.world.phys.AABB(pos).distanceToSqr(eye) <= reach*reach;
    }
    private boolean breakWorkBlock(ServerPlayer player, BlockPos pos, Vec3 eye, double reach, boolean creative) {
        if (!canDig(player,pos,eye,reach)) return false;
        var state = level().getBlockState(pos);
        var book = optics.getItem(0);
        ItemStack tool = MechHarvest.tool(level(), state, effectiveArmTier(), book);
        if(book.isEmpty() && hasUpgrade(BestMechProgression.ZHENYUAN)) {
            var enchantments = registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
            tool.enchant(enchantments.getHolderOrThrow(silkCollection()
                    ? net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH : net.minecraft.world.item.enchantment.Enchantments.FORTUNE), silkCollection() ? 1 : 3);
        }
        if(state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) return false;
        ItemStack held = player.getMainHandItem(); boolean success;
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        BestMechLoot.Scope loot = BestMechLoot.begin(player, pos, tool);
        try { success = player.gameMode.destroyBlock(pos); }
        finally { loot.close(); player.setItemInHand(InteractionHand.MAIN_HAND, held); }
        if(!success || level().getBlockState(pos).equals(state)) return false;
        loot.collect(this);
        if(!creative) spend(workCost(), workHeat(), 1);
        return true;
    }
    public Component status() {
        return Component.literal("工程机甲 · " + energy() + "/" + capacity() + " XH · 热 " + heat() + "/1000 · 磨损 " + wear() + "/2400 · 结构 "
                + hullHealth() + "/" + getMaxHealth() + " · " + (isolated() ? "已隔离" : "已接通") + (entityData.get(LOCKED) ? " · 热锁定（400恢复）" : "")
                + " · 工时 " + workTicks + "/100 · 相位采集器冷却 " + drillCooldown + "/" + Math.max(20, Math.max(workCooldown(), drillCooldown)) + "t")
                .append(Component.literal(" · 扩展槽 " + Integer.bitCount(rackMask() & ((1<<RACK_SIZE)-1)) + "/" + RACK_SIZE))
                .append(Component.literal(" · ")).append(supportsBody() ? BestMechBodies.installed(bodyKey()) : getName())
                .append(Component.literal(" · ")).append(supportsBody() ? BestMechBodies.controls() : Component.empty())
                .append(Component.literal(" · ")).append(BestMechCores.installed(coreKey()))
                .append(Component.literal(" · ")).append(BestMechCores.controls())
                .append(Component.literal(" · ")).append(BestMechCores.fuel(coreFuelTicks()))
                .append(Component.literal(" · ")).append(BestMechLegs.installed(legsKey()))
                .append(Component.literal(" · ")).append(BestMechLegs.controls());
    }
    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if(level().isClientSide) return InteractionResult.SUCCESS;
        if(held.is(CatalogueContent.item(BestMechPowerSystems.WIRELESS))) {
            if(hand==InteractionHand.MAIN_HAND && player.isShiftKeyDown() && canServiceModule(player) && powerSystems.installWireless()) {
                entityData.set(VISUAL_WIRELESS, true);
                held.shrink(1); player.getInventory().setChanged();
                player.displayClientMessage(Component.literal("无线充能组件已安装：同主人平台8格内接通充电"),true);
            } else player.displayClientMessage(Component.literal("安装失败：须停稳落地、无人乘坐，且无线槽为空"),true);
            return InteractionResult.CONSUME;
        }
        if(player.isShiftKeyDown() && hand==InteractionHand.MAIN_HAND && held.is(CatalogueContent.item("best_diagnostic_tool")) && player.getOffhandItem().is(Items.COPPER_INGOT)) {
            int slot=player.getInventory().getFreeSlot();
            if(canServiceModule(player) && slot>=0 && powerSystems.removeWireless()) {
                entityData.set(VISUAL_WIRELESS, false);
                player.getInventory().setItem(slot,CatalogueContent.stack(BestMechPowerSystems.WIRELESS,1)); player.getInventory().setChanged();
                player.displayClientMessage(Component.literal("无线充能组件已拆回"),true);
            } else player.displayClientMessage(Component.literal("无法拆卸无线组件：检查停稳落地和背包空位"),true);
            return InteractionResult.CONSUME;
        }
        if(player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND && held.is(Items.CHEST)) {
            if(canAccessCargo(player)) BestMechCargoMenu.open(player, this);
            return InteractionResult.CONSUME;
        }
        if(!BestMechLegs.key(held).isEmpty()) {
            if(!installLegs(player, hand)) player.displayClientMessage(Component.translatable("mech.starfall_blueprint.legs.failed"), false);
            player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
        }
        if(!BestMechCores.key(held).isEmpty()) {
            if(!installCore(player, hand)) player.displayClientMessage(Component.translatable("mech.starfall_blueprint.core.failed"), false);
            player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
        }
        if(!BestMechBodies.key(held).isEmpty()) {
            if(!installBody(player, hand)) player.displayClientMessage(Component.translatable("mech.starfall_blueprint.body.failed"), false);
            player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
        }
        boolean diagnostic = held.is(CatalogueContent.item("best_diagnostic_tool"));
        if(diagnostic) {
            if(player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND && player.getOffhandItem().is(Items.MINECART)) {
                if(!removeLegs(player)) player.displayClientMessage(Component.translatable("mech.starfall_blueprint.legs.failed"), false);
                player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
            }
            if(player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND && player.getOffhandItem().is(Items.FURNACE)) {
                if(!removeCore(player)) player.displayClientMessage(Component.translatable("mech.starfall_blueprint.core.failed"), false);
                player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
            }
            if(player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND && player.getOffhandItem().is(Items.IRON_BLOCK)) {
                if(!removeBody(player)) player.displayClientMessage(Component.translatable("mech.starfall_blueprint.body.failed"), false);
                player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
            }
            if(!qualifiedFor(player)) return InteractionResult.FAIL;

            player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
        }
        if(held.isEmpty()) {
            if(player.isShiftKeyDown()) {
                if(hand == InteractionHand.MAIN_HAND && canAccessLoadout(player)) {
                    BestMechLoadoutMenu.open(player, this);
                    return InteractionResult.CONSUME;
                }
                player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
            }
            return qualifiedFor(player) && getPassengers().isEmpty() && player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        if(!player.isShiftKeyDown() || !qualifiedFor(player) || !getPassengers().isEmpty()) return InteractionResult.PASS;
        if(held.is(CatalogueContent.item("s01"))) {
            var data = CatalogueEquipment.getData(held);
            int stored = Math.clamp(data.getInt("Energy"), 0, 200_000);
            IEnergyStorage target = energyPort();
            int n = stored > 0 ? target.receiveEnergy(Math.min(stored, 20_000), false) : 0;
            if(n > 0) {
                data.putInt("Energy", stored - n);
                CatalogueEquipment.setData(held, data);
                player.displayClientMessage(Component.literal("已注入 " + n + " XH · 机甲 " + energy() + "/" + capacity() + " XH"), true);
            } else {
                player.displayClientMessage(status(), false);
            }
            return InteractionResult.CONSUME;
        }
        if (wrecked()) { player.displayClientMessage(repairHint(), true); return InteractionResult.CONSUME; }
        if(held.is(CatalogueContent.item("steel")) && isAlive() && (wear() > 0 || getHealth() < getMaxHealth())) {
            entityData.set(WEAR, Math.max(0, wear() - 200)); setHealth(Math.min(getMaxHealth(), getHealth() + 5)); held.shrink(1);
            player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
        }
        if(held.is(Items.WATER_BUCKET) && heat() > 0) {
            int slot = player.getInventory().getFreeSlot();
            if(held.getCount() > 1 && slot < 0) return InteractionResult.FAIL;
            entityData.set(HEAT, Math.max(0, heat() - 400)); if(heat() <= RECOVER_HEAT) entityData.set(LOCKED, false);
            if(held.getCount() == 1) player.setItemInHand(hand, new ItemStack(Items.BUCKET));
            else { held.shrink(1); player.getInventory().setItem(slot, new ItemStack(Items.BUCKET)); }
            player.displayClientMessage(status(), false); return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
}
