package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.*;
import net.neoforged.neoforge.gametest.*;

/** One isolated test world, two JVMs. Never register this fixture in normal play. */
@GameTestHolder("starfall_blueprint_b01")
@PrefixGameTestTemplate(false)
public final class BestRestartTest {
    private static final BlockPos PAD = new BlockPos(16392, 100, 16392);
    private static final BlockPos BENCH = PAD.offset(-5, 1, -5);
    private static final String UNIT = "best_weapon_power_unit";

    private static FakePlayer pilot(ServerLevel level, String name) {
        var p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(PAD.getX()+4, PAD.getY()+1, PAD.getZ());
        return p;
    }

    private static void verify(GameTestHelper h, BestMechEntity m) {
        h.assertTrue(m.hullHealth()==592 && m.energy()==m.capacity() && m.efficiencyCount()==4
                && m.actionEnergy(10000)==6080 && m.cargo().countItem(CatalogueContent.item(UNIT))==3
                && m.powerSystems().fusionFuelTicks()==731
                && m.coreKey().equals(BestMechCores.FUSION), "Chassis balances and paid fuel must match");
    }

    @GameTest(template="empty", timeoutTicks=1200)
    public static void handoffAcrossRestart(GameTestHelper h) {
        var level=h.getLevel();
        boolean write="write".equals(System.getProperty("starfall.b01Phase"));
        int x=PAD.getX()>>4, z=PAD.getZ()>>4;
        level.setChunkForced(x,z,true);
        var first=pilot(level,"B01Writer");
        var second=pilot(level,"B01Reader");
        var box=new AABB(PAD).inflate(6,10,6);
        level.getChunkAt(PAD);
        // Block entities are available before the asynchronous entity section load completes.
        // Never repeat the refund or packing side effects while awaiting that load.
        h.startSequence().thenWaitUntil(()->{
            if (write) return;
            var restored=level.getEntitiesOfClass(BestMechEntity.class,box);
            h.assertTrue(!restored.isEmpty(),"Await restored entity section");
            var chassis=restored.getFirst();
            h.assertTrue(chassis.onGround() && chassis.getDeltaMovement().lengthSqr() <= .01,
                    "Await stationary ground contact before packing: "+chassis.position()+" v="+chassis.getDeltaMovement());
        }).thenExecute(()->{
            if (write) {
                h.assertTrue(level.isEmptyBlock(BENCH),"Use a fresh test world");
                for(int i=-3;i<=3;i++)for(int j=-3;j<=3;j++)level.setBlockAndUpdate(PAD.offset(i,0,j),Blocks.STONE.defaultBlockState());
                var block=BestEngineering.WORKBENCH.get();
                level.setBlockAndUpdate(BENCH,block.defaultBlockState());
                block.setPlacedBy(level,BENCH,level.getBlockState(BENCH),first,new ItemStack(BestEngineering.WORKBENCH_ITEM.get()));
                var f=(Fabricator)level.getBlockEntity(BENCH);
                var plan=Fabrication.ALL.get(19);
                h.assertTrue(plan.output().equals(BestMechModules.EFFICIENCY) && f.order(plan),"Order efficiency module");
                plan.cost().forEach((k,n)->h.assertTrue(f.deposit(CatalogueContent.stack(k,n),-1)==n,"Deliver "+k));
                f.port(Direction.DOWN).receiveEnergy(12345,false);
                f.tick();
                h.assertTrue(f.paid()==800 && f.pause(true),"Pause a paid order");
                var m=BestMechs.UNIVERSAL_TYPE.get().create(level);
                var state=m.stateTag();
                state.putString(BestMechCores.STATE,BestMechCores.FUSION);
                state.putInt("Energy",m.capacity());
                state.putFloat("Health",592);
                state.putInt("FusionFuelTicks",731);
                m.loadState(state);
                m.rack().setItem(BestMechEntity.RACK_EFFICIENCY,CatalogueContent.stack(BestMechModules.EFFICIENCY,4));
                m.cargo().setItem(0,CatalogueContent.stack(UNIT,3));
                m.moveTo(PAD.getX()+.5,PAD.getY()+1,PAD.getZ()+.5,0,0);
                h.assertTrue(level.addFreshEntity(m),"Place chassis");verify(h,m);
                level.setChunkForced(x,z,false);
            } else {
                var f=(Fabricator)level.getBlockEntity(BENCH);
                h.assertTrue(f!=null && f.status()==Fabricator.PAUSED && f.plan()==Fabrication.ALL.get(19)
                        && f.paid()==800 && f.power()==11545,"Order, progress and stored power survive restart");
                h.assertTrue(f.cancel() && f.take(second) && !f.take(first),"Refund to a different player exactly once");
                Fabrication.ALL.get(19).cost().forEach((k,n)->h.assertTrue(second.getInventory().countItem(CatalogueContent.item(k))==n,"Refund "+k));
                var mechs=level.getEntitiesOfClass(BestMechEntity.class,box);
                h.assertTrue(mechs.size()==1,"Exactly one chassis restored");
                var m=mechs.getFirst();verify(h,m);
                h.assertTrue(m.qualifiedFor(first),"First pilot can operate the restored chassis");
                h.assertTrue(m.pack(first),"First pilot packs a stationary restored chassis");
                h.assertTrue(!m.pack(second),"A second pilot cannot duplicate the packed chassis");
                second.getInventory().selected=8;
                var stack=first.getInventory().removeItemNoUpdate(0);
                second.setItemInHand(InteractionHand.MAIN_HAND,stack);
                var hit=new BlockHitResult(PAD.getCenter(),Direction.UP,PAD,false);
                h.assertTrue(stack.useOn(new UseOnContext(second,InteractionHand.MAIN_HAND,hit)).consumesAction() && stack.isEmpty(),"Redeploy once");
                var deployed=level.getEntitiesOfClass(BestMechEntity.class,box);
                h.assertTrue(deployed.size()==1,"No duplicate after handoff");verify(h,deployed.getFirst());
                var restored=deployed.getFirst();
                h.assertTrue(restored.repairFromBeam(3,0) && restored.hullHealth()==595,"Beam restores structure");
                h.assertTrue(restored.repairFromMaintenancePlatform() && restored.hullHealth()==600,"Platform restores five HP");
                h.assertTrue(!restored.repairFromMaintenancePlatform() && !restored.repairFromBeam(3,200)
                        && !BestMechSupport.needsService(restored),"Full hull and battery reject further service");
                h.assertTrue(restored.consumeSupportEnergy(10000) && restored.repairFromBeam(0,6080)
                        && restored.energy()==restored.capacity() && restored.hullHealth()==600,"Direct transfer remains exact");
                level.setChunkForced(x,z,false);
                com.mojang.logging.LogUtils.getLogger().info("B01_READ order and chassis handoff complete");
            }
        }).thenWaitUntil(()->{
            if (write) h.assertTrue(!level.hasChunk(x,z) && level.getEntitiesOfClass(BestMechEntity.class,box).isEmpty(),"Await actual chunk eviction");
        }).thenExecute(()->{
            if (write) {
                level.getServer().saveEverything(true,true,true);
                com.mojang.logging.LogUtils.getLogger().info("B01_WRITE unload and flush complete");
            }
        }).thenSucceed();
    }
}
