package cn.starfall.blueprint.test;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;
@GameTestHolder("starfall_blueprint_check_anchor")
@PrefixGameTestTemplate(false)
public final class BestAnchorCheck {
    @GameTest(template="combat_arena")
    public static void checkAnchor(GameTestHelper h) throws Exception { BestChassisChecks.run(h,"best_mech"); }
}
