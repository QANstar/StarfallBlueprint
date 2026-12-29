package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class BestEfficiencyGameTests {
    @GameTest(template="combat_arena")
    public static void efficiencyRackBillingAndReload(GameTestHelper h) {
        for (int count=0; count<=4; count++) {
            var mech=BestMechs.COMBAT_TYPE.get().create(h.getLevel());
            if (count>0) mech.rack().setItem(BestMechEntity.RACK_EFFICIENCY,
                    CatalogueContent.stack(BestMechModules.EFFICIENCY,count));
            mech.cargo().setItem(0,CatalogueContent.stack("steel",7));
            int cost=8000-480*count;
            var state=mech.stateTag();
            state.putInt("Energy",cost-1);

            var copy=BestMechs.COMBAT_TYPE.get().create(h.getLevel());
            copy.loadState(state);
            h.assertTrue(copy.efficiencyCount()==count && copy.cargo().getItem(0).getCount()==7 && !copy.ready(10000),"Reload and insufficient energy: "+count);
            h.assertTrue(copy.actionEnergy(1)==1 && copy.actionEnergy(0)==0
                    && copy.actionEnergy(400)==320-(320*count*6/100),"Rounded movement charge: "+count);
            h.assertTrue(copy.energyPort().receiveEnergy(1,false)==1 && copy.ready(10000),"Exact admission: "+count);
            h.assertTrue(copy.consumeSupportEnergy(10000),"Support debit accepted");
            h.assertTrue(copy.energy()==0 && !copy.ready(1),"Exactly one debit: "+count);
        }
        h.succeed();
    }
}
