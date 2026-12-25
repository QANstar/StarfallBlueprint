package cn.starfall.blueprint.test;

import cn.starfall.blueprint.BestEngineering;
import cn.starfall.blueprint.BestEquipment;
import cn.starfall.blueprint.BestWorkbenchMenu;
import cn.starfall.blueprint.CatalogueContent;
import cn.starfall.blueprint.CatalogueEquipment;
import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Player transactions and actual survival mining; every player has an isolated profile. */
@GameTestHolder(StarfallBlueprint.ID)
@PrefixGameTestTemplate(false)
public final class BestEngineeringGameTests {
    private static final BlockPos WORKBENCH = new BlockPos(1, 1, 1);
    private static final BlockPos ORE = new BlockPos(2, 1, 2);

    private static FakePlayer player(GameTestHelper h) {
        FakePlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "BestEngineering"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.setShiftKeyDown(false);
        player.setSprinting(false);
        player.getAbilities().flying = false;
        nearWorkbench(h, player);
        return player;
    }

    private static void nearWorkbench(GameTestHelper h, FakePlayer player) {
        BlockPos absolute = h.absolutePos(WORKBENCH);
        player.setPos(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() + 1.5);
    }

    private static List<ItemStack> snapshot(FakePlayer player) {
        List<ItemStack> copy = new ArrayList<>();
        for (int i = 0; i < 36; i++) copy.add(player.getInventory().getItem(i).copy());
        return copy;
    }

    private static void unchanged(GameTestHelper h, FakePlayer player, List<ItemStack> before, String reason) {
        for (int i = 0; i < 36; i++) {
            h.assertTrue(ItemStack.matches(before.get(i), player.getInventory().getItem(i)), reason + "; slot=" + i);
        }
    }

    private static int count(FakePlayer player, String key) {
        return player.getInventory().items.stream().filter(stack -> CatalogueContent.matches(key, stack))
                .mapToInt(ItemStack::getCount).sum();
    }

    private static ItemStack cutter(int energy, int heat, int wear) {
        ItemStack stack = CatalogueContent.stack("best_cutter", 1);
        var data = CatalogueEquipment.getData(stack);
        data.putInt("BestEnergy", energy);
        data.putInt("BestHeat", heat);
        data.putInt("BestWear", wear);
        CatalogueEquipment.setData(stack, data);
        return stack;
    }

    private static ItemStack battery(int energy) {
        ItemStack stack = CatalogueContent.stack("s01", 1);
        var data = CatalogueEquipment.getData(stack);
        data.putInt("Energy", energy);
        CatalogueEquipment.setData(stack, data);
        return stack;
    }

    @GameTest(template = "empty")
    public static void workbenchAssemblesOneCutterOnlyForValidRequests(GameTestHelper h) {
        h.setBlock(WORKBENCH, BestEngineering.WORKBENCH.get());
        FakePlayer player = player(h);
        BestWorkbenchMenu menu = new BestWorkbenchMenu(1, player.getInventory(),
                ContainerLevelAccess.create(h.getLevel(), h.absolutePos(WORKBENCH)));
        var inv = player.getInventory();
        inv.setItem(0, CatalogueContent.stack("steel", 4));
        inv.setItem(1, CatalogueContent.stack("conductor", 3));
        inv.setItem(2, CatalogueContent.stack("head", 2));
        inv.setItem(3, CatalogueContent.stack("board", 2));
        for (int i = 4; i < 36; i++) inv.setItem(i, new ItemStack(Items.STONE, 64));
        var full = snapshot(player);
        h.assertTrue(menu.stillValid(player) && !menu.clickMenuButton(player, 3), "No space for a cutter");
        unchanged(h, player, full, "Full inventory rolls back all ingredients");
        inv.setItem(4, ItemStack.EMPTY);
        var before = snapshot(player);
        h.assertTrue(!menu.clickMenuButton(player, -1) && !menu.clickMenuButton(player, Integer.MAX_VALUE), "Invalid action");
        player.setPos(player.getX() + 20, player.getY(), player.getZ());
        h.assertTrue(!menu.stillValid(player) && !menu.clickMenuButton(player, 3), "Distant workbench");
        nearWorkbench(h, player);
        h.setBlock(WORKBENCH, Blocks.AIR);
        h.assertTrue(!menu.stillValid(player) && !menu.clickMenuButton(player, 3), "Removed workbench");
        unchanged(h, player, before, "Rejected requests cannot spend materials");
        h.setBlock(WORKBENCH, BestEngineering.WORKBENCH.get());
        h.assertTrue(menu.clickMenuButton(player, 3), "Nearby player can assemble without research");
        h.assertTrue(count(player, "best_cutter") == 1 && count(player, "steel") == 1 && count(player, "conductor") == 1
                && count(player, "head") == 1 && count(player, "board") == 1, "One cutter costs exactly 3/2/1/1");
        var after = snapshot(player);
        menu.removed(player);
        unchanged(h, player, after, "Menu close retains inventory");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void repairPreservesChargeHeatLockNameAndOtherData(GameTestHelper h) {
        FakePlayer player = player(h);
        try {
            ItemStack held = cutter(12345, 713, 350);
            Component name = Component.literal("专用维修测试装备");
            held.set(DataComponents.CUSTOM_NAME, name);
            var data = CatalogueEquipment.getData(held);
            data.putBoolean("BestOverheated", true);
            data.putString("RepairSentinel", "preserve-me");
            CatalogueEquipment.setData(held, data);
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            player.getInventory().setItem(1, CatalogueContent.stack("steel", 3));
            h.assertTrue(BestEngineering.perform(player, 4), "A held damaged equipment piece accepts workbench repair");
            ItemStack repaired = player.getMainHandItem();
            h.assertTrue(BestEquipment.wear(repaired) == 150 && count(player, "steel") == 2,
                    "One steel repairs exactly 200 engineering wear");
            h.assertTrue(BestEquipment.charge(repaired) == 12345 && BestEquipment.heat(repaired) == 713
                    && CatalogueEquipment.getData(repaired).getBoolean("BestOverheated")
                    && "preserve-me".equals(CatalogueEquipment.getData(repaired).getString("RepairSentinel"))
                    && name.equals(repaired.get(DataComponents.CUSTOM_NAME)),
                    "Repair preserves stored energy, temperature, thermal lock, custom data and custom name");
            h.assertTrue(BestEngineering.perform(player, 4) && BestEquipment.wear(player.getMainHandItem()) == 0
                    && count(player, "steel") == 1, "Repair clamps residual wear at zero");
            List<ItemStack> before = snapshot(player);
            h.assertTrue(!BestEngineering.perform(player, 4), "Undamaged equipment cannot be repaired again");
            unchanged(h, player, before, "An unnecessary repair never charges another steel");
        } finally { player.getInventory().clearContent(); }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void survivalMiningRejectsUnreadyCuttersThenChargesOnce(GameTestHelper h) {
        FakePlayer player = player(h);
        try {
            h.setBlock(ORE, Blocks.IRON_ORE);
            for (ItemStack blocked : List.of(cutter(255, 0, 0),
                    cutter(4096, BestEquipment.MAX_HEAT, 0),
                    cutter(4096, 0, BestEquipment.MAX_WEAR))) {
                player.setItemInHand(InteractionHand.MAIN_HAND, blocked);
                ItemStack before = blocked.copy();
                h.assertTrue(!player.gameMode.destroyBlock(h.absolutePos(ORE)) && h.getBlockState(ORE).is(Blocks.IRON_ORE),
                        "Actual mining rejects insufficient energy, maximum heat or worn-out equipment");
                h.assertTrue(ItemStack.matches(before, blocked), "Rejected unready mining cannot consume the held cutter state");
            }
            ItemStack cutter = cutter(4096, 10, 7);
            player.setItemInHand(InteractionHand.MAIN_HAND, cutter);
            for (BlockPos adjacent : List.of(ORE.north(), ORE.south(), ORE.east(), ORE.west(), ORE.above(), ORE.below())) {
                h.setBlock(adjacent, Blocks.IRON_ORE);
            }
            h.assertTrue(player.gameMode.destroyBlock(h.absolutePos(ORE)), "A qualified survival player can break real iron ore with the cutter");
            h.assertTrue(h.getBlockState(ORE).isAir(), "The actual server destroyBlock removes the selected ore");
            for (BlockPos adjacent : List.of(ORE.north(), ORE.south(), ORE.east(), ORE.west(), ORE.above(), ORE.below())) {
                h.assertTrue(h.getBlockState(adjacent).is(Blocks.IRON_ORE), "Single-point drill cutting leaves every adjacent block intact");
            }
            h.assertTrue(BestEquipment.charge(cutter) == 3840 && BestEquipment.heat(cutter) == 130
                    && BestEquipment.wear(cutter) == 8 && cutter.getCount() == 1 && cutter.getDamageValue() == 0,
                    "One real ore break consumes exactly 256 energy, adds 120 heat and one engineering wear without vanilla damage");
        } finally { player.getInventory().clearContent(); }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void thermalLockPersistsUntilCoolingReachesExactlyFourHundred(GameTestHelper h) {
        ItemStack cutter = cutter(4096, 900, 0);
        BestEquipment.spend(cutter, 256, 120);
        h.assertTrue(BestEquipment.heat(cutter) == 1000 && !BestEquipment.ready(cutter, 256)
                && CatalogueEquipment.getData(cutter).getBoolean("BestOverheated"), "Hitting the thermal limit latches an overheat lock");
        for (int i = 0; i < 299; i++) BestEquipment.cool(cutter);
        h.assertTrue(BestEquipment.heat(cutter) == 402 && !BestEquipment.ready(cutter, 256),
                "Cooling below the maximum alone cannot clear the lock before 400");
        BestEquipment.cool(cutter);
        h.assertTrue(BestEquipment.heat(cutter) == 400 && BestEquipment.ready(cutter, 256)
                && !CatalogueEquipment.getData(cutter).getBoolean("BestOverheated"), "Cooling to exactly 400 restores readiness");
        h.assertTrue(BestEquipment.charge(cutter) == 3840 && BestEquipment.wear(cutter) == 0,
                "Cooling changes neither stored charge nor engineering wear");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void cutterRechargeSharesOneBudgetPerTick(GameTestHelper h) {
        FakePlayer player = player(h);
        ItemStack target = cutter(200, 0, 0), first = battery(350), second = battery(900);
        player.setItemInHand(InteractionHand.MAIN_HAND, target);
        player.getInventory().setItem(1, first);
        player.getInventory().setItem(2, second);
        var receiver = target.getCapability(Capabilities.EnergyStorage.ITEM);
        var source = first.getCapability(Capabilities.EnergyStorage.ITEM);
        h.assertTrue(receiver != null && source != null, "The actual registered equipment and battery item energy capabilities are exposed");
        List<ItemStack> before = snapshot(player);
        h.assertTrue(receiver.receiveEnergy(5000, true) == 512 && receiver.receiveEnergy(5000, true) == 512
                && source.extractEnergy(5000, true) == 350 && source.extractEnergy(5000, true) == 350,
                "Repeated simulation quotes the same transfer without consuming the per-tick allowance");
        unchanged(h, player, before, "Simulation changes neither source nor receiver components");
        h.assertTrue(BestEquipment.recharge(player, target) == 512 && BestEquipment.charge(target) == 712
                && CatalogueEquipment.energy(first).getEnergyStored() == 0 && CatalogueEquipment.energy(second).getEnergyStored() == 738,
                "Two battery stacks jointly supply exactly one receiver budget with no conversion loss");
        h.assertTrue(BestEquipment.charge(target) + CatalogueEquipment.energy(first).getEnergyStored()
                + CatalogueEquipment.energy(second).getEnergyStored() == 1450, "The first recharge conserves total stored energy");
        before = snapshot(player);
        h.assertTrue(BestEquipment.recharge(player, target) == 0 && receiver.receiveEnergy(1, true) == 0
                && BestEquipment.energy(target).receiveEnergy(1, false) == 0,
                "Repeated recharge and fresh capability objects share the exhausted same-tick budget");
        unchanged(h, player, before, "An exhausted receiver budget never drains another source");
        long firstTick = h.getLevel().getServer().overworld().getGameTime();
        h.runAfterDelay(2, () -> {
            try {
                h.assertTrue(h.getLevel().getServer().overworld().getGameTime() > firstTick,
                        "The renewed budget is tested on a real later server tick");
                h.assertTrue(BestEquipment.recharge(player, target) == 512 && BestEquipment.charge(target) == 1224
                        && CatalogueEquipment.energy(second).getEnergyStored() == 226,
                        "A later server tick renews exactly one 512 energy allowance");
                h.assertTrue(BestEquipment.charge(target) + CatalogueEquipment.energy(first).getEnergyStored()
                        + CatalogueEquipment.energy(second).getEnergyStored() == 1450,
                        "Renewing the allowance still conserves source plus receiver energy");
                h.assertTrue(BestEquipment.recharge(player, target) == 0,
                        "The renewed tick also refuses a second transfer after its allowance is exhausted");
            } finally { player.getInventory().clearContent(); }
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void nearCapacityRechargeExtractsOnlyTheAcceptedEnergy(GameTestHelper h) {
        FakePlayer player = player(h);
        try {
            ItemStack target = cutter(BestEquipment.CAPACITY - 37, 0, 0), source = battery(900);
            player.setItemInHand(InteractionHand.MAIN_HAND, target);
            player.getInventory().setItem(1, source);
            h.assertTrue(BestEquipment.recharge(player, target) == 37 && BestEquipment.charge(target) == BestEquipment.CAPACITY
                    && CatalogueEquipment.energy(source).getEnergyStored() == 863,
                    "A nearly full cutter extracts only the 37 energy it can actually accept");
            List<ItemStack> before = snapshot(player);
            h.assertTrue(BestEquipment.recharge(player, target) == 0, "A full cutter accepts no additional charge");
            unchanged(h, player, before, "A full receiver cannot waste any battery energy");
        } finally { player.getInventory().clearContent(); }
        h.succeed();
    }

}
