package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.*;

public final class LingchuanFront extends Structure {
    private static final int RADIUS=32, DEPTH=6;
    private static final String NAME="lingchuan_frontline_base";
    private static final ResourceKey<Structure> SITE=ResourceKey.create(Registries.STRUCTURE,StarfallBlueprint.id(NAME));
    private static final MapCodec<LingchuanFront> CODEC=simpleCodec(LingchuanFront::new);
    private static final DeferredRegister<StructureType<?>> TYPES=DeferredRegister.create(Registries.STRUCTURE_TYPE,StarfallBlueprint.ID);
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,StarfallBlueprint.ID);
    private static final DeferredHolder<StructureType<?>,StructureType<LingchuanFront>> TYPE=TYPES.register(NAME,()->()->CODEC);
    private static final DeferredHolder<StructurePieceType,StructurePieceType> PIECE=PIECES.register("lingchuan_field",()->Field::new);

    static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
        NeoForge.EVENT_BUS.addListener(LingchuanFront::approach);
    }

    private LingchuanFront(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE.get(); }

    private static int ground(GenerationContext c,int x,int z) {
        return c.chunkGenerator().getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState())-1;
    }
    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int x=c.chunkPos().getMiddleBlockX(),z=c.chunkPos().getMiddleBlockZ(),y=ground(c,x,z);
        for (int dx=-RADIUS;dx<=RADIUS;dx+=16) for (int dz=-RADIUS;dz<=RADIUS;dz+=16) {
            int h=ground(c,x+dx,z+dz);
            if (h<c.chunkGenerator().getSeaLevel() || Math.abs(h-y)>DEPTH) return Optional.empty();
        }
        return Optional.of(new GenerationStub(new BlockPos(x,y,z),builder->builder.addPiece(new Field(x,y,z))));
    }

    private static final class Field extends StructurePiece {
        Field(int x,int y,int z) {
            super(PIECE.get(),0,new BoundingBox(x-RADIUS,y-DEPTH,z-RADIUS,x+RADIUS,y+20,z+RADIUS));
        }
        Field(StructurePieceSerializationContext c,CompoundTag tag) { super(PIECE.get(),tag); }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext c,CompoundTag tag) {}
        @Override public void postProcess(WorldGenLevel level,StructureManager manager,ChunkGenerator generator,
                RandomSource random,BoundingBox clip,ChunkPos chunk,BlockPos origin) {
            var pos=new BlockPos.MutableBlockPos();
            var center=boundingBox.getCenter();
            for (int x=Math.max(clip.minX(),boundingBox.minX());x<=Math.min(clip.maxX(),boundingBox.maxX());x++)
                for (int z=Math.max(clip.minZ(),boundingBox.minZ());z<=Math.min(clip.maxZ(),boundingBox.maxZ());z++)
                    for (int y=Math.max(clip.minY(),boundingBox.minY());y<=Math.min(clip.maxY(),boundingBox.maxY());y++) {
                        var block=block(x-center.getX(),y-boundingBox.minY()-DEPTH,z-center.getZ());
                        pos.set(x,y,z);
                        if (!level.getBlockState(pos).is(block)) level.setBlock(pos,block.defaultBlockState(),2);
                    }
        }
    }

    static Block block(int x,int y,int z) {
        int a=Math.max(Math.abs(x),Math.abs(z)),b=Math.min(Math.abs(x),Math.abs(z));
        if (y<0) return Blocks.TUFF;
        if (y==0) {
            int radius=x*x+z*z;
            if (a==0 || b==4 && a%6==0) return Blocks.SEA_LANTERN;
            if (Math.abs(radius-400)<=20 || b==4 && a>20) return Blocks.WHITE_CONCRETE;
            if (a<=9 && (Math.abs(x)==Math.abs(z+4) || Math.abs(x)==Math.abs(z))) return Blocks.RED_CONCRETE;
            if (a<=10 || b<=3) return Blocks.BLACK_CONCRETE;
            return x%8==0 || z%8==0 ? Blocks.POLISHED_DEEPSLATE:Blocks.GRAY_CONCRETE;
        }
        // Floodlit sentry towers flank an unobstructed drill field and four gates.
        if (b>=26) {
            if (y==7 || y==11) return Blocks.DEEPSLATE_TILES;
            if (a==31 && b==27 && y<7) return Blocks.POLISHED_BASALT;
            if (a==29 && b==29 && y==12) return Blocks.REDSTONE_BLOCK;
            if (a==29 && b==29 && y==13) return Blocks.REDSTONE_LAMP;
            if (a==32 || b==26) {
                if (y==8) return Blocks.RED_CONCRETE;
                if (y==9 || y==10) return Blocks.GRAY_STAINED_GLASS;
            }
        }
        if (a==32 && b>=5 && y<=3) return y==3 ? Blocks.RED_CONCRETE:Blocks.DEEPSLATE_BRICKS;
        if (a>=31 && b==5 && y<=6) return y==6 ? Blocks.SEA_LANTERN:Blocks.BLACK_CONCRETE;
        if (a==32 && b<5 && y==6) return b<=1 ? Blocks.RED_CONCRETE:Blocks.BLACK_CONCRETE;
        if (a>=27 && a<=29 && b>=12 && b<=18 && y<=3)
            return b%3==0 ? Blocks.POLISHED_BLACKSTONE:Blocks.GREEN_TERRACOTTA;
        return Blocks.AIR;
    }

    private static void approach(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount%10!=0 || !p.isAlive() || p.isSpectator() || p.isCreative()) return;
        var level=p.serverLevel();
        if (level.dimension()!=Level.OVERWORLD || level.getDifficulty()==Difficulty.PEACEFUL) return;
        var start=level.structureManager().getStructureWithPieceAt(p.blockPosition(),h->h.is(SITE));
        if (!start.isValid()) return;
        var box=start.getBoundingBox();
        var site=box.getCenter().atY(box.minY()+DEPTH+1);
        if (p.distanceToSqr(Vec3.atBottomCenterOf(site))<=26*26 && begin(level,site)!=null)
            p.displayClientMessage(Component.translatable("structure.starfall_blueprint.lingchuan_frontline_base"),true);
    }

    static BlackFinger begin(ServerLevel level,BlockPos site) {
        var ledger=Ledger.get(level);
        if (ledger.claims.containsKey(site.asLong())) return null;
        var boss=BlackFinger.TYPE.get().create(level);
        if (boss==null) return null;
        boss.site=site;
        boss.setPos(Vec3.atBottomCenterOf(site));
        if (!level.addFreshEntity(boss)) return null;
        ledger.claims.put(site.asLong(),boss.getUUID());
        ledger.setDirty();
        return boss;
    }
    static void release(ServerLevel level,BlockPos site,UUID owner) {
        var ledger=Ledger.get(level);
        if (ledger.claims.remove(site.asLong(),owner)) ledger.setDirty();
    }
    static boolean victory(ServerLevel level,BlockPos site,UUID owner) {
        var ledger=Ledger.get(level);
        if (!ledger.claims.replace(site.asLong(),owner,Ledger.CLEARED)) return false;
        ledger.setDirty();
        return true;
    }

    private static final class Ledger extends SavedData {
        static final UUID CLEARED=new UUID(0,0);
        final Map<Long,UUID> claims=new HashMap<>();
        static Ledger get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Ledger::new,Ledger::load),"starfall_lingchuan_front");
        }
        static Ledger load(CompoundTag tag,HolderLookup.Provider registry) {
            Ledger data=new Ledger();
            for (var key:tag.getAllKeys()) data.claims.put(Long.parseLong(key),tag.getUUID(key));
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registry) {
            claims.forEach((pos,id)->tag.putUUID(pos.toString(),id));
            return tag;
        }
    }
}
