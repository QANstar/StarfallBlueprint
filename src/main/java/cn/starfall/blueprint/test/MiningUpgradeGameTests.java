package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(StarfallBlueprint.ID)
@PrefixGameTestTemplate(false)
public final class MiningUpgradeGameTests {
    private static IndustryBlockEntity machine(GameTestHelper h, int index) {
        var root = h.absolutePos(new BlockPos(1600 + index * 8, 70, 1600));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) h.getLevel().getChunk((root.getX() >> 4) + x, (root.getZ() >> 4) + z);
        Block base = ((BlockItem) CatalogueContent.item("resonance_base_copper_ore")).getBlock();
        var state = CatalogueContent.BLOCKS.get("quarry").get().defaultBlockState().setValue(IndustryBlock.FACING, Direction.NORTH);
        for (int part = 0; part < 4; part++) {
            var pos = root.offset(LargeMachineBlock.offset(Direction.NORTH, part));
            h.getLevel().setBlock(pos.below(), base.defaultBlockState(), 3);
            h.getLevel().setBlock(pos, state.setValue(LargeMachineBlock.PART, part), 3);
            if (part < 2) h.getLevel().removeBlock(pos.north(), false);
        }
        var be = (IndustryBlockEntity) h.getLevel().getBlockEntity(root);
        be.setPower(200000);
        return be;
    }

    private static ItemStack miningModule(GameTestHelper h, boolean silk, int fortune) {
        var stack = CatalogueContent.stack("mining_module", 1);
        var reg = h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        if (silk) stack.enchant(reg.getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        if (fortune > 0) stack.enchant(reg.getHolderOrThrow(Enchantments.FORTUNE), fortune);
        return stack;
    }

    private static void tick(IndustryBlockEntity be, int ticks) { for (int i = 0; i < ticks; i++) IndustryProcessing.tick(be); }
    private static void reload(GameTestHelper h, IndustryBlockEntity be) { be.loadWithComponents(be.saveWithFullMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess()); }
    private static boolean same(List<ItemStack> expected, IndustryBlockEntity be) {
        var actual = be.allPendingOutputs();
        if (expected.size() != actual.size()) return false;
        for (int i = 0; i < expected.size(); i++) if (!ItemStack.matches(expected.get(i), actual.get(i))) return false;
        return true;
    }

    @GameTest(template = "empty")
    public static void fortuneSmeltingLocksRealDropsBudgetAndSeedAcrossBlockedReload(GameTestHelper h) {
        var be = machine(h, 0);
        var reg = h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var blank = CatalogueContent.stack("mining_module", 1);
        h.assertTrue(blank.isEnchantable()
                && blank.supportsEnchantment(reg.getHolderOrThrow(Enchantments.FORTUNE))
                && blank.supportsEnchantment(reg.getHolderOrThrow(Enchantments.SILK_TOUCH))
                && !blank.supportsEnchantment(reg.getHolderOrThrow(Enchantments.UNBREAKING)),
                "Mining module is enchantable with Fortune or Silk Touch only");
        be.upgrades.setItem(0, miningModule(h, false, 3));
        be.upgrades.setItem(1, CatalogueContent.stack("auto_smelt", 1));
        h.assertTrue(!MachineUpgrades.accepts(be, CatalogueContent.stack("mining_module", 1)), "Only one mining module allowed per quarry");
        h.assertTrue(MiningUpgrades.fortune(be) == 3, "Fortune reads directly from the enchanted mining module");
        tick(be, 1);
        int count = be.allPendingOutputs().stream().mapToInt(ItemStack::getCount).sum();
        h.assertTrue(be.progressTicks == 1 && count >= 2 && count <= 20
                && be.allPendingOutputs().stream().allMatch(s -> s.is(Items.COPPER_INGOT)),
                "Copper uses real Fortune III ore loot, then the real raw-copper smelting recipe");
        long cost = 4000 + 100L * count;
        h.assertTrue(be.processCost == cost && be.processTicks == 200 && MiningUpgrades.hasSnapshot(be),
                "Only actually converted pieces add 100 XH each to the reserved batch");
        var expected = be.allPendingOutputs().stream().map(ItemStack::copy).toList();
        var snapshot = be.miningSnapshot.copy();
        for (int slot = 9; slot < 13; slot++) be.stock.set(slot, new ItemStack(Items.DIRT, 64));
        long power = be.getPower(), paid = be.processPaid;
        reload(h, be); tick(be, 20);
        h.assertTrue(be.status == 5 && be.progressTicks == 1 && be.getPower() == power && be.processPaid == paid
                && same(expected, be) && be.miningSnapshot.equals(snapshot),
                "Reload under output backpressure never rerolls, reprices, charges or advances a reserved batch");
        for (int slot = 9; slot < 13; slot++) be.stock.set(slot, ItemStack.EMPTY);
        tick(be, 199);
        h.assertTrue(be.idle() && !MiningUpgrades.hasSnapshot(be) && be.getPower() == 200000 - cost
                && be.stock.subList(9, 13).stream().filter(s -> s.is(Items.COPPER_INGOT)).mapToInt(ItemStack::getCount).sum() == count,
                "Reserved smelted fortune output settles once and pays its exact fixed budget");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void unlimitedFortuneOverflowsCleanlyWithoutJamming(GameTestHelper h) {
        var be = machine(h, 2);
        be.upgrades.setItem(0, miningModule(h, false, 100));
        h.assertTrue(MiningUpgrades.fortune(be) == 100, "Fortune has no artificial level cap");
        tick(be, 1);
        int totalPending = be.allPendingOutputs().stream().mapToInt(ItemStack::getCount).sum();
        h.assertTrue(be.progressTicks == 1 && totalPending > 20, "High Fortune produces boosted ore yield");
        reload(h, be);
        tick(be, 199);
        int collected = 0;
        for (int guard = 0; guard < 16; guard++) {
            for (int slot = 9; slot < 13; slot++) {
                collected += be.stock.get(slot).getCount();
                be.stock.set(slot, ItemStack.EMPTY);
            }
            if (be.idle()) break;
            tick(be, 1);
        }
        h.assertTrue(be.idle() && collected == totalPending, "Overflow buffer drains every high-Fortune item cleanly without loss");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void silkHarvestAndConflictingOrForgedSavedMiningFreezeSafely(GameTestHelper h) {
        var be = machine(h, 1);
        be.upgrades.setItem(0, miningModule(h, true, 0));
        tick(be, 1);
        h.assertTrue(be.pending.get(0).is(Items.COPPER_ORE) && be.pending.get(0).getCount() == 1 && be.processCost == 4000,
                "Silk Touch uses the original block's actual vanilla loot rule");
        reload(h, be); tick(be, 199);
        h.assertTrue(be.idle() && be.stock.get(9).is(Items.COPPER_ORE) && be.stock.get(9).getCount() == 1,
                "Saved silk output settles exactly once");
        long power = be.getPower();
        for (ItemStack conflict : List.of(miningModule(h, false, 1), CatalogueContent.stack("auto_smelt", 1))) {
            be.upgrades.setItem(1, conflict);
            reload(h, be); tick(be, 5);
            h.assertTrue(be.idle() && be.status == 14 && be.getPower() == power,
                    "Incompatible mining configuration loaded from NBT cannot start or consume power");
        }
        be.upgrades.setItem(1, ItemStack.EMPTY);
        tick(be, 1);
        var validSave = be.saveWithFullMetadata(h.getLevel().registryAccess());
        int progress = be.progressTicks; power = be.getPower();
        be.pending.set(0, new ItemStack(Items.DIAMOND, 64));
        tick(be, 5);
        h.assertTrue(be.status == 14 && be.progressTicks == progress && be.getPower() == power,
                "A vanilla namespace alone cannot authorize forged pending items or counts");
        be.loadWithComponents(validSave, h.getLevel().registryAccess());
        be.activeRecipe = "QM-R32";
        tick(be, 5);
        h.assertTrue(be.status == 14 && be.progressTicks == progress && be.getPower() == power,
                "Mining snapshots cannot bypass retired-route validation");
        h.succeed();
    }
}
