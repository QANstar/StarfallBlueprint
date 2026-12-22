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

/** Tandem seats. The operator stays in the rear even when the driver leaves. */
public final class IndustrialMech extends PathfinderMob {
    private static final EntityDataAccessor<Integer> DRIVER = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STROKE = SynchedEntityData.defineId(IndustrialMech.class, EntityDataSerializers.INT);
    private static final int MAX_FUEL = 16_000;
    private int fuel, nextFront, nextRear;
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
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(proprietor!=null) tag.putUUID("HarvestOwner",proprietor);
        tag.putBoolean("ShareSpan",shareSpan);
        tag.putInt("Fuel", fuel);
        tag.putInt("ChainMode", chainMode);
        tag.putInt("Span", span);
        tag.put("Arm", optics.getItem(0).saveOptional(registryAccess()));
        tag.put("Book", optics.getItem(1).saveOptional(registryAccess()));
        tag.put("Hold", hold.createTag(registryAccess()));
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        proprietor=tag.hasUUID("HarvestOwner") ? tag.getUUID("HarvestOwner") : null;
        shareSpan=tag.getBoolean("ShareSpan");
        fuel = tag.getInt("Fuel");
        chainMode = Math.clamp(tag.getInt("ChainMode"),0,2);
        optics.setItem(0,ItemStack.parseOptional(registryAccess(),tag.getCompound("Arm")));
        optics.setItem(1,ItemStack.parseOptional(registryAccess(),tag.getCompound("Book")));
        span = Math.clamp(tag.getInt("Span"),1,maxSpan());
        hold.clearContent();
        hold.fromTag(tag.getList("Hold", 10), registryAccess());
    }
    @Override protected void dropEquipment() {
        super.dropEquipment();
        Containers.dropContents(level(), this, hold);
        Containers.dropContents(level(), this, optics);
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
        move.accept(e, seat.x, seat.y + .08, seat.z);
    }
    @Override public boolean isControlledByLocalInstance() { return !level().isClientSide; }
    @Override protected Vec3 getRiddenInput(Player p, Vec3 input) {
        return fuel > 0 || p.isCreative() ? new Vec3(p.xxa * .75, 0, p.zza) : Vec3.ZERO;
    }
    @Override protected float getRiddenSpeed(Player p) { return .235f; }
    @Override protected void tickRidden(Player p, Vec3 input) {
        if (level().isClientSide) return;
        setYRot(p.getYRot()); yBodyRot = yHeadRot = getYRot();
        if (!p.isCreative() && fuel > 0 && (p.xxa != 0 || p.zza != 0)) fuel--;
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide || tickCount % 20 != 0) return;
        for (Entity e : getPassengers()) if (e instanceof Player p)
            p.displayClientMessage(Component.literal((p == getControllingPassenger() ? "主驾" : "副驾") + " · 燃料 " + fuel
                    + " · 左键采掘 / 右键攻击" + (fuel == 0 ? " · 下车手持煤或木炭补充" : "")), true);
    }
    @Override public InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (p.isSpectator() || !level().mayInteract(p, blockPosition())) return InteractionResult.FAIL;
        ItemStack stack = p.getItemInHand(hand);
        if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL)) {
            if (fuel <= MAX_FUEL-1600) { fuel += 1600; stack.consume(1, p); }
            p.displayClientMessage(Component.literal("燃料 " + fuel + "/" + MAX_FUEL), true);
        } else if (p.isShiftKeyDown()) {
            HarvestMenu.open(p,this);
        } else if (!p.startRiding(this)) return InteractionResult.FAIL;
        return InteractionResult.CONSUME;
    }
    public int stroke() { return entityData.get(STROKE); }
    public void input(ServerPlayer p, int bits) {
        if (!hasPassenger(p) || !isAlive() || !p.isAlive() || p.isSpectator() || !p.mayBuild()) return;
        boolean front = p == getControllingPassenger();
        if (!p.isCreative() && fuel < 10 || tickCount < (front ? nextFront : nextRear)) return;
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
        if (attack && !p.isCreative()) fuel -= 10;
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
            MechHarvest.chain(level(),center,source,24,() -> p.isCreative() || fuel >= 10,
                    pos -> harvest(p,pos));
        } else if (size > 1) {
            for (var pos : MechHarvest.plane(p,hit,size,size)) {
                if (!p.isCreative() && fuel < 10) break;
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
        if (!p.isCreative()) fuel -= 10;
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
                mech.fuel = MAX_FUEL;
                mech.span = mech.maxSpan();
                mech.chainMode = MechHarvest.ON;
                mech.hold.setItem(0, new ItemStack(Items.COAL, 64));
            }
            if (!world.addFreshEntity(mech)) return InteractionResult.FAIL;
            ctx.getItemInHand().consume(1, p);
            return InteractionResult.CONSUME;
        }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            if (BestMechItem.isPreset(stack)) BestMechItem.presetHint(lines, "industrial");
            lines.add(Component.translatable("item.starfall_blueprint.best_industrial_mech.guide"));
            lines.add(Component.translatable("mech.starfall_blueprint.light_arm"));
            lines.add(Component.translatable("mech.starfall_blueprint.light_book"));
            lines.add(Component.translatable("mech.starfall_blueprint.chain_guide"));
        }
    }
}
