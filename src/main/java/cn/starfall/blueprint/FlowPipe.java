package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;

final class FlowPipe extends ConduitBlock {
    enum Arrow implements StringRepresentable {
        AUTO, NORTH, EAST, SOUTH, WEST, UP, DOWN;
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
    }
    static final EnumProperty<Arrow> FLOW=EnumProperty.create("flow",Arrow.class);
    FlowPipe(String kind, Properties properties){
        super(kind,properties);
        registerDefaultState(defaultBlockState().setValue(FLOW,Arrow.AUTO));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        super.createBlockStateDefinition(builder);
        builder.add(FLOW);
    }
    static void point(IndustryBlockEntity pipe,Direction direction){
        BlockState state=pipe.getBlockState();
        Arrow arrow=direction==null?Arrow.AUTO:Arrow.valueOf(direction.name());
        if(state.hasProperty(FLOW)&&state.getValue(FLOW)!=arrow)
            pipe.getLevel().setBlock(pipe.getBlockPos(),state.setValue(FLOW,arrow),Block.UPDATE_CLIENTS);
    }
    static boolean connected(IndustryBlockEntity node, Direction side){
        BlockState state=node.getBlockState();
        return ((ConduitBlock)state.getBlock()).connects(state,node.getLevel(),node.getBlockPos(),side);
    }

    // A plain segment has one outlet. Prefer straight runs, then a stable bend.
    static List<Direction> outlet(IndustryBlockEntity pipe, BlockPos previous){
        BlockPos pos=pipe.getBlockPos();
        Direction forward=Direction.fromDelta(pos.getX()-previous.getX(),pos.getY()-previous.getY(),pos.getZ()-previous.getZ());
        Direction next=null;
        if(connected(pipe,forward))next=forward;
        else for(Direction side:Direction.values()){
            if(side!=forward.getOpposite()&&connected(pipe,side)){next=side;break;}
        }
        point(pipe,next);
        return next==null?List.of():List.of(next);
    }

    static final class Junction extends ConduitBlock {
        static final net.minecraft.world.level.block.state.properties.IntegerProperty MODE =
                net.minecraft.world.level.block.state.properties.IntegerProperty.create("routing",0,2);
        Junction(String kind, Properties properties){
            super(kind,properties);
            registerDefaultState(defaultBlockState().setValue(MODE,kind.equals("item_router")?1:0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
            super.createBlockStateDefinition(builder);
            builder.add(MODE);
        }
    }
    static int mode(IndustryBlockEntity node){
        return node.getBlockState().getOptionalValue(Junction.MODE).orElse(0);
    }
    static void changeMode(IndustryBlockEntity node, Player player){
        int next=(mode(node)+1)%3;
        node.getLevel().setBlock(node.getBlockPos(),node.getBlockState().setValue(Junction.MODE,next),3);
        player.displayClientMessage(Component.literal(switch(next){
            case 1 -> "分流：背面输入，其余方向输出";
            case 2 -> "汇流：多面输入，箭头方向输出";
            default -> "直通：背面输入，正面输出";
        }),true);
    }
}
