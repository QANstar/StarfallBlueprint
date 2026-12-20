package cn.starfall.blueprint;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

@GameTestHolder(StarfallBlueprint.ID)
@PrefixGameTestTemplate(false)
public final class ConduitGameTests {
    private static final BlockPos POS = new BlockPos(2,2,2);

    @GameTest(template="empty")
    public static void minedConduitsStackWithNewItems(GameTestHelper h) {
        for (String key : java.util.List.of("pipe","cable","item_duct","item_extractor","fluid_valve","item_router")) {
            h.setBlock(POS,CatalogueContent.BLOCKS.get(key).get());
            var node=(IndustryBlockEntity)h.getBlockEntity(POS);
            node.selectedInlet=Direction.NORTH;
            node.rotationCursor=42;
            var drops=Block.getDrops(node.getBlockState(),h.getLevel(),node.getBlockPos(),node);
            h.assertTrue(drops.size()==1&&ItemStack.isSameItemSameComponents(drops.getFirst(),CatalogueContent.stack(key,1)),
                    "New and mined stacks must match for "+key);
        }
        h.succeed();
    }

    private static Container box(GameTestHelper h,BlockPos pos) {
        h.setBlock(pos,Blocks.BARREL);
        return (Container)h.getBlockEntity(pos);
    }

    @GameTest(template="empty",timeoutTicks=120)
    public static void redirectBothSegmentsAndAvoidBranch(GameTestHelper h) {
        var west=box(h,POS.west());
        var east=box(h,POS.east(2));
        var branch=box(h,POS.north());
        var duct=CatalogueContent.BLOCKS.get("item_duct").get();
        h.setBlock(POS,duct);
        h.setBlock(POS.east(),duct);
        var node=(IndustryBlockEntity)h.getBlockEntity(POS);
        var player=FakePlayerFactory.getMinecraft(h.getLevel());
        // Select west even if the coordinate sort crosses the world origin.
        IndustryNetworks.redirect(node,player);
        for(int i=0;i<3&&node.selectedInlet!=Direction.WEST;i++)IndustryNetworks.redirect(node,player);
        west.setItem(0,new ItemStack(Items.IRON_INGOT,4));
        h.runAfterDelay(30,()->{
            h.assertTrue(west.isEmpty()&&east.getItem(0).getCount()==4&&branch.isEmpty(),"Straight path only");
            h.assertTrue(h.getBlockState(POS.east()).getValue(FlowPipe.FLOW)==FlowPipe.Arrow.EAST,"Downstream arrow");
            var far=(IndustryBlockEntity)h.getBlockEntity(POS.east());
            for(int i=0;i<3&&far.selectedInlet!=Direction.EAST;i++)IndustryNetworks.redirect(node,player);
            h.assertTrue(h.getBlockState(POS).getValue(FlowPipe.FLOW)==FlowPipe.Arrow.WEST,"Upstream arrow reverses");
        });
        h.runAfterDelay(70,()->{
            h.assertTrue(east.isEmpty()&&west.getItem(0).getCount()==4&&branch.isEmpty(),"No return loop");
            h.succeed();
        });
    }

    @GameTest(template="empty",timeoutTicks=160)
    public static void junctionSplitsThenMerges(GameTestHelper h) {
        var south=box(h,POS.south());
        var west=box(h,POS.west());
        var east=box(h,POS.east());
        south.setItem(0,new ItemStack(Items.COPPER_INGOT,8));
        h.setBlock(POS,CatalogueContent.BLOCKS.get("item_router").get());
        h.runAfterDelay(50,()->{
            h.assertTrue(south.isEmpty()&&west.getItem(0).getCount()==4&&east.getItem(0).getCount()==4,"Round robin outputs");
            var router=(IndustryBlockEntity)h.getBlockEntity(POS);
            FlowPipe.changeMode(router,FakePlayerFactory.getMinecraft(h.getLevel()));
            h.getLevel().setBlock(router.getBlockPos(),router.getBlockState().setValue(IndustryBlock.FACING,Direction.SOUTH),3);
        });
        h.runAfterDelay(110,()->{
            h.assertTrue(west.isEmpty()&&east.isEmpty()&&south.getItem(0).getCount()==8,"Two inputs merge without loss");
            h.succeed();
        });
    }
}
