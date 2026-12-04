package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TidalSwordRuin extends Structure {
    private static final int RADIUS = 8;
    private static final int FOUNDATION = 6;
    private static final int HEIGHT = 6;
    private static final MapCodec<TidalSwordRuin> CODEC = simpleCodec(TidalSwordRuin::new);
    private static final DeferredRegister<StructureType<?>> TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, StarfallBlueprint.ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, StarfallBlueprint.ID);
    private static final DeferredHolder<StructureType<?>, StructureType<TidalSwordRuin>> TYPE =
            TYPES.register("tidal_sword_ruin", () -> () -> CODEC);
    private static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE =
            PIECES.register("tidal_sword_sanctuary", () -> Sanctuary::new);

    static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
    }

    private TidalSwordRuin(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE.get(); }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkGenerator generator = context.chunkGenerator();
        int x = context.chunkPos().getMiddleBlockX();
        int z = context.chunkPos().getMiddleBlockZ();
        int floor = floorAt(context, x, z);
        if (floor - FOUNDATION <= context.heightAccessor().getMinBuildHeight() || floor + 21 > generator.getSeaLevel()) {
            return Optional.empty();
        }
        for (int dx = -RADIUS; dx <= RADIUS; dx += 4) {
            for (int dz = -RADIUS; dz <= RADIUS; dz += 4) {
                if (Math.abs(floorAt(context, x + dx, z + dz) - floor) > FOUNDATION) return Optional.empty();
                var column = generator.getBaseColumn(x + dx, z + dz, context.heightAccessor(), context.randomState());
                if (!column.getBlock(floor + HEIGHT + 1).is(Blocks.WATER)) return Optional.empty();
            }
        }
        BlockPos center = new BlockPos(x, floor, z);
        return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new Sanctuary(center))));
    }

    private static int floorAt(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                context.heightAccessor(), context.randomState()) - 1;
    }

    static final class Sanctuary extends StructurePiece {
        Sanctuary(BlockPos center) {
            super(PIECE.get(), 0, new BoundingBox(center.getX() - RADIUS, center.getY() - FOUNDATION, center.getZ() - RADIUS,
                    center.getX() + RADIUS, center.getY() + HEIGHT, center.getZ() + RADIUS));
        }

        Sanctuary(StructurePieceSerializationContext context, CompoundTag tag) { super(PIECE.get(), tag); }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {}

        @Override
        public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random,
                                BoundingBox clip, ChunkPos chunk, BlockPos origin) {
            BlockPos center = boundingBox.getCenter();
            for (int x = Math.max(clip.minX(), boundingBox.minX()); x <= Math.min(clip.maxX(), boundingBox.maxX()); x++) {
                for (int z = Math.max(clip.minZ(), boundingBox.minZ()); z <= Math.min(clip.maxZ(), boundingBox.maxZ()); z++) {
                    for (int y = Math.max(clip.minY(), boundingBox.minY()); y <= Math.min(clip.maxY(), boundingBox.maxY()); y++) {
                        BlockState block = stateAt(x - center.getX(), y - center.getY(), z - center.getZ());
                        if (block != null) {
                            BlockPos pos = new BlockPos(x, y, z);
                            if (!level.getBlockState(pos).is(WandererWeapons.SWORD_PEDESTAL.get())) level.setBlock(pos, block, 2);
                        }
                    }
                }
            }
        }
    }

    private static BlockState stateAt(int x, int y, int z) {
        int ax = Math.abs(x), az = Math.abs(z), rim = Math.max(ax, az);
        int r2 = x * x + z * z;
        if (r2 > 100) return null;
        if (y < 0) return Blocks.PRISMARINE.defaultBlockState();
        if (y == 0) {
            if (r2 <= 5 || rim == 7) return Blocks.DARK_PRISMARINE.defaultBlockState();
            if (r2 == 16 || ax == az && ax == 5) return Blocks.SEA_LANTERN.defaultBlockState();
            if (Math.floorMod(x * 17 + z * 31, 7) == 0) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            return Blocks.PRISMARINE_BRICKS.defaultBlockState();
        }
        if (y == 1 && r2 == 0) return WandererWeapons.SWORD_PEDESTAL.get().defaultBlockState().setValue(SwordPedestal.WATERLOGGED, true);
        if (ax == 5 && az == 5 && y <= 5) return (y == 5 ? Blocks.SEA_LANTERN : Blocks.CHISELED_STONE_BRICKS).defaultBlockState();
        if (rim == 7 && Math.min(ax, az) >= 3 && y <= 1 + Math.floorMod(x * 13 + z * 7, 3)) {
            return Blocks.PRISMARINE.defaultBlockState();
        }
        if (az == 5 && ax < 5 && (y == 5 || y == 4 && ax >= 3) && z < 0) return Blocks.DARK_PRISMARINE.defaultBlockState();
        return Blocks.WATER.defaultBlockState();
    }
}
