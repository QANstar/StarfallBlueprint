package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import static cn.starfall.blueprint.BestLegion.Kind.*;

/** One bit per authored slot, independent of chunk processing order and surviving entity count. */
final class BestGarrison {
    static final Set<BestLegion.Kind> NIGHT=Set.of(SAW_SPIDER,RIVET_GUARD);
    static void placements(RegisterSpawnPlacementsEvent event) {
        for (var kind:NIGHT) event.register(BestLegion.ENTITIES.get(kind).get(),SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,(type,level,reason,pos,rng)->
                        level.getLevel().dimension()==Level.OVERWORLD && level.getLevel().isNight() && level.canSeeSky(pos)
                        && Monster.checkMonsterSpawnRules(type,level,reason,pos,rng),RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
    static final Map<Integer,BestLegion.Kind> ROOMS=Map.of(5,SAW_SPIDER,13,RIVET_GUARD,23,THUNDER_MINE,37,SLAG_THROWER);
    record Post(int x,int y,int z,BestLegion.Kind kind) {}
    static final List<Post> YARD=List.of(new Post(-35,4,0,RECON_WING),new Post(35,4,4,RECON_WING),
            new Post(4,0,-35,RIVET_GUARD),new Post(-5,0,36,RIVET_GUARD),new Post(-34,0,5,SAW_SPIDER),new Post(34,0,-5,SAW_SPIDER),
            new Post(-22,0,4,BASTION),new Post(21,0,-4,SKYLANCER),new Post(3,0,23,SLAG_THROWER),new Post(-5,0,-23,BORER),
            new Post(-14,0,-4,SIEGE_CARRIER),new Post(12,0,4,DELUGE));
    private long used;
    BestGarrison() {}
    BestGarrison(CompoundTag tag) { used=tag.getLong("GuardSlots"); }
    synchronized void save(CompoundTag tag) { tag.putLong("GuardSlots",used); }
    void yard(WorldGenLevel level,BoundingBox clip,BlockPos center) {
        for(int i=0;i<YARD.size();i++) {
            var p=YARD.get(i);place(level,clip,center,i,center.offset(p.x,p.y,p.z),BestLegion.ENTITIES.get(p.kind).get());
        }
        place(level,clip,center,12,center.offset(-20,3,4),FurnaceWarden.DRONE.get());
        place(level,clip,center,13,center.offset(35,0,1),SalvageBot.SAPPER.get());
    }
    synchronized boolean place(WorldGenLevel level,BoundingBox clip,BlockPos center,int slot,BlockPos pos,EntityType<? extends Mob> type) {
        long bit=1L<<slot;
        if ((used&bit)!=0 || !clip.isInside(pos) || level.getDifficulty()==Difficulty.PEACEFUL
                || !level.getWorldBorder().isWithinBounds(pos) || level.isOutsideBuildHeight(pos)) return false;
        var mob=type.create(level.getLevel());if (mob==null) return false;
        if (mob instanceof FurnaceRepairDrone drone) drone.fieldMode();
        var point=Vec3.atBottomCenterOf(pos);mob.moveTo(point.x,point.y,point.z,0,0);
        mob.setPersistenceRequired();BestSquad.assign(mob,new UUID(0x4245535447554152L,center.asLong()),point);
        if (!level.addFreshEntity(mob)) return false;
        used|=bit;return true;
    }
}
