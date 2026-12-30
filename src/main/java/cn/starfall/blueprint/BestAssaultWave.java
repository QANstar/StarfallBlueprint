package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import static cn.starfall.blueprint.BestLegion.Kind.*;

/** Saved wave order plus a monotonic cursor; retries never reroll the unit being deployed. */
enum BestAssaultWave {
    SCOUT, FRONT, BREACH, SKY, SHELL, FLANK, REPAIR, COMMAND, FINAL;
    enum Unit {
        SAW(SAW_SPIDER), GUN(RIVET_GUARD), SAPPER(null), HAMMER(null), WING(RECON_WING), MINE(THUNDER_MINE),
        SLAG(SLAG_THROWER), AA(SKYLANCER), WALL(BASTION), DRILL(BORER), ART(SIEGE_CARRIER), BEE(null), ELITE(DELUGE);
        final BestLegion.Kind kind;
        Unit(BestLegion.Kind kind) { this.kind=kind; }
        EntityType<? extends Mob> type() {
            return switch(this) {
                case SAPPER -> SalvageBot.SAPPER.get();case HAMMER -> VaultGuard.HAMMER.get();case BEE -> FurnaceWarden.DRONE.get();
                default -> BestLegion.ENTITIES.get(kind).get();
            };
        }
        boolean capture() { return switch(this) { case SAW,SAPPER,HAMMER,MINE,WALL,DRILL,SLAG -> true;default -> false; }; }
    }
    static List<BestAssaultWave> plan(int tier,long seed) {
        var pool=new ArrayList<>(switch(tier) {
            case 1 -> List.of(SCOUT,FRONT,FLANK);
            case 2 -> List.of(SCOUT,FRONT,BREACH,FLANK,REPAIR);
            case 3 -> List.of(SCOUT,FRONT,BREACH,SKY,SHELL,FLANK,REPAIR);
            default -> throw new IllegalArgumentException("Invalid assault tier");
        });
        Collections.shuffle(pool,new Random(seed));
        if (tier==3) { pool.subList(5,7).clear();pool.add(COMMAND);pool.add(FINAL); }
        return List.copyOf(pool);
    }
    Component label() { return Component.translatable("assault.wave."+name().toLowerCase(Locale.ROOT)); }
    List<Unit> roster(int tier) {
        return switch(this) {
            case SCOUT -> tier==1?List.of(Unit.SAW,Unit.SAPPER,Unit.SAW):List.of(Unit.WING,Unit.SAW,Unit.SAW,Unit.GUN,Unit.SAPPER);
            case FRONT -> tier==1?List.of(Unit.HAMMER,Unit.SAPPER,Unit.GUN,Unit.SAW):List.of(Unit.WALL,Unit.GUN,Unit.GUN,Unit.SAPPER,Unit.SLAG);
            case BREACH -> List.of(Unit.MINE,Unit.SAW,tier==3?Unit.DRILL:Unit.HAMMER,Unit.MINE,Unit.SLAG);
            case SKY -> List.of(Unit.WING,Unit.AA,Unit.SAW,Unit.GUN,Unit.AA,Unit.SAPPER);
            case SHELL -> List.of(Unit.WING,Unit.ART,Unit.WALL,Unit.SAPPER,Unit.GUN,Unit.SAW);
            case FLANK -> tier==1?List.of(Unit.SAW,Unit.GUN,Unit.SAPPER,Unit.SAW):List.of(Unit.SAW,Unit.MINE,Unit.SAPPER,Unit.SLAG,Unit.GUN,Unit.SAW);
            case REPAIR -> List.of(Unit.WALL,Unit.BEE,Unit.SLAG,Unit.SAPPER,Unit.GUN);
            case COMMAND -> List.of(Unit.ELITE,Unit.WING,Unit.SAW,Unit.GUN,Unit.SAPPER,Unit.WALL,Unit.BEE);
            case FINAL -> List.of(Unit.ELITE,Unit.WALL,Unit.GUN,Unit.BEE,Unit.WING,Unit.DRILL,Unit.AA,Unit.SLAG,Unit.SAW,Unit.ART);
        };
    }
    static int percent(int n) { return n<=1?100:n==2?155:n==3?205:Math.min(400,250+30*(n-4)); }
    static int elitePercent(int n) { return Math.min(200,100+20*(n-1)); }
    List<Unit> budget(int tier,int players) {
        var base=roster(tier);var list=new ArrayList<>(base);
        var reinforcements=base.stream().filter(u->u!=Unit.ELITE && u!=Unit.BEE && u!=Unit.ART && u!=Unit.WING).toList();
        int size=(base.size()*percent(players)+99)/100;
        if (this==FINAL && players>=4) list.add(Unit.ELITE);
        for(int i=0;list.size()<size;i++) list.add(reinforcements.get(i%reinforcements.size()));
        return list;
    }
    static BlockPos landing(ServerLevel world,BlockPos center,double angle,int radius,Unit unit) {
        BlockPos column=center.offset((int)Math.round(Math.cos(angle)*radius),0,(int)Math.round(Math.sin(angle)*radius));
        if (!world.hasChunksAt(column.offset(-2,0,-2),column.offset(2,0,2))) return null;
        for(int dy=5;dy>=-5;dy--) {
            BlockPos p=column.above(dy);
            if (world.isOutsideBuildHeight(p.below()) || world.isOutsideBuildHeight(p.above(7))
                    || !world.getBlockState(p.below()).isFaceSturdy(world,p.below(),Direction.UP)) continue;
            if (unit==Unit.WING || unit==Unit.BEE) p=p.above(2);
            var box=unit.type().getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p));
            if (world.getWorldBorder().isWithinBounds(box) && world.noCollision(box) && !world.containsAnyLiquid(box)
                    && world.getEntitiesOfClass(LivingEntity.class,box.inflate(1)).isEmpty()
                    && world.getNearestPlayer(p.getX()+.5,p.getY(),p.getZ()+.5,7,false)==null) return p;
        }
        return null;
    }
}
