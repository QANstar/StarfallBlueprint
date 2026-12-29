package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.Tags;

/**
 * Early-game Best Engineering compact pioneer walker ("溪流" 拓荒轻型机甲).
 * Designed specifically to accelerate early-game survival: 1x2 tunnel clearance, built-in ore/tree vein mining,
 * on-board auto-smelter, 16-block ore sonar pulse, magnetic 27-slot cargo hold, and lossless pack-up.
 */
public final class IndustrialMech extends PathfinderMob {
    public static final int MODE_MINE = 0, MODE_SCAN = 1, MODE_DEFEND = 2;
    public static final int ARM_DRILL = 0, ARM_PHASE = 1;
    public static final int HAND_NONE = 0, HAND_RIGHT = 1, HAND_LEFT = 2, HAND_BOTH = 3, HAND_RIVET = 4;
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ARM_TYPE = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DRILLING = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SWING_TICK = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SWING_HAND = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RIGHT_TICK = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DIG_PROGRESS = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ENERGY = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> AUTO_SMELT = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SMELT_PROGRESS = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SCAN_PULSE = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COOLDOWN_SYNC = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SPAN_SYNC = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CHAIN_SYNC = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> TIER_SYNC = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> PLACE_BLOCK_MODE = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.BOOLEAN);

    private static final int MOVE_COST = 80;
    public static final int WORK_COST = 600, CHAIN_COST = 900, SMELT_COST = 1200, SCAN_COST = 3600, CAPACITY = 3_200_000;
    public static final int SMELT_TICKS = 24, HOLD_SIZE = 27;
    private static final String ITEM_STATE = "IndustrialMechState";

    private static final EntityDataAccessor<Integer> CARGO_USED = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> BUILD_STACK = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.ITEM_STACK);
    final SimpleContainer building = new SimpleContainer(1);
    boolean magnet = true, rawOnly;
    public int cargoUsed() { return entityData.get(CARGO_USED); }
    public ItemStack buildStack() { return entityData.get(BUILD_STACK); }
    int reserveHeat() { return reserve; }
    final SimpleContainer supply = new SimpleContainer(1);
    final SimpleContainer optics = new SimpleContainer(2); // 0 = drill/phase arm or pickaxe, 1 = enchantment book
    private final SimpleContainer hold = new SimpleContainer(HOLD_SIZE) {
        @Override public boolean stillValid(Player p) {
            return isAlive() && p.distanceToSqr(IndustrialMech.this) < 64;
        }
    };

    private int reserve, smeltTicks, pilotInput, lastInputTick = Integer.MIN_VALUE;
    public static final String RIVET="best_industrial_rivet";
    private static final EntityDataAccessor<Boolean> WRECK = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.BOOLEAN);
    public boolean wrecked() { return entityData.get(WRECK); }
    @Override public void setHealth(float hp) {
        if (!level().isClientSide && (hp<=0 || wrecked())) {
            entityData.set(WRECK,true);
            pilotInput=0;
            setDeltaMovement(Vec3.ZERO);
            super.setHealth(1);
            return;
        }
        super.setHealth(hp);
    }
    private int actionCooldown, sonarCooldown, shockCooldown, jumpCooldown, stepTicks, digSoundTicks;
    private BlockPos digPos;
    private float digProgress;
    private boolean prevRight;
    int chainMode = MechHarvest.ON, span = 1;
    private UUID proprietor;

    public IndustrialMech(EntityType<? extends IndustrialMech> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
        hold.addListener(c -> {
            smeltDirty = true;
            int used = 0;
            for (int i = 0; i < HOLD_SIZE; i++) if (!hold.getItem(i).isEmpty()) used++;
            entityData.set(CARGO_USED, used);
        });
        optics.addListener(c -> smeltDirty = true);
        setHealth(getMaxHealth());
    }

    private final BestMechCockpit.Impacts impacts = new BestMechCockpit.Impacts();

    boolean sharePilotHit(DamageSource source, float amount) {
        if (impacts.duplicate(level().getGameTime(), source, true)) return false;
        super.hurt(source, amount * .90f);
        return true;
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (getControllingPassenger() != null && impacts.duplicate(level().getGameTime(), source, false)) return false;
        return super.hurt(source, amount * .90f);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WRECK,false);
        data.define(MODE, MODE_MINE);
        data.define(ARM_TYPE, ARM_DRILL);
        data.define(DRILLING, false);
        data.define(SWING_TICK, 0);
        data.define(SWING_HAND, HAND_NONE);
        data.define(RIGHT_TICK, 0);
        data.define(DIG_PROGRESS, 0);
        data.define(ENERGY, 0);
        data.define(CARGO_USED, 0);
        data.define(BUILD_STACK, ItemStack.EMPTY);
        data.define(AUTO_SMELT, true);
        data.define(SMELT_PROGRESS, 0);
        data.define(SCAN_PULSE, 0);
        data.define(COOLDOWN_SYNC, 0);
        data.define(SPAN_SYNC, 1);
        data.define(CHAIN_SYNC, true);
        data.define(TIER_SYNC, ToolTierUpgrades.IRON);
        data.define(PLACE_BLOCK_MODE, false);
    }

    public int energy() { return entityData.get(ENERGY); }
    private void setEnergy(int value) { entityData.set(ENERGY, Math.clamp(value, 0, CAPACITY)); }
    public int mode() { return entityData.get(MODE); }
    public int armTypeSynced() { return entityData.get(ARM_TYPE); }
    public boolean hasPhaseHarvester() { return armTypeSynced() == ARM_PHASE; }
    public double mineReach() {
        return switch (armTypeSynced()) {
            case ARM_PHASE -> 8.5;
            default -> 5.0;
        };
    }
    public boolean drilling() { return entityData.get(DRILLING); }
    public int swingTick() { return entityData.get(SWING_TICK); }
    public int swingHand() { return entityData.get(SWING_HAND); }
    public int rightTick() { return entityData.get(RIGHT_TICK); }
    public int digProgressSynced() { return entityData.get(DIG_PROGRESS); }
    public boolean autoSmeltOn() { return entityData.get(AUTO_SMELT); }
    public int smeltProgress() { return entityData.get(SMELT_PROGRESS); }
    public int scanPulse() { return entityData.get(SCAN_PULSE); }
    public int cooldownSynced() { return entityData.get(COOLDOWN_SYNC); }
    public int spanSynced() { return entityData.get(SPAN_SYNC); }
    public boolean chainSynced() { return entityData.get(CHAIN_SYNC); }
    public int tierSynced() { return entityData.get(TIER_SYNC); }
    public boolean placeBlockMode() { return entityData.get(PLACE_BLOCK_MODE); }
    public boolean togglePlaceMode(Player player) {
        if (level().isClientSide || getControllingPassenger() != player || mode() != MODE_MINE) return false;
        boolean next = !placeBlockMode();
        entityData.set(PLACE_BLOCK_MODE, next);
        level().playSound(null, blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.7f, next ? 1.35f : 0.95f);
        player.displayClientMessage(Component.translatable(next ? "rill.blocks" : "rill.torches"), true);
        return true;
    }
    public boolean canPreviewMine(BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
        if (state.getDestroySpeed(level(), BlockPos.ZERO) < 0) return false;
        if (!state.requiresCorrectToolForDrops()) return true;
        ItemStack probe = MechHarvest.tool(level(), state, level().isClientSide ? tierSynced() : toolTier(), ItemStack.EMPTY);
        return probe.isCorrectToolForDrops(state);
    }
    private int computeArmType() {
        return BestMechArms.isCollector(optics.getItem(0)) ? ARM_PHASE : ARM_DRILL;
    }
    private void triggerSwing(int hand, int ticks) {
        entityData.set(SWING_HAND, hand);
        entityData.set(SWING_TICK, ticks);
    }
    private void triggerRightAction(int ticks) {
        entityData.set(RIGHT_TICK, ticks);
    }
    private void resetDig() {
        if (digPos != null) {
            level().destroyBlockProgress(getId(), digPos, -1);
            digPos = null;
        }
        digProgress = 0f;
        digSoundTicks = 0;
        if (entityData.get(DRILLING)) entityData.set(DRILLING, false);
        if (entityData.get(DIG_PROGRESS) != 0) entityData.set(DIG_PROGRESS, 0);
    }
    public boolean isChainTarget(Player player, BlockPos pos) {
        return chainSynced() && !player.isShiftKeyDown() && MechHarvest.chainable(level().getBlockState(pos));
    }
    public Iterable<BlockPos> digPreview(Player player, BlockHitResult hit) {
        BlockPos center = hit.getBlockPos();
        if (player.isShiftKeyDown()) return List.of(center);
        if (isChainTarget(player, center)) {
            BlockState source = level().getBlockState(center);
            var out = new ArrayList<BlockPos>();
            out.add(center);
            MechHarvest.chain(level(), center, source, tierSynced() >= ToolTierUpgrades.DIAMOND ? 36 : 20, () -> true, pos -> { out.add(pos); return true; });
            return out;
        }
        int s = Math.max(1, spanSynced());
        return s <= 1 ? List.of(center) : MechHarvest.plane(player, hit, s, s);
    }
    public SimpleContainer cargo() { return hold; }
    boolean manages(Player player) { return proprietor != null && (player.getUUID().equals(proprietor) || player.hasPermissions(2)); }

    public int toolTier() {
        ItemStack tool = optics.getItem(0);
        if (tool.isEmpty()) return ToolTierUpgrades.IRON;
        if (BestMechArms.isCollector(tool)) return ToolTierUpgrades.tier(tool);
        if (tool.is(Items.DIAMOND_PICKAXE)) return ToolTierUpgrades.DIAMOND;
        if (tool.getItem() instanceof TieredItem tiered) {
            float speed = tiered.getTier().getSpeed();
            if (speed >= 8f) return ToolTierUpgrades.DIAMOND;
        }
        return ToolTierUpgrades.IRON;
    }

    public int maxSpan() { return toolTier() >= ToolTierUpgrades.DIAMOND ? 5 : 3; }
    public int chainLimit() { return toolTier() >= ToolTierUpgrades.DIAMOND ? 36 : 20; }

    public static boolean acceptsUpgrade(ItemStack stack) {
        return !stack.isEmpty() && (BestMechArms.isCollector(stack) || stack.getItem() instanceof PickaxeItem);
    }

    public static boolean acceptsPower(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var port = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        return port != null ? port.canExtract() : !stack.isDamageableItem() && !stack.isEnchanted() && GeneratorFuel.isFuel(stack);
    }

    public void selectMode(Player player, int next) {
        if (level().isClientSide || getControllingPassenger() != player || next < MODE_MINE || next > MODE_DEFEND) return;
        if (mode() != next) resetDig();
        entityData.set(MODE, next);
    }

    void toggleRawOnly() {
        rawOnly = !rawOnly;
        smeltDirty = true;
    }

    public boolean toggleAutoSmelt(Player player) {
        if (level().isClientSide || !manages(player)) return false;
        boolean next = !autoSmeltOn();
        entityData.set(AUTO_SMELT, next);
        if (!next) { smeltTicks = 0; entityData.set(SMELT_PROGRESS, 0); }
        level().playSound(null, blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.7f, next ? 1.3f : 0.85f);
        return true;
    }

    public CompoundTag stateTag() {
        CompoundTag tag = new CompoundTag();
        writeState(tag);
        return tag;
    }

    private void writeState(CompoundTag tag) {
        if (proprietor != null) tag.putUUID("HarvestOwner", proprietor);
        tag.putInt("Energy", energy());
        tag.putInt("GeneratorReserve", reserve);
        tag.put("Supply", supply.getItem(0).saveOptional(registryAccess()));
        tag.put("Building", building.getItem(0).saveOptional(registryAccess()));
        tag.putBoolean("Magnet", magnet);
        tag.putBoolean("RawOnly", rawOnly);
        if (smeltTicks > 0 && smeltSlot >= 0 && ItemStack.isSameItemSameComponents(smeltInput, hold.getItem(smeltSlot))) {
            tag.putInt("SmeltSlot", smeltSlot);
            tag.putInt("SmeltTicks", smeltTicks);
        }
        tag.putInt("ChainMode", chainMode);
        tag.putInt("Span", span);
        tag.putInt("Mode", mode());
        tag.putBoolean("AutoSmelt", autoSmeltOn());
        tag.putBoolean("PlaceBlockMode", placeBlockMode());
        tag.putFloat("Health", wrecked()?0:getHealth());
        tag.putInt("RivetDelay",actionCooldown);
        tag.put("Arm", optics.getItem(0).saveOptional(registryAccess()));
        tag.put("Book", optics.getItem(1).saveOptional(registryAccess()));
        ListTag cargo = new ListTag();
        for (int i = 0; i < hold.getContainerSize(); i++) {
            ItemStack stack = hold.getItem(i);
            if (stack.isEmpty()) continue;
            CompoundTag entry = (CompoundTag) stack.save(registryAccess());
            entry.putInt("Slot", i);
            cargo.add(entry);
        }
        tag.put("Hold", cargo);
    }

    public void loadState(CompoundTag tag) {
        proprietor = tag.hasUUID("HarvestOwner") ? tag.getUUID("HarvestOwner") : null;
        setEnergy(tag.contains("Energy") ? tag.getInt("Energy") : Math.clamp(tag.getInt("Fuel"), 0, 16_000) * 200);
        reserve = Math.max(0, tag.getInt("GeneratorReserve"));
        supply.setItem(0, ItemStack.parseOptional(registryAccess(), tag.getCompound("Supply")));
        building.setItem(0, ItemStack.parseOptional(registryAccess(), tag.getCompound("Building")));
        magnet = !tag.contains("Magnet") || tag.getBoolean("Magnet");
        rawOnly = tag.getBoolean("RawOnly");
        chainMode = tag.contains("ChainMode") ? Math.clamp(tag.getInt("ChainMode"), 1, 2) : MechHarvest.ON;
        optics.setItem(0, ItemStack.parseOptional(registryAccess(), tag.getCompound("Arm")));
        optics.setItem(1, ItemStack.parseOptional(registryAccess(), tag.getCompound("Book")));
        span = Math.clamp(tag.contains("Span") ? tag.getInt("Span") : 1, 1, maxSpan());
        entityData.set(SPAN_SYNC, span);
        entityData.set(CHAIN_SYNC, chainMode == MechHarvest.ON);
        entityData.set(ARM_TYPE, computeArmType());
        entityData.set(TIER_SYNC, toolTier());
        entityData.set(MODE, Math.clamp(tag.getInt("Mode"), MODE_MINE, MODE_DEFEND));
        entityData.set(AUTO_SMELT, tag.getBoolean("AutoSmelt"));
        entityData.set(PLACE_BLOCK_MODE, tag.getBoolean("PlaceBlockMode"));
        entityData.set(WRECK,false);
        if (tag.contains("Health")) setHealth(Math.clamp(tag.getFloat("Health"), 0f, getMaxHealth()));
        actionCooldown=Math.clamp(tag.getInt("RivetDelay"),0,11);
        hold.clearContent();
        ListTag cargo = tag.getList("Hold", 10);
        for (int i = 0; i < cargo.size(); i++) {
            CompoundTag entry = cargo.getCompound(i);
            int slot = entry.contains("Slot") ? entry.getInt("Slot") : i;
            if (slot >= 0 && slot < hold.getContainerSize())
                hold.setItem(slot, ItemStack.parseOptional(registryAccess(), entry));
        }
        smeltDirty = true;
        smeltSlot = tag.contains("SmeltSlot") ? tag.getInt("SmeltSlot") : -1;
        if (smeltSlot < 0 || smeltSlot >= HOLD_SIZE) smeltSlot = -1;
        smeltInput = smeltSlot < 0 ? ItemStack.EMPTY : hold.getItem(smeltSlot).copyWithCount(1);
        smeltTicks = smeltInput.isEmpty() ? 0 : Math.clamp(tag.getInt("SmeltTicks"), 0, SMELT_TICKS - 1);
        entityData.set(SMELT_PROGRESS, smeltTicks * 100 / SMELT_TICKS);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        writeState(tag);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        loadState(tag);
    }

    /** Losslessly pack the light mech (energy, cargo, tools, settings) back into an inventory item. */
    public boolean pack(Player player) {
        if (level().isClientSide || !isAlive() || isRemoved() || !manages(player) || player.isSpectator()
                || player.level() != level() || player.distanceToSqr(this) > 64 || !level().mayInteract(player, blockPosition())) return false;
        if (isVehicle() && getControllingPassenger() != player) return false;
        int free = player.getInventory().getFreeSlot();
        ItemStack packed = CatalogueContent.stack("best_industrial_mech", 1);
        CompoundTag state = stateTag();
        CustomData.update(DataComponents.CUSTOM_DATA, packed, root -> root.put(ITEM_STATE, state));
        if (free < 0) {
            player.displayClientMessage(Component.translatable("message.starfall_blueprint.light_pack_full"), true);
            return false;
        }
        player.getInventory().setItem(free, packed);
        player.getInventory().setChanged();
        resetDig();
        if (player.getVehicle() == this) player.stopRiding();
        level().playSound(null, blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 0.9f, 1.3f);
        discard();
        return true;
    }

    @Override protected void dropEquipment() {
        super.dropEquipment();
        Containers.dropContents(level(), this, hold);
        Containers.dropContents(level(), this, optics);
        Containers.dropContents(level(), this, supply);
        Containers.dropContents(level(), this, building);
    }

    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (distance > 3.5f && level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 10, 0.55, 0.08, 0.55, 0.06);
            level().playSound(null, blockPosition(), SoundEvents.IRON_GOLEM_STEP, SoundSource.PLAYERS, 0.9f, 0.7f);
        }
        return false;
    }

    @Override protected boolean canAddPassenger(Entity e) {
        return e instanceof Player p && getPassengers().isEmpty() && !p.isSpectator() && (level().isClientSide || proprietor == null || manages(p));
    }

    @Override protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (!level().isClientSide && proprietor == null && e instanceof Player p) proprietor = p.getUUID();
    }

    @Override protected void removePassenger(Entity e) {
        if (!level().isClientSide) {
            resetDig();
            sonar = null;
            pilotInput = 0;
            lastInputTick = Integer.MIN_VALUE;
            prevRight = false;
        }
        super.removePassenger(e);
    }

    @Override public void die(DamageSource source) {
        if (!level().isClientSide) resetDig();
        super.die(source);
    }

    @Override public Player getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override protected void positionRider(Entity e, Entity.MoveFunction move) {
        if (!hasPassenger(e)) return;
        Vec3 seat = position().add(Vec3.directionFromRotation(0, getYRot()).scale(0.04));
        double seatY = seat.y + 0.68;
        // Keep the pilot's eye safely below any overhead solid block (e.g. falling gravel, piston, low overhang).
        double eyeY = seatY + e.getEyeHeight();
        BlockPos eyePos = BlockPos.containing(seat.x, eyeY, seat.z);
        if (level().hasChunkAt(eyePos) && level().getBlockState(eyePos).isSuffocating(level(), eyePos)) {
            seatY = Math.max(seat.y + 0.08, Math.floor(eyeY) - e.getEyeHeight() - 0.12);
        }
        move.accept(e, seat.x, seatY, seat.z);
    }

    @Override public boolean onClimbable() { return false; }

    @Override public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) { return false; }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        BlockPos base = blockPosition();
        for (int radius = 1; radius <= 3; radius++) {
            for (int dy = 1; dy >= -1; dy--) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                        BlockPos pos = base.offset(dx, dy, dz);
                        if (!level().hasChunkAt(pos) || !level().getFluidState(pos).isEmpty()) continue;
                        Vec3 safe = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), pos, true);
                        if (safe != null && level().noCollision(passenger, passenger.getType().getDimensions().makeBoundingBox(safe))) {
                            return safe;
                        }
                    }
                }
            }
        }
        Vec3 footprint = position();
        if (level().noCollision(passenger, passenger.getType().getDimensions().makeBoundingBox(footprint))) {
            return footprint;
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override public boolean isControlledByLocalInstance() { return !level().isClientSide; }

    @Override protected Vec3 getRiddenInput(Player p, Vec3 input) {
        return (energy() >= MOVE_COST || p.isCreative()) ? new Vec3(p.xxa * 0.85, 0, p.zza) : Vec3.ZERO;
    }

    @Override protected float getRiddenSpeed(Player p) { return 0.27f; }

    @Override protected void tickRidden(Player p, Vec3 input) {
        if (level().isClientSide || wrecked()) return;
        setYRot(p.getYRot());
        yBodyRot = yHeadRot = getYRot();
        setJumping(false);
    }

    @Override public void travel(Vec3 input) {
        if (level().isClientSide) { super.travel(Vec3.ZERO); return; }
        Player pilot = wrecked() ? null : getControllingPassenger();
        boolean creative = pilot != null && pilot.isCreative();
        int bits = activeInput(pilot);
        boolean jumpHeld = (bits & BestMechEntity.INPUT_JUMP) != 0;
        boolean sprint = (bits & BestMechEntity.INPUT_SPRINT) != 0 && input.horizontalDistanceSqr() > 1e-6;
        boolean operational = pilot != null && (creative || energy() >= MOVE_COST);

        Vec3 vel = getDeltaMovement();
        double vx = vel.x, vy = vel.y, vz = vel.z;
        if (operational && jumpHeld) {
            if (isInWater()) {
                vy = Math.max(vy + 0.10, 0.24);
            } else if (onGround() && jumpCooldown == 0 && (creative || energy() >= 400)) {
                vy = 0.70;
                jumpCooldown = 8;
                hasImpulse = true;
                if (!creative) setEnergy(energy() - 400);
                level().playSound(null, blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.55f, 1.35f);
            }
        }
        if (operational && input.horizontalDistanceSqr() > 1e-6) {
            float waterMult = isInWater() ? 0.82f : isInLava() ? 0.55f : 1.0f;
            float speed = getRiddenSpeed(pilot) * (sprint ? 1.48f : 1.15f) * waterMult;
            double len = input.horizontalDistance();
            double nx = len > 1.0 ? input.x / len : input.x;
            double nz = len > 1.0 ? input.z / len : input.z;
            float rad = getYRot() * Mth.DEG_TO_RAD;
            float sin = Mth.sin(rad), cos = Mth.cos(rad);
            double wishX = (nx * cos - nz * sin) * speed;
            double wishZ = (nz * cos + nx * sin) * speed;
            double accel = onGround() ? 0.70 : 0.50;
            vx = Mth.lerp(accel, vx, wishX);
            vz = Mth.lerp(accel, vz, wishZ);
        } else {
            double damp = onGround() ? 0.20 : 0.40;
            vx *= damp; vz *= damp;
            if (vx * vx + vz * vz < 0.002) { vx = 0; vz = 0; }
        }
        if (!isNoGravity()) {
            double grav = isInWater() ? 0.025 : 0.08;
            vy = Math.max(-1.1, (vy - grav) * (isInWater() ? 0.88 : 0.98));
        }
        setDeltaMovement(vx, vy, vz);
        double bx = getX(), bz = getZ();
        move(MoverType.SELF, getDeltaMovement());
        calculateEntityAnimation(false);
        if (operational && input.horizontalDistanceSqr() > 1e-6 && Math.abs(getX() - bx) + Math.abs(getZ() - bz) > 1e-4) {
            if (!creative) setEnergy(energy() - (sprint ? MOVE_COST * 3 / 2 : MOVE_COST));
            if (onGround() && ++stepTicks >= (sprint ? 7 : 10)) {
                stepTicks = 0;
                level().playSound(null, blockPosition(), SoundEvents.IRON_GOLEM_STEP, SoundSource.PLAYERS, 0.35f, 1.35f);
            }
        }
    }

    private int activeInput(Player pilot) {
        return pilot != null && tickCount - lastInputTick <= 6 ? pilotInput : 0;
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (!isAlive() || wrecked()) { resetDig(); sonar=null; return; }
        if (actionCooldown > 0) actionCooldown--;
        if (sonarCooldown > 0) sonarCooldown--;
        if (sonar != null && (!(getControllingPassenger() instanceof ServerPlayer pilot) || sonar.step(pilot))) sonar = null;
        if (shockCooldown > 0) shockCooldown--;
        if (jumpCooldown > 0) jumpCooldown--;
        int pulse = entityData.get(SCAN_PULSE);
        if (pulse > 0) entityData.set(SCAN_PULSE, pulse - 1);
        int sw = entityData.get(SWING_TICK);
        if (sw > 0) {
            entityData.set(SWING_TICK, sw - 1);
            if (sw == 1) entityData.set(SWING_HAND, HAND_NONE);
        }
        int rt = entityData.get(RIGHT_TICK);
        if (rt > 0) entityData.set(RIGHT_TICK, rt - 1);

        tickPower();
        tickAutoSmelt();
        if (!ItemStack.matches(buildStack(), building.getItem(0))) entityData.set(BUILD_STACK, building.getItem(0).copy());
        tickPilotAssist();

        int cd = mode() == MODE_SCAN ? sonarCooldown : mode() == MODE_DEFEND ? Math.max(actionCooldown, shockCooldown) : actionCooldown;
        entityData.set(COOLDOWN_SYNC, cd);
        entityData.set(SPAN_SYNC, Math.min(span, maxSpan()));
        entityData.set(CHAIN_SYNC, chainMode == MechHarvest.ON);
        entityData.set(ARM_TYPE, computeArmType());
        entityData.set(TIER_SYNC, toolTier());
    }

    private void tickPower() {
        if (energy() >= CAPACITY) return;
        int limit = Math.min(CAPACITY - energy(), 4000);
        if (reserve == 0) {
            ItemStack stack = supply.getItem(0);
            if (stack.isEmpty()) return;
            var port = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            if (port != null) {
                if (stack.getCount() != 1 || !port.canExtract()) return;
                int amount = port.extractEnergy(limit, false);
                if (amount > 0) { setEnergy(energy() + amount); supply.setChanged(); }
                return;
            }
            if (stack.isDamageableItem() || stack.isEnchanted()) return;
            ItemStack unit = stack.copyWithCount(1);
            int heat = GeneratorFuel.heat(unit);
            if (heat <= 0) return;
            ItemStack remainder = unit.getCraftingRemainingItem();
            if (!remainder.isEmpty() && stack.getCount() > 1) return;
            supply.removeItem(0, 1);
            if (!remainder.isEmpty()) supply.setItem(0, remainder);
            reserve = heat;
        }
        int generated = Math.min(limit, reserve);
        reserve -= generated;
        setEnergy(energy() + generated);
    }

    private boolean smeltDirty = true;
    private int smeltSlot = -1;
    private ItemStack smeltInput = ItemStack.EMPTY;

    private void tickAutoSmelt() {
        if (!autoSmeltOn()) return;
        // Recheck idle inventories periodically for data pack reloads, not every tick.
        if (smeltDirty || (smeltSlot < 0 && tickCount % 100 == 0)) {
            smeltDirty = false;
            int slot = findSmeltableSlot();
            if (slot < 0 || slot != smeltSlot || !ItemStack.isSameItemSameComponents(smeltInput, hold.getItem(slot))) smeltTicks = 0;
            smeltSlot = slot;
            smeltInput = slot < 0 ? ItemStack.EMPTY : hold.getItem(slot).copyWithCount(1);
            entityData.set(SMELT_PROGRESS, smeltTicks * 100 / SMELT_TICKS);
        }
        if (smeltSlot < 0 || energy() < SMELT_COST) return;
        if (++smeltTicks >= SMELT_TICKS) {
            ItemStack input = hold.getItem(smeltSlot);
            ItemStack output = smeltResult(smeltSlot);
            if (!output.isEmpty() && ItemStack.isSameItemSameComponents(input, smeltInput)) {
                input.shrink(1);
                insertHold(output);
                setEnergy(energy() - SMELT_COST);
                if (level() instanceof ServerLevel server)
                    server.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.45, getZ(), 2, 0.25, 0.15, 0.25, 0.02);
            }
            smeltDirty = true;
            smeltTicks = 0;
        }
        entityData.set(SMELT_PROGRESS, smeltTicks * 100 / SMELT_TICKS);
    }

    private int findSmeltableSlot() {
        if (smeltSlot >= 0 && !smeltResult(smeltSlot).isEmpty()) return smeltSlot;
        for (int i = 0; i < HOLD_SIZE; i++) if (i != smeltSlot && !smeltResult(i).isEmpty()) return i;
        return -1;
    }

    private ItemStack smeltResult(int slot) {
        ItemStack stack = hold.getItem(slot);
        if (stack.isEmpty() || !isEarlySmeltInput(stack)) return ItemStack.EMPTY;
        if (rawOnly && !stack.is(Tags.Items.RAW_MATERIALS)) return ItemStack.EMPTY;
        if (stack.is(Tags.Items.ORES) || BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_ore")) {
            var silk = registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH);
            if (optics.getItem(1).getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).getLevel(silk) > 0
                    || optics.getItem(0).getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).getLevel(silk) > 0) return ItemStack.EMPTY;
        }
        var input = new SingleRecipeInput(stack.copyWithCount(1));
        var recipe = level().getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level());
        if (recipe.isEmpty()) return ItemStack.EMPTY;
        ItemStack out = recipe.get().value().assemble(input, registryAccess());
        return !out.isEmpty() && canFitInHold(out, slot) ? out : ItemStack.EMPTY;
    }

    private static boolean isEarlySmeltInput(ItemStack s) {
        if (s.is(Items.RAW_IRON) || s.is(Items.RAW_COPPER) || s.is(Items.RAW_GOLD)
                || s.is(Items.SAND) || s.is(Items.RED_SAND) || s.is(Items.CLAY_BALL)
                || s.is(Tags.Items.ORES) || s.is(Tags.Items.RAW_MATERIALS)) return true;
        var id = BuiltInRegistries.ITEM.getKey(s.getItem());
        return id.getNamespace().equals(StarfallBlueprint.ID) && (id.getPath().endsWith("_ore") || id.getPath().equals("mixed_steel_billet"));
    }

    private boolean canFitInHold(ItemStack stack, int consumed) {
        int remaining = stack.getCount();
        for (int i = 0; i < hold.getContainerSize(); i++) {
            ItemStack s = hold.getItem(i);
            int count = s.getCount() - (i == consumed ? 1 : 0);
            if (count <= 0) remaining -= stack.getMaxStackSize();
            else if (ItemStack.isSameItemSameComponents(s, stack)) remaining -= s.getMaxStackSize() - count;
            if (remaining <= 0) return true;
        }
        return false;
    }

    private ItemStack insertHold(ItemStack stack) {
        ItemStack rest = stack.copy();
        for (int i = 0; i < hold.getContainerSize() && !rest.isEmpty(); i++) {
            ItemStack s = hold.getItem(i);
            if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, rest)) {
                int take = Math.min(rest.getCount(), s.getMaxStackSize() - s.getCount());
                if (take > 0) { s.grow(take); rest.shrink(take); }
            }
        }
        for (int i = 0; i < hold.getContainerSize() && !rest.isEmpty(); i++) {
            if (hold.getItem(i).isEmpty()) {
                int take = Math.min(rest.getCount(), rest.getMaxStackSize());
                hold.setItem(i, rest.copyWithCount(take));
                rest.shrink(take);
            }
        }
        hold.setChanged();
        return rest;
    }

    private void tickPilotAssist() {
        Player pilot = wrecked() ? null : getControllingPassenger();
        if (pilot == null) { prevRight = false; resetDig(); return; }
        boolean creative = pilot.isCreative();
        // Underwater cockpit air supply & gentle passive loot magnet
        if (pilot.isUnderWater() && (creative || energy() >= 10)) {
            pilot.setAirSupply(pilot.getMaxAirSupply());
            if (!creative && tickCount % 4 == 0) setEnergy(energy() - 10);
        }
        // Passive gentle cargo magnet (radius 3.5 blocks) so mined drops never get left behind
        if (magnet && tickCount % 4 == 0 && (creative || energy() >= 20)) {
            magnetPull(pilot, 3.5, false);
        }
        // Continuous action execution from held pilot inputs
        if (pilot instanceof ServerPlayer server) {
            int bits = activeInput(pilot);
            boolean left = (bits & BestMechEntity.INPUT_PRIMARY) != 0;
            boolean right = (bits & BestMechEntity.INPUT_SECONDARY) != 0;
            boolean rightEdge = right && !prevRight;
            prevRight = right;
            if (left && mode() == MODE_MINE) {
                tickMine(server);
            } else {
                resetDig();
                if (left) handleLeft(server);
            }
            if (right && mode() == MODE_MINE) {
                placeUtilityBlock(server, rightEdge);
            } else if (rightEdge) {
                handleRight(server);
            }
        }
    }

    @Override public InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (p.isSpectator() || !level().mayInteract(p, blockPosition())) return InteractionResult.FAIL;
        ItemStack stack = p.getItemInHand(hand);
        if (p.isShiftKeyDown()) {
            if (!manages(p)) return InteractionResult.FAIL;
            if (stack.isEmpty() && !isVehicle()) {
                return pack(p) ? InteractionResult.CONSUME : InteractionResult.FAIL;
            }
            HarvestMenu.open(p, this);
        } else if (stack.is(Items.IRON_INGOT) && getHealth() < getMaxHealth()) {
            if (wrecked()) { entityData.set(WRECK,false); setHealth(15f); }
            else heal(15f);
            if (!p.isCreative()) stack.shrink(1);
            level().playSound(null, blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, SoundSource.PLAYERS, 0.9f, 1.1f);
            if (level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.4, getZ(), 8, 0.6, 0.5, 0.6, 0.05);
            }
            p.displayClientMessage(Component.translatable("rill.repaired", Math.round(getHealth()), Math.round(getMaxHealth())), true);
        } else if (wrecked() || !p.startRiding(this)) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.CONSUME;
    }

    public void input(ServerPlayer p, int bits) {
        if (wrecked() || getControllingPassenger() != p || !isAlive() || !p.isAlive() || p.isSpectator()) return;
        pilotInput = bits;
        lastInputTick = tickCount;
    }

    private void handleLeft(ServerPlayer p) {
        if (!p.mayBuild()) return;
        switch (mode()) {
            case MODE_SCAN -> triggerSonar(p);
            case MODE_DEFEND -> {
                if (!p.isCreative() && hold.countItem(CatalogueContent.item(RIVET))==0) clawStrike(p);
                else fireRivet(p);
            }
        }
    }

    private void handleRight(ServerPlayer p) {
        switch (mode()) {
            case MODE_SCAN -> {
                if (actionCooldown > 0) return;
                if (!p.isCreative() && energy() < 300) return;
                int pulled = magnetPull(p, 10.5, true);
                if (!p.isCreative() && pulled > 0) setEnergy(energy() - 300);
                actionCooldown = 10;
                triggerRightAction(10);
                level().playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.55f, 1.85f);
                if (level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 1.0, getZ(), 14, 1.4, 0.6, 1.4, 0.14);
                }
            }
            case MODE_DEFEND -> hydraulicShockwave(p);
        }
    }

    /** Mode 1 Right-Click (holdable): continuously place torches or building blocks (toggled via R key). */
    private void placeUtilityBlock(ServerPlayer p, boolean notifyEmpty) {
        if (!p.mayBuild() || actionCooldown > 0) return;
        var hit = (BlockHitResult) p.pick(6.5, 1, false);
        if (hit.getType() != HitResult.Type.BLOCK) return;
        boolean blockMode = placeBlockMode();
        ItemStack source = findUtilityStack(p, !blockMode);
        if (source.isEmpty()) {
            if (notifyEmpty) {
                p.displayClientMessage(Component.translatable(blockMode ? "rill.no_blocks" : "rill.no_torches"), true);
            }
            return;
        }
        if (!(source.getItem() instanceof BlockItem blockItem)) return;
        var ctx = new BlockPlaceContext(p, InteractionHand.MAIN_HAND, source.copyWithCount(1), hit);
        BlockPos pos = ctx.getClickedPos();
        if (!level().hasChunkAt(pos) || !level().mayInteract(p, pos) || !Outpost.allows(level(), pos)
                || !p.mayUseItemAt(pos, hit.getDirection(), source)) return;
        if (blockItem.place(ctx).consumesAction()) {
            if (!p.isCreative()) source.shrink(1);
            building.setChanged();
            hold.setChanged();
            p.getInventory().setChanged();
            actionCooldown = 4;
            triggerRightAction(6);
        }
    }

    private ItemStack findUtilityStack(Player p, boolean torch) {
        if (!torch) return building.getItem(0);
        for (int i = 0; i < HOLD_SIZE; i++) if (isTorch(hold.getItem(i))) return hold.getItem(i);
        for (ItemStack stack : p.getInventory().items) if (isTorch(stack)) return stack;
        return ItemStack.EMPTY;
    }

    private static boolean isTorch(ItemStack stack) {
        return stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH) || stack.is(Items.REDSTONE_TORCH);
    }

    static boolean acceptsBuilding(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item) || isTorch(stack) || stack.is(Tags.Items.ORES)) return false;
        BlockState state = item.getBlock().defaultBlockState();
        return !state.hasBlockEntity() && state.isSolid();
    }

    private IndustrialSonar sonar;
    public boolean triggerSonar(Player player) {
        if (level().isClientSide || !(player instanceof ServerPlayer p) || getControllingPassenger() != p) return false;
        if (wrecked() || sonarCooldown > 0) return false;
        if (!p.isCreative() && energy() < SCAN_COST) {
            p.displayClientMessage(Component.translatable("message.starfall_blueprint.light_low_power"), true);
            return false;
        }
        if (!p.isCreative()) setEnergy(energy() - SCAN_COST);
        sonarCooldown = 100;
        entityData.set(SCAN_PULSE, 20);
        triggerRightAction(12);
        BlockPos origin = blockPosition();
        sonar = new IndustrialSonar(origin);
        level().playSound(null, origin, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.9f, 1.55f);
        if (level() instanceof ServerLevel server) {
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12.0;
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX() + Math.cos(a) * 1.6, getY() + 1.1, getZ() + Math.sin(a) * 1.6, 1, 0, 0, 0, 0.08);
            }
        }
        return true;
    }

    private int magnetPull(Player pilot, double radius, boolean pullXp) {
        int count = 0;
        AABB box = getBoundingBox().inflate(radius);
        for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && !e.hasPickUpDelay())) {
            if (item.getTarget() != null && !pilot.getUUID().equals(item.getTarget())) continue;
            if (!hold.canAddItem(item.getItem())) continue;
            if (net.neoforged.neoforge.event.EventHooks.fireItemPickupPre(item, pilot).canPickup().isFalse() || !item.isAlive()) continue;
            ItemStack original = item.getItem().copy();
            ItemStack left = insertHold(original);
            if (left.getCount() != item.getItem().getCount()) {
                count++;
                item.setItem(left);
                net.neoforged.neoforge.event.EventHooks.fireItemPickupPost(item, pilot, original);
                if (left.isEmpty()) item.discard();
            }
        }
        if (pullXp) {
            for (ExperienceOrb orb : level().getEntitiesOfClass(ExperienceOrb.class, box, Entity::isAlive)) {
                orb.setPos(pilot.getX(), pilot.getY() + 0.5, pilot.getZ());
                count++;
            }
        }
        return count;
    }

    private void fireRivet(ServerPlayer p) {
        if (actionCooldown>0 || !level().mayInteract(p,blockPosition()) || (!p.isCreative() && energy()<WORK_COST)) return;
        if (!p.isCreative()) {
            if (hold.removeItemType(CatalogueContent.item(RIVET),1).isEmpty()) return;
            setEnergy(energy()-WORK_COST);
        }
        actionCooldown=6;
        triggerSwing(HAND_RIVET,5);
        Vec3 eye=p.getEyePosition(), end=eye.add(p.getLookAngle().scale(32));
        end=level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getLocation();
        var hit=net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(level(),this,eye,end,
                new net.minecraft.world.phys.AABB(eye,end).inflate(.5),e->e instanceof LivingEntity && e!=p && e!=this && e.isAlive() && !e.isSpectator(),0f);
        if (hit!=null) {
            var target=hit.getEntity(); end=hit.getLocation();
            if (!(target instanceof Player) && !(target instanceof TamableAnimal) && !p.isAlliedTo(target)
                    && !(target instanceof IndustrialMech) && !(target instanceof BestMechEntity) && level().mayInteract(p,target.blockPosition()))
                target.hurt(damageSources().playerAttack(p),6f);
        }
        level().playSound(null,blockPosition(),SoundEvents.CROSSBOW_SHOOT,SoundSource.PLAYERS,.75f,1.5f);
        BlackDogWeapons.beam(p.serverLevel(),eye,end,1);
    }

    /** Mode 3 Left-Click: Heavy hydraulic claw sweep for reliable early-game cave self-defense. */
    private void clawStrike(ServerPlayer p) {
        if (actionCooldown > 0) return;
        if (!p.isCreative() && energy() < WORK_COST) return;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle().normalize();
        double reach = 4.8;
        float dmg = toolTier() >= ToolTierUpgrades.DIAMOND ? 13f : 11f;
        boolean hitAny = false;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach),
                t -> t != this && t != p && !hasPassenger(t) && t.isAlive() && !t.isSpectator()
                        && (!(t instanceof Player other) || p.canHarmPlayer(other)))) {
            Vec3 delta = e.getBoundingBox().getCenter().subtract(eye);
            double dist = delta.length();
            if (dist > reach || dist < 1e-4 || delta.normalize().dot(look) < 0.35) continue;
            if (!level().mayInteract(p, e.blockPosition())) continue;
            e.hurt(damageSources().playerAttack(p), dmg);
            e.push(look.x * 0.95, 0.32, look.z * 0.95);
            e.hurtMarked = true;
            hitAny = true;
        }
        actionCooldown = 11;
        triggerSwing(HAND_LEFT, 10);
        if (!p.isCreative()) setEnergy(energy() - WORK_COST);
        level().playSound(null, blockPosition(), hitAny ? SoundEvents.IRON_GOLEM_ATTACK : SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.85f, hitAny ? 1.15f : 0.95f);
        if (level() instanceof ServerLevel server) {
            Vec3 front = eye.add(look.scale(2.4));
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, front.x, front.y - 0.2, front.z, 1, 0, 0, 0, 0);
        }
    }

    /** Mode 3 Right-Click: 360-degree hydraulic shockwave knocking back surrounding cave mobs. */
    private void hydraulicShockwave(ServerPlayer p) {
        if (shockCooldown > 0) return;
        if (!p.isCreative() && energy() < 1500) return;
        if (!p.isCreative()) setEnergy(energy() - 1500);
        shockCooldown = 50;
        triggerSwing(HAND_BOTH, 12);
        Vec3 center = position();
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(5.5, 2.5, 5.5),
                t -> t != this && t != p && !hasPassenger(t) && t.isAlive() && !t.isSpectator()
                        && !(t instanceof Player) && !(t instanceof TamableAnimal) && !p.isAlliedTo(t))) {
            Vec3 diff = e.position().subtract(center);
            double d = Math.max(0.2, diff.horizontalDistance());
            if (d > 5.5) continue;
            e.hurt(damageSources().playerAttack(p), 8f);
            e.push(diff.x / d * 1.45, 0.42, diff.z / d * 1.45);
            e.hurtMarked = true;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
        }
        level().playSound(null, blockPosition(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.85f, 0.92f);
        level().playSound(null, blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.75f, 0.58f);
        level().playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.85f, 0.78f);
        if (level() instanceof ServerLevel server) {
            for (int i = 0; i < 20; i++) {
                double a = i * Math.PI / 10.0;
                server.sendParticles(ParticleTypes.CLOUD, getX() + Math.cos(a) * 2.5, getY() + 0.3, getZ() + Math.sin(a) * 2.5, 1, 0, 0.05, 0, 0.08);
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX() + Math.cos(a) * 2.0, getY() + 0.8, getZ() + Math.sin(a) * 2.0, 1, 0, 0, 0, 0.14);
            }
        }
    }

    /** Progressive hold-to-mine loop: mirrors vanilla pickaxe breaking with cracks, noticeably faster per tier. */
    private void tickMine(ServerPlayer p) {
        if (!p.mayBuild()) { resetDig(); return; }
        if (!p.isCreative() && energy() < WORK_COST) { resetDig(); return; }
        if (actionCooldown > 0) {
            entityData.set(DRILLING, true);
            return;
        }
        double reach = mineReach();
        var hit = (BlockHitResult) p.pick(reach, 1, false);
        if (hit.getType() != HitResult.Type.BLOCK) { resetDig(); return; }
        BlockPos pos = hit.getBlockPos();
        if (!level().hasChunkAt(pos) || !level().getWorldBorder().isWithinBounds(pos)
                || !Outpost.allows(level(), pos) || !level().mayInteract(p, pos)) { resetDig(); return; }
        BlockState state = level().getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) { resetDig(); return; }
        float hardness = state.getDestroySpeed(level(), pos);
        if (hardness < 0 && !p.isCreative()) { resetDig(); return; }
        ItemStack tool = effectiveTool(state);
        boolean canHarvest = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        if (!canHarvest && !p.isCreative()) { resetDig(); return; }

        if (!pos.equals(digPos)) {
            resetDig();
            digPos = pos.immutable();
        }
        entityData.set(DRILLING, true);

        float speed = Math.max(1f, tool.getDestroySpeed(state));
        var enchReg = level().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        int eff = tool.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY)
                .getLevel(enchReg.getHolderOrThrow(Enchantments.EFFICIENCY));
        if (eff > 0 && speed > 1f) speed += eff * eff + 1;
        int arm = computeArmType();
        float boost = arm == ARM_PHASE ? 2.15f : 1.65f;
        float delta = (hardness <= 0f || p.isCreative()) ? 1.0f : (speed * boost) / hardness / 30.0f;
        digProgress += delta;
        entityData.set(DIG_PROGRESS, Math.clamp((int) (digProgress * 100f), 1, 100));

        if (level() instanceof ServerLevel server) {
            boolean phase = arm == ARM_PHASE;
            if (phase) {
                if ((digSoundTicks & 1) == 0) emitPhaseBeam(server, hit.getLocation());
                if (digSoundTicks % 7 == 0) {
                    level().playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35f, 1.55f);
                }
            } else {
                if ((digSoundTicks & 1) == 0) {
                    Vec3 loc = hit.getLocation();
                    server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), loc.x, loc.y, loc.z, 3, 0.14, 0.14, 0.14, 0.08);
                    if ((digSoundTicks & 3) == 0) {
                        server.sendParticles(ParticleTypes.ELECTRIC_SPARK, loc.x, loc.y, loc.z, 1, 0.08, 0.08, 0.08, 0.06);
                    }
                }
                if (digSoundTicks % 4 == 0) {
                    level().playSound(null, pos, state.getSoundType(level(), pos, p).getHitSound(), SoundSource.BLOCKS, 0.55f, 1.1f);
                }
            }
            digSoundTicks++;
        }

        if (digProgress < 1.0f) {
            level().destroyBlockProgress(getId(), digPos, Math.min(9, (int) (digProgress * 10f)));
            return;
        }
        completeMine(p, hit);
    }

    private void emitPhaseBeam(ServerLevel server, Vec3 target) {
        float rad = getYRot() * Mth.DEG_TO_RAD;
        double rightX = -Math.cos(rad), rightZ = -Math.sin(rad);
        double fwdX = -Math.sin(rad), fwdZ = Math.cos(rad);
        Vec3 from = position().add(rightX * 0.92 + fwdX * 0.65, 1.68, rightZ * 0.92 + fwdZ * 0.65);
        var dust = new DustParticleOptions(new org.joml.Vector3f(0.12f, 0.95f, 1.0f), 0.72f);
        int steps = Math.clamp((int) (from.distanceTo(target) * 3.0), 6, 20);
        for (int i = 1; i <= steps; i++) {
            Vec3 v = from.lerp(target, i / (double) steps);
            server.sendParticles(dust, v.x, v.y, v.z, 1, 0, 0, 0, 0);
        }
    }

    private void completeMine(ServerPlayer p, BlockHitResult hit) {
        BlockPos center = hit.getBlockPos();
        BlockState source = level().getBlockState(center);
        level().destroyBlockProgress(getId(), center, -1);
        digPos = null;
        digProgress = 0f;
        digSoundTicks = 0;
        entityData.set(DIG_PROGRESS, 0);
        if (!harvest(p, center, WORK_COST)) return;
        if (hasPhaseHarvester() && level() instanceof ServerLevel server) {
            emitPhaseBeam(server, hit.getLocation());
        }
        int size = Math.min(span, maxSpan());
        if (!p.isShiftKeyDown()) {
            if (chainMode == MechHarvest.ON && MechHarvest.chainable(source)) {
                MechHarvest.chain(level(), center, source, chainLimit(), () -> p.isCreative() || energy() >= CHAIN_COST,
                        pos -> harvest(p, pos, CHAIN_COST));
            } else if (size > 1) {
                for (BlockPos pos : MechHarvest.plane(p, hit, size, size)) {
                    if (!p.isCreative() && energy() < WORK_COST) break;
                    if (!pos.equals(center)) harvest(p, pos.immutable(), WORK_COST);
                }
            }
        }
        actionCooldown = p.isCreative() ? 3 : 2;
    }

    private ItemStack effectiveTool(BlockState state) {
        ItemStack base = MechHarvest.tool(level(), state, toolTier(), optics.getItem(1));
        ItemStack installed = optics.getItem(0);
        // Inherit Fortune / Silk Touch / Efficiency directly if the player inserted an enchanted pickaxe!
        if (installed.getItem() instanceof PickaxeItem) {
            var enchants = installed.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
            var reg = level().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
            int eff = enchants.getLevel(reg.getHolderOrThrow(Enchantments.EFFICIENCY));
            if (eff > 0) base.enchant(reg.getHolderOrThrow(Enchantments.EFFICIENCY), eff);
            if (optics.getItem(1).isEmpty()) {
                int silk = enchants.getLevel(reg.getHolderOrThrow(Enchantments.SILK_TOUCH));
                int fort = enchants.getLevel(reg.getHolderOrThrow(Enchantments.FORTUNE));
                if (silk > 0) base.enchant(reg.getHolderOrThrow(Enchantments.SILK_TOUCH), silk);
                else if (fort > 0) base.enchant(reg.getHolderOrThrow(Enchantments.FORTUNE), fort);
            }
        }
        return base;
    }

    private boolean harvest(ServerPlayer p, BlockPos pos, int cost) {
        double reach = mineReach() + 1.5;
        if (!level().hasChunkAt(pos) || !level().getWorldBorder().isWithinBounds(pos)
                || new AABB(pos).distanceToSqr(p.getEyePosition()) > reach * reach
                || !Outpost.allows(level(), pos) || !level().mayInteract(p, pos)) return false;
        BlockState state = level().getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity() || state.getDestroySpeed(level(), pos) < 0) return false;
        ItemStack tool = effectiveTool(state);
        if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) return false;
        ItemStack held = p.getMainHandItem();
        var loot = BestMechLoot.begin(p, pos, tool);
        try (loot) {
            p.setItemInHand(InteractionHand.MAIN_HAND, tool);
            if (!p.gameMode.destroyBlock(pos) || level().getBlockState(pos).equals(state)) return false;
        } finally { p.setItemInHand(InteractionHand.MAIN_HAND, held); }
        if (!p.isCreative()) setEnergy(energy() - cost);
        loot.collect(hold, hold.getContainerSize());
        return true;
    }

    public static final class Deployer extends Item {
        public Deployer(Properties props) { super(props.stacksTo(1)); }

        public static ItemStack creativeStack() {
            ItemStack stack = CatalogueContent.stack("best_industrial_mech", 1);
            BestMechItem.markPreset(stack);
            return stack;
        }

        @Override public InteractionResult useOn(UseOnContext ctx) {
            Level world = ctx.getLevel();
            Player p = ctx.getPlayer();
            BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
            if (p == null || !world.mayInteract(p, pos) || !p.mayUseItemAt(pos, ctx.getClickedFace(), ctx.getItemInHand())) return InteractionResult.FAIL;
            if (world.isClientSide) return InteractionResult.SUCCESS;
            IndustrialMech mech = new IndustrialMech(BestMechs.INDUSTRIAL.get(), world);
            mech.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), 0);
            if (!world.noCollision(mech) || !world.isUnobstructed(mech)) return InteractionResult.FAIL;
            ItemStack stack = ctx.getItemInHand();
            CompoundTag custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (BestMechItem.isPreset(stack)) {
                mech.proprietor = p.getUUID();
                mech.optics.setItem(0, BestMechItem.diamondCollector());
                mech.optics.setItem(1, BestMechItem.fortuneBook(world.registryAccess()));
                mech.setEnergy(CAPACITY);
                mech.span = mech.maxSpan();
                mech.chainMode = MechHarvest.ON;
                mech.entityData.set(AUTO_SMELT, true);
                mech.supply.setItem(0, new ItemStack(Items.COAL, 64));
            } else if (custom.contains(ITEM_STATE, 10)) {
                mech.loadState(custom.getCompound(ITEM_STATE));
                if (mech.proprietor == null) mech.proprietor = p.getUUID();
                if (!mech.manages(p)) return InteractionResult.FAIL;
            } else {
                mech.proprietor = p.getUUID();
                // Freshly built pioneer mech ships with 25% starter charge so early-game players can drive immediately!
                mech.setEnergy(CAPACITY / 4);
                mech.chainMode = MechHarvest.ON;
                mech.span = 1;
            }
            mech.entityData.set(ARM_TYPE, mech.computeArmType());
            mech.entityData.set(TIER_SYNC, mech.toolTier());
            mech.entityData.set(SPAN_SYNC, Math.min(mech.span, mech.maxSpan()));
            mech.entityData.set(CHAIN_SYNC, mech.chainMode == MechHarvest.ON);
            if (!world.addFreshEntity(mech)) return InteractionResult.FAIL;
            if (!p.isCreative()) stack.shrink(1);
            // Creative use restores the original stack count. Replace the hand for a packed (non-template) unit.
            else if (custom.contains(ITEM_STATE, 10)) p.setItemInHand(ctx.getHand(), stack.copyWithCount(stack.getCount() - 1));
            world.playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.PLAYERS, 0.85f, 1.2f);
            return InteractionResult.CONSUME;
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            if (BestMechItem.isPreset(stack)) BestMechItem.presetHint(lines, "industrial");
            CompoundTag custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (custom.contains(ITEM_STATE, 10)) {
                CompoundTag st = custom.getCompound(ITEM_STATE);
                int e = st.getInt("Energy");
                int items = st.getList("Hold", 10).size();
                lines.add(Component.translatable("rill.packed", e * 100 / CAPACITY, items, HOLD_SIZE)
                        .withStyle(net.minecraft.ChatFormatting.AQUA));
            }
            lines.add(Component.translatable("item.starfall_blueprint.best_industrial_mech.guide").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
