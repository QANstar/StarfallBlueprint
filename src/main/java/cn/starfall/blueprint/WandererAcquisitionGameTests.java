package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class WandererAcquisitionGameTests {
    @GameTest(template = "combat_arena")
    public static void trialConsumesOnceAndDropsExactlyOneWeapon(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var trial = WandererWeapons.TRIAL.get();
        var stack = trial.getDefaultInstance();
        stack.setCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos floor = h.absolutePos(new BlockPos(4, 1, 4));
        player.setPos(Vec3.atBottomCenterOf(floor.offset(0, 1, -3)));
        h.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false);
        var use = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        h.getLevel().setBlockAndUpdate(floor.above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(trial.useOn(use) == InteractionResult.FAIL && stack.getCount() == 2,
                "An obstructed summon preserves the trial item");
        h.getLevel().setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
        h.assertTrue(trial.useOn(use).consumesAction() && stack.getCount() == 1, "One trial item is consumed on summon");
        var bosses = h.getLevel().getEntitiesOfClass(WhiteDevil.class, player.getBoundingBox().inflate(8));
        h.assertTrue(bosses.size() == 1 && trial.useOn(use) == InteractionResult.FAIL && stack.getCount() == 1,
                "A second local summon is blocked without spending an item");
        var boss = bosses.getFirst();
        boss.hurt(h.getLevel().damageSources().playerAttack(player), 10000);
        var rewards = h.getLevel().getEntitiesOfClass(ItemEntity.class, boss.getBoundingBox().inflate(2));
        h.assertTrue(!boss.isAlive() && rewards.size() == 1 && rewards.getFirst().getItem().getCount() == 1
                && (rewards.getFirst().getItem().is(WandererWeapons.BOW.get())
                || rewards.getFirst().getItem().is(WandererWeapons.DAGGER.get())), "The defeated boss drops exactly one trial weapon");
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void pedestalPaysOnceAndStaysWaterlogged(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var pedestal = WandererWeapons.SWORD_PEDESTAL.get();
        BlockPos pos = h.absolutePos(new BlockPos(4, 2, 4));
        var filled = pedestal.defaultBlockState().setValue(SwordPedestal.WATERLOGGED, true);
        level.setBlockAndUpdate(pos, filled);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        h.assertTrue(pedestal.useWithoutItem(filled, level, pos, player, hit).consumesAction(), "Occupied pedestal grants its sword");
        // A stale second interaction is rejected against the current block state.
        h.assertTrue(pedestal.useWithoutItem(filled, level, pos, player, hit) == InteractionResult.FAIL,
                "A claimed pedestal cannot grant another sword");
        var emptied = level.getBlockState(pos);
        h.assertTrue(!emptied.getValue(SwordPedestal.OCCUPIED) && emptied.getValue(SwordPedestal.WATERLOGGED)
                && player.getInventory().countItem(WandererWeapons.SWORD.get()) == 1, "Exactly one sword is granted and water stays");
        h.succeed();
    }

    @GameTest(template = "combat_arena", timeoutTicks = 200)
    public static void fixedSeedCanGenerateDeepSeaRuin(GameTestHelper h) {
        var level = h.getLevel();
        var registries = level.registryAccess();
        long seed = 20261202L;
        var generator = registries.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL)
                .createWorldDimensions().overworld();
        var noise = RandomState.create(registries.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD),
                registries.lookupOrThrow(Registries.NOISE), seed);
        var key = StarfallBlueprint.id("tidal_sword_ruin");
        var ruin = registries.registryOrThrow(Registries.STRUCTURE).get(key);
        var set = registries.registryOrThrow(Registries.STRUCTURE_SET).get(key);
        var placement = (RandomSpreadStructurePlacement) set.placement();
        for (int i = 0; i < 1024; i++) {
            var chunk = placement.getPotentialStructureChunk(seed, (i % 32 - 16) * 80, (i / 32 - 16) * 80);
            var context = new Structure.GenerationContext(registries, generator, generator.getBiomeSource(), noise,
                    level.getStructureManager(), seed, chunk, level, ruin.biomes()::contains);
            var result = ruin.findValidGenerationPoint(context);
            if (result.isEmpty()) continue;
            var bounds = result.get().getPiecesBuilder().build().calculateBoundingBox();
            h.assertTrue(bounds.getXSpan() == 17 && bounds.getZSpan() == 17 && bounds.maxY() <= generator.getSeaLevel() - 15,
                    "The whole ruin fits well below sea level");
            com.mojang.logging.LogUtils.getLogger().info("Tidal ruin seed {} at {}", seed, bounds.getCenter());
            h.succeed();
            return;
        }
        h.fail("No natural deep-sea ruin on fixed seed");
    }
}
