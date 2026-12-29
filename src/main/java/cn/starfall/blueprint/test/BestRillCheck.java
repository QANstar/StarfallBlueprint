package cn.starfall.blueprint.test;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;
@GameTestHolder("starfall_blueprint_check_rill")
@PrefixGameTestTemplate(false)
public final class BestRillCheck {
    @GameTest(template="combat_arena")
    public static void checkRill(GameTestHelper h) throws Exception { BestChassisChecks.run(h,"best_industrial_mech"); }
}
