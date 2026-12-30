package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class PowerSwitchBlock extends ConduitBlock {
    private static final VoxelShape NORTH_SOUTH = Block.box(2, 2, 0, 14, 14, 16);
    private static final VoxelShape EAST_WEST = Block.box(0, 2, 2, 16, 14, 14);

    PowerSwitchBlock(Properties properties) {
        super("power_switch", properties);
        registerDefaultState(defaultBlockState().setValue(ACTIVE, true));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(PowerSwitchBlock::new);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }

    @Override public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return side != null && side.getAxis().isHorizontal() && side.getAxis() != state.getValue(FACING).getAxis();
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                        Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.mayBuild()) return InteractionResult.PASS;
        if (!level.isClientSide && level.mayInteract(player, pos)
                && level.getBlockEntity(pos) instanceof IndustryBlockEntity node) {
            node.stopped = !node.stopped;
            node.setChanged();
            boolean connected = !node.redstoneStopped();
            level.setBlock(pos, state.setValue(ACTIVE, connected), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, connected ? 0.6F : 0.5F);
            String mode = node.stopped ? "manual_off" : connected ? "auto_on" : "auto_off";
            player.displayClientMessage(Component.translatable("grid.power_switch." + mode), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
