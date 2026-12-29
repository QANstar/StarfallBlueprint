package cn.starfall.blueprint.test;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;
@GameTestHolder("starfall_blueprint_check_emplacement")
@PrefixGameTestTemplate(false)
public final class BestEmplacementCheck {
    @GameTest(template="combat_arena")
    public static void checkEmplacement(GameTestHelper h) throws Exception { BestChassisChecks.run(h,"best_combat_mech"); }
}
