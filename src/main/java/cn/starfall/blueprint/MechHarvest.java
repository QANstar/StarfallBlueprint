package cn.starfall.blueprint;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.Tags;

final class MechHarvest {
    static final int ON = 2;
    private MechHarvest() {}

    static int rank(net.minecraft.world.level.Level level, ItemStack stack, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        var ench = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
        return Math.min(ench.value().getMaxLevel(), stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).getLevel(ench));
    }
    static boolean validBook(Level level, ItemStack book) {
        return book.is(Items.ENCHANTED_BOOK) && ((rank(level,book,Enchantments.SILK_TOUCH)>0) != (rank(level,book,Enchantments.FORTUNE)>0));
    }
    static ItemStack tool(Level level, BlockState state, int tier, ItemStack book) {
        boolean axe = state.is(BlockTags.MINEABLE_WITH_AXE);
        boolean shovel = state.is(BlockTags.MINEABLE_WITH_SHOVEL);
        var item = new ItemStack(switch (tier) {
            case ToolTierUpgrades.NETHERITE -> axe ? Items.NETHERITE_AXE : shovel ? Items.NETHERITE_SHOVEL : Items.NETHERITE_PICKAXE;
            case ToolTierUpgrades.DIAMOND -> axe ? Items.DIAMOND_AXE : shovel ? Items.DIAMOND_SHOVEL : Items.DIAMOND_PICKAXE;
            default -> axe ? Items.IRON_AXE : shovel ? Items.IRON_SHOVEL : Items.IRON_PICKAXE;
        });
        if (!book.isEmpty()) {
            var key = rank(level,book,Enchantments.SILK_TOUCH)>0 ? Enchantments.SILK_TOUCH : Enchantments.FORTUNE;
            int n = rank(level,book,key);
            if (n>0) item.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key),n);
        }
        return item;
    }
    static void pulse(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.phys.Vec3 target) {
        var from = player.getEyePosition().add(0,-.32,0);
        var dust = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.12f,.95f,1),.72f);
        for (int i=1; i<=14; i++) {
            var v = from.lerp(target,i/14.0);
            player.serverLevel().sendParticles(dust,v.x,v.y,v.z,1,0,0,0,0);
        }
    }

    static boolean chainable(BlockState state) {
        if (state.is(BlockTags.LOGS) || state.is(Tags.Blocks.ORES)) return true;
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("starfall_blueprint") && (id.getPath().endsWith("_ore") || id.getPath().contains("ore_meteor_phase"));
    }

    // Only successfully harvested blocks can extend the search. The center has already been billed.
    static void chain(Level level, BlockPos center, BlockState source, int limit, BooleanSupplier ready, Predicate<BlockPos> harvest) {
        var queue = new ArrayDeque<BlockPos>();
        var visited = new HashSet<BlockPos>();
        queue.add(center);
        visited.add(center);
        int count = 1;
        while (!queue.isEmpty()) {
            var at = queue.remove();
            for (var cursor : BlockPos.betweenClosed(at.offset(-1,-1,-1), at.offset(1,1,1))) {
                if (visited.contains(cursor)) continue;
                var pos = cursor.immutable();
                visited.add(pos);
                if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(source.getBlock())) continue;
                if (!ready.getAsBoolean()) return;
                if (harvest.test(pos)) {
                    if (++count >= limit) return;
                    queue.add(pos);
                }
            }
        }
    }

    // Even sizes extend one extra block to the right/up (forward on horizontal surfaces).
    static Iterable<BlockPos> plane(Player player, BlockHitResult hit, int w, int l) {
        BlockPos center = hit.getBlockPos();
        if (player.isShiftKeyDown()) return java.util.List.of(center);
        var face = hit.getDirection();
        boolean horizontal = face.getAxis().isVertical();
        var forward = horizontal ? player.getDirection() : face.getOpposite();
        var right = forward.getClockWise();
        var up = horizontal ? forward : net.minecraft.core.Direction.UP;
        return BlockPos.betweenClosed(center.relative(right, -(w-1)/2).relative(up, -(l-1)/2),
                center.relative(right, w/2).relative(up, l/2));
    }
}
