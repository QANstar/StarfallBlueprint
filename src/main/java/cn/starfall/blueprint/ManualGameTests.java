package cn.starfall.blueprint;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("starfall_blueprint_manual")
@PrefixGameTestTemplate(false)
public final class ManualGameTests {
    private static FakePlayer player(GameTestHelper h) {
        var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "ManualTest"));
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        p.experienceLevel = 0;
        return p;
    }
    @GameTest(template = "empty")
    public static void manualIsGrantedOnceAndFullInventoryCanRetry(GameTestHelper h) {
        var p = player(h);
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Blocks.DIRT, 64));
        PlayerManual.give(p);
        p.getInventory().clearContent();
        PlayerManual.give(p);
        PlayerManual.give(p);
        int count = 0;
        for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).is(PlayerManual.ITEM.get()))
            count += p.getInventory().getItem(i).getCount();
        h.assertTrue(count == 1, "A full inventory can retry delivery, and repeat logins never duplicate the manual");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void onlyZhenyuanEnablesNetheriteHarvesting(GameTestHelper h) {
        var p = player(h);
        var smithing = new ToolTierSmithingRecipe(ToolTierUpgrades.NETHERITE);
        var arm = CatalogueContent.stack(BestMechArms.DRILL, 1);
        h.assertTrue(ToolTierUpgrades.tier(arm) == ToolTierUpgrades.IRON, "Base collector starts at iron");
        arm = ToolTierUpgrades.upgrade(arm, ToolTierUpgrades.DIAMOND);
        h.assertTrue(!arm.isEmpty() && ToolTierUpgrades.tier(arm) == ToolTierUpgrades.DIAMOND, "Collector reaches diamond");
        h.assertTrue(!smithing.isBaseIngredient(arm) && ToolTierUpgrades.upgrade(arm, ToolTierUpgrades.NETHERITE).isEmpty(), "Collector smithing cap");
        p.getInventory().clearContent();
        p.getInventory().setItem(p.getInventory().selected, arm);
        BestEngineering.cost(31).forEach((k, n) -> p.getInventory().add(CatalogueContent.stack(k, n)));
        h.assertTrue(!BestEngineering.perform(p, 31) && p.getInventory().countItem(Items.NETHERITE_INGOT) == 1, "Collector bench cap");
        var data = CatalogueEquipment.getData(arm);
        data.putInt(ToolTierUpgrades.KEY, ToolTierUpgrades.NETHERITE);
        CatalogueEquipment.setData(arm, data);
        h.assertTrue(ToolTierUpgrades.tier(arm) == ToolTierUpgrades.DIAMOND, "Collector stored tier cap");
        for (String key : java.util.List.of("best_cutter", "sample_pick")) {
            var handTool = ToolTierUpgrades.upgrade(CatalogueContent.stack(key, 1), ToolTierUpgrades.DIAMOND);
            h.assertTrue(smithing.isBaseIngredient(handTool), key + " remains upgradeable");
        }
        h.assertTrue(MechHarvest.tool(h.getLevel(), Blocks.DIRT.defaultBlockState(), ToolTierUpgrades.IRON, ItemStack.EMPTY).is(Items.IRON_SHOVEL)
                && MechHarvest.tool(h.getLevel(), Blocks.OAK_LOG.defaultBlockState(), ToolTierUpgrades.DIAMOND, ItemStack.EMPTY).is(Items.DIAMOND_AXE), "Collector adapts to soil and logs");
        var stone = Blocks.STONE.defaultBlockState();
        h.assertTrue(MechHarvest.tool(h.getLevel(), stone, ToolTierUpgrades.DIAMOND, ItemStack.EMPTY).is(Items.DIAMOND_PICKAXE)
                && MechHarvest.tool(h.getLevel(), stone, ToolTierUpgrades.NETHERITE, ItemStack.EMPTY).is(Items.NETHERITE_PICKAXE), "Mining respects effective tier");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void freshPlayerCanManufactureWithoutResearch(GameTestHelper h) {
        var p = player(h);
        h.assertTrue(BestEngineering.researchLevel(p) == 3 && BestEngineering.hasMechOperation(p)
                && Lingchuan.knowledge(p) == 65535 && Haijia.knows(p, "orbit")
                && BestMechAssembly.knows(p, "confluence"), "All manufacturing branches are open for fresh players");
        for (int action : new int[]{2, 21, 18}) {
            BestEngineering.cost(action).forEach((key, count) -> p.getInventory().add(CatalogueContent.stack(key, count)));
            h.assertTrue(BestEngineering.perform(p, action), "Guide recipe can be assembled: " + action);
        }
        for (String key : new String[]{"best_industrial_mech", "best_mech_drill_arm", "best_mech"})
            h.assertTrue(p.getInventory().countItem(CatalogueContent.item(key)) == 1, "Guide keeps product: " + key);
        h.assertTrue(IndustrialMech.acceptsUpgrade(CatalogueContent.stack(BestMechArms.DRILL, 1)), "Collector fits Rill");
        h.assertTrue(!Progression.learn(p, "best:basic") && p.experienceLevel == 0,
                "Legacy research cannot charge XP or grant research rewards");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void personalSettingsAreIndependentAndSurviveClone(GameTestHelper h) {
        var p = player(h); var other = player(h); var replacement = player(h);
        h.assertTrue(PlayerManual.allows(p, PlayerManual.ESPER) && PlayerManual.allows(p, PlayerManual.BLACK_DOG),
                "Both settings retain enabled defaults");
        var menu = new ProgressionMenu(9, p.getInventory());
        p.containerMenu = menu;
        h.assertTrue(!menu.clickMenuButton(other, PlayerManual.ESPER), "Another player cannot change this menu owner's settings");
        h.assertTrue(!menu.clickMenuButton(p, 999), "Unknown setting packets are rejected");
        h.assertTrue(menu.clickMenuButton(p, PlayerManual.ESPER), "The owner can toggle esper terrain changes");
        h.assertTrue(!PlayerManual.allows(p, PlayerManual.ESPER) && PlayerManual.allows(p, PlayerManual.BLACK_DOG)
                && PlayerManual.allows(other, PlayerManual.ESPER), "The toggle affects only its player and ability family");
        PlayerManual.clonePlayer(new PlayerEvent.Clone(replacement, p, true));
        h.assertTrue(!PlayerManual.allows(replacement, PlayerManual.ESPER), "Death clone retains the setting");
        PlayerManual.toggle(replacement, PlayerManual.ESPER);
        h.assertTrue(!PlayerManual.allows(p, PlayerManual.ESPER), "Clone data is copied independently");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void disabledBlackDogCannonLeavesTerrainAndEnergyIntact(GameTestHelper h) {
        var p = player(h);
        BlockPos stone = h.absolutePos(new BlockPos(2, 2, 2));
        h.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        var watch = new ItemStack(BlackDogArmor.ARMED_WATCH.get());
        BlackDogArmor.setCharge(watch, 10000);
        int charge = BlackDogArmor.charge(watch);
        PlayerManual.toggle(p, PlayerManual.BLACK_DOG);
        Vec3 from = Vec3.atCenterOf(stone).add(0, 0, -2);
        BlackDogWeapons.mine(p, watch, from, new Vec3(0, 0, 1));
        h.assertTrue(h.getLevel().getBlockState(stone).is(Blocks.STONE) && BlackDogArmor.charge(watch) == charge,
                "Disabled mining does not remove blocks or spend block excavation energy");
        h.succeed();
    }
}
