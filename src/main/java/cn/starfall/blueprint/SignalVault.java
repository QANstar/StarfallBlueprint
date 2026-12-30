package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class SignalVault extends Structure {
    private static final MapCodec<SignalVault> CODEC = simpleCodec(SignalVault::new);
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE,StarfallBlueprint.ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE,StarfallBlueprint.ID);
    private static final DeferredHolder<StructureType<?>,StructureType<SignalVault>> TYPE = TYPES.register("signal_vault",() -> () -> CODEC);
    private static final DeferredHolder<StructurePieceType,StructurePieceType> PIECE = PIECES.register("signal_maze",() -> Maze::new);
    static void register(IEventBus bus) { TYPES.register(bus); PIECES.register(bus); }
    private SignalVault(StructureSettings s) { super(s); }
    @Override public StructureType<?> type() { return TYPE.get(); }
    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int x = c.chunkPos().getMiddleBlockX(), z = c.chunkPos().getMiddleBlockZ();
        var g = c.chunkGenerator();
        int y = g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState());
        if (y<g.getSeaLevel() || y-17<c.heightAccessor().getMinBuildHeight() || y+5>=c.heightAccessor().getMaxBuildHeight())
            return Optional.empty();
        var top = new BlockPos(x,y,z);
        return Optional.of(new GenerationStub(top, b -> b.addPiece(new Maze(top))));
    }

    static final int SIZE=7, START=24;
    static final class Layout {
        final boolean[][] open = new boolean[29][29];
        final int[] order = new int[49];
        int farthest = START;
        Layout(long seed) {
            // Rebuild the same spanning tree for every chunk, independently of generation order.
            RandomSource rng = RandomSource.create(seed);
            int[] depth = new int[49];
            ArrayDeque<Integer> path = new ArrayDeque<>();
            path.push(START);
            depth[START]=1;
            int count=1;
            order[0]=START;
            while (!path.isEmpty()) {
                int a = path.peek(), x=a%SIZE, z=a/SIZE;
                for (int i=x*4+1;i<x*4+4;i++) for (int j=z*4+1;j<z*4+4;j++) open[i][j]=true;
                int next=-1, choices=0;
                for (int b : new int[]{a-1,a+1,a-SIZE,a+SIZE})
                    if (b>=0 && b<49 && Math.abs(b%SIZE-x)<=1 && depth[b]==0 && rng.nextInt(++choices)==0) next=b;
                if (next<0) { path.pop(); continue; }
                int mx=(x+next%SIZE)*2+2, mz=(z+next/SIZE)*2+2;
                for (int i=-1;i<=1;i++) open[mx+(x==next%SIZE ? i:0)][mz+(z==next/SIZE ? i:0)]=true;
                depth[next]=depth[a]+1;
                if (depth[next]>depth[farthest]) farthest=next;
                order[count++]=next;
                path.push(next);
            }
        }
    }
    static final class Maze extends StructurePiece {
        Maze(BlockPos top) {
            super(PIECE.get(),0,new BoundingBox(top.getX()-14,top.getY()-16,top.getZ()-14,
                    top.getX()+14,top.getY()+4,top.getZ()+14));
        }
        private BestGarrison guards=new BestGarrison();
        Maze(StructurePieceSerializationContext c,CompoundTag tag) { super(PIECE.get(),tag);guards=new BestGarrison(tag); }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext c,CompoundTag tag) { guards.save(tag); }
        @Override public void postProcess(WorldGenLevel level, StructureManager manager, net.minecraft.world.level.chunk.ChunkGenerator generator,
                                           RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos origin) {
            BlockPos base = new BlockPos(boundingBox.minX()+14,boundingBox.minY(),boundingBox.minZ()+14);
            Layout layout = new Layout(level.getSeed() ^ base.asLong());
            for (int x=-14;x<=14;x++) for (int z=-14;z<=14;z++) {
                if (!clip.isInside(base.offset(x,0,z))) continue;
                int r=Math.max(Math.abs(x),Math.abs(z));
                boolean center = x%4==0 && z%4==0;
                for (int y=0;y<=(r<=3 ? 20:5);y++) {
                    Block block;
                    if (y==0) block = center ? Blocks.CUT_COPPER : Blocks.POLISHED_DEEPSLATE;
                    else if (y<=5) block = y==5 ? (center ? Blocks.SEA_LANTERN : Blocks.DEEPSLATE_TILES)
                            : layout.open[x+14][z+14] ? Blocks.AIR : y==3 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.DEEPSLATE_BRICKS;
                    else if (y<=15) {
                        if (r>1 && y<15) continue;
                        block = r==0 ? Blocks.AIR : Blocks.DEEPSLATE_TILES;
                    } else if (y==20) block = r==3 ? Blocks.CUT_COPPER : Blocks.TINTED_GLASS;
                    else if (Math.abs(x)==2 && Math.abs(z)==2) block = y==19 ? Blocks.SEA_LANTERN : Blocks.POLISHED_BASALT;
                    else block = Blocks.AIR;
                    if (x==0 && z==1 && y>=1 && y<=16) block=Blocks.POLISHED_BASALT;
                    level.setBlock(base.offset(x,y,z),block.defaultBlockState(),2);
                }
            }
            for (int y=1;y<=16;y++) if (clip.isInside(base.above(y)))
                level.setBlock(base.above(y),Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.NORTH),2);
            for (int i=1;i<49;i++) {
                int cell=layout.order[i];
                BlockPos p=base.offset((cell%7-3)*4,1,(cell/7-3)*4);
                if (!clip.isInside(p)) continue;
                boolean vault=cell==layout.farthest;
                if (vault || i%12==0) {
                    ResourceKey<LootTable> loot = ResourceKey.create(Registries.LOOT_TABLE,StarfallBlueprint.id(vault ? "chests/signal_core":"chests/signal_cache"));
                    createChest(level,clip,random,p,loot,null);
                }
                if (vault || i%7==0) {
                    var type = vault ? VaultGuard.SHADE : i%3==0 ? VaultGuard.RELAY : i%3==1 ? VaultGuard.HAMMER : VaultGuard.SHADE;
                    guards.place(level,clip,base,i,vault?(clip.isInside(p.south())?p.south():p.north()):p,type.get());
                } else if (BestGarrison.ROOMS.containsKey(i)) {
                    guards.place(level,clip,base,i,p,BestLegion.ENTITIES.get(BestGarrison.ROOMS.get(i)).get());
                }
            }
        }
    }
}
