package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;

final class GridItem extends BlockItem {
    private final String key;

    GridItem(Block block, Properties properties, String key) {
        super(block, properties);
        this.key = key;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("grid.tip." + key).withStyle(ChatFormatting.AQUA));
    }
}
