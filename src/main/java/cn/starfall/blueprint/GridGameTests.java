package cn.starfall.blueprint;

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
public final class GridGameTests {
    static OrbitalBlockEntity station(GameTestHelper h, BlockPos root, String key) {
        var shape=OrbitalStructure.of(key);
        var state=Haijia.BLOCKS.get(key).get().defaultBlockState();
        for(int i=0;i<shape.parts();i++)
            h.getLevel().setBlockAndUpdate(root.offset(shape.offset(Direction.NORTH,i)),state.setValue(OrbitalBlock.PART,i));
        return (OrbitalBlockEntity)h.getLevel().getBlockEntity(root);
    }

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
        level.setBlockAndUpdate(pos,StarfallBlueprint.STAGE_TIMER.get().defaultBlockState());
        var panel=(StageClock.Panel)level.getBlockEntity(pos);
        var sw=machine(h,pos.east(),"power_switch");
        var source=machine(h,pos.east().north(),"g05");source.bioLayers=6;source.setPower(1000);
        var lamp=pos.east().south();
        level.setBlockAndUpdate(lamp.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(lamp,StarfallBlueprint.STRIP.get().defaultBlockState());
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
        var strip=StarfallBlueprint.STRIP.get();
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
        var strip=StarfallBlueprint.STRIP.get();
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

    @GameTest(template="combat_arena")
    public static void powerSwitchBothDirections(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,2,4));
        for(var direction:new Direction[]{Direction.EAST,Direction.WEST,Direction.NORTH,Direction.SOUTH}){
            var block=CatalogueContent.BLOCKS.get("power_switch").get();
            level.setBlockAndUpdate(pos,block.defaultBlockState().setValue(IndustryBlock.FACING,
                    direction.getAxis()==Direction.Axis.X?Direction.EAST:Direction.NORTH));
            var node=(IndustryBlockEntity)level.getBlockEntity(pos);
            var source=machine(h,pos.relative(direction),"g05");
            source.bioLayers=6;
            source.setPower(256000);
            var target=machine(h,pos.relative(direction.getOpposite()),"press");
            var side=machine(h,pos.relative(direction.getClockWise()),"press");
            target.setPower(50);
            var control=pos.relative(direction.getCounterClockWise());
            level.setBlockAndUpdate(control,Blocks.REDSTONE_BLOCK.defaultBlockState());
            IndustryBlockEntity.tick(level,pos,node.getBlockState(),node);
            h.assertTrue(!node.getBlockState().getValue(IndustryBlock.ACTIVE)
                    && source.getPower()==256000 && target.getPower()==50,"Signal isolates both terminals: "+direction);
            h.assertTrue(!node.hasEnergyPort()&&!node.connectionOpen(Direction.UP)
                    &&!node.connectionOpen(direction.getClockWise()),"No side taps or internal battery");
            level.removeBlock(control,false);
            IndustryBlockEntity.tick(level,pos,node.getBlockState(),node);
            h.assertTrue(node.getBlockState().getValue(IndustryBlock.ACTIVE)
                    &&target.getPower()==2098&&source.getPower()==253952&&side.getPower()==0,
                    "Automatic reconnect conserves power: "+direction);
            pos=pos.south(4);
        }
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void powerSwitchManualAndRecipe(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,2,4));
        var node=machine(h,pos,"power_switch");
        var player=FakePlayerFactory.getMinecraft(level);
        var block=(PowerSwitchBlock)node.getBlockState().getBlock();
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        block.useWithoutItem(node.getBlockState(),level,pos,player,hit);
        var saved=node.saveWithoutMetadata(level.registryAccess());
        var copy=new IndustryBlockEntity(pos,node.getBlockState());
        copy.loadWithComponents(saved,level.registryAccess());
        h.assertTrue(copy.stopped&&node.redstoneStopped(),"Manual disconnect survives a save");
        level.setBlockAndUpdate(pos.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.removeBlock(pos.east(),false);
        h.assertTrue(node.redstoneStopped(),"Removing redstone cannot override manual off");
        block.useWithoutItem(node.getBlockState(),level,pos,player,hit);
        h.assertTrue(!node.redstoneStopped(),"Second use returns to auto");
        var input=CraftingInput.of(2,2,java.util.List.of(CatalogueContent.stack("breaker",1),
                CatalogueContent.stack("cable",1),new ItemStack(net.minecraft.world.item.Items.REDSTONE),
                CatalogueContent.stack("cable",1)));
        var recipe=level.getRecipeManager().byKey(StarfallBlueprint.id("catalogue_ny-e01")).orElseThrow().value();
        var out=CatalogueContent.stack("power_switch",1);
        h.assertTrue(recipe instanceof CatalogueCraftingRecipe craft && craft.matches(input,level)
                && ItemStack.matches(craft.assemble(input,level.registryAccess()),out),"Shapeless switch recipe");
        var drops=Block.getDrops(node.getBlockState(),level,pos,node);
        h.assertTrue(drops.size()==1&&ItemStack.matches(drops.getFirst(),out),"Switch drops one clean item");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void lineTiers(GameTestHelper h){
        var p=h.absolutePos(new BlockPos(3,2,2));
        for(String key:new String[]{"hv_line","busjoint","cable"}){
            var source=machine(h,p,"g05");source.bioLayers=6;source.setPower(256000);
            var line=machine(h,p.east(),key);
            var trunk=machine(h,p.east(2),"super_bus");
            h.getLevel().setBlockAndUpdate(p.east(3),CatalogueContent.BLOCKS.get("power_switch").get()
                    .defaultBlockState().setValue(IndustryBlock.FACING,Direction.EAST));
            var bank=station(h,p.east(4),"grid_array");
            IndustryNetworks.tick(line);IndustryNetworks.tick(trunk);
            int expected=key.equals("hv_line")?256000:key.equals("busjoint")?32768:2048;
            h.assertTrue(bank.energy.getEnergyStored()==expected&&source.getPower()==256000-expected,"Shared weakest tier: "+key);
            p=p.south(4);
        }
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void sharedIndustrialLimits(GameTestHelper h){
        var p=h.absolutePos(new BlockPos(2,2,2));
        for(String key:new String[]{"hv_line","super_bus"}){
            var first=station(h,p,"grid_array");
            var second=station(h,p.east(8),"grid_array");
            for(int i=3;i<=7;i++){
                var segment=p.east(i);
                machine(h,segment,key);
                for(var side:new Direction[]{Direction.NORTH,Direction.SOUTH}){
                    var source=machine(h,segment.relative(side),"g05");
                    source.bioLayers=6;source.setPower(256000);
                }
            }
            for(int i=3;i<=7;i++)IndustryNetworks.tick((IndustryBlockEntity)h.getLevel().getBlockEntity(p.east(i)));
            int expected=key.equals("hv_line")?262144:2097152;
            h.assertTrue(first.energy.getEnergyStored()+second.energy.getEnergyStored()==expected,"Ten generators, two arrays, one shared limit: "+key);
            p=p.south(6);
        }
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void arrayLedger(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,2,2));
        var bank=station(h,p,"grid_array");var other=l.getCapability(Capabilities.EnergyStorage.BLOCK,p.offset(2,2,2),Direction.UP);
        int rate=GridStorage.ARRAY_RATE;
        h.assertTrue(other!=null&&other.receiveEnergy(Integer.MAX_VALUE,true)==rate&&bank.energy.getEnergyStored()==0,"Simulation is read-only");
        h.assertTrue(bank.energy.receiveEnergy(10,false)+other.receiveEnergy(Integer.MAX_VALUE,false)==rate&&bank.energy.receiveEnergy(1,false)==0,"Shared casing input");
        var tag=bank.saveWithoutMetadata(l.registryAccess());tag.putInt("Energy",1_000_000_000);bank.loadWithComponents(tag,l.registryAccess());
        h.assertTrue(other.extractEnergy(100,false)+bank.energy.extractEnergy(Integer.MAX_VALUE,false)==rate&&other.extractEnergy(1,false)==0,"Shared casing output");
        l.setBlockAndUpdate(p.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(1,()->{
            h.assertTrue(other.extractEnergy(1,false)==0,"Redstone disables every face");
            l.removeBlock(p.west(),false);
            h.assertTrue(other.extractEnergy(rate,true)==rate&&other.getEnergyStored()==1_000_000_000-rate,"New tick, same balance");
            l.removeBlock(p.above(),false);
            h.assertTrue(other.extractEnergy(1,false)==0&&l.getBlockEntity(p)==null,"No stale access after dismantling");h.succeed();
        });
    }

    @GameTest(template="combat_arena")
    public static void industrialPair(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,2,2));
        var a=station(h,p,"industrial_relay");var b=station(h,p.east(6),"industrial_relay");
        var legacy=station(h,p.south(5),"relay");
        h.assertTrue(!a.link(legacy)&&a.link(b)&&!b.link(a),"Exclusive, same-tier pair");
        int rate=GridStorage.RELAY_RATE;
        h.assertTrue(!a.energy.canExtract()&&!b.energy.canReceive()&&a.energy.receiveEnergy(Integer.MAX_VALUE,false)==rate,"Directional ports");
        for(int i=0;i<2;i++)OrbitalBlockEntity.tick(l,p,a.getBlockState(),a);
        h.assertTrue(a.energy.getEnergyStored()==0&&b.energy.getEnergyStored()==rate&&a.energy.receiveEnergy(1,false)==0,"One conserved allowance");
        var saved=b.saveWithoutMetadata(l.registryAccess());var copy=new OrbitalBlockEntity(b.getBlockPos(),b.getBlockState());
        copy.loadWithComponents(saved,l.registryAccess());
        h.assertTrue(copy.receiver&&copy.links.contains(p)&&copy.energy.getEnergyStored()==rate,"Role and buffer persist");
        var line=machine(h,p.east(6).south(2),"hv_line");
        var bank=station(h,p.east(6).south(3),"grid_array");
        IndustryNetworks.tick(line);
        h.assertTrue(bank.energy.getEnergyStored()==rate&&b.energy.getEnergyStored()==0,"Full wireless throughput reaches a wired load");
        for(String key:new String[]{"hj_grid_array","hj_industrial_relay"}){
            var recipe=l.getRecipeManager().byKey(StarfallBlueprint.id(key)).orElseThrow().value();
            h.assertTrue(recipe.getIngredients().size()==9&&recipe.getIngredients().stream().allMatch(i->i.getItems().length>0),"Resolvable recipe "+key);
        }
        h.succeed();
    }
}
