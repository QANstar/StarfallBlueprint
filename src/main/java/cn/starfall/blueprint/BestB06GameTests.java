package cn.starfall.blueprint;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static cn.starfall.blueprint.BestLegion.Kind.*;
import static cn.starfall.blueprint.BestOrdnance.Profile.STANDARD;

@GameTestHolder("starfall_blueprint_legion")
@PrefixGameTestTemplate(false)
public final class BestB06GameTests {
    private static BestLegion spawn(GameTestHelper h,BestLegion.Kind kind) {
        var e=BestLegion.ENTITIES.get(kind).get().create(h.getLevel());
        e.setPos(h.absoluteVec(new Vec3(6.5,10,3.5)));e.yBodyRot=0;h.getLevel().addFreshEntity(e);return e;
    }
    private static LivingEntity target(BestLegion unit,int distance) {
        var e=EntityType.IRON_GOLEM.create(unit.level());e.setPos(unit.position().add(0,0,distance));
        unit.level().addFreshEntity(e);unit.setTarget(e);return e;
    }
    private static void step(BestLegion e,int ticks) {
        for(int i=0;i<ticks;i++) { e.tickCount++;e.special.tick(); }
    }
    @GameTest(template="combat_arena",batch="b06_mine")
    public static void fuseAndCore(GameTestHelper h) {
        var mine=spawn(h,THUNDER_MINE);var victim=target(mine,2);
        step(mine,30);h.assertTrue(mine.special.volatileMine() && victim.getHealth()==100,"30 tick warning");
        Vec3 p=mine.getBoundingBox().getCenter();
        BestOrdnance.hit(h.makeMockPlayer(GameType.SURVIVAL),mine,100,STANDARD,p.add(0,0,4),p);
        h.assertTrue(!mine.isAlive() && victim.getHealth()==100,"core kill prevents secondary blast");mine.discard();
        var live=spawn(h,THUNDER_MINE);live.setTarget(victim);step(live,31);
        h.assertTrue(live.isRemoved() && victim.getHealth()<100,"fuse detonates once");victim.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b06_armor")
    public static void directionalPlates(GameTestHelper h) {
        var guard=spawn(h,BASTION);var rear=spawn(h,RIVET_GUARD);rear.setPos(guard.position().add(0,0,-2));
        var c=guard.getBoundingBox().getCenter();var front=c.add(0,0,6);
        h.assertTrue(BestLegionArmor.cover(rear,front,c.add(0,0,-2))==guard,"shield covers rear");
        h.assertTrue(guard.plates.resolve(c.add(4,0,-2),c,STANDARD,20).losses().isEmpty(),"flank bypasses plate");
        var hit=guard.plates.resolve(front,c,STANDARD,250);guard.plates.commit(hit);
        h.assertTrue(hit.hull()==70 && guard.staggered() && BestLegionArmor.cover(rear,front,c.add(0,0,-2))==null,"finite plate budget and break");
        var save=new CompoundTag();guard.plates.save(save);var copy=spawn(h,BASTION);copy.plates.load(save);
        h.assertTrue(copy.plateBroken(0),"broken plate persists");copy.discard();guard.discard();rear.discard();
        var slag=spawn(h,SLAG_THROWER);c=slag.getBoundingBox().getCenter();
        BestOrdnance.hit(h.makeMockPlayer(GameType.SURVIVAL),slag,16,STANDARD,c.add(0,0,-5),c);
        h.assertTrue(slag.plateBroken(0) && slag.staggered(),"rear tank rupture");slag.discard();
        var heavy=spawn(h,DELUGE);c=heavy.position().add(0,heavy.getBbHeight()*.7,0);
        var blast=heavy.plates.resolve(c.add(0,0,1.8),c,BestOrdnance.Profile.BLAST,100);
        double spent=blast.losses().stream().mapToDouble(loss->loss.amount()/1.5).sum();
        h.assertTrue(blast.losses().size()>=2 && Math.abs(blast.hull()+spent-100)<.01,"adjacent plates share blast budget");
        heavy.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b06_charge")
    public static void drillWall(GameTestHelper h) {
        var drill=spawn(h,BORER);var victim=target(drill,10);var pos=drill.blockPosition().offset(0,0,5);
        step(drill,32);h.assertTrue(drill.preparing(),"charge telegraph");
        for(int y=0;y<4;y++) h.getLevel().setBlockAndUpdate(pos.above(y),Blocks.STONE.defaultBlockState());
        step(drill,6);var save=new CompoundTag();drill.addAdditionalSaveData(save);
        h.assertTrue(save.getInt("ShieldStagger")==60 && victim.getHealth()==100 && h.getLevel().getBlockState(pos).is(Blocks.STONE),"wall jams without damage");
        var c=drill.getBoundingBox().getCenter();h.assertTrue(drill.plates.resolve(c.add(0,0,5),c,STANDARD,10).hull()==15,"exposed drive");
        drill.discard();victim.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b06_sky")
    public static void lockAndIntercept(GameTestHelper h) {
        var sky=spawn(h,SKYLANCER);var victim=target(sky,10);
        victim.setPos(victim.position().add(0,5,0));victim.setOnGround(false);victim.setDeltaMovement(.8,0,0);
        h.assertTrue(BestSquad.clear(victim,victim.position(),victim.position().add(0,-2.5,0)),"airborne test clearance");
        step(sky,10);h.assertTrue(sky.preparing(),"airborne lock starts");victim.setDeltaMovement(-.8,0,0);step(sky,1);
        h.assertTrue(sky.recovering(),"reversal loses lock");step(sky,40);
        var shots=h.getLevel().getEntitiesOfClass(BestLegionRound.class,sky.getBoundingBox().inflate(3));
        h.assertTrue(shots.size()==1,"one guided round after reacquisition");
        var shot=shots.getFirst();shot.tick();shot.hurt(sky.damageSources().playerAttack(h.makeMockPlayer(GameType.SURVIVAL)),1);
        h.assertTrue(shot.isRemoved() && victim.getHealth()==100,"intercept without blast");sky.discard();victim.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b06_shell")
    public static void frozenCoordinates(GameTestHelper h) {
        var gun=spawn(h,SIEGE_CARRIER);var world=h.getLevel();var zone=gun.getBoundingBox().inflate(5);
        step(gun,40);h.assertTrue(!gun.preparing() && world.getEntitiesOfClass(BestLegionRound.class,zone).isEmpty(),"no blind fire");
        var wing=spawn(h,RECON_WING);wing.squad.signal(gun.position().add(0,0,30),50);step(gun,10);
        h.assertTrue(gun.preparing(),"deploy on report");wing.discard();step(gun,20);
        var rounds=world.getEntitiesOfClass(BestLegionRound.class,zone);h.assertTrue(rounds.size()==1,"last report produces one shot");
        var shell=rounds.getFirst();for(int i=0;i<39;i++) shell.tick();
        h.assertTrue(!shell.isRemoved(),"40 tick arc");shell.tick();
        h.assertTrue(shell.isRemoved() && Math.abs(shell.getZ()-gun.getZ()-30)<.1,"fixed impact point");gun.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b06_field")
    public static void fieldLimitAndPulse(GameTestHelper h) {
        var tank=spawn(h,BASTION);tank.setHealth(200);var world=h.getLevel();
        var bees=new FurnaceRepairDrone[3];var data=new CompoundTag();data.putBoolean("FieldRepair",true);
        for(int i=0;i<3;i++) {
            var bee=FurnaceWarden.DRONE.get().create(world);bee.readAdditionalSaveData(data);bee.setPos(tank.position().add(i-1,2,3));world.addFreshEntity(bee);bees[i]=bee;
            h.assertTrue(bee.getHealth()==36 && bee.getArmorValue()==4,"field stats");
        }
        for(int t=0;t<32;t++) for(var bee:bees) { bee.tickCount++;bee.tick(); }
        h.assertTrue(tank.getHealth()==209,"two pulses per window: "+tank.getHealth());
        tank.getPersistentData().remove("FieldRepairNext0");tank.getPersistentData().remove("FieldRepairNext1");
        for(var bee:bees) { bee.interruptRepair();for(int i=0;i<60;i++) { bee.tickCount++;bee.tick(); }bee.discard(); }
        h.assertTrue(tank.getHealth()==209,"pulse suspends repairs");tank.discard();h.succeed();
    }
}
