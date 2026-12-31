package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** The four connections are in the model's local plane (floor before blockstate rotation). */
public final class StageStrip extends Block implements EntityBlock {
    public static final BooleanProperty LIT=BlockStateProperties.LIT;
    public static final EnumProperty<DyeColor> COLOR=EnumProperty.create("color",DyeColor.class);
    static final DirectionProperty FACE=BlockStateProperties.FACING;
    static final BooleanProperty[] LINKS={BlockStateProperties.NORTH,BlockStateProperties.EAST,
            BlockStateProperties.SOUTH,BlockStateProperties.WEST};
    private static final Map<Level,Set<BlockPos>> ACTIVE=new WeakHashMap<>();

    StageStrip(Properties properties) {
        super(properties);
        BlockState state=defaultBlockState().setValue(FACE,Direction.UP).setValue(COLOR,DyeColor.WHITE).setValue(LIT,false);
        for(var link:LINKS) state=state.setValue(link,false);
        registerDefaultState(state);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACE,COLOR,LIT).add(LINKS);
    }

    static Direction edge(Direction normal,int i) {
        Direction first=normal==Direction.UP?Direction.NORTH:normal==Direction.DOWN?Direction.SOUTH:Direction.DOWN;
        Direction second=normal.getAxis().isVertical()?Direction.EAST:normal.getClockWise();
        Direction d=(i&1)==0?first:second;
        return i<2?d:d.getOpposite();
    }

    private boolean matches(BlockState other,Direction face) {
        return other.is(this) && other.getValue(FACE)==face;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction face=c.getClickedFace();
        BlockState state=defaultBlockState().setValue(FACE,face);
        for(int i=0;i<4;i++) {
            var pos=c.getClickedPos().relative(edge(face,i));
            state=state.setValue(LINKS[i],c.getLevel().hasChunkAt(pos) && matches(c.getLevel().getBlockState(pos),face));
        }
        return state;
    }

    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        Direction face=state.getValue(FACE);
        BlockPos support=pos.relative(face.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level,support,face);
    }

    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState other,LevelAccessor level,BlockPos pos,BlockPos neighbor) {
        Direction face=state.getValue(FACE);
        if(side==face.getOpposite() && !state.canSurvive(level,pos)) return Blocks.AIR.defaultBlockState();
        for(int i=0;i<4;i++) if(edge(face,i)==side) return state.setValue(LINKS[i],matches(other,face));
        return state;
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context) {
        Direction normal=state.getValue(FACE);
        double[] lo={5,5,5},hi={11,11,11};
        int axis=normal.getAxis().ordinal();
        lo[axis]=normal.getAxisDirection()==Direction.AxisDirection.POSITIVE?0:14;
        hi[axis]=lo[axis]+2;
        VoxelShape shape=box(lo[0],lo[1],lo[2],hi[0],hi[1],hi[2]);
        for(int i=0;i<4;i++) if(state.getValue(LINKS[i])) {
            Direction d=edge(normal,i);
            int a=d.getAxis().ordinal();
            if(d.getAxisDirection()==Direction.AxisDirection.POSITIVE) hi[a]=16; else lo[a]=0;
            shape=Shapes.or(shape,box(lo[0],lo[1],lo[2],hi[0],hi[1],hi[2]));
            lo[a]=5;hi[a]=11;
        }
        return shape;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                          Player player,InteractionHand hand,BlockHitResult hit) {
        if(!(stack.getItem() instanceof DyeItem dye)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(!player.mayBuild() || !level.mayInteract(player,pos)) return ItemInteractionResult.FAIL;
        if(!level.isClientSide && dye.getDyeColor()!=state.getValue(COLOR)
                && level.setBlock(pos,state.setValue(COLOR,dye.getDyeColor()),UPDATE_CLIENTS)) stack.consume(1,player);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("gala.strip_tip"));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new Node(pos,state);}

    // Resolve at the end of the level tick, independent of cable/source ticking order.
    static void endTick(LevelTickEvent.Post event) { settle(event.getLevel()); }
    static void settle(Level level) {
        if(level.isClientSide) return;
        var active=ACTIVE.get(level);
        if(active==null) return;
        active.removeIf(pos -> {
            if(!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof Node node)) return true;
            boolean lit=node.paid==level.getGameTime();
            BlockState state=node.getBlockState();
            if(state.getValue(LIT)!=lit) level.setBlock(pos,state.setValue(LIT,lit),UPDATE_CLIENTS);
            return !lit;
        });
    }

    public static final class Node extends BlockEntity implements IEnergyStorage {
        private long paid=Long.MIN_VALUE;
        Node(BlockPos pos,BlockState state) {super(StarfallBlueprint.STRIP_ENTITY.get(),pos,state);}
        private void track() {ACTIVE.computeIfAbsent(level,k->new HashSet<>()).add(worldPosition);}
        @Override public void onLoad() {
            super.onLoad();
            if(!level.isClientSide && getBlockState().getValue(LIT)) track();
        }
        @Override public int receiveEnergy(int amount,boolean simulate) {
            if(amount<=0 || !canReceive()) return 0;
            long tick=level.getGameTime();
            Direction face=getBlockState().getValue(FACE);
            var queue=new ArrayDeque<Node>();
            var seen=new HashSet<BlockPos>();
            queue.add(this);seen.add(worldPosition);
            int used=0;
            while(!queue.isEmpty()) {
                Node n=queue.removeFirst();
                if(n.paid!=tick) {
                    if(!simulate) {n.paid=tick;n.track();}
                    if(++used==amount) break;
                }
                for(int i=0;i<4 && seen.size()<512;i++) {
                    BlockPos next=n.worldPosition.relative(edge(face,i));
                    if(!seen.contains(next) && level.hasChunkAt(next) && level.getBlockEntity(next) instanceof Node neighbor
                            && neighbor.getBlockState().getValue(FACE)==face) {
                        seen.add(next);queue.add(neighbor);
                    }
                }
            }
            return used;
        }
        @Override public boolean canReceive(){return level!=null && !level.isClientSide && !isRemoved();}
        @Override public boolean canExtract(){return false;}
        @Override public int extractEnergy(int max,boolean simulate){return 0;}
        @Override public int getEnergyStored(){return 0;}
        @Override public int getMaxEnergyStored(){return 512;}
    }
}
