package cn.starfall.blueprint;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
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
    public static void lineTiers(GameTestHelper h){
        var p=h.absolutePos(new BlockPos(3,2,2));
        for(String key:new String[]{"hv_line","busjoint","cable"}){
            var source=machine(h,p,"g05");source.bioLayers=6;source.setPower(256000);
            var line=machine(h,p.east(),key);
            var trunk=machine(h,p.east(2),"super_bus");
            var bank=station(h,p.east(3),"grid_array");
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
