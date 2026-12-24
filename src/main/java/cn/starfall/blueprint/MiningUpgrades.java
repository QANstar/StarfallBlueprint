package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** Vanilla quarry harvesting via enchantable Resonance Harvesting Module (unlimited Fortune / Silk Touch). */
public final class MiningUpgrades {
    private MiningUpgrades() {}
    public static final long SMELTING_ENERGY_PER_ITEM = 100;
    private static final String SNAPSHOT = "MiningSnapshot";
    private static final Set<String> STONE_SOURCES = Set.of(
            "stone", "deepslate", "granite", "diorite", "andesite", "tuff",
            "calcite", "blackstone", "basalt", "end_stone", "netherrack", "obsidian");
    private static final Map<IndustryBlockEntity, Validation> VALIDATED = new WeakHashMap<>();
    private record Validation(CompoundTag snapshot, List<ItemStack> outputs, boolean valid) {}
    public record Plan(List<ItemStack> outputs, long extraCost, CompoundTag snapshot) {}

    public static int stackFortune(ItemStack stack) {
        int level = 0;
        for (var entry : stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) {
            if (entry.getKey().is(Enchantments.FORTUNE)) level = Math.max(level, entry.getIntValue());
        }
        return level;
    }

    public static boolean stackSilk(ItemStack stack) {
        for (var entry : stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) {
            if (entry.getKey().is(Enchantments.SILK_TOUCH) && entry.getIntValue() > 0) return true;
        }
        return false;
    }

    public static ItemStack module(IndustryBlockEntity be) {
        for (int i = 0; i < be.upgrades.getContainerSize(); i++) {
            ItemStack s = be.upgrades.getItem(i);
            if (!s.isEmpty() && s.is(CatalogueContent.item("mining_module"))) return s;
        }
        return ItemStack.EMPTY;
    }

    public static int fortune(IndustryBlockEntity be) {
        ItemStack mod = module(be);
        return mod.isEmpty() ? 0 : stackFortune(mod);
    }

    public static boolean silk(IndustryBlockEntity be) {
        ItemStack mod = module(be);
        return !mod.isEmpty() && stackSilk(mod);
    }

    private static boolean smelting(IndustryBlockEntity be) { return MachineUpgrades.count(be, "auto_smelt") > 0; }

    /** Installation check; runtime also rejects incompatible inventories loaded from external NBT. */
    public static boolean conflicts(IndustryBlockEntity be, ItemStack candidate) {
        String key = CatalogueContent.key(candidate);
        if (key.equals("mining_module")) {
            if (MachineUpgrades.count(be, "mining_module") > 0) return true;
            boolean cSilk = stackSilk(candidate);
            boolean cFortune = stackFortune(candidate) > 0;
            return cSilk && (cFortune || smelting(be));
        }
        if (key.equals("auto_smelt")) return silk(be);
        return false;
    }

    public static boolean conflicts(IndustryBlockEntity be) {
        if (MachineUpgrades.count(be, "mining_module") > 1) return true;
        return silk(be) && (fortune(be) > 0 || smelting(be));
    }

    /** Caller must first validate the source against ResonanceBases' independent canonical routes. */
    public static Optional<Plan> plan(IndustryBlockEntity be, String source, String output, int count) {
        if (conflicts(be) || !(be.getLevel() instanceof ServerLevel level)) return Optional.empty();
        int fortune = fortune(be);
        boolean silk = silk(be), smelt = smelting(be);
        if (fortune == 0 && !silk && !smelt)
            return Optional.of(new Plan(List.of(new ItemStack(vanillaItem(output), count)), 0, new CompoundTag()));
        long seed = level.random.nextLong();
        var result = harvest(be, source, output, count, fortune, silk, smelt, seed);
        if (result.isEmpty()) return Optional.empty();
        CompoundTag snapshot = new CompoundTag();
        snapshot.putInt("Version", 1);
        snapshot.putString("Source", source);
        snapshot.putInt("Fortune", fortune);
        snapshot.putBoolean("Silk", silk);
        snapshot.putBoolean("Smelt", smelt);
        snapshot.putLong("Seed", seed);
        return Optional.of(new Plan(result.get().outputs(), result.get().extraCost(), snapshot));
    }

    private static Item vanillaItem(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("minecraft", path));
    }

    private static Optional<List<ItemStack>> packUnlimited(List<ItemStack> outputs) {
        List<ItemStack> packed = new ArrayList<>();
        for (ItemStack output : outputs) {
            if (output.isEmpty()) return Optional.empty();
            int left = output.getCount();
            for (ItemStack existing : packed) {
                if (ItemStack.isSameItemSameComponents(existing, output)) {
                    int n = Math.min(left, existing.getMaxStackSize() - existing.getCount());
                    existing.grow(n);
                    left -= n;
                    if (left == 0) break;
                }
            }
            while (left > 0) {
                int n = Math.min(left, output.getMaxStackSize());
                if (n <= 0) return Optional.empty();
                packed.add(output.copyWithCount(n));
                left -= n;
            }
        }
        return packed.isEmpty() ? Optional.empty() : Optional.of(packed);
    }

    private static Optional<Plan> harvest(IndustryBlockEntity be, String source, String output, int count,
            int fortune, boolean silk, boolean smelt, long seed) {
        if (!(be.getLevel() instanceof ServerLevel level) || fortune < 0 || silk && (fortune > 0 || smelt))
            return Optional.empty();
        List<ItemStack> drops = new ArrayList<>();
        if (fortune == 0 && !silk) {
            drops.add(new ItemStack(vanillaItem(output), count));
        } else {
            var state = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("minecraft", source)).defaultBlockState();
            ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
            var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
            if (silk) tool.enchant(enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
            else tool.enchant(enchantments.getHolderOrThrow(Enchantments.FORTUNE), fortune);
            var params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(be.getBlockPos()))
                    .withParameter(LootContextParams.BLOCK_STATE, state)
                    .withParameter(LootContextParams.TOOL, tool)
                    .create(LootContextParamSets.BLOCK);
            var table = level.getServer().reloadableRegistries().getLootTable(state.getBlock().getLootTable());
            var random = RandomSource.create(seed);
            int harvests = STONE_SOURCES.contains(source) ? count : 1;
            for (int i = 0; i < harvests; i++) drops.addAll(table.getRandomItems(params, random));
        }
        if (drops.isEmpty() || drops.stream().anyMatch(s -> s.isEmpty()
                || !BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals("minecraft")))
            return Optional.empty();
        List<ItemStack> products = new ArrayList<>();
        long converted = 0;
        for (ItemStack drop : drops) {
            if (smelt) {
                var input = new SingleRecipeInput(drop.copyWithCount(1));
                var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
                if (recipe.isPresent()) {
                    ItemStack result = recipe.get().value().assemble(input, level.registryAccess());
                    if (result.isEmpty() || !BuiltInRegistries.ITEM.getKey(result.getItem()).getNamespace().equals("minecraft"))
                        return Optional.empty();
                    long total = (long) result.getCount() * drop.getCount();
                    if (total <= 0) return Optional.empty();
                    int maxStack = Math.max(1, result.getMaxStackSize());
                    while (total > 0) {
                        int n = (int) Math.min(total, maxStack);
                        products.add(result.copyWithCount(n));
                        total -= n;
                    }
                    converted += drop.getCount();
                    continue;
                }
            }
            products.add(drop.copy());
        }
        var packed = packUnlimited(products);
        long extraCost = converted * SMELTING_ENERGY_PER_ITEM;
        return packed.map(outputs -> new Plan(outputs, extraCost, new CompoundTag()));
    }

    /** Re-evaluates a running quarry batch immediately when mining/smelting upgrades change. */
    public static void refreshActive(IndustryBlockEntity be) {
        if (!be.kind().equals("quarry") || be.activeRecipe.isEmpty() || conflicts(be)) return;
        if (!(be.getLevel() instanceof ServerLevel level)) return;
        var route = ResonanceBases.activeRoute(be);
        if (route == null) return;
        int fortune = fortune(be);
        boolean silk = silk(be), smelt = smelting(be);
        if (hasSnapshot(be)
                && be.miningSnapshot.getInt("Fortune") == fortune
                && be.miningSnapshot.getBoolean("Silk") == silk
                && be.miningSnapshot.getBoolean("Smelt") == smelt) return;
        if (!hasSnapshot(be) && fortune == 0 && !silk && !smelt) return;
        long seed = hasSnapshot(be) && be.miningSnapshot.contains("Seed", 4)
                ? be.miningSnapshot.getLong("Seed") : level.random.nextLong();
        var recipe = CatalogueContent.RECIPES.get(be.activeRecipe);
        long recipeEnergy = recipe != null && recipe.has("energy") ? recipe.get("energy").getAsLong() : 4000L;
        if (fortune == 0 && !silk && !smelt) {
            be.pending = net.minecraft.core.NonNullList.withSize(4, ItemStack.EMPTY);
            be.pending.set(0, new ItemStack(vanillaItem(route.output()), route.count()));
            be.pendingExtra.clear();
            be.baseProcessCost = recipeEnergy;
            clear(be);
            return;
        }
        var result = harvest(be, route.source(), route.output(), route.count(), fortune, silk, smelt, seed);
        if (result.isEmpty()) return;
        var outputs = result.get().outputs();
        be.pending = net.minecraft.core.NonNullList.withSize(4, ItemStack.EMPTY);
        be.pendingExtra.clear();
        for (int i = 0; i < outputs.size(); i++) {
            if (i < 4) be.pending.set(i, outputs.get(i));
            else be.pendingExtra.add(outputs.get(i));
        }
        be.baseProcessCost = recipeEnergy + result.get().extraCost();
        CompoundTag snapshot = new CompoundTag();
        snapshot.putInt("Version", 1);
        snapshot.putString("Source", route.source());
        snapshot.putInt("Fortune", fortune);
        snapshot.putBoolean("Silk", silk);
        snapshot.putBoolean("Smelt", smelt);
        snapshot.putLong("Seed", seed);
        snapshot.putString("Recipe", be.activeRecipe);
        be.miningSnapshot = snapshot;
        VALIDATED.remove(be);
    }

    public static void reserve(IndustryBlockEntity be, Plan plan) {
        clear(be);
        if (plan.snapshot().isEmpty()) return;
        be.miningSnapshot = plan.snapshot().copy();
        be.miningSnapshot.putString("Recipe", be.activeRecipe);
    }

    /** Called after MachineUpgrades.reserve has fixed general speed and energy adjustments. */
    public static void lock(IndustryBlockEntity be) {
        if (be.miningSnapshot.isEmpty()) return;
        be.miningSnapshot.putLong("Cost", be.processCost);
        be.miningSnapshot.putInt("Ticks", be.processTicks);
    }

    public static void clear(IndustryBlockEntity be) { be.miningSnapshot = new CompoundTag(); VALIDATED.remove(be); }
    public static boolean hasSnapshot(IndustryBlockEntity be) { return !be.miningSnapshot.isEmpty(); }

    /** The canonical recipe gate remains mandatory, even for an otherwise valid mining snapshot. */
    public static boolean validSnapshot(IndustryBlockEntity be, String source, String output, int count) {
        CompoundTag snapshot = be.miningSnapshot;
        int fortune = snapshot.getInt("Fortune");
        boolean silk = snapshot.getBoolean("Silk"), smelt = snapshot.getBoolean("Smelt");
        if (snapshot.getInt("Version") != 1 || !snapshot.getString("Source").equals(source)
                || !snapshot.getString("Recipe").equals(be.activeRecipe) || !snapshot.contains("Seed", 4)
                || fortune < 0 || silk && (fortune > 0 || smelt) || fortune == 0 && !silk && !smelt
                || fortune != fortune(be) || silk != silk(be) || smelt != smelting(be)
                || snapshot.getLong("Cost") != be.processCost || snapshot.getInt("Ticks") != be.processTicks
                || !be.pendingFluid.isEmpty()) return false;
        var outputs = be.allPendingOutputs();
        Validation previous = VALIDATED.get(be);
        if (previous != null && previous.snapshot().equals(snapshot) && sameOutputs(previous.outputs(), outputs))
            return previous.valid();
        var plan = harvest(be, source, output, count, fortune, silk, smelt, snapshot.getLong("Seed"));
        boolean valid = plan.isPresent() && sameOutputs(plan.get().outputs(), outputs);
        VALIDATED.put(be, new Validation(snapshot.copy(), outputs.stream().map(ItemStack::copy).toList(), valid));
        return valid;
    }

    private static boolean sameOutputs(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    public static void save(IndustryBlockEntity be, CompoundTag tag) {
        if (!be.idle() && hasSnapshot(be)) tag.put(SNAPSHOT, be.miningSnapshot.copy());
        else tag.remove(SNAPSHOT);
    }

    public static void load(IndustryBlockEntity be, CompoundTag tag) {
        clear(be);
        if (!be.idle() && tag.contains(SNAPSHOT, 10)) be.miningSnapshot = tag.getCompound(SNAPSHOT).copy();
    }
}
