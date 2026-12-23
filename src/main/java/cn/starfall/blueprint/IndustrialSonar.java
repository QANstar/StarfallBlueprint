package cn.starfall.blueprint;

import java.util.Comparator;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server thread only. Scan six horizontal layers per tick without loading chunks. */
final class IndustrialSonar {
    private static final int RADIUS = 20, LIMIT = 240;
    private record Hit(BlockPos pos, int tier, int distance) {}
    private static final Comparator<Hit> BEST = Comparator.comparingInt(Hit::tier).reversed().thenComparingInt(Hit::distance);
    private final PriorityQueue<Hit> hits = new PriorityQueue<>(LIMIT, BEST.reversed());
    private final BlockPos origin;
    private int layer = -RADIUS, total, special;

    IndustrialSonar(BlockPos origin) { this.origin = origin; }

    boolean step(ServerPlayer player) {
        var level = player.serverLevel();
        var cursor = new BlockPos.MutableBlockPos();
        int end = Math.min(layer + 6, RADIUS + 1);
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                int horizontal = dx * dx + dz * dz;
                if (horizontal > RADIUS * RADIUS) continue;
                int x = origin.getX() + dx, z = origin.getZ() + dz;
                var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                if (chunk == null) continue;
                for (int dy = layer; dy < end; dy++) {
                    int distance = horizontal + dy * dy;
                    if (distance > RADIUS * RADIUS) continue;
                    cursor.set(x, origin.getY() + dy, z);
                    if (level.isOutsideBuildHeight(cursor) || chunk.getSection(chunk.getSectionIndex(cursor.getY())).hasOnlyAir()) continue;
                    int tier = oreTier(chunk.getBlockState(cursor));
                    if (tier < 0) continue;
                    total++;
                    if (tier == 2) special++;
                    Hit hit = new Hit(cursor.immutable(), tier, distance);
                    if (hits.size() == LIMIT) {
                        if (BEST.compare(hit, hits.peek()) >= 0) continue;
                        hits.remove();
                    }
                    hits.add(hit);
                }
            }
        }
        layer = end;
        if (layer <= RADIUS) return false;
        int marked = 0;
        if (player.connection.hasChannel(BestMechNetworking.OrePulse.TYPE)) {
            var ordered = hits.stream().sorted(BEST).toList();
            PacketDistributor.sendToPlayer(player, new BestMechNetworking.OrePulse(
                    ordered.stream().map(Hit::pos).toList(), ordered.stream().map(Hit::tier).toList()));
            marked = ordered.size();
        }
        player.displayClientMessage(total == 0 ? Component.translatable("message.starfall_blueprint.light_sonar_none")
                : Component.translatable("message.starfall_blueprint.light_sonar_found", total, special, marked), true);
        return true;
    }

    private static int oreTier(BlockState state) {
        if (state.isAir()) return -1;
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id.getNamespace().equals(StarfallBlueprint.ID) && (id.getPath().endsWith("_ore") || id.getPath().contains("ore_meteor_phase"))) return 2;
        if (state.is(BlockTags.DIAMOND_ORES) || state.is(BlockTags.EMERALD_ORES) || state.is(BlockTags.GOLD_ORES)
                || state.is(BlockTags.REDSTONE_ORES) || state.is(BlockTags.LAPIS_ORES) || state.is(Blocks.ANCIENT_DEBRIS)) return 1;
        if (state.is(Tags.Blocks.ORES) || state.is(BlockTags.IRON_ORES) || state.is(BlockTags.COPPER_ORES) || state.is(BlockTags.COAL_ORES)
                || id.getPath().endsWith("_ore")) return 0;
        return -1;
    }
}
