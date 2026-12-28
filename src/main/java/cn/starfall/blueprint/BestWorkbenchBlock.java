package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

public final class BestWorkbenchBlock extends BaseEntityBlock {
    public static final MapCodec<BestWorkbenchBlock> CODEC=simpleCodec(BestWorkbenchBlock::new);
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART=LargeMachineBlock.PART;
    private static final ThreadLocal<Boolean> BREAKING=ThreadLocal.withInitial(()->false);
    public BestWorkbenchBlock(Properties properties){
        super(properties.pushReaction(PushReaction.BLOCK));
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(PART,0));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,PART);}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Fabricator(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState s,BlockEntityType<T> type){
        return level.isClientSide||s.getValue(PART)!=0?null:createTickerHelper(type,BestEngineering.FABRICATOR.get(),(l,p,b,f)->f.tick());
    }
    static BlockPos partPos(BlockPos root,BlockState state,int i){return root.offset(LargeMachineBlock.offset(state.getValue(FACING),i));}
    public static Fabricator controller(Level level,BlockPos pos,BlockState state){
        var root=LargeMachineBlock.anchor(pos,state);
        return level.hasChunkAt(root)&&level.getBlockEntity(root) instanceof Fabricator f && !f.isRemoved()
                &&f.getBlockState()==state.setValue(PART,0)?f:null;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){
        var state=defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());
        var l=c.getLevel();var player=c.getPlayer();
        for(int i=0;i<8;i++){
            var p=partPos(c.getClickedPos(),state,i);
            if(!l.hasChunkAt(p)||l.isOutsideBuildHeight(p)||!l.getWorldBorder().isWithinBounds(p)||!l.getBlockState(p).canBeReplaced(c)
                    ||!l.isUnobstructed(state,p,net.minecraft.world.phys.shapes.CollisionContext.empty()))return null;
            if(player!=null&&(!l.mayInteract(player,p)||!player.mayUseItemAt(p,c.getClickedFace(),c.getItemInHand())))return null;
        }
        return state;
    }
    @Override public void setPlacedBy(Level l,BlockPos root,BlockState state,LivingEntity who,ItemStack stack){
        if(!l.isClientSide)for(int i=1;i<8;i++)l.setBlock(partPos(root,state,i),state.setValue(PART,i),3);
    }
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return m==Mirror.NONE?s:rotate(s,m.getRotation(s.getValue(FACING))).setValue(PART,s.getValue(PART)^1);}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level l,BlockPos pos,Player player,BlockHitResult hit){
        if(!l.isClientSide){
            var f=controller(l,pos,state);if(f==null)return InteractionResult.FAIL;
            if(player.isShiftKeyDown()&&player.getMainHandItem().isEmpty()&&f.take(player))return InteractionResult.CONSUME;
            player.openMenu(new SimpleMenuProvider((id,inv,who)->new BestWorkbenchMenu(id,inv,ContainerLevelAccess.create(l,f.getBlockPos())),getName()));
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected boolean hasAnalogOutputSignal(BlockState state){return true;}
    @Override protected int getAnalogOutputSignal(BlockState state,Level l,BlockPos p){var f=controller(l,p,state);return f==null?0:f.signal();}
    @Override public List<ItemStack> getDrops(BlockState state,LootParams.Builder params){
        if(!(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof Fabricator part))return List.of();
        var f=part.dismantled!=null?part.dismantled:part.root();if(f==null)return List.of();
        var stack=new ItemStack(this);
        if(f.status()!=Fabricator.IDLE||f.power()!=0)stack.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(f.saveWithFullMetadata(params.getLevel().registryAccess())));
        return List.of(stack);
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!next.is(this)&&!level.isClientSide&&!BREAKING.get()){
            var root=LargeMachineBlock.anchor(pos,state);
            if(level.getBlockEntity(pos) instanceof Fabricator part && state.getValue(PART)!=0)part.dismantled=controller(level,pos,state);
            BREAKING.set(true);
            try{
                for(int i=0;i<8;i++){
                    var other=partPos(root,state,i);
                    if(!other.equals(pos)&&level.hasChunkAt(other)&&level.getBlockState(other)==state.setValue(PART,i))level.removeBlock(other,false);
                }
            }finally{BREAKING.remove();}
        }
        super.onRemove(state,level,pos,next,moving);
    }
}
