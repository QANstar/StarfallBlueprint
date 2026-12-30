package cn.starfall.blueprint;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;
import static cn.starfall.blueprint.BestLegion.Kind.*;

@GameTestHolder("starfall_blueprint_legion")
@PrefixGameTestTemplate(false)
public final class BestB07GameTests {
    private static BestLegion titan(GameTestHelper h) {
        var u=BestLegion.ENTITIES.get(DELUGE).get().create(h.getLevel());
        u.setPos(h.absoluteVec(new Vec3(6.5,10,3.5)));u.yBodyRot=0;h.getLevel().addFreshEntity(u);return u;
    }
    private static void step(BestLegion u,int n) { for(int i=0;i<n;i++) { u.tickCount++;u.commander.tick(); } }
    private static void breakPart(GameTestHelper h,BestLegion u,int i,double x,double y,double z) {
        var end=u.position().add(x*u.getBbWidth(),y*u.getBbHeight(),z*u.getBbWidth());
        var result=u.plates.resolve(end.add(0,0,z<0?-6:6),end,BestOrdnance.Profile.STANDARD,300);
        h.assertTrue(result.losses().size()==1 && result.losses().getFirst().index()==i && Math.abs(result.losses().getFirst().amount()+result.hull()-300)<.01,"part budget "+i);
        u.plates.commit(result);h.assertTrue(u.plateBroken(i),"broken part "+i);
    }
    @GameTest(template="combat_arena",batch="b07_parts")
    public static void weaponsAndOrders(GameTestHelper h) {
        var u=titan(h);var w=h.getLevel();var ally=BestLegion.ENTITIES.get(RIVET_GUARD).get().create(w);
        ally.setPos(u.position().add(4,0,0));w.addFreshEntity(ally);
        var t=EntityType.IRON_GOLEM.create(w);t.setPos(u.position().add(0,0,10));w.addFreshEntity(t);u.setTarget(t);
        step(u,10);h.assertTrue(ally.squad.coordinated(t) && u.preparing(),"live command and telegraph");
        var ai=u.commander;h.assertTrue(ai.shots(1)==7 && ai.shots(2)==3 && ai.reload(3)==46,"intact weapons");
        breakPart(h,u,0,-.43,.55,.1);breakPart(h,u,1,.43,.55,.1);breakPart(h,u,2,.32,.87,.1);
        h.assertTrue(ai.shots(1)==3 && ai.shots(2)==1 && ai.reload(3)==90,"weapons degraded");
        Vec3 p=u.position().add(0,4.2,0);
        h.assertTrue(u.plates.resolve(p.add(0,0,-6),p,BestOrdnance.Profile.STANDARD,300).losses().isEmpty(),"array protected before assault");
        u.setHealth(560);u.advancePhase();breakPart(h,u,3,0,.75,-.35);
        h.assertTrue(!ally.squad.coordinated(t),"array loss immediately revokes orders");
        var tag=new CompoundTag();u.addAdditionalSaveData(tag);var copy=titan(h);copy.readAdditionalSaveData(tag);
        for(int i=0;i<4;i++) h.assertTrue(copy.plateBroken(i),"persistent part "+i);
        copy.discard();u.discard();ally.discard();t.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b07_phases")
    public static void phasesAndFinalFire(GameTestHelper h) {
        var u=titan(h);var w=h.getLevel();float before=u.getHealth();u.hurt(w.damageSources().magic(),120);
        h.assertTrue(Math.abs(before-u.getHealth()-102.4)<.1 && u.delugePhase()==1,"1200 effective hull");
        u.setHealth(600);u.advancePhase();u.heal(100);h.assertTrue(u.delugePhase()==2,"repair cannot reverse phase");
        u.setHealth(256);h.assertTrue(u.delugePhase()==2,"quarter boundary");u.setHealth(250);u.advancePhase();
        var c=u.position().add(0,u.getBbHeight()*.7,0);
        h.assertTrue(u.delugePhase()==3 && u.plates.resolve(c.add(0,0,6),c,BestOrdnance.Profile.STANDARD,10).hull()==15,"exposed central core");
        var bee=FurnaceWarden.DRONE.get().create(w);bee.fieldMode();bee.setPos(u.position().add(3,2,0));w.addFreshEntity(bee);
        for(int i=0;i<40;i++) { bee.tickCount++;bee.tick(); }h.assertTrue(u.getHealth()==250,"no late repairs");
        var t=EntityType.IRON_GOLEM.create(w);t.setPos(u.position().add(0,0,10));w.addFreshEntity(t);u.setTarget(t);step(u,16);
        var shots=w.getEntitiesOfClass(BestLegionRound.class,u.getBoundingBox().inflate(2),s->s.getOwner()==u);
        h.assertTrue(shots.size()==2,"overlapping fire");shots.forEach(BestLegionRound::discard);
        u.stagger(16);h.assertTrue(!u.acting() && u.getTarget()==null,"shield interruption");bee.discard();u.discard();t.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b07_cycle")
    public static void rotationAndShock(GameTestHelper h) {
        var u=titan(h);var w=h.getLevel();var t=EntityType.IRON_GOLEM.create(w);
        t.setPos(u.position().add(0,0,10));w.addFreshEntity(t);u.setTarget(t);
        for(int i=1;i<=3;i++) {
            for(int j=0;j<55 && !u.preparing();j++) step(u,1);
            h.assertTrue(u.preparing() && u.weapon()==i,"weapon order "+i);
            step(u,i==3?36:14);
            var box=u.getBoundingBox().inflate(2);
            h.assertTrue(w.getEntitiesOfClass(BestLegionRound.class,box,s->s.getOwner()==u).isEmpty(),"no early shot");
            step(u,1+4*(u.commander.shots(i)-1));
            var volley=w.getEntitiesOfClass(BestLegionRound.class,box,s->s.getOwner()==u);
            h.assertTrue(volley.size()==u.commander.shots(i) && u.recovering(),"volley count "+i);
            volley.forEach(BestLegionRound::discard);
        }
        u.setHealth(500);t.setPos(u.position().add(0,0,5));step(u,46);
        h.assertTrue(u.weapon()==4 && t.getHealth()==100,"assault shock warning");step(u,17);
        h.assertTrue(t.getHealth()<100 && u.recovering(),"shock connects after warning");
        t.discard();u.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b07_yard")
    public static void guardClaims(GameTestHelper h) {
        var w=h.getLevel();var pos=h.absolutePos(new BlockPos(6,10,6));var center=pos.offset(-12,0,-4);
        var clip=BoundingBox.fromCorners(pos.offset(-2,0,-2),pos.offset(2,6,2));var guards=new BestGarrison();
        guards.yard(w,clip,center);guards.yard(w,clip,center);var area=new AABB(pos).inflate(3);
        var spawned=w.getEntitiesOfClass(BestLegion.class,area);
        h.assertTrue(spawned.size()==1 && spawned.getFirst().kind()==DELUGE && spawned.getFirst().isPersistenceRequired(),"one persistent elite in clip");
        spawned.getFirst().discard();var tag=new CompoundTag();guards.save(tag);new BestGarrison(tag).yard(w,clip,center);
        h.assertTrue(w.getEntitiesOfClass(BestLegion.class,area).isEmpty(),"spent guard cannot respawn after reload");
        h.assertTrue(BestGarrison.NIGHT.equals(Set.of(SAW_SPIDER,RIVET_GUARD)) && Set.copyOf(BestGarrison.ROOMS.values()).equals(Set.of(SAW_SPIDER,RIVET_GUARD,THUNDER_MINE,SLAG_THROWER)),"spawn lists");
        for(var k:BestLegion.Kind.values()) { var e=BestLegion.ENTITIES.get(k).get().create(w);h.assertTrue(e.commander!=null || e.special!=null || e.squad!=null,"combat AI "+k); }
        h.succeed();
    }
}
