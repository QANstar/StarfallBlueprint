package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Tandem seats. The operator stays in the rear even when the driver leaves. */
public final class IndustrialMech extends PathfinderMob {
    private static final EntityDataAccessor<Integer> DRIVER = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STROKE = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ENERGY = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final int MOVE_COST = 200;
    public static final int WORK_COST = 10 * MOVE_COST, CAPACITY = 16_000 * MOVE_COST;
    final SimpleContainer supply = new SimpleContainer(1);
    private int reserve;
    private int nextFront, nextRear;
    public int energy() { return entityData.get(ENERGY); }
    private void setEnergy(int value) { entityData.set(ENERGY, Math.clamp(value, 0, CAPACITY)); }
    public static boolean acceptsPower(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var port=stack.getCapability(Capabilities.EnergyStorage.ITEM);
        return port!=null ? port.canExtract() : GeneratorFuel.isFuel(stack);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive() || energy()>=CAPACITY) return;
        int limit=Math.min(CAPACITY-energy(), WORK_COST);
        if (reserve==0) {
            var stack=supply.getItem(0);
            if (stack.isEmpty()) return;
            var port=stack.getCapability(Capabilities.EnergyStorage.ITEM);
            if (port!=null) {
                if (stack.getCount()!=1 || !port.canExtract()) return;
                int amount=port.extractEnergy(limit,false);
                if (amount>0) { setEnergy(energy()+amount); supply.setChanged(); }
                return;
            }
            var unit=stack.copyWithCount(1);
            int heat=GeneratorFuel.heat(unit);
            if (heat<=0) return;
            var remainder=unit.getCraftingRemainingItem();
            if (!remainder.isEmpty() && stack.getCount()>1) return;
            supply.removeItem(0,1);
            if (!remainder.isEmpty()) supply.setItem(0,remainder);
            reserve=heat;
        }
        // Keep unused heat across full charge and chunk unloads.
        int generated=Math.min(limit,reserve);
        reserve-=generated;
        setEnergy(energy()+generated);
    }
    int chainMode, span = 1;
    final SimpleContainer optics = new SimpleContainer(2);
    private java.util.UUID proprietor;
    boolean shareSpan;
    boolean manages(Player player) { return player.getUUID().equals(proprietor) || player.hasPermissions(2); }
    int maxSpan() { return ToolTierUpgrades.tier(optics.getItem(0)) >= ToolTierUpgrades.DIAMOND ? 5 : 3; }
    SimpleContainer cargo() { return hold; }
    private final SimpleContainer hold = new SimpleContainer(18) {
        @Override public boolean stillValid(Player p) {
            return isAlive() && p.distanceToSqr(IndustrialMech.this) < 64 && !p.isPassengerOfSameVehicle(IndustrialMech.this);
        }
    };

    public IndustrialMech(EntityType<? extends IndustrialMech> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DRIVER, -1);
        data.define(STROKE, 0);
        data.define(ENERGY, 0);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(proprietor!=null) tag.putUUID("HarvestOwner",proprietor);
        tag.putBoolean("ShareSpan",shareSpan);
        tag.putInt("Energy", energy());
        tag.putInt("GeneratorReserve", reserve);
        tag.put("Supply", supply.getItem(0).saveOptional(registryAccess()));
        tag.putInt("ChainMode", chainMode);
        tag.putInt("Span", span);
        tag.put("Arm", optics.getItem(0).saveOptional(registryAccess()));
        tag.put("Book", optics.getItem(1).saveOptional(registryAccess()));
        // SimpleContainer.fromTag merges partial stacks; preserve the player's slot layout.
        var cargo=new net.minecraft.nbt.ListTag();
        for (int i=0;i<hold.getContainerSize();i++) {
            var stack=hold.getItem(i);
            if (stack.isEmpty()) continue;
            var entry=(CompoundTag)stack.save(registryAccess());
            entry.putInt("Slot",i);
            cargo.add(entry);
        }
        tag.put("Hold",cargo);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        proprietor=tag.hasUUID("HarvestOwner") ? tag.getUUID("HarvestOwner") : null;
        shareSpan=tag.getBoolean("ShareSpan");
        setEnergy(tag.contains("Energy") ? tag.getInt("Energy") : Math.clamp(tag.getInt("Fuel"),0,16_000)*MOVE_COST);
        reserve=Math.max(0,tag.getInt("GeneratorReserve"));
        supply.setItem(0,ItemStack.parseOptional(registryAccess(),tag.getCompound("Supply")));
        chainMode = Math.clamp(tag.getInt("ChainMode"),0,2);
        optics.setItem(0,ItemStack.parseOptional(registryAccess(),tag.getCompound("Arm")));
        optics.setItem(1,ItemStack.parseOptional(registryAccess(),tag.getCompound("Book")));
        span = Math.clamp(tag.getInt("Span"),1,maxSpan());
        hold.clearContent();
        var cargo=tag.getList("Hold",10);
        for (int i=0;i<cargo.size();i++) {
            var entry=cargo.getCompound(i);
            int slot=entry.contains("Slot") ? entry.getInt("Slot") : i;
            if (slot>=0 && slot<hold.getContainerSize()) hold.setItem(slot,ItemStack.parseOptional(registryAccess(),entry));
        }
    }
    @Override protected void dropEquipment() {
        super.dropEquipment();
        Containers.dropContents(level(), this, hold);
        Containers.dropContents(level(), this, optics);
        Containers.dropContents(level(), this, supply);
    }
    @Override protected boolean canAddPassenger(Entity e) {
        return e instanceof Player p && getPassengers().size()<2 && (level().isClientSide || proprietor==null
                || getControllingPassenger()!=null || manages(p));
    }
    @Override protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (!level().isClientSide && entityData.get(DRIVER) == -1) {
            entityData.set(DRIVER,e.getId());
            if (proprietor==null && e instanceof Player p) proprietor=p.getUUID();
        }
    }
    @Override protected void removePassenger(Entity e) {
        super.removePassenger(e);
        if (!level().isClientSide && e.getId() == entityData.get(DRIVER)) entityData.set(DRIVER, -1);
    }
    @Override public Player getControllingPassenger() {
        for (Entity e : getPassengers()) if (e.getId() == entityData.get(DRIVER) && e instanceof Player p) return p;
        return null;
    }
    @Override protected void positionRider(Entity e, Entity.MoveFunction move) {
        if (!hasPassenger(e)) return;
        Vec3 seat = position().add(Vec3.directionFromRotation(0, getYRot()).scale(e == getControllingPassenger() ? .32 : -.32));
        move.accept(e, seat.x, seat.y + .25, seat.z);
    }
    @Override public boolean isControlledByLocalInstance() { return !level().isClientSide; }
    @Override protected Vec3 getRiddenInput(Player p, Vec3 input) {
        return energy() >= MOVE_COST || p.isCreative() ? new Vec3(p.xxa * .75, 0, p.zza) : Vec3.ZERO;
    }
    @Override protected float getRiddenSpeed(Player p) { return .235f; }
    @Override protected void tickRidden(Player p, Vec3 input) {
        if (level().isClientSide) return;
        setYRot(p.getYRot()); yBodyRot = yHeadRot = getYRot();
        if (!p.isCreative() && energy() >= MOVE_COST && (p.xxa != 0 || p.zza != 0)) setEnergy(energy()-MOVE_COST);
    }
    @Override public InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (p.isSpectator() || !level().mayInteract(p, blockPosition())) return InteractionResult.FAIL;
        ItemStack stack = p.getItemInHand(hand);
        if (p.isShiftKeyDown()) {
            HarvestMenu.open(p,this);
        } else if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL)) {
            int charge=GeneratorFuel.heat(stack.copyWithCount(1));
            if (charge>0 && charge<=CAPACITY-energy()) { setEnergy(energy()+charge); stack.consume(1,p); }
            p.displayClientMessage(Component.literal(energy()+" / "+CAPACITY+" XH"),true);
        } else if (!p.startRiding(this)) return InteractionResult.FAIL;
        return InteractionResult.CONSUME;
    }
    public int stroke() { return entityData.get(STROKE); }
    public void input(ServerPlayer p, int bits) {
        if (!hasPassenger(p) || !isAlive() || !p.isAlive() || p.isSpectator() || !p.mayBuild()) return;
        boolean front = p == getControllingPassenger();
        if (!p.isCreative() && energy() < WORK_COST || tickCount < (front ? nextFront : nextRear)) return;
        boolean attack = (bits & BestMechEntity.INPUT_SECONDARY) != 0;
        if (!attack && (bits & BestMechEntity.INPUT_PRIMARY) == 0) return;
        int next = tickCount + (attack ? 12 : 6);
        if (front) nextFront = next; else nextRear = next;
        var hit = (BlockHitResult)p.pick(attack ? 3.5 : 9, 1, false);
        if (attack) {
            var eye = p.getEyePosition();
            var target = ProjectileUtil.getEntityHitResult(level(), p, eye, hit.getLocation(), new AABB(eye, hit.getLocation()).inflate(1),
                    e -> e instanceof LivingEntity && e != this && !hasPassenger(e) && e.isPickable() && !e.isSpectator());
            if (target == null || !level().mayInteract(p, target.getEntity().blockPosition())
                    || target.getEntity() instanceof Player other && !p.canHarmPlayer(other)
                    || !target.getEntity().hurt(damageSources().playerAttack(p), 6)) return;
        } else if (!mine(p, hit)) return;
        entityData.set(STROKE, stroke() + 1);
        if (attack && !p.isCreative()) setEnergy(energy()-WORK_COST);
    }
    private boolean mine(ServerPlayer p, BlockHitResult hit) {
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        var center = hit.getBlockPos();
        if (!level().hasChunkAt(center)) return false;
        var source = level().getBlockState(center);
        if (!harvest(p,center)) return false;
        MechHarvest.pulse(p,hit.getLocation());
        int size = Math.min(span,maxSpan());
        if (p.isShiftKeyDown()) return true;
        if (chainMode == MechHarvest.ON && MechHarvest.chainable(source)) {
            MechHarvest.chain(level(),center,source,24,() -> p.isCreative() || energy() >= WORK_COST,
                    pos -> harvest(p,pos));
        } else if (size > 1) {
            for (var pos : MechHarvest.plane(p,hit,size,size)) {
                if (!p.isCreative() && energy() < WORK_COST) break;
                if (!pos.equals(center)) harvest(p,pos.immutable());
            }
        }
        return true;
    }
    private boolean harvest(ServerPlayer p, BlockPos pos) {
        double reach = 9;
        if (!level().hasChunkAt(pos) || !level().getWorldBorder().isWithinBounds(pos)
                || new AABB(pos).distanceToSqr(p.getEyePosition()) > reach*reach
                || !Outpost.allows(level(), pos) || !level().mayInteract(p, pos)) return false;
        var state = level().getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity() || state.getDestroySpeed(level(), pos) < 0) return false;
        var tool = MechHarvest.tool(level(),state,ToolTierUpgrades.tier(optics.getItem(0)),optics.getItem(1));
        if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) return false;
        ItemStack held = p.getMainHandItem();
        var loot = BestMechLoot.begin(p, pos, tool);
        try (loot) {
            p.setItemInHand(InteractionHand.MAIN_HAND, tool);
            if (!p.gameMode.destroyBlock(pos) || level().getBlockState(pos).equals(state)) return false;
        } finally { p.setItemInHand(InteractionHand.MAIN_HAND, held); }
        if (!p.isCreative()) setEnergy(energy()-WORK_COST);
        loot.collect(hold, hold.getContainerSize());
        return true;
    }
    public static final class Deployer extends Item {
        public Deployer(Properties props) { super(props.stacksTo(1)); }
        public static ItemStack creativeStack() {
            var stack = CatalogueContent.stack("best_industrial_mech", 1);
            BestMechItem.markPreset(stack);
            return stack;
        }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var world = ctx.getLevel(); var p = ctx.getPlayer(); var pos = ctx.getClickedPos().relative(ctx.getClickedFace());
            if (p == null || !world.mayInteract(p, pos) || !p.mayUseItemAt(pos, ctx.getClickedFace(), ctx.getItemInHand())) return InteractionResult.FAIL;
            if (world.isClientSide) return InteractionResult.SUCCESS;
            var mech = new IndustrialMech(BestMechs.INDUSTRIAL.get(), world);
            mech.proprietor=p.getUUID();
            mech.moveTo(pos.getX()+.5, pos.getY(), pos.getZ()+.5, p.getYRot(), 0);
            if (!world.noCollision(mech) || !world.isUnobstructed(mech)) return InteractionResult.FAIL;
            if (BestMechItem.isPreset(ctx.getItemInHand())) {
                mech.optics.setItem(0, BestMechItem.maxArm(BestMechArms.HEAVY_DRILL));
                mech.optics.setItem(1, BestMechItem.fortuneBook(world.registryAccess()));
                mech.setEnergy(CAPACITY);
                mech.span = mech.maxSpan();
                mech.chainMode = MechHarvest.ON;
                mech.supply.setItem(0, new ItemStack(Items.COAL, 64));
            }
            if (!world.addFreshEntity(mech)) return InteractionResult.FAIL;
            ctx.getItemInHand().consume(1, p);
            return InteractionResult.CONSUME;
        }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            if (BestMechItem.isPreset(stack)) BestMechItem.presetHint(lines, "industrial");
            lines.add(Component.translatable("item.starfall_blueprint.best_industrial_mech.guide"));
            lines.add(Component.translatable("mech.starfall_blueprint.light_arm").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
