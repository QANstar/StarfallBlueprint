package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_b04")
@PrefixGameTestTemplate(false)
public final class BestB04GameTests {
    private record Rig(BestMechEntity hull, Player pilot) implements AutoCloseable {
        public void close() { pilot.stopRiding(); hull.discard(); }
        void shield() {
            hull.rack().setItem(BestMechEntity.RACK_SHIELD,CatalogueContent.stack(BestMechCombatSystems.SHIELD,1));
            hull.selectGear(pilot,2,BestPilotLayout.SHIELD);
        }
    }
    private static Rig rig(GameTestHelper h,int count,int x) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var knowledge=new CompoundTag(); knowledge.putBoolean("confluence",true);
        p.getPersistentData().put("BestModuleKnowledge",knowledge);
        var m=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
        var state=m.stateTag(); state.putInt("Energy",100_000_000); state.putInt("UpgradeMask",BestMechProgression.CHANGCHUAN);
        m.loadState(state); m.setHealth(m.getMaxHealth());
        if (count==0) m.toggleDrone(BestMechDrones.Kind.DEFENSE);
        if (count>1) m.rack().setItem(BestMechEntity.RACK_DEFENSE_DRONE,CatalogueContent.stack(BestMechCombatSystems.DEFENSE_DRONE,count-1));
        var at=h.absolutePos(new BlockPos(x,10,4));
        m.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0); h.getLevel().addFreshEntity(m);
        p.startRiding(m,true); p.moveTo(m.position()); p.setYRot(0); p.setXRot(0);
        h.assertTrue(m.qualifiedFor(p) && m.getControllingPassenger()==p,"qualified driver");
        return new Rig(m,p);
    }
    @GameTest(template="combat_arena",batch="b04_curve")
    public static void wardenCurve(GameTestHelper h) {
        var boss=FurnaceWarden.TYPE.get().create(h.getLevel());
        int[] pct={0,22,35,45,53,59,64,68,71,74};
        for(int n=0;n<=9;n++) try(var r=rig(h,n,5)) {
            var m=r.hull; boss.setPos(m.position().add(0,0,-10));
            int before=m.energy(); float hp=m.getHealth();
            var hit=boss.damageSources().mobAttack(boss);
            float raw=m.combatSystems().reduceDamage(hit,100);
            h.assertTrue(raw==100-pct[n] && before-m.energy()==2000*n,"curve and cost "+n+" got "+raw);
            h.assertTrue(m.hurt(hit,FurnaceBattle.RANGED_DAMAGE) && before-m.energy()==4000*n,"single hull payment "+n);
            h.assertTrue(!m.hurt(hit,FurnaceBattle.RANGED_DAMAGE) && before-m.energy()==4000*n,"rejected hit free "+n);
            System.out.println("B04 Warden 36 n="+n+" hpLoss="+(hp-m.getHealth())+" cost="+(before-m.energy())/2);
        }
        h.succeed();
    }
    // Fixed cadence benchmark, not a full encounter. Keep built-in maintenance but disable buffs.
    @GameTest(template="combat_arena",batch="b04_endurance",timeoutTicks=100)
    public static void wardenEndurance(GameTestHelper h) {
        var boss=FurnaceWarden.TYPE.get().create(h.getLevel());
        int last=0;
        for(int n:new int[]{0,1,4,9}) try(var r=rig(h,n,5)) {
            var m=r.hull; m.setNoGravity(true);m.toggleDrone(BestMechDrones.Kind.ATTACK);
            BestMechSupport.setChangchuanEnabled(m,false);
            int before=m.energy(),hits=0;var anchor=m.position();
            while(!m.wrecked() && hits<150) {
                // Direct tick() does not perform ServerLevel's tickCount increment. Hold the
                // rig stationary so repeated knockback cannot move it outside the test arena.
                for(int i=0;i<20;i++) {
                    m.setPos(anchor);m.setDeltaMovement(Vec3.ZERO);m.tickCount++;m.tick();
                }
                h.assertTrue(!m.isRemoved() && m.getControllingPassenger()==r.pilot,"rig remains mounted");
                boss.setPos(m.position().add(0,0,-10));
                float hp=m.hullHealth();
                h.assertTrue(m.hurt(boss.damageSources().mobAttack(boss),FurnaceBattle.RANGED_DAMAGE),"accepted periodic damage");
                h.assertTrue(m.hullHealth()<hp,"each hit removes structure: "+hp+" -> "+m.hullHealth());
                hits++;
            }
            h.assertTrue(m.wrecked() && hits>last,"survival increases with defense "+n+" hits="+hits);
            last=hits;
            System.out.println("B04 endurance n="+n+" hits="+hits+" energy="+(before-m.energy()));
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b04_pd")
    public static void interceptThresholds(GameTestHelper h) {
        var boss=FurnaceWarden.TYPE.get().create(h.getLevel());
        for(int tier:new int[]{2,5,8}) for(int n:new int[]{tier-1,tier,9}) try(var r=rig(h,n,5)) {
            var m=r.hull; Vec3 end=m.getBoundingBox().getCenter(),from=end.add(0,0,7);
            boss.setPos(from); int before=m.energy();
            var stop=BestDefense.intercept(boss,from,end,tier,36);
            h.assertTrue((stop!=null)==(n>=tier),"tier="+tier+" n="+n);
            int cost=n<tier?0:tier==2?2000:tier==5?4000:7200;
            h.assertTrue(before-m.energy()==cost,"single interception payment");
            if (n>=tier) {
                int delay=m.defenseDelay(); m.loadState(m.stateTag());
                h.assertTrue(delay>0 && m.defenseDelay()==delay && BestDefense.intercept(boss,from,end,tier,36)==null && before-m.energy()==cost,"reload preserves cooldown");
            }
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b04_pair")
    public static void bestProviderOnly(GameTestHelper h) {
        try(var weak=rig(h,4,3);var strong=rig(h,9,10)) {
            var target=BestMechs.COMBAT_TYPE.get().create(h.getLevel());target.setPos(weak.hull.position().add(3,0,3));h.getLevel().addFreshEntity(target);
            var boss=FurnaceWarden.TYPE.get().create(h.getLevel());boss.setPos(target.position().add(0,0,9));
            var hit=boss.damageSources().mobAttack(boss);
            h.assertTrue(target.combatSystems().reduceDamage(hit,100)==26 && weak.hull.energy()==100000000 && strong.hull.energy()==99982000,"one strongest provider");
            strong.hull.setIsolated(true);
            h.assertTrue(target.combatSystems().reduceDamage(hit,100)==47 && weak.hull.energy()==99992000,"fallback after isolation");
            target.discard();
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b04_shield")
    public static void shieldDirections(GameTestHelper h) {
        try(var r=rig(h,0,5)) {
            var m=r.hull;r.shield();Vec3 c=m.position();
            h.assertTrue(m.tryBlock(c.add(3,0,.3),20) && !m.tryBlock(c.add(10,0,.3),20) && !m.tryBlock(c.add(0,0,-5),20),"short flank only");
            float hp=m.getHealth();int before=m.energy();
            var boss=FurnaceWarden.TYPE.get().create(h.getLevel());boss.setPos(c.add(0,0,-10));
            h.getLevel().explode(boss,c.x,c.y+1,c.z+3,4,Level.ExplosionInteraction.NONE);
            h.assertTrue(m.getHealth()==hp && m.energy()<before,"front blast from rear owner");
            boss.setPos(c.add(0,0,10));before=m.energy();
            h.getLevel().explode(boss,c.x,c.y+1,c.z-3,4,Level.ExplosionInteraction.NONE);
            h.assertTrue(m.getHealth()<hp && m.energy()==before,"rear blast from front owner");
            var state=m.stateTag();state.putInt("Energy",1);m.loadState(state);r.shield();
            h.assertTrue(!m.tryBlock(c.add(0,0,5),36) && m.energy()==1,"insufficient energy");
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b04_support")
    public static void concurrentSupport(GameTestHelper h) {
        try(var r=rig(h,0,5)) {
            var m=r.hull; m.setHealth(100); r.pilot.setHealth(10);
            m.rack().setItem(BestMechEntity.RACK_MAINT_DRONE,CatalogueContent.stack(BestMechSupport.MAINTENANCE_DRONE,1));
            m.rack().setItem(BestMechEntity.RACK_HEAL_DRONE,CatalogueContent.stack(BestMechSupport.HEALING_DRONE,1));
            m.tickCount=40; m.setRepairBeam(true,m.position()); BestMechSupport.tick(m);
            h.assertTrue(m.getHealth()==100 && r.pilot.getHealth()==14 && m.energy()==99995200,"buff and healing continue; maintenance half speed");
            m.tickCount=80;BestMechSupport.tick(m);h.assertTrue(m.getHealth()==104,"half speed pulse");
            m.stopRepairBeam();m.tickCount=120;BestMechSupport.tick(m);h.assertTrue(m.getHealth()==108,"normal cadence restored");
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b04_transfer")
    public static void beamsAndReserve(GameTestHelper h) {
        try(var a=rig(h,0,4);var b=rig(h,0,7)) {
            var t=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());t.setPos(a.hull.position().add(1.5,0,8));h.getLevel().addFreshEntity(t);t.setHealth(50);
            for(var r:new Rig[]{a,b}) {
                r.pilot.setYRot((float)-Math.toDegrees(Math.atan2(t.getX()-r.hull.getX(),8)));
                r.hull.tickCount=3;h.assertTrue(BestMechSupport.sustainRepairBeam(r.hull,r.pilot,false),"acquire target");
            }
            int before=t.energy();
            for(var r:new Rig[]{a,b}) { r.hull.tickCount=4;BestMechSupport.sustainRepairBeam(r.hull,r.pilot,false); }
            h.assertTrue(Math.abs(t.getHealth()-55.33333)<.01 && t.energy()-before==26666,"two beams diminish: "+t.getHealth()+" / "+(t.energy()-before));
            h.assertTrue(a.hull.energy()==99985467 && BestMechSupport.transfer(t,a.hull,false)==0,"no energy creation or backflow");
            a.hull.setIsolated(true);h.assertTrue(!a.hull.repairBeaming(),"isolation clears beam");
            t.setHealth(0);h.assertTrue(!BestMechSupport.needsService(t) && !t.repairFromBeam(5,1000),"wreck stays wrecked");t.discard();
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b04_live")
    public static void liveWardenOrdnance(GameTestHelper h) {
        try(var r=rig(h,9,5)) {
            var m=r.hull; var center=m.getBoundingBox().getCenter();
            var boss=FurnaceWarden.TYPE.get().create(h.getLevel());boss.setPos(center.add(0,-6.5,14));
            h.getLevel().addFreshEntity(boss);
            var battle=boss.battle; battle.aim=center; battle.enter(FurnaceBattle.Move.CANNON,4);
            int before=m.energy();float hp=m.getHealth();
            for(int i=0;i<3;i++) battle.tick(h.getLevel());
            h.assertTrue(m.energy()==before,"telegraph is free");
            battle.tick(h.getLevel());
            h.assertTrue(m.energy()==before-7200 && m.defenseDelay()==3 && m.getHealth()==hp,"live cannon intercepted once");
            m.defenseDelay(0);r.shield();before=m.energy();
            var missile=BlackDogWeapons.MISSILE.get().create(h.getLevel());
            missile.setOwner(boss);missile.setPos(center.add(0,0,m.getBbWidth()*1.1+.3));missile.setDeltaMovement(0,0,-1.5);
            h.getLevel().addFreshEntity(missile);missile.tick();
            h.assertTrue(missile.isRemoved() && m.getHealth()==hp && m.defenseDelay()==0 && before-m.energy()==m.actionEnergy(350+40*36),"shield stops missile without drone bill");
            boss.discard();
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b04_clash")
    public static void borerClash(GameTestHelper h) {
        for(int duration:new int[]{40,76}) try(var r=rig(h,0,5)) {
            var m=r.hull;r.shield();
            var e=BestLegion.ENTITIES.get(BestLegion.Kind.BORER).get().create(h.getLevel());
            e.moveTo(m.getX(),m.getY(),m.getZ()+4,180,0);e.yBodyRot=180;
            e.setDeltaMovement(0,0,-.4);h.getLevel().addFreshEntity(e);
            h.assertTrue(m.startShieldRush(r.pilot,duration) && m.shieldRushing()==(duration==76) && e.staggered()==(duration==76),"head-on clash "+duration);
            e.discard();
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b04_break")
    public static void bastionAndPoise(GameTestHelper h) {
        try(var r=rig(h,0,5)) {
            var m=r.hull;r.shield();
            for(var kind:new BestLegion.Kind[]{BestLegion.Kind.BASTION,BestLegion.Kind.DELUGE}) {
                var e=BestLegion.ENTITIES.get(kind).get().create(h.getLevel());e.moveTo(m.getX(),m.getY(),m.getZ()+4,180,0);h.getLevel().addFreshEntity(e);
                for(int i=1;i<=4;i++) {
                    h.assertTrue(m.startShieldRush(r.pilot,76),"rush starts");m.cancelShieldRush(true);
                    h.assertTrue(e.staggered()==(kind==BestLegion.Kind.BASTION || i>=3),"stagger threshold "+kind+" "+i);
                    if(kind==BestLegion.Kind.BASTION) { h.assertTrue(!e.plateBroken(0),"temporary, not broken"); break; }
                    if(i==4) h.assertTrue(e.getPersistentData().getInt("BestPoise")==0,"lockout");
                }
                e.discard();
            }
        }
        h.succeed();
    }
}
