package cn.starfall.blueprint;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class FluidWorksGameTests {
    private static IndustryBlockEntity put(GameTestHelper h,BlockPos p,String key){
        var state=CatalogueContent.BLOCKS.get(key).get().defaultBlockState().setValue(IndustryBlock.FACING,Direction.NORTH);
        if(FluidWorks.large(key))for(int i=0;i<8;i++)h.getLevel().setBlockAndUpdate(p.offset(LargeMachineBlock.offset(Direction.NORTH,i)),state.setValue(LargeMachineBlock.PART,i));
        else h.getLevel().setBlockAndUpdate(p,state);
        return (IndustryBlockEntity)h.getLevel().getBlockEntity(p);
    }
    static FluidStack water(int mb){return new FluidStack(CatalogueFluids.fluid("water"),mb);}
    @GameTest(template="combat_arena")
    public static void pipeRates(GameTestHelper h){
        var p=h.absolutePos(new BlockPos(2,2,2));int i=0;
        for(String k:new String[]{"pipe","industrial_pipe","pressure_pipe","phase_pipe"}){
            var a=put(h,p,"small_tank");a.fluidPort().fill(water(64000),EXECUTE);
            var pipe=put(h,p.east(),k);put(h,p.east(2),"phase_pipe");var b=put(h,p.east(3),"industrial_tank");
            IndustryNetworks.tick(pipe);IndustryNetworks.tick(pipe);
            int n=new int[]{100,1000,8000,32000}[i++];
            h.assertTrue(b.tanks[0].getFluidAmount()==n&&a.tanks[0].getFluidAmount()==64000-n,"shared rate "+k+" got "+b.tanks[0].getFluidAmount());
            p=p.south(2);
        }h.succeed();
    }
    @GameTest(template="combat_arena")
    public static void tankCapacity(GameTestHelper h){
        var p=h.absolutePos(new BlockPos(3,2,3));var t=put(h,p,"bulk_tank");
        var port=h.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,p.above(),Direction.UP);
        h.assertTrue(port!=null&&port.fill(water(20000000),EXECUTE)==16384000,"shell capacity");
        t.fluidPort().drain(1000,EXECUTE);
        h.assertTrue(port.fill(new FluidStack(CatalogueFluids.fluid("bio"),1),EXECUTE)==0,"reject mixing");
        t.stopped=true;h.assertTrue(port.drain(1,EXECUTE).isEmpty()&&t.processData.get(9)==16383000,"locked");h.succeed();
    }
    @GameTest(template="combat_arena")
    public static void reactorBatch(GameTestHelper h){
        h.assertTrue(CatalogueContent.recipe("BIO-R02").get("station").getAsString().equals("g05"),"original generator recipe retained");
        var r=put(h,h.absolutePos(new BlockPos(3,2,3)),"bio_reactor");
        r.fluidPort().fill(water(48000),EXECUTE);r.setItem(0,new ItemStack(Items.OAK_LOG,32));
        for(int i=0;i<250;i++){r.setPower(12800);IndustryProcessing.tick(r);}
        h.assertTrue(r.tanks[1].getFluidAmount()==32000&&r.tanks[2].getFluidAmount()==16000&&r.tanks[0].isEmpty()&&r.getItem(0).isEmpty(),"recycled batches: "+r.status+" "+r.progressTicks+" "+r.tanks[1].getFluidAmount());h.succeed();
    }
    @GameTest(template="combat_arena")
    public static void pumpOverflow(GameTestHelper h){
        var p=h.absolutePos(new BlockPos(3,2,3));var r=put(h,p,"industrial_pump");
        h.getLevel().setBlockAndUpdate(p.below(),Blocks.WATER.defaultBlockState());r.setPower(3000);
        r.tanks[0].fill(water(63000),EXECUTE);IndustryEnergy.tick(r);IndustryEnergy.tick(r);
        h.assertTrue(r.tanks[0].getFluidAmount()==64000&&r.getPower()==2000,"full pump stops");h.succeed();
    }
    @GameTest(template="combat_arena")
    public static void filterSurvivesReload(GameTestHelper h){
        var p=h.absolutePos(new BlockPos(3,2,3));var r=put(h,p,"bio_processor");
        r.tanks[1].fill(new FluidStack(CatalogueFluids.fluid("bio"),1000),EXECUTE);
        r.tanks[2].fill(new FluidStack(CatalogueFluids.fluid("returnwater"),1000),EXECUTE);
        var line=put(h,p.east(),"industrial_pipe");var tank=put(h,p.east(2),"small_tank");
        var registry=h.getLevel().registryAccess();line.fluidFilter="returnwater";
        var saved=line.saveWithFullMetadata(registry);line.fluidFilter="";line.loadWithComponents(saved,registry);
        IndustryNetworks.tick(line);
        h.assertTrue(r.tanks[1].getFluidAmount()==1000&&r.tanks[2].isEmpty()&&tank.tanks[0].getFluid().is(CatalogueFluids.fluid("returnwater")),"filter selects second outlet after reload");h.succeed();
    }
    @GameTest(template="combat_arena")
    public static void reactorOverflow(GameTestHelper h){
        var r=put(h,h.absolutePos(new BlockPos(3,2,3)),"bio_reactor");
        r.tanks[1].fill(new FluidStack(CatalogueFluids.fluid("bio"),48001),EXECUTE);
        r.fluidPort().fill(water(32000),EXECUTE);r.setItem(0,new ItemStack(Items.WHEAT,64));r.setPower(12800);
        IndustryProcessing.tick(r);
        h.assertTrue(r.idle()&&r.status==5&&r.tanks[0].getFluidAmount()==32000&&r.getPower()==12800&&r.getItem(0).getCount()==64,"insufficient space must not reserve inputs");
        r.fluidPort().drain(1,EXECUTE);IndustryProcessing.tick(r);
        h.assertTrue(!r.idle()&&r.getItem(0).isEmpty()&&r.tanks[0].isEmpty(),"restart when space available");h.succeed();
    }
    @GameTest(template="combat_arena")
    public static void monitorDispatch(GameTestHelper h){
        var p=h.absolutePos(new BlockPos(3,2,3));var m=put(h,p.north(),"grid_monitor");
        var line=put(h,p,"super_bus");var g=put(h,p.west(),"g05");g.bioLayers=6;g.setPower(256000);
        put(h,p.east(),"hv_line");GridGameTests.station(h,p.east(2),"grid_array");IndustryNetworks.tick(line);
        h.assertTrue(!m.hasEnergyPort()&&m.processData.get(2)==262144&&m.processData.get(11)==256000&&m.reading.stored()==256000&&m.reading.capacity()==1073741824L&&m.reading.mixed()&&m.reading.devices()==2,"monitor dispatch: "+m.reading);
        h.getLevel().setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
        h.runAfterDelay(3,()->{h.assertTrue(m.processData.get(2)==0,"stale reading");h.succeed();});
    }
}
