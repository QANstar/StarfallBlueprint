package cn.starfall.blueprint.test;

import cn.starfall.blueprint.FurnaceWarden;
import cn.starfall.blueprint.FusionTestSite;
import cn.starfall.blueprint.StarfallBlueprint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class FurnaceWardenGameTests {
    @GameTest(template = "combat_arena")
    public static void spawnEggAndSiteResolveOnServer(GameTestHelper helper) {
        var level = helper.getLevel();
        var site = StarfallBlueprint.id("fusion_test_site");
        helper.assertTrue(level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(site) instanceof FusionTestSite,
                "Worldgen data must resolve the fusion test site");
        helper.assertTrue(level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(site) != null,
                "Structure placement must load");
        var egg = FurnaceWarden.EGG.toStack();
        var type = FurnaceWarden.EGG.get().getType(egg);
        helper.assertTrue(type == FurnaceWarden.TYPE.get(), "Spawn egg must resolve the hostile warden");
        helper.setBlock(new BlockPos(2,1,2),net.minecraft.world.level.block.Blocks.STONE);
        var entity = type.spawn(level, helper.absolutePos(new BlockPos(2, 2, 2)), MobSpawnType.SPAWN_EGG);
        helper.assertTrue(entity instanceof FurnaceWarden warden && warden.getBbHeight() == 9 && warden.getMaxHealth() == 900,
                "Warden must spawn with its configured body and attributes");
        var boss = (FurnaceWarden) entity;
        var pad = helper.absolutePos(new BlockPos(2,2,2));
        helper.assertTrue(boss.action()==cn.starfall.blueprint.FurnaceBattle.Move.DROP && boss.getY()>pad.getY()+30,"Egg launches from the sky");
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(boss.action()==cn.starfall.blueprint.FurnaceBattle.Move.LAND && Math.abs(boss.getY()-pad.getY())<.15,
                    "Live egg spawn reaches the chosen block and kneels");
        });
        helper.runAfterDelay(72, () -> {
            helper.assertTrue(boss.action()==cn.starfall.blueprint.FurnaceBattle.Move.READY && !boss.isNoAi() && !boss.isNoGravity(),
                    "Egg spawn completes recovery");
            entity.discard();
            helper.succeed();
        });
    }
}
