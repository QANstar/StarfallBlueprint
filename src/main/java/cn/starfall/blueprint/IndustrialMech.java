package cn.starfall.blueprint;

import java.util.List;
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
    private int fuel, nextFront, nextRear;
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
        tag.putInt("Fuel", fuel);
        tag.put("Hold", hold.createTag(registryAccess()));
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        fuel = tag.getInt("Fuel");
        hold.clearContent();
        hold.fromTag(tag.getList("Hold", 10), registryAccess());
    }
    @Override protected void dropEquipment() {
        super.dropEquipment();
        Containers.dropContents(level(), this, hold);
    }
    @Override protected boolean canAddPassenger(Entity e) { return e instanceof Player && getPassengers().size() < 2; }
    @Override protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (!level().isClientSide && entityData.get(DRIVER) == -1) entityData.set(DRIVER, e.getId());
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
            if (fuel <= 14400) { fuel += 1600; stack.consume(1, p); }
            p.displayClientMessage(Component.literal("燃料 " + fuel + "/16000"), true);
        } else if (p.isShiftKeyDown()) {
            p.openMenu(new SimpleMenuProvider((id, inv, user) -> new ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x2, id, inv, hold, 2), getDisplayName()));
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
        var hit = (BlockHitResult)p.pick(attack ? 3.5 : 5, 1, false);
        if (attack) {
            var eye = p.getEyePosition();
            var target = ProjectileUtil.getEntityHitResult(level(), p, eye, hit.getLocation(), new AABB(eye, hit.getLocation()).inflate(1),
                    e -> e instanceof LivingEntity && e != this && !hasPassenger(e) && e.isPickable() && !e.isSpectator());
            if (target == null || !level().mayInteract(p, target.getEntity().blockPosition())
                    || target.getEntity() instanceof Player other && !p.canHarmPlayer(other)
                    || !target.getEntity().hurt(damageSources().playerAttack(p), 6)) return;
        } else if (!mine(p, hit)) return;
        entityData.set(STROKE, stroke() + 1);
        if (!p.isCreative()) fuel -= 10;
    }
    private boolean mine(ServerPlayer p, BlockHitResult hit) {
        var pos = hit.getBlockPos();
        if (hit.getType() != HitResult.Type.BLOCK || !level().hasChunkAt(pos) || !level().getWorldBorder().isWithinBounds(pos)
                || !Outpost.allows(level(), pos) || !level().mayInteract(p, pos)) return false;
        var state = level().getBlockState(pos);
        if (state.hasBlockEntity() || state.getDestroySpeed(level(), pos) < 0) return false;
        Item item = state.is(BlockTags.MINEABLE_WITH_AXE) ? Items.IRON_AXE : state.is(BlockTags.MINEABLE_WITH_SHOVEL)
                ? Items.IRON_SHOVEL : state.is(BlockTags.MINEABLE_WITH_PICKAXE) ? Items.IRON_PICKAXE : null;
        if (item == null) return false;
        var tool = new ItemStack(item);
        if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) return false;
        ItemStack held = p.getMainHandItem();
        var loot = BestMechLoot.begin(p, pos, tool);
        try (loot) {
            p.setItemInHand(InteractionHand.MAIN_HAND, tool);
            if (!p.gameMode.destroyBlock(pos) || level().getBlockState(pos).equals(state)) return false;
        } finally { p.setItemInHand(InteractionHand.MAIN_HAND, held); }
        loot.collect(hold, hold.getContainerSize());
        return true;
    }
    public static final class Deployer extends Item {
        public Deployer(Properties props) { super(props.stacksTo(1)); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var world = ctx.getLevel(); var p = ctx.getPlayer(); var pos = ctx.getClickedPos().relative(ctx.getClickedFace());
            if (p == null || !world.mayInteract(p, pos) || !p.mayUseItemAt(pos, ctx.getClickedFace(), ctx.getItemInHand())) return InteractionResult.FAIL;
            if (world.isClientSide) return InteractionResult.SUCCESS;
            var mech = new IndustrialMech(BestMechs.INDUSTRIAL.get(), world);
            mech.moveTo(pos.getX()+.5, pos.getY(), pos.getZ()+.5, p.getYRot(), 0);
            if (!world.noCollision(mech) || !world.isUnobstructed(mech) || !world.addFreshEntity(mech)) return InteractionResult.FAIL;
            ctx.getItemInHand().consume(1, p);
            return InteractionResult.CONSUME;
        }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.starfall_blueprint.best_industrial_mech.guide"));
        }
    }
}
