package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;

public final class ButterflyShrine extends Structure {
    private static final DeferredRegister<StructureType<?>> TYPES=DeferredRegister.create(Registries.STRUCTURE_TYPE,StarfallBlueprint.ID);
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,StarfallBlueprint.ID);
    private static final DeferredRegister<EntityType<?>> MOBS=DeferredRegister.create(Registries.ENTITY_TYPE,StarfallBlueprint.ID);
    private static final MapCodec<ButterflyShrine> CODEC=simpleCodec(ButterflyShrine::new);
    private static final DeferredHolder<StructureType<?>,StructureType<ButterflyShrine>> TYPE=TYPES.register("butterfly_shrine",()->()->CODEC);
    private static final DeferredHolder<StructurePieceType,StructurePieceType> PIECE=PIECES.register("butterfly_dais",()->Dais::new);
    public static final DeferredHolder<EntityType<?>,EntityType<LingdieBoss>> BOSS=MOBS.register("lingdie",()->
            EntityType.Builder.of(LingdieBoss::new,MobCategory.MONSTER).sized(.7f,1.95f).clientTrackingRange(10)
                    .updateInterval(1).build(StarfallBlueprint.id("lingdie").toString()));
    static final DeferredBlock<Block> ALTAR=StarfallBlueprint.BLOCKS.register("butterfly_altar",()->new Block(
            BlockBehaviour.Properties.of().strength(-1,3600000).lightLevel(s->15)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)){
        @Override protected InteractionResult useWithoutItem(net.minecraft.world.level.block.state.BlockState state,
                Level level,BlockPos pos,Player p,BlockHitResult hit) {
            if (level instanceof ServerLevel server && !p.isSpectator()) {
                if (!summon(server,pos,p)) p.displayClientMessage(net.minecraft.network.chat.Component.literal("灵蝶祠 · 需要非和平难度与祭坛上方的空地"),true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    });

    static boolean summon(ServerLevel level,BlockPos pos,Player p) {
        if(!level.getBlockState(pos).is(ALTAR.get()) || level.getDifficulty()==Difficulty.PEACEFUL || !level.mayInteract(p,pos))return false;
        var boss=BOSS.get().create(level);
        if(boss==null)return false;
        boss.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,180,0);
        if(!level.noCollision(boss) || !level.addFreshEntity(boss))return false;
        level.setBlockAndUpdate(pos,Blocks.AMETHYST_BLOCK.defaultBlockState());
        if(!p.isCreative())boss.setTarget(p);
        return true;
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
        MOBS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->e.put(BOSS.get(),LingdieBoss.attributes().build()));
    }
    private ButterflyShrine(StructureSettings settings){super(settings);}
    @Override public StructureType<?> type(){return TYPE.get();}
    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x=context.chunkPos().getMiddleBlockX(), z=context.chunkPos().getMiddleBlockZ();
        int y=context.chunkGenerator().getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,context.heightAccessor(),context.randomState());
        if(y<48 || y+11>=context.heightAccessor().getMaxBuildHeight())return Optional.empty();
        BlockPos center=new BlockPos(x,y,z);
        return Optional.of(new GenerationStub(center,b->b.addPiece(new Dais(center))));
    }

    static final class Dais extends StructurePiece {
        Dais(BlockPos p){super(PIECE.get(),0,BoundingBox.fromCorners(p.offset(-12,-5,-12),p.offset(12,10,12)));}
        Dais(StructurePieceSerializationContext c,CompoundTag tag){super(PIECE.get(),tag);}
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext c,CompoundTag tag){}
        @Override public void postProcess(WorldGenLevel level,StructureManager manager,ChunkGenerator generator,RandomSource random,
                                          BoundingBox clip,ChunkPos chunk,BlockPos origin) {
            var center=boundingBox.getCenter().atY(boundingBox.minY()+5);
            for(int x=-12;x<=12;x++)for(int z=-12;z<=12;z++){
                if(x*x+z*z>150 || !clip.isInside(center.offset(x,0,z)))continue;
                for(int y=-5;y<=10;y++){
                    Block b=block(x,y,z);
                    if(b!=null)level.setBlock(center.offset(x,y,z),b.defaultBlockState(),2);
                }
            }
        }
        static Block block(int x,int y,int z) {
            int a=Math.abs(x),b=Math.abs(z),r=x*x+z*z;
            if(y<0)return r>150+12*y ? null:y==-1 ? Blocks.OBSIDIAN:Blocks.END_STONE_BRICKS;
            if(y==0){
                if(r>125 || r<6)return Blocks.PURPUR_BLOCK;
                // Mirrored forewings and hindwings inlaid into the floor.
                int wing=(a-4)*(a-4)+(z+3)*(z+3),tail=(a-3)*(a-3)+(z-3)*(z-3);
                if(wing<=12 || tail<=7)return wing==0 || tail==0 ? Blocks.SEA_LANTERN:Blocks.AMETHYST_BLOCK;
                return a==0 || r>102 ? Blocks.POLISHED_BLACKSTONE:Blocks.END_STONE_BRICKS;
            }
            if(r==0 && y==1)return ALTAR.get();
            if(a==7 && b==7 && y<=9)return y==9 ? Blocks.SEA_LANTERN:y%4==0 ? Blocks.AMETHYST_BLOCK:Blocks.PURPUR_PILLAR;
            if(Math.max(a,b)==7 && Math.min(a,b)<=7 && y==8)return Blocks.PURPUR_BLOCK;
            if(Math.max(a,b)==7 && Math.min(a,b)==6 && y==7)return Blocks.SEA_LANTERN;
            if(b==10 && a>=2 && a<=5 && y==9-a)return Blocks.AMETHYST_BLOCK;
            if(r>125 && Math.min(a,b)>2 && y==1)return Blocks.PURPUR_SLAB;
            return Blocks.AIR;
        }
    }
}
