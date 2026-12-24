package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

final class FusionConsoleBlock extends BaseEntityBlock {
    FusionConsoleBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }
    @Override protected MapCodec<FusionConsoleBlock> codec() { return simpleCodec(FusionConsoleBlock::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(BlockStateProperties.HORIZONTAL_FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,c.getHorizontalDirection().getOpposite()); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new FusionController(p,s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> type) {
        return l.isClientSide ? null : createTickerHelper(type,FusionPlant.ENTITY.get(),(world,p,state,be)->be.tick());
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player user,InteractionHand hand,BlockHitResult hit){
        if(level.getBlockEntity(pos) instanceof FusionController be){
            if(net.neoforged.neoforge.fluids.FluidUtil.interactWithFluidHandler(user,hand,level,pos,hit.getDirection()))return ItemInteractionResult.sidedSuccess(level.isClientSide);
            if(be.fuel.isItemValid(0,stack)){
                if(!level.isClientSide){
                    var left=be.fuel.insertItem(0,stack.copy(),false);
                    if(!user.isCreative())user.setItemInHand(hand,left);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!state.is(next.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof FusionController be)
            popResource(level,pos,be.fuel.extractItem(0,64,false));
        super.onRemove(state,level,pos,next,moving);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player user, BlockHitResult hit) {
        if (!l.isClientSide && l.getBlockEntity(p) instanceof FusionController be) user.displayClientMessage(be.interact(user.isShiftKeyDown()),true);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
}
