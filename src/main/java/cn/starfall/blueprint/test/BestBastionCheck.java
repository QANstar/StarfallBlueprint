package cn.starfall.blueprint.test;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;
@GameTestHolder("starfall_blueprint_check_bastion")
@PrefixGameTestTemplate(false)
public final class BestBastionCheck {
    @GameTest(template="combat_arena")
    public static void checkBastion(GameTestHelper h) throws Exception { BestChassisChecks.run(h,"best_universal_mech"); }
}
