package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_mech_combat")
@PrefixGameTestTemplate(false)
public final class MechBeamGameTests {
    @GameTest(template="combat_arena",batch="beam_cover")
    public static void repairThroughCoverAndPayment(GameTestHelper h) {
        var p=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var source=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
        var ally=BestMechs.COMBAT_TYPE.get().create(h.getLevel());
        var pos=h.absolutePos(new BlockPos(4,1,2));
        var state=new CompoundTag();state.putInt("Energy",40000000);source.loadState(state);
        source.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        ally.moveTo(source.getX(),source.getY(),source.getZ()+7,0,0);
        h.getLevel().addFreshEntity(source);h.getLevel().addFreshEntity(ally);ally.setHealth(5);
        p.startRiding(source,true);p.moveTo(source.position());p.setXRot(0);p.setYRot(0);source.selectGear(p,1,19);
        source.cargo().setItem(0,CatalogueContent.stack("steel",2));
        for(int y=1;y<=5;y++) h.setBlock(new BlockPos(4,y,5),Blocks.STONE);
        h.assertTrue(BestMechSupport.inspectRepairTarget(source,p)==null,"inspection respects walls");
        h.assertTrue(!BestMechSupport.sustainRepairBeam(source,p,false) && source.energy()==40000000,"wall blocks beam and payment");
        for(int y=1;y<=5;y++) h.setBlock(new BlockPos(4,y,5),Blocks.AIR);
        ally.setHealth(ally.getMaxHealth());
        var full=ally.stateTag();full.putInt("Energy",ally.capacity());ally.loadState(full);
        h.assertTrue(!BestMechSupport.needsService(ally) && BestMechSupport.inspectRepairTarget(source,p)==ally,
                "healthy ally visible without firing");
        h.assertTrue(!BestMechSupport.sustainRepairBeam(source,p,false) && source.energy()==40000000
                && !source.repairBeaming(),"inspection does not activate beam or pay");
        full.putInt("Energy",0);ally.loadState(full);ally.setHealth(5);
        for(int i=1;i<=6;i++) {
            source.tickCount=i*4;
            h.assertTrue(BestMechSupport.sustainRepairBeam(source,p,false) && source.repairTarget()==ally.getId(),"visible damaged ally");
            h.assertTrue(source.cargo().getItem(0).getCount()==(i<6?2:1) && source.energy()==40000000-i*21200 && ally.energy()==i*20000,"steel and FE pulse "+i);
            if(i==3) { source.loadState(source.stateTag()); source.selectGear(p,1,19); }
        }
        p.stopRiding();source.discard();ally.discard();h.succeed();
    }
}
