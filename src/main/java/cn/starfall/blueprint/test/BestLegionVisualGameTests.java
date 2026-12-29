package cn.starfall.blueprint.test;

import cn.starfall.blueprint.BestLegion;
import cn.starfall.blueprint.BestLegion.Kind;
import cn.starfall.blueprint.StarfallBlueprint;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("starfall_blueprint_legion")
@PrefixGameTestTemplate(false)
public final class BestLegionVisualGameTests {
    @GameTest(template = "combat_arena", timeoutTicks = 40)
    public static void allTenLegionUnitsSpawnWithExpectedStatsAndEggs(GameTestHelper helper) {
        helper.assertTrue(Kind.values().length == 10, "Expected 10 new Best legion units");
        helper.assertTrue(BestLegion.EGGS.size() == 10, "Expected 10 legion summon eggs");

        var level = helper.getLevel();
        var origin = helper.absoluteVec(new Vec3(4.5, 2.0, 4.5));
        for (Kind kind : Kind.values()) {
            var egg = BestLegion.EGG_MAP.get(kind).get();
            helper.assertTrue(egg.getColor(0) == 0xFFFFFF && egg.getColor(1) == 0xFFFFFF,
                    "Summon egg tint must stay neutral white for custom icon: " + kind.id);

            BestLegion mob = BestLegion.ENTITIES.get(kind).get().create(level);
            helper.assertTrue(mob != null, "Failed to create legion entity: " + kind.id);
            mob.setPos(origin.x, origin.y, origin.z);
            helper.assertTrue(level.addFreshEntity(mob), "Failed to spawn legion entity: " + kind.id);
            helper.assertTrue(mob.kind() == kind, "Kind mismatch for " + kind.id);
            helper.assertTrue(Math.abs(mob.getMaxHealth() - kind.maxHealth) < 0.01f,
                    "Unexpected HP for " + kind.id + ": " + mob.getMaxHealth());
            helper.assertTrue(Math.abs(mob.getAttributeValue(Attributes.ARMOR) - kind.armor) < 0.01,
                    "Unexpected armor for " + kind.id);
            helper.assertTrue(mob.isNoGravity() == kind.flying, "Gravity flag mismatch for " + kind.id);
            mob.tick();
            mob.discard();
        }
        helper.succeed();
    }
}
