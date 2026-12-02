package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** One durable claim per structure center in this dimension. */
public final class FusionEncounter extends SavedData {
    private static final ResourceKey<Structure> SITE = ResourceKey.create(Registries.STRUCTURE, StarfallBlueprint.id("fusion_test_site"));
    private final Map<Long, UUID> active = new HashMap<>();
    private final Map<Long, Long> emptySince = new HashMap<>();
    static final int RETREAT_RADIUS = 56, RETREAT_DELAY = 100;

    public static void levelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD && level.getGameTime() % 10 == 0) {
            get(level).checkAttendance(level, level.players(), level.getGameTime());
        }
    }
    void checkAttendance(ServerLevel level, List<ServerPlayer> players, long now) {
        var iterator = active.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            long key = entry.getKey();
            var center = BlockPos.of(key).getCenter();
            if (players.stream().anyMatch(p -> FurnaceBattle.eligible(p) && p.distanceToSqr(center) <= RETREAT_RADIUS * RETREAT_RADIUS)) {
                if (emptySince.remove(key) != null) setDirty();
                continue;
            }
            if (!emptySince.containsKey(key)) { emptySince.put(key, now); setDirty(); }
            if (now - emptySince.get(key) < RETREAT_DELAY) continue;
            var entity = level.getEntity(entry.getValue());
            iterator.remove(); emptySince.remove(key); setDirty();
            if (entity instanceof FurnaceWarden boss) boss.withdraw(level);
        }
    }
    boolean owns(BlockPos site, UUID id) { return id.equals(active.get(site.asLong())); }

    private final Set<Long> won = new HashSet<>();

    public static FusionEncounter get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(FusionEncounter::new, FusionEncounter::load), "starfall_fusion_encounters");
    }
    public static void playerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0 || !p.isAlive() || p.isSpectator() || p.isCreative()) return;
        ServerLevel level = p.serverLevel();
        if (level.dimension() != Level.OVERWORLD || level.getDifficulty() == Difficulty.PEACEFUL) return;
        var start = level.structureManager().getStructureWithPieceAt(p.blockPosition(), holder -> holder.is(SITE));
        if (!start.isValid()) return;
        var bounds = start.getBoundingBox();
        var center = new BlockPos(bounds.getCenter().getX(), bounds.minY() + 7, bounds.getCenter().getZ());
        double dx = p.getX() - center.getX() - .5, dz = p.getZ() - center.getZ() - .5;
        if (dx*dx + dz*dz <= 24*24 && Math.abs(p.getY()-center.getY()) <= 6) get(level).start(level, center);
    }
    public FurnaceWarden start(ServerLevel level, BlockPos center) {
        long key = center.asLong();
        if (won.contains(key) || active.containsKey(key)) return null;
        var boss = FurnaceWarden.TYPE.get().create(level);
        if (boss == null) return null;
        boss.battle.begin(center);
        if (!level.addFreshEntity(boss)) return null;
        active.put(key, boss.getUUID()); setDirty();
        return boss;
    }
    void abandon(BlockPos center, UUID owner) {
        if (active.remove(center.asLong(), owner)) { emptySince.remove(center.asLong()); setDirty(); }
    }
    void victory(ServerLevel level, BlockPos center, UUID owner) {
        long key = center.asLong();
        if (!active.remove(key, owner) || !won.add(key)) return;
        emptySince.remove(key); setDirty();
        BlockPos pos = center;
        // Leave player storage intact when the landing pad has been built over.
        while (!level.getBlockState(pos).canBeReplaced() && pos.getY() < level.getMaxBuildHeight()-1) pos = pos.above();
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            chest.setItem(13, FurnaceWarden.CORE.toStack());
            Item[] common = {Items.IRON_INGOT, Items.COPPER_INGOT, Items.REDSTONE};
            String[] best = {"load", "conductor", "steel_fix"};
            chest.setItem(11, new ItemStack(common[level.random.nextInt(common.length)], 3+level.random.nextInt(6)));
            chest.setItem(15, new ItemStack(CatalogueContent.item(best[level.random.nextInt(best.length)]), 1+level.random.nextInt(3)));
            chest.setChanged();
        }
    }
    public static FusionEncounter load(CompoundTag tag, HolderLookup.Provider lookup) {
        FusionEncounter out = new FusionEncounter();
        for (long key : tag.getLongArray("Won")) out.won.add(key);
        for (Tag entry : tag.getList("Active", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            out.active.put(row.getLong("Site"), row.getUUID("Boss"));
            if (row.contains("EmptySince")) out.emptySince.put(row.getLong("Site"), row.getLong("EmptySince"));
        }
        return out;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putLongArray("Won", won.stream().mapToLong(Long::longValue).toArray());
        ListTag list = new ListTag();
        active.forEach((key, id) -> { CompoundTag row = new CompoundTag(); row.putLong("Site", key); row.putUUID("Boss", id); if (emptySince.containsKey(key)) row.putLong("EmptySince", emptySince.get(key)); list.add(row); });
        tag.put("Active", list); return tag;
    }
}
