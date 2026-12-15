package cn.starfall.blueprint;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Worldgen chooses the host rock without changing the dropped item or recipe IDs. */
class LayeredOreBlock extends Block {
    private static final BooleanProperty DEEP = BooleanProperty.create("deep");

    LayeredOreBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(DEEP, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DEEP);
    }
}
