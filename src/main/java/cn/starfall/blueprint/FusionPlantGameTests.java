package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import static cn.starfall.blueprint.FusionPlant.Part.*;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class FusionPlantGameTests {
    @GameTest(template="combat_arena")
    public static void fixedSeedSite(GameTestHelper h){
        var level=h.getLevel(); var access=level.registryAccess(); long seed=20261202L;
        var gen=access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL).createWorldDimensions().overworld();
        var random=net.minecraft.world.level.levelgen.RandomState.create(access.registryOrThrow(net.minecraft.core.registries.Registries.NOISE_SETTINGS).getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD),access.lookupOrThrow(net.minecraft.core.registries.Registries.NOISE),seed);
        var site=(FusionTestSite)access.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).get(StarfallBlueprint.id("fusion_test_site"));
        var set=access.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET).get(StarfallBlueprint.id("fusion_test_site"));
        var placement=(net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement)set.placement();
        for(int i=0;i<1024;i++){
            var chunk=placement.getPotentialStructureChunk(seed,(i%32-16)*placement.spacing(),(i/32-16)*placement.spacing());
            var ctx=new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(access,gen,gen.getBiomeSource(),random,level.getStructureManager(),seed,chunk,level,site.biomes()::contains);
            var chosen=site.findValidGenerationPoint(ctx);if(chosen.isEmpty())continue;
            var box=chosen.get().getPiecesBuilder().build().calculateBoundingBox();
            h.assertTrue(box.getXSpan()==107 && box.getZSpan()==81 && box.minX()+40==chunk.getMiddleBlockX(),"Full annex bounds and independent landing anchor");
            com.mojang.logging.LogUtils.getLogger().info("Fusion site seed {}, landing {}, {}, {}",seed,box.minX()+40,box.minY()+7,box.getCenter().getZ());
            h.succeed();return;
        }
        h.fail("No valid natural trial site on fixed overworld seed");
    }
    @GameTest(template="combat_arena")
    public static void salvageAndCore(GameTestHelper h){
        var counts=new EnumMap<FusionPlant.Part,Integer>(FusionPlant.Part.class);
        for(int y=1;y<=5;y++)for(int z=-12;z<=12;z++)for(int x=-12;x<=12;x++){
            var block=FusionRuin.block(x,y,z);
            FusionPlant.blocks.forEach((part,holder)->{if(holder.get()==block)counts.merge(part,1,Integer::sum);});
        }
        h.assertTrue(counts.equals(Map.of(CASING,96,COIL,32,WINDOW,16,PORT,1,CONTROL,1)),"Exact recoverable material budget");
        var needed=new EnumMap<FusionPlant.Part,Integer>(FusionPlant.Part.class);
        FusionPlant.layout.values().forEach(part->{if(part!=AIR)needed.merge(part,1,Integer::sum);});
        h.assertTrue(needed.equals(Map.of(CASING,126,COIL,48,WINDOW,24,PORT,2,CONTROL,1,CORE,1)),"Assembly bill");
        var level=h.getLevel();var pad=h.absolutePos(new BlockPos(4,2,4));var boss=FusionEncounter.get(level).start(level,pad);
        boss.hurt(level.damageSources().genericKill(),10000);
        var reward=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,boss.getBoundingBox().inflate(1),d->d.getItem().is(FurnaceWarden.CORE.get())).getFirst().getItem();
        h.assertTrue(reward.getCount()==1 && reward.getItem() instanceof net.minecraft.world.item.BlockItem item && item.getBlock()==FusionPlant.block(CORE),"Boss awards placeable core");
        var pos=pad.above();var core=FusionPlant.block(CORE).defaultBlockState();level.setBlockAndUpdate(pos,core);
        var drops=Block.getDrops(core,level,pos,null,null,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
        h.assertTrue(drops.size()==1 && drops.getFirst().is(reward.getItem()) && drops.getFirst().getCount()==1,"One core recovered");h.succeed();
    }
    @GameTest(template="combat_arena")
    public static void assemblyAndPower(GameTestHelper h){
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(6,4,6));
        for(var front:Direction.Plane.HORIZONTAL){
            var control=center.relative(front,4);
            for(var entry:FusionPlant.layout.entrySet()){
                var block=FusionPlant.block(entry.getValue()).defaultBlockState();
                if(entry.getValue()==CONTROL)block=block.setValue(BlockStateProperties.HORIZONTAL_FACING,front);
                level.setBlockAndUpdate(FusionPlant.world(control,front,entry.getKey()),block);
            }
            var be=(FusionController)level.getBlockEntity(control);be.interact(false);
            for(int i=0;i<61;i++)be.tick();
            var fuel=level.getCapability(Capabilities.ItemHandler.BLOCK,control,front);
            var water=level.getCapability(Capabilities.FluidHandler.BLOCK,control,front);
            h.assertTrue(be.getEnergyStored()==0 && !fuel.insertItem(0,new ItemStack(Items.DIRT),false).isEmpty(),"No free fusion or dirt fuel");
            h.assertTrue(water.fill(new FluidStack(Fluids.LAVA,500),FluidAction.EXECUTE)==0,"Only water cools the core");
            water.fill(new FluidStack(Fluids.WATER,64),FluidAction.EXECUTE);be.tick();
            h.assertTrue(be.getEnergyStored()==0 && water.getFluidInTank(0).getAmount()==64,"No water consumed without stone");
            fuel.insertItem(0,new ItemStack(Items.COBBLESTONE,2),false);be.tick();be.tick();
            h.assertTrue(be.getEnergyStored()==FusionController.RATE && water.getFluidInTank(0).isEmpty() && fuel.getStackInSlot(0).getCount()==1,"Dry core pauses with one prepaid stone");
            water.fill(new FluidStack(Fluids.WATER,1280),FluidAction.EXECUTE);
            var a=center.relative(front.getClockWise(),4);var b=center.relative(front.getCounterClockWise(),4);
            var left=level.getCapability(Capabilities.EnergyStorage.BLOCK,a,null);var right=level.getCapability(Capabilities.EnergyStorage.BLOCK,b,null);
            h.assertTrue(left!=null && right!=null && left.extractEnergy(Integer.MAX_VALUE,true)==FusionController.RATE,"Full output available after ignition");
            if(front==Direction.NORTH){
                var cable=a.east();var battery=cable.east();
                level.setBlockAndUpdate(cable,CatalogueContent.BLOCKS.get("cable").get().defaultBlockState());
                level.setBlockAndUpdate(battery,CatalogueContent.BLOCKS.get("s02").get().defaultBlockState());
                IndustryNetworks.tick((IndustryBlockEntity)level.getBlockEntity(cable));
                var receiver=(IndustryBlockEntity)level.getBlockEntity(battery);
                int wired=(int)receiver.getPower();
                int transferred=FusionController.RATE-left.extractEnergy(Integer.MAX_VALUE,true);
                h.assertTrue(wired>0 && transferred<=2048 && wired==transferred*90/100,"Real cable powers a battery within its own bandwidth");
                level.removeBlock(cable,false);level.removeBlock(battery,false);
            }
            // Do not reuse the low-voltage cable position: grids run once per world tick.
            if(front==Direction.EAST){
                var line=a.south();var root=line.south();
                var array=GridGameTests.station(h,root,"grid_array");
                level.setBlockAndUpdate(line,CatalogueContent.BLOCKS.get("super_bus").get().defaultBlockState());
                IndustryNetworks.tick((IndustryBlockEntity)level.getBlockEntity(line));
                h.assertTrue(array.energy.getEnergyStored()==FusionController.RATE,"One superconducting bus carries full fusion output: "+array.energy.getEnergyStored());
                level.removeBlock(line,false);level.removeBlock(root,false);
            }
            int available=left.extractEnergy(Integer.MAX_VALUE,true);
            int sent=left.extractEnergy(40,false)+right.extractEnergy(Integer.MAX_VALUE,false);
            h.assertTrue(sent==available && left.extractEnergy(1,false)==0,"Both ports share one tick allowance");
            var nbt=be.saveWithFullMetadata(level.registryAccess());level.removeBlock(control,false);
            var state=FusionPlant.block(CONTROL).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,front);level.setBlockAndUpdate(control,state);
            var restored=(FusionController)level.getBlockEntity(control);restored.loadWithComponents(nbt,level.registryAccess());restored.tick();
            h.assertTrue(restored.canExtract(),"Reconstructed controller validates saved running state");
            h.assertTrue(restored.water.getFluidAmount()==1216 && restored.fuel.getStackInSlot(0).getCount()==1,"Inputs and partial stone survive reload");
            for(int i=0;i<18;i++)restored.tick();
            h.assertTrue(restored.fuel.getStackInSlot(0).getCount()==1,"One stone covers exactly 20 full ticks");
            restored.tick();h.assertTrue(restored.fuel.getStackInSlot(0).isEmpty(),"Next tick consumes second stone");
            restored.water.fill(new FluidStack(Fluids.WATER,4000),FluidAction.EXECUTE);
            restored.fuel.insertItem(0,new ItemStack(Items.STONE,4),false);
            for(int i=0;i<44;i++)restored.tick();
            int remaining=restored.water.getFluidAmount();
            restored.tick();
            h.assertTrue(restored.getEnergyStored()==FusionController.CAPACITY && remaining==4000-44*64
                && restored.water.getFluidAmount()==remaining,"Full buffer consumes no additional coolant");
            var partial=restored.saveWithoutMetadata(level.registryAccess());
            partial.putInt("Buffer",FusionController.CAPACITY-1);
            restored.loadWithComponents(partial,level.registryAccess());restored.tick();
            h.assertTrue(restored.water.getFluidAmount()==remaining-1 && restored.getEnergyStored()==FusionController.CAPACITY,"One XH only reserves one mB");
            partial=restored.saveWithoutMetadata(level.registryAccess());partial.putInt("Buffer",FusionController.CAPACITY-1);
            restored.loadWithComponents(partial,level.registryAccess());restored.tick();
            h.assertTrue(restored.water.getFluidAmount()==remaining-1 && restored.getEnergyStored()==FusionController.CAPACITY,"Partial coolant credit survives reload");
            level.setBlockAndUpdate(center.above(),Blocks.STONE.defaultBlockState());restored.tick();
            h.assertTrue(!restored.canExtract(),"Obstructed chamber trips reactor");
            level.setBlockAndUpdate(center.above(),Blocks.AIR.defaultBlockState());restored.interact(false);level.removeBlock(center,false);restored.tick();
            h.assertTrue(level.getCapability(Capabilities.EnergyStorage.BLOCK,a,null)==null,"Core loss aborts ignition");level.removeBlock(control,false);
        }
        h.succeed();
    }
    @GameTest(template="combat_arena")
    public static void heavyFusionFuelCellBoostsReactorAndSurvivesReload(GameTestHelper h){
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(6,4,6));var front=Direction.EAST;
        var control=center.relative(front,4);
        for(var entry:FusionPlant.layout.entrySet()){
            var block=FusionPlant.block(entry.getValue()).defaultBlockState();
            if(entry.getValue()==CONTROL)block=block.setValue(BlockStateProperties.HORIZONTAL_FACING,front);
            level.setBlockAndUpdate(FusionPlant.world(control,front,entry.getKey()),block);
        }
        var be=(FusionController)level.getBlockEntity(control);be.interact(false);
        for(int i=0;i<61;i++)be.tick();
        var fuel=level.getCapability(Capabilities.ItemHandler.BLOCK,control,front);
        var water=level.getCapability(Capabilities.FluidHandler.BLOCK,control,front);
        h.assertTrue(fuel.insertItem(0,CatalogueContent.stack(BestMechPowerSystems.FUEL,2),false).isEmpty(),"Console accepts heavy fusion fuel cells");
        water.fill(new FluidStack(Fluids.WATER,64),FluidAction.EXECUTE);
        be.tick();
        h.assertTrue(be.getEnergyStored()==FusionController.BOOST_RATE && water.getFluidInTank(0).isEmpty()
                && fuel.getStackInSlot(0).getCount()==1,"One fuel cell outputs double rate (2,097,152 XH/t) on 64 mB water");
        var a=center.relative(front.getClockWise(),4);
        var line=a.south();var root=line.south();
        var array=GridGameTests.station(h,root,"grid_array");
        level.setBlockAndUpdate(line,CatalogueContent.BLOCKS.get("super_bus").get().defaultBlockState());
        IndustryNetworks.tick((IndustryBlockEntity)level.getBlockEntity(line));
        h.assertTrue(array.energy.getEnergyStored()==FusionController.BOOST_RATE,"Superconducting bus carries full 2,097,152 XH/t boosted fusion output");
        level.removeBlock(line,false);level.removeBlock(root,false);
        var nbt=be.saveWithFullMetadata(level.registryAccess());
        long savedCredit=nbt.getLong("FuelCellCredit");
        h.assertTrue(savedCredit==FusionController.PER_FUEL_CELL-FusionController.BOOST_RATE,"Long fuel cell credit avoids 32-bit overflow");
        level.removeBlock(control,false);
        level.setBlockAndUpdate(control,FusionPlant.block(CONTROL).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,front));
        var restored=(FusionController)level.getBlockEntity(control);
        restored.loadWithComponents(nbt,level.registryAccess());
        restored.water.fill(new FluidStack(Fluids.WATER,64*25),FluidAction.EXECUTE);
        for(int i=0;i<25;i++)restored.tick();
        h.assertTrue(restored.fuel.getStackInSlot(0).getCount()==1 && restored.getEnergyStored()==25*FusionController.BOOST_RATE,
                "Single fuel cell runs far past 25 ticks at double rate without consuming the second cell");
        level.removeBlock(control,false);
        h.succeed();
    }
}
