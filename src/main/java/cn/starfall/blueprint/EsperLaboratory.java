package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import static net.minecraft.world.level.block.Blocks.*;

public final class EsperLaboratory extends Structure {
    private static final String ID="esper_laboratory";
    private static final MapCodec<EsperLaboratory> CODEC=simpleCodec(EsperLaboratory::new);
    private static final DeferredRegister<StructureType<?>> TYPES=DeferredRegister.create(Registries.STRUCTURE_TYPE,StarfallBlueprint.ID);
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,StarfallBlueprint.ID);
    private static final DeferredHolder<StructureType<?>,StructureType<EsperLaboratory>> TYPE=TYPES.register(ID,()->()->CODEC);
    private static final DeferredHolder<StructurePieceType,StructurePieceType> PIECE=PIECES.register(ID,()->Hall::new);
    private static final ResourceKey<LootTable> CACHE=ResourceKey.create(Registries.LOOT_TABLE,StarfallBlueprint.id("chests/"+ID));
    static void register(IEventBus bus) { TYPES.register(bus); PIECES.register(bus); }
    private EsperLaboratory(StructureSettings settings){super(settings);}
    @Override public StructureType<?> type(){return TYPE.get();}
    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x=context.chunkPos().getMiddleBlockX(),z=context.chunkPos().getMiddleBlockZ();
        int y=context.chunkGenerator().getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,context.heightAccessor(),context.randomState());
        if(y<context.chunkGenerator().getSeaLevel() || y+17>=context.heightAccessor().getMaxBuildHeight())return Optional.empty();
        for(int dx:new int[]{-14,14})for(int dz:new int[]{-12,12}) {
            int corner=context.chunkGenerator().getBaseHeight(x+dx,z+dz,Heightmap.Types.OCEAN_FLOOR_WG,context.heightAccessor(),context.randomState());
            if(Math.abs(corner-y)>5)return Optional.empty();
        }
        var pos=new BlockPos(x,y,z);
        return Optional.of(new GenerationStub(pos,b->b.addPiece(new Hall(pos))));
    }

    static final class Hall extends StructurePiece {
        Hall(BlockPos p){super(PIECE.get(),0,BoundingBox.fromCorners(p.offset(-16,-7,-14),p.offset(16,15,14)));}
        Hall(StructurePieceSerializationContext c,CompoundTag tag){super(PIECE.get(),tag);}
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext c,CompoundTag tag){}
        @Override public void postProcess(WorldGenLevel level,StructureManager manager,ChunkGenerator generator,
                RandomSource rng,BoundingBox clip,ChunkPos chunk,BlockPos origin) {
            var center=boundingBox.getCenter().atY(boundingBox.minY()+7);
            for(int x=-16;x<=16;x++)for(int z=-14;z<=14;z++){
                if(!clip.isInside(center.offset(x,0,z)) || Math.abs(x)+Math.abs(z)>25)continue;
                for(int y=-7;y<=15;y++){
                    var block=block(x,y,z);
                    if(block!=null)level.setBlock(center.offset(x,y,z),block.defaultBlockState(),2);
                }
            }
            for(int side:new int[]{-1,1}) {
                for(int z:new int[]{-7,6}) {
                    BlockPos chest=center.offset(side*13,0,z);
                    if(clip.isInside(chest))createChest(level,clip,rng,chest,CACHE,null);
                }
                var station=center.offset(side*12,0,0);
                if(clip.isInside(station))level.setBlock(station,ChargeStand.BLOCK.get().defaultBlockState(),2);
            }
            if(clip.isInside(center)){
                var boss=PhaseGear.BOSS.get().create(level.getLevel());
                if(boss!=null){
                    boss.moveTo(center.getX()+.5,center.getY(),center.getZ()+.5,0,0);
                    boss.setPersistenceRequired();
                    level.addFreshEntity(boss);
                }
            }
        }
        static Block block(int x,int y,int z) {
            int a=Math.abs(x),b=Math.abs(z),r=x*x+z*z;
            boolean edge=a==16 || b==14 || a+b==25;
            boolean gate=z>10 && a<3;
            boolean pillar=a==9 && b==8;
            if(y< -1)return edge || pillar ? DEEPSLATE_BRICKS : y>=-3 ? POLISHED_DEEPSLATE : null;
            if(y==-1){
                if(r<=4)return AMETHYST_BLOCK;
                if(r>=39 && r<=48 || a==2 && z>6 || a==10 && b<10)return SEA_LANTERN;
                return edge || r<=54 || pillar ? POLISHED_BLACKSTONE : a%5==0 || b%5==0 ? LIGHT_GRAY_CONCRETE : SMOOTH_QUARTZ;
            }
            if(y>=8){
                int roof=r<100?8+(int)Math.sqrt((100-r)*.32):8;
                if(pillar && y<15)return y==14?SEA_LANTERN:POLISHED_BLACKSTONE;
                if(y==roof)return r<100 && a!=b && x!=0 && z!=0 ? LIGHT_BLUE_STAINED_GLASS:
                        r<5 || r>=100 && r<=110 ? SEA_LANTERN:WHITE_CONCRETE;
                return y>roof ? null:AIR;
            }
            if(gate && y<5)return AIR;
            if(edge){
                if(y==0 || y==7 || (a==16?b:a)%5==0 || a+b==25)return WHITE_CONCRETE;
                if(y==5)return CYAN_CONCRETE;
                return y==6?POLISHED_BLACKSTONE:LIGHT_BLUE_STAINED_GLASS;
            }
            if(pillar)return y==1 || y==6 ? SEA_LANTERN:POLISHED_BLACKSTONE;
            if(a==10 && b>2 && b<10 && y<6)return y==0 || y==5?CYAN_CONCRETE:GLASS;
            if(a==14 && b<=8 && b>=2 && y<=1)return y==0?SMOOTH_STONE:b%3==0?OBSERVER:BLACK_STAINED_GLASS;
            if(a==6 && z<=-10 && y<6)return y==0 || y==5 ? SEA_LANTERN : CYAN_STAINED_GLASS;
            if(z==-12 && a<=4 && y<=3)return y==0?POLISHED_BLACKSTONE:y==2 && a%2==0?SEA_LANTERN:TINTED_GLASS;
            if(y==7 && (a==10 || b==10))return SEA_LANTERN;
            return AIR;
        }
    }
}
