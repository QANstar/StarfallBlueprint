package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Packed state is the only energy balance; never cached in a capability object. */
public final class BestMechItem extends Item {
    private static final String STATE = "BestMech";
    private final String platformType;
    public String platformType() { return platformType; }
    public BestMechItem(Properties properties, String type) { super(properties.stacksTo(1)); this.platformType=type; }
    public BestMechItem(Properties properties) { this(properties, BestMechProgression.ENGINEERING); }
    public static CompoundTag state(ItemStack stack) { CompoundTag tag=CatalogueEquipment.getData(stack).getCompound(STATE).copy(); return tag; }
    public static void setState(ItemStack stack, CompoundTag state) {
        CompoundTag data = CatalogueEquipment.getData(stack); data.put(STATE, state.copy()); CatalogueEquipment.setData(stack, data);
    }
    public static final int STARTER_ENERGY = 4_000_000;
    public static ItemStack starterEngineeringStack() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        ItemStack stack = CatalogueContent.stack("best_mech", 1);
        CompoundTag tag = new CompoundTag();
        ListTag rack = new ListTag();
        putSlot(rack, BestMechEntity.RACK_DRILL, CatalogueContent.stack(BestMechArms.DRILL, 1), registries);
        tag.put("Rack", rack);
        tag.putInt("Energy", STARTER_ENERGY);
        tag.putFloat("Health", BestMechBodies.maxHealth(""));
        setState(stack, tag);
        return stack;
    }
    static void markPreset(ItemStack stack) {
        var data = CatalogueEquipment.getData(stack);
        data.putBoolean("MechPreset", true);
        CatalogueEquipment.setData(stack, data);
        stack.set(DataComponents.ITEM_NAME, Component.translatable("item.starfall_blueprint.creative_mech", stack.getHoverName()));
    }
    static boolean isPreset(ItemStack stack) {
        return CatalogueEquipment.getData(stack).getBoolean("MechPreset");
    }
    static void presetHint(List<Component> lines, String type) {
        lines.add(Component.translatable("mech.starfall_blueprint.preset." + type).withStyle(net.minecraft.ChatFormatting.GOLD));
    }
    static ItemStack maxArm(String key) {
        var arm = CatalogueContent.stack(key, 1);
        ToolTierUpgrades.applyTier(arm, ToolTierUpgrades.NETHERITE);
        return arm;
    }
    static ItemStack fortuneBook(HolderLookup.Provider registries) {
        // Model previews can have only static registries, without world enchantments.
        var fortune = registries.lookup(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .flatMap(r -> r.get(net.minecraft.world.item.enchantment.Enchantments.FORTUNE));
        if (fortune.isEmpty()) return ItemStack.EMPTY;
        var book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(fortune.get(), 3);
        return book;
    }
    public static ItemStack creativeStack(String type) {
        return creativeStack(type, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }
    public static ItemStack creativeStack(String type, HolderLookup.Provider registries) {
        if(!java.util.Set.of(BestMechProgression.ENGINEERING, BestMechProgression.COMBAT, BestMechProgression.UNIVERSAL).contains(type))
            throw new IllegalArgumentException("Unknown mech type: " + type);
        boolean eng = BestMechProgression.ENGINEERING.equals(type);
        boolean combat = BestMechProgression.COMBAT.equals(type);
        boolean univ = BestMechProgression.UNIVERSAL.equals(type);
        ItemStack stack = CatalogueContent.stack(BestMechProgression.itemKey(type), 1);
        CompoundTag tag = new CompoundTag();
        int upgrades = BestMechProgression.sanitize(type, 511);
        tag.putInt(BestMechProgression.STATE, upgrades);
        tag.putString(BestMechLegs.STATE, BestMechLegs.CRUISE);
        tag.putBoolean(BestMechPowerSystems.WIRELESS_STATE, true);
        if(eng) tag.putString(BestMechBodies.STATE, BestMechBodies.REINFORCED);
        if(univ) {
            tag.putString(BestMechCores.STATE, BestMechCores.FUSION);
            tag.putInt("FusionFuelTicks", BestMechPowerSystems.FUEL_TICKS);
        } else {
            tag.putString(BestMechCores.STATE, BestMechCores.GENERATOR);
            tag.putInt("CoreFuelTicks", BestMechCores.MAX_FUEL_TICKS);
        }

        tag.putBoolean("UnifiedCollector", true);
        ListTag rack = new ListTag();
        putSlot(rack, BestMechEntity.RACK_RADIATOR, CatalogueContent.stack(BestMechModules.RADIATOR, 4), registries);
        putSlot(rack, BestMechEntity.RACK_DRIVE, CatalogueContent.stack(BestMechModules.DRIVE, 2), registries);
        if(!combat) {
            putSlot(rack, BestMechEntity.RACK_MAINT_DRONE, CatalogueContent.stack(BestMechSupport.MAINTENANCE_DRONE, BestMechDrones.LIMIT), registries);
            putSlot(rack, BestMechEntity.RACK_HEAL_DRONE, CatalogueContent.stack(BestMechSupport.HEALING_DRONE, BestMechDrones.LIMIT), registries);
            putSlot(rack, BestMechEntity.RACK_DRILL, maxArm(BestMechArms.HEAVY_DRILL), registries);
            tag.putInt("ChainMode", MechHarvest.ON);
            tag.putInt("DigWidth", 9);
            tag.putInt("DigLength", 9);
            // Universal's built-in Fortune/Silk switch requires an empty book slot.
            if (eng) {
                var book = fortuneBook(registries);
                if (!book.isEmpty()) tag.put("HarvestBook", book.save(registries));
            }
        }
        if(!eng) {
            putSlot(rack, BestMechEntity.RACK_ATTACK_DRONE, CatalogueContent.stack(BestMechCombatSystems.ATTACK_DRONE, BestMechDrones.LIMIT), registries);
            putSlot(rack, BestMechEntity.RACK_DEFENSE_DRONE, CatalogueContent.stack(BestMechCombatSystems.DEFENSE_DRONE, BestMechDrones.LIMIT), registries);
            for(int i = BestMechEntity.RACK_MELEE; i <= BestMechEntity.RACK_EXPLOSIVE; i++) {
                putSlot(rack, i, CatalogueContent.stack(BestMechLoadoutMenu.RACK_KEYS[i], 1), registries);
            }
        }
        tag.put("Rack", rack);

        // Preload practical maintenance supplies, fuel and ammunition into cargo.
        ListTag cargo = new ListTag();
        int c = 0;
        c = putFull(cargo, c, CatalogueContent.item("steel"), registries);
        c = putFull(cargo, c, CatalogueContent.item("steel"), registries);
        if (!combat) {
            for (String spare : List.of(BestMechArms.DRILL, BestMechArms.EXCAVATOR, BestMechArms.HEAVY_EXCAVATOR))
                putSlot(cargo, c++, maxArm(spare), registries);
        }
        if(!eng) {
            for (int i=0; i<4; i++) c = putFull(cargo, c, CatalogueContent.item(BestMechCombatSystems.BULLET), registries);
            c = putFull(cargo, c, CatalogueContent.item(BestMechCombatSystems.SNIPER_ROUND), registries);
            for (var round : BestMissileMode.Round.values()) c = putFull(cargo, c, round.item(), registries);
        }
        if(univ) {
            putFull(cargo, c, CatalogueContent.item(BestMechPowerSystems.FUEL), registries);
        } else {
            putFull(cargo, c, Items.COAL_BLOCK, registries);
        }
        tag.put("Cargo", cargo);

        tag.putInt("Energy", BestMechProgression.capacity(type, tag));
        tag.putFloat("Health", BestMechProgression.maxHealth(type, tag));
        setState(stack, tag);
        markPreset(stack);
        return stack;
    }
    private static void putSlot(ListTag list, int slot, ItemStack stack, HolderLookup.Provider registries) {
        if(stack.isEmpty()) return;
        int count = Math.min(stack.getCount(), stack.getMaxStackSize());
        if(count <= 0) return;
        ItemStack copy = stack.copyWithCount(count);
        CompoundTag entry = new CompoundTag();
        entry.putInt("Slot", slot);
        entry.put("Item", copy.save(registries));
        list.add(entry);
    }
    private static int putFull(ListTag list, int slot, Item item, HolderLookup.Provider registries) {
        if(item == null || item == Items.AIR) return slot;
        putSlot(list, slot, new ItemStack(item, item.getDefaultMaxStackSize()), registries);
        return slot + 1;
    }
    public static IEnergyStorage energy(ItemStack stack) { return new IEnergyStorage() {
        private long tick() { var server = ServerLifecycleHooks.getCurrentServer(); return server == null ? 0 : server.overworld().getGameTime(); }
        public int receiveEnergy(int max, boolean simulate) {
            CompoundTag tag = state(stack);
            if((tag.contains("Health") && !(tag.getFloat("Health") > 0))) return 0;
            long now = tick(); int used = tag.getLong("ChargeTick") == now ? Math.clamp(tag.getInt("ChargeUsed"), 0, 50_000) : 0;
            int stored = getEnergyStored(), n = Math.max(0, Math.min(Math.min(max, 50_000 - used), getMaxEnergyStored() - stored));
            if(!simulate && n > 0) { tag.putInt("Energy", stored + n); tag.putLong("ChargeTick", now); tag.putInt("ChargeUsed", used + n); setState(stack, tag); }
            return n;
        }
        public int extractEnergy(int max, boolean simulate) { return 0; }
        public int getEnergyStored() { return Math.clamp(state(stack).getInt("Energy"), 0, getMaxEnergyStored()); }
        public int getMaxEnergyStored() { return BestMechProgression.capacity(BestMechProgression.type(stack),state(stack)); }
        public boolean canReceive() { var tag = state(stack); return (!tag.contains("Health") || tag.getFloat("Health") > 0); }
        public boolean canExtract() { return false; }
    }; }
    private static InteractionResult rejectDeploy(Player player, String reason) {
        if (!player.level().isClientSide) player.displayClientMessage(Component.literal(reason), true);
        return InteractionResult.FAIL;
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer(); if(player == null) return InteractionResult.FAIL;
        if(!BestMechEntity.qualifiedFor(player,platformType)) return rejectDeploy(player, "尚未掌握该机型驾驶知识");
        Level level = context.getLevel(); ItemStack stack = context.getItemInHand();
        if(player.isShiftKeyDown()) {
            if(!energy(stack).canReceive()) return rejectDeploy(player, "机体已损毁，无法充能");
            if(level.getCapability(Capabilities.EnergyStorage.BLOCK, context.getClickedPos(), context.getClickedFace()) == null) return InteractionResult.FAIL;
            player.startUsingItem(context.getHand()); return InteractionResult.CONSUME;
        }
        if(level.isClientSide) return InteractionResult.SUCCESS;
        CompoundTag tag = state(stack);
        if(tag.contains("Health") && !Float.isFinite(tag.getFloat("Health"))) return rejectDeploy(player, "机体数据异常");
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        if(!level.hasChunkAt(pos) || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, context.getClickedFace(), stack)) return rejectDeploy(player, "当前区域无部署权限");
        BestMechEntity mech = (BestMechProgression.COMBAT.equals(platformType)?BestMechs.COMBAT_TYPE.get():BestMechProgression.UNIVERSAL.equals(platformType)?BestMechs.UNIVERSAL_TYPE.get():BestMechs.TYPE.get()).create(level); if(mech == null) return InteractionResult.FAIL;
        mech.loadState(tag); mech.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0);
        if(stack.has(DataComponents.CUSTOM_NAME)) mech.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
        AABB box = mech.getBoundingBox();
        if(!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(mech, box)) return rejectDeploy(player, "部署空间受阻");
        if(!level.getEntities(mech, box, entity -> !entity.isSpectator()
                && !(entity instanceof net.minecraft.world.entity.item.ItemEntity)
                && !(entity instanceof net.minecraft.world.entity.ExperienceOrb)).isEmpty()) return rejectDeploy(player, "部署区域内存在其他实体");
        java.util.List<BlockPos> replaceable = new java.util.ArrayList<>();
        for(BlockPos cell : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX - 1e-6, box.maxY - 1e-6, box.maxZ - 1e-6))) {
            if(!level.hasChunkAt(cell) || !level.getFluidState(cell).isEmpty()) return rejectDeploy(player, "部署空间存在流体或未加载区块");
            var state = level.getBlockState(cell);
            if(!state.isAir() && state.canBeReplaced() && state.getCollisionShape(level, cell).isEmpty() && Outpost.allows(level,cell) && level.mayInteract(player, cell)) {
                replaceable.add(cell.immutable());
            }
        }
        int totalCols = 0, sturdyCols = 0;
        for(int x = (int)Math.floor(box.minX); x <= (int)Math.floor(box.maxX - 1e-6); x++)
            for(int z = (int)Math.floor(box.minZ); z <= (int)Math.floor(box.maxZ - 1e-6); z++) {
                totalCols++;
                BlockPos floor = new BlockPos(x, pos.getY() - 1, z);
                if(!level.getFluidState(floor).isEmpty()) return rejectDeploy(player, "下方地面存在流体，无法稳固部署");
                if(level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) sturdyCols++;
            }
        BlockPos centerFloor = new BlockPos(pos.getX(), pos.getY() - 1, pos.getZ());
        boolean centerSturdy = level.getBlockState(centerFloor).isFaceSturdy(level, centerFloor, Direction.UP);
        if(!centerSturdy && sturdyCols * 5 < totalCols * 3) return rejectDeploy(player, "下方地面支撑不足，请选择较平坦地面");
        for(BlockPos foliage : replaceable) level.destroyBlock(foliage, true, player);
        if(!level.addFreshEntity(mech)) return InteractionResult.FAIL;
        if (!player.isCreative() || !isPreset(stack)) stack.shrink(1);
        return InteractionResult.CONSUME;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if(!player.isShiftKeyDown() || !BestMechEntity.qualifiedFor(player,platformType) || !energy(stack).canReceive()) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand); return InteractionResultHolder.consume(stack);
    }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }
    @Override public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if(level.isClientSide || !(user instanceof Player player)) return;
        if(!player.isShiftKeyDown() || !BestMechEntity.qualifiedFor(player,platformType) || !energy(stack).canReceive()) { player.stopUsingItem(); return; }
        Vec3 from = player.getEyePosition(); double reach = Math.min(5, player.blockInteractionRange());
        BlockHitResult hit = level.clip(new ClipContext(from, from.add(player.getLookAngle().scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if(hit.getType() != HitResult.Type.BLOCK || !level.hasChunkAt(hit.getBlockPos()) || !level.mayInteract(player, hit.getBlockPos())) return;
        IEnergyStorage source = level.getCapability(Capabilities.EnergyStorage.BLOCK, hit.getBlockPos(), hit.getDirection());
        if(source == null || !source.canExtract()) return;
        // Air-use can begin before aiming at a block; authorize the actual source before every transfer.
        var interaction = net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(player, player.getUsedItemHand(), hit.getBlockPos(), hit);
        if(interaction.isCanceled() || interaction.getUseItem().isFalse()) { player.stopUsingItem(); return; }
        IEnergyStorage target = energy(stack); int n = target.receiveEnergy(source.extractEnergy(50_000, true), true);
        if(n > 0) target.receiveEnergy(source.extractEnergy(n, false), false);
        if(player.tickCount % 20 == 0) player.displayClientMessage(Component.literal("机甲蓄能 " + target.getEnergyStored() + "/" + target.getMaxEnergyStored() + " XH"), true);
    }
    @Override public boolean isBarVisible(ItemStack stack) { return energy(stack).getEnergyStored() > 0; }
    @Override public int getBarWidth(ItemStack stack) { return (int)((long)energy(stack).getEnergyStored() * 13 / energy(stack).getMaxEnergyStored()); }
    @Override public int getBarColor(ItemStack stack) { return 0x49bca3; }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var tag = state(stack);
        if (isPreset(stack)) presetHint(lines, platformType);
        lines.add(Component.literal("右键地面部署 · " + energy(stack).getEnergyStored() + "/" + energy(stack).getMaxEnergyStored() + " XH")
                .withStyle(net.minecraft.ChatFormatting.AQUA));
        lines.add(Component.literal("充能：潜行按住右键瞄准发电机/储能块，或放入发电机充能槽")
                .withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
        if (!ItemTooltips.shiftDown()) {
            ItemTooltips.hintShift(lines);
            return;
        }
        {
            lines.add(Component.translatable("mech.starfall_blueprint.chain_guide"));
            if (tag.getInt("ChainMode") != 0) lines.add(Component.translatable(tag.getInt("ChainMode") == MechHarvest.ON
                    ? "mech.starfall_blueprint.chain_on" : "mech.starfall_blueprint.chain_off"));
        }
        float maxHealth = BestMechProgression.maxHealth(platformType, tag);
        float hp = tag.contains("Health") ? tag.getFloat("Health") : maxHealth;
        if (hp <= 0) lines.add(BestMechEntity.repairHint().copy().withStyle(net.minecraft.ChatFormatting.RED));
        lines.add(Component.literal(String.format(java.util.Locale.ROOT, "结构 %.0f/%.0f · 热 %d · 磨损 %d",
                hp, maxHealth, tag.getInt("Heat"), tag.getInt("Wear"))).withStyle(net.minecraft.ChatFormatting.GRAY));
        if (BestMechProgression.ENGINEERING.equals(platformType))
            lines.add(BestMechBodies.installed(BestMechBodies.read(tag)).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(BestMechCores.installed(BestMechCores.read(tag)).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(BestMechLegs.installed(BestMechLegs.read(tag)).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        if (tag.getBoolean(BestMechPowerSystems.WIRELESS_STATE))
            lines.add(Component.literal("无线充能：已安装").withStyle(net.minecraft.ChatFormatting.AQUA));
        int rackUsed = tag.getList("Rack", Tag.TAG_COMPOUND).size();
        int cargoUsed = tag.getList("Cargo", Tag.TAG_COMPOUND).size();
        lines.add(Component.literal("已挂载 " + rackUsed + " 组设备 · 货舱：" + cargoUsed + " 格")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(Component.literal("潜行空手右键或驾驶按 E/I 打开机甲终端").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }
}
