package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class FusionTestSite extends Structure {
    private static final int RADIUS = 40;
    private static final int FOUNDATION = 6;
    private static final int CLEARANCE = 10;
    private static final MapCodec<FusionTestSite> CODEC = simpleCodec(FusionTestSite::new);
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, StarfallBlueprint.ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, StarfallBlueprint.ID);
    private static final DeferredHolder<StructureType<?>, StructureType<FusionTestSite>> TYPE = TYPES.register("fusion_test_site", () -> () -> CODEC);
    private static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE = PIECES.register("fusion_yard", () -> Yard::new);

    public static void register(IEventBus bus) { TYPES.register(bus); PIECES.register(bus); }
    private FusionTestSite(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE.get(); }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        int surface = height(context, x, z);
        for (int dx = -RADIUS; dx <= RADIUS; dx += 20) {
            for (int dz = -RADIUS; dz <= RADIUS; dz += 20) {
                int ground = height(context, x + dx, z + dz);
                if (ground < context.chunkGenerator().getSeaLevel() || Math.abs(ground - surface) > FOUNDATION - 1) return Optional.empty();
            }
        }
        for (int dx : new int[]{42,54,66}) for(int dz : new int[]{-12,0,12}) {
            int ground=height(context,x+dx,z+dz);
            if(ground<context.chunkGenerator().getSeaLevel() || Math.abs(ground-surface)>=FOUNDATION)return Optional.empty();
        }
        return Optional.of(new GenerationStub(new BlockPos(x, surface, z), builder -> builder.addPiece(new Yard(x, surface, z))));
    }
    private static int height(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()) - 1;
    }

    private static final class Yard extends StructurePiece {
        Yard(int x, int floor, int z) {
            super(PIECE.get(), 0, new BoundingBox(x-RADIUS, floor-FOUNDATION, z-RADIUS, x+66, floor+CLEARANCE, z+RADIUS));
        }
        private BestGarrison guards=new BestGarrison();
        Yard(StructurePieceSerializationContext context, CompoundTag tag) { super(PIECE.get(), tag);guards=new BestGarrison(tag); }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) { guards.save(tag); }
        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random,
                                          BoundingBox clip, ChunkPos chunk, BlockPos origin) {
            BlockPos center = boundingBox.getCenter();
            int floor = boundingBox.minY() + FOUNDATION;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = Math.max(clip.minX(), boundingBox.minX()); x <= Math.min(clip.maxX(), boundingBox.maxX()); x++) {
                for (int z = Math.max(clip.minZ(), boundingBox.minZ()); z <= Math.min(clip.maxZ(), boundingBox.maxZ()); z++) {
                    int dx = x-(boundingBox.minX()+RADIUS), dz = z-center.getZ();
                    if(dx>RADIUS && (Math.abs(dz)>12 || (dx==41 && Math.abs(dz)>3)))continue;
                    for (int y = Math.max(clip.minY(), boundingBox.minY()); y <= Math.min(clip.maxY(), boundingBox.maxY()); y++) {
                        Block block = dx>RADIUS ? FusionRuin.block(dx-54,y-floor,dz) : y < floor ? Blocks.TUFF : y == floor ? paving(dx, dz) : installation(dx, y-floor, dz);
                        pos.set(x, y, z);
                        if (!level.getBlockState(pos).is(block)) level.setBlock(pos, block.defaultBlockState(), 2);
                    }
                }
            }
            guards.yard(level,clip,new BlockPos(boundingBox.minX()+RADIUS,floor+1,center.getZ()));
        }
    }

    private static Block paving(int x, int z) {
        int r2 = x*x + z*z;
        if (r2 <= 2) return Blocks.SEA_LANTERN;
        for (int r : new int[]{8, 16, 24}) if (Math.abs(r2-r*r) <= r) return Blocks.SMOOTH_QUARTZ;
        if ((Math.abs(x) <= 1 || Math.abs(z) <= 1) && r2 > 576) return Blocks.YELLOW_TERRACOTTA;
        if (x % 8 == 0 || z % 8 == 0) return Blocks.POLISHED_DEEPSLATE;
        return Math.floorMod(x*31 + z*17 + x*z, 19) == 0 ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.GRAY_CONCRETE;
    }

    private static Block installation(int x, int h, int z) {
        int ax = Math.abs(x), az = Math.abs(z);
        // Broken perimeter walls with four wide approaches and lit survey posts.
        if (Math.max(ax, az) == RADIUS && Math.min(ax, az) >= 5) {
            int along = Math.min(ax, az);
            if (along % 10 == 0 && h <= 5) return h == 5 ? Blocks.SHROOMLIGHT : Blocks.POLISHED_BASALT;
            if (h <= 1 + along % 3) return Blocks.CRACKED_STONE_BRICKS;
        }
        // Observation bunker with slit windows, a south doorway and a collapsed roof corner.
        if (x >= -36 && x <= -24 && z >= -36 && z <= -27) {
            boolean wall = x == -36 || x == -24 || z == -36 || z == -27;
            if (h == 6 && x + z < -55) return Blocks.DEEPSLATE_TILES;
            if (wall && h <= 5 && !(z == -27 && x >= -30 && x <= -28 && h <= 3)) {
                if (h == 3 && x % 4 != 0 && z == -27) return Blocks.CYAN_STAINED_GLASS;
                return Blocks.LIGHT_GRAY_CONCRETE;
            }
        }
        // Pair of oxidised cooling mains with supports and copper collars.
        if (x >= -32 && x <= 32 && (z == 30 || z == 33)) {
            if (h == 3) return x % 6 == 0 ? Blocks.CUT_COPPER : Blocks.OXIDIZED_COPPER;
            if (h < 3 && x % 6 == 0) return Blocks.POLISHED_BLACKSTONE;
        }
        if (ax >= 26 && ax <= 32 && az >= 8 && az <= 9 && h <= 2) return Blocks.CRACKED_DEEPSLATE_BRICKS;
        return Blocks.AIR;
    }
}
