package cn.starfall.gala;

import cn.starfall.blueprint.*;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class StageGameTests {
    private static IndustryBlockEntity machine(GameTestHelper h,BlockPos pos,String key){
        h.getLevel().setBlockAndUpdate(pos,CatalogueContent.BLOCKS.get(key).get().defaultBlockState());
        return (IndustryBlockEntity)h.getLevel().getBlockEntity(pos);
    }

    @GameTest(template="combat_arena")
    public static void stageCueTiming(GameTestHelper h){
        var t=new StageTimer();
        t.preset=1;t.start(1000,0);
        t.pause(2000,1000);t.start(3000,2000);
        h.assertTrue(t.display(6800,5800).equals("1") && !t.advance(6800,5800,100),"200 ms still displays one");
        h.assertTrue(t.advance(7000,6000,101) && t.advance(7150,6150,104) && !t.advance(7200,6200,105),"Four tick pulse");
        t.start(7000,6200);
        h.assertTrue(t.state==StageTimer.State.DONE && !t.advance(0,6300,106),"No repeat after wall-clock rollback");
        t.reset();t.absolute=true;t.preset=2;t.hold=1;
        long start=GalaClock.PREMIERE;
        t.start(start-3000,0);
        var nbt=new net.minecraft.nbt.CompoundTag();t.save(nbt);
        var restored=new StageTimer();restored.load(nbt);restored.restore(start+51_000,100);
        h.assertTrue(restored.state==StageTimer.State.MISSED && !restored.advance(start+51_000,100,1),"No stale cue after unload");
        h.assertTrue(t.advance(start+50_000,53_000,1) && t.advance(start+59_999,62_999,2)
                && !t.advance(start+60_000,63_000,3),"Ten real seconds of blackout");
        h.assertTrue(StageClock.TIME.format(java.time.Instant.ofEpochMilli(start+60_000)).equals("00:00:00"),"Beijing midnight");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void stageTimerSwitch(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,3,6));
        level.setBlockAndUpdate(pos,GalaMod.STAGE_TIMER.get().defaultBlockState());
        var panel=(StageClock.Panel)level.getBlockEntity(pos);
        var sw=machine(h,pos.east(),"power_switch");
        var source=machine(h,pos.east().north(),"g05");source.bioLayers=6;source.setPower(1000);
        var lamp=pos.east().south();
        level.setBlockAndUpdate(lamp.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(lamp,GalaMod.STRIP.get().defaultBlockState());
        level.setBlockAndUpdate(pos.south(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(3,()->{
            h.assertTrue(panel.program.state==StageTimer.State.RUNNING && level.getBlockState(lamp).getValue(StageStrip.LIT),"Rear trigger starts countdown");
            panel.program.deadline=System.nanoTime()/1_000_000-1;
        });
        h.runAfterDelay(6,()->{
            h.assertTrue(level.getSignal(pos,Direction.WEST)==15 && level.getSignal(pos,Direction.NORTH)==0
                    && sw.redstoneStopped() && !level.getBlockState(lamp).getValue(StageStrip.LIT),"Side pulse cuts lamp");
        });
        h.runAfterDelay(11,()->{
            h.assertTrue(panel.program.state==StageTimer.State.DONE && !sw.redstoneStopped()
                    && level.getBlockState(lamp).getValue(StageStrip.LIT),"Steady rear signal cannot retrigger");
            h.succeed();
        });
    }

    @GameTest(template="combat_arena")
    public static void stageStripCircuit(GameTestHelper h){
        var level=h.getLevel();
        var start=h.absolutePos(new BlockPos(6,3,5));
        var corner=start.east();
        var end=corner.south();
        var sw=start.west();
        var source=machine(h,sw.west(),"g05");
        source.bioLayers=6;
        source.setPower(1000);
        level.setBlockAndUpdate(sw,CatalogueContent.BLOCKS.get("power_switch").get().defaultBlockState()
                .setValue(IndustryBlock.FACING,Direction.EAST));
        var strip=GalaMod.STRIP.get();
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        for(BlockPos p:java.util.List.of(start,corner,end)) {
            level.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());
            var hit=new BlockHitResult(Vec3.atCenterOf(p.below()),Direction.UP,p.below(),false);
            var placement=new net.minecraft.world.item.context.BlockPlaceContext(player,hand,new ItemStack(strip),hit);
            level.setBlockAndUpdate(p,strip.getStateForPlacement(placement));
        }
        var state=level.getBlockState(corner);
        h.assertTrue(state.getValue(StageStrip.LINKS[3]) && state.getValue(StageStrip.LINKS[2]),"West to south bend");
        var dye=new ItemStack(net.minecraft.world.item.Items.CYAN_DYE,2);
        var hit=new BlockHitResult(Vec3.atCenterOf(corner),Direction.UP,corner,false);
        strip.useItemOn(dye,state,level,corner,player,hand,hit);
        strip.useItemOn(dye,level.getBlockState(corner),level,corner,player,hand,hit);
        h.assertTrue(dye.getCount()==1 && level.getBlockState(corner).getValue(StageStrip.COLOR)==net.minecraft.world.item.DyeColor.CYAN,"Recolor only on change");
        var port=level.getCapability(Capabilities.EnergyStorage.BLOCK,start,Direction.WEST);
        h.assertTrue(port!=null && port.receiveEnergy(20,true)==3 && port.receiveEnergy(20,true)==3,"Simulation does not charge");
        IndustryNetworks.tick((IndustryBlockEntity)level.getBlockEntity(sw));
        StageStrip.settle(level);
        h.assertTrue(source.getPower()==997 && level.getBlockState(end).getValue(StageStrip.LIT),"One XH per segment through switch");
        var other=level.getCapability(Capabilities.EnergyStorage.BLOCK,end,Direction.UP);
        h.assertTrue(other.receiveEnergy(5,false)==0 && other.extractEnergy(5,false)==0,"No double billing or backfeed");
        level.setBlockAndUpdate(sw.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(3,()->{
            h.assertTrue(!level.getBlockState(start).getValue(StageStrip.LIT) && !level.getBlockState(end).getValue(StageStrip.LIT),"Signal blacks out strip");
            level.removeBlock(sw.north(),false);
        });
        h.runAfterDelay(6,()->{
            h.assertTrue(level.getBlockState(end).getValue(StageStrip.LIT),"Signal release restores strip");
            var drops=Block.getDrops(level.getBlockState(corner),level,corner,level.getBlockEntity(corner));
            h.assertTrue(drops.size()==1 && drops.getFirst().is(strip.asItem()) && drops.getFirst().getCount()==1,"One reusable strip");
            level.removeBlock(corner.below(),false);
        });
        h.runAfterDelay(9,()->{
            h.assertTrue(level.isEmptyBlock(corner) && level.getBlockState(start).getValue(StageStrip.LIT)
                    && !level.getBlockState(end).getValue(StageStrip.LIT),"Support loss separates the circuit");
            h.succeed();
        });
    }

    @GameTest(template="combat_arena")
    public static void stageStripFaces(GameTestHelper h){
        var level=h.getLevel();
        var base=h.absolutePos(new BlockPos(6,5,6));
        level.setBlockAndUpdate(base,Blocks.STONE.defaultBlockState());
        var strip=GalaMod.STRIP.get();
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        for(Direction face:Direction.values()) {
            var hit=new BlockHitResult(Vec3.atCenterOf(base),face,base,false);
            var context=new net.minecraft.world.item.context.BlockPlaceContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(strip),hit);
            var state=strip.getStateForPlacement(context);
            h.assertTrue(state.getValue(StageStrip.FACE)==face && state.canSurvive(level,base.relative(face)),"Mount "+face);
            var edges=java.util.EnumSet.noneOf(Direction.class);
            for(int i=0;i<4;i++) edges.add(StageStrip.edge(face,i));
            h.assertTrue(edges.size()==4 && !edges.contains(face) && !edges.contains(face.getOpposite()),"Planar edges "+face);
        }
        h.succeed();
    }

}
