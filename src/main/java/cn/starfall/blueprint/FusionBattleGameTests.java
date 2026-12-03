package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class FusionBattleGameTests {
    @GameTest(template="combat_arena")
    public static void oneLandingAndOneVictoryPerSite(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(4,2,4));
        var ledger = FusionEncounter.get(level);
        var boss = ledger.start(level,center);
        h.assertTrue(boss != null && ledger.start(level,center)==null,"Two entrants must share one boss");
        for (int i=0;i<37;i++) boss.battle.tick(level);
        var state = new CompoundTag(); boss.addAdditionalSaveData(state);
        var restored = FurnaceWarden.TYPE.get().create(level);
        restored.readAdditionalSaveData(state);
        h.assertTrue(restored.battle.remaining==FurnaceBattle.DROP_TICKS-37 && center.equals(restored.battle.site),"Reload must preserve drop clock and site");
        var loaded = FusionEncounter.load(ledger.save(new CompoundTag(),level.registryAccess()),level.registryAccess());
        h.assertTrue(loaded.start(level,center)==null,"Reload must preserve site claim");
        for(int i=0;i<FurnaceBattle.DROP_TICKS-37;i++) boss.battle.tick(level);
        h.assertTrue(!boss.isNoAi() && boss.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(center))<.01,"Drop ends at the pad with combat enabled");
        level.setBlockAndUpdate(center,Blocks.AIR.defaultBlockState());
        boss.hurt(level.damageSources().genericKill(),10000);
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,boss.getBoundingBox().inflate(1));
        h.assertTrue(level.getBlockState(center).isAir() && drops.size()==6,"Victory scatters six stacks and leaves the pad intact");
        h.assertTrue(drops.stream().filter(d -> d.getItem().is(FurnaceWarden.CORE.get()) && d.isCurrentlyGlowing()).count()==1,"One glowing core");
        h.assertTrue(drops.stream().mapToInt(d -> d.getItem().getCount()).sum()==31,"Core plus thirty mech materials and parts");
        for (int tick=1; tick<60; tick++) boss.tickDeath();
        h.assertTrue(!boss.isRemoved() && boss.deathTime == 59, "Shutdown pose lasts until final beat");
        boss.tickDeath();
        h.assertTrue(boss.isRemoved(), "Shutdown clears the wreck at three seconds");
        ledger.victory(level,center,boss.getUUID(),boss.position());
        h.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,boss.getBoundingBox().inflate(1)).size()==6 && ledger.start(level,center)==null,"Victory cannot refill or retrigger");
        h.assertTrue(FusionEncounter.load(ledger.save(new CompoundTag(),level.registryAccess()),level.registryAccess()).start(level,center)==null,"Victory survives reload");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void meteorFalloff(GameTestHelper h) {
        var boss = h.spawn(FurnaceWarden.TYPE.get(),4,2,4);
        var pad = boss.position();
        boss.battle.origin = pad;
        for (int radius : new int[]{0, 12, 20, 25}) {
            var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            player.setPos(pad.add(radius,0,0));
            boss.battle.applyLanding(player);
            switch (radius) {
                case 0 -> h.assertTrue(!player.isAlive(), "Direct meteor hit defeats a full-health player");
                case 12 -> h.assertTrue(player.getHealth()>0 && player.getHealth()<20, "Midrange hit can be survived");
                case 20 -> h.assertTrue(player.getHealth()==20 && player.getDeltaMovement().x>0, "Outer shock pushes outward without damage");
                case 25 -> h.assertTrue(player.getHealth()==20 && player.getDeltaMovement().lengthSqr()==0, "Beyond the shock radius is safe");
            }
        }
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void lastPlayerRetreatAndRetry(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(4,2,4));
        var ledger = FusionEncounter.get(level);
        var boss = ledger.start(level, center);
        var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Pilot"), net.minecraft.server.level.ClientInformation.createDefault());
        player.setPos(center.getCenter());
        var squad = java.util.List.of(player);
        ledger.checkAttendance(level, squad, 10);
        player.setPos(center.getCenter().add(57,0,0));
        ledger.checkAttendance(level, squad, 20);
        player.setPos(center.getCenter());
        ledger.checkAttendance(level, squad, 110);
        ledger.checkAttendance(level, squad, 150);
        h.assertTrue(!boss.isRemoved(), "Returning survivor cancels the retreat timer");
        player.setHealth(0);
        ledger.checkAttendance(level, squad, 160);
        ledger.checkAttendance(level, squad, 259);
        h.assertTrue(!boss.isRemoved(), "Defeated team has a five second grace period");
        ledger.checkAttendance(level, squad, 260);
        h.assertTrue(boss.isRemoved() && !(level.getBlockEntity(center) instanceof ChestBlockEntity), "Retreat releases the pad without victory loot");
        var fresh = ledger.start(level, center);
        h.assertTrue(fresh != null && fresh.getHealth()==fresh.getMaxHealth() && fresh.battle.move==FurnaceBattle.Move.DROP, "Fresh challenge starts from air drop");
        player.setHealth(20); player.setPos(center.getCenter().add(57,0,0));
        ledger.checkAttendance(level,squad,300);
        ledger.checkAttendance(level,squad,400);
        h.assertTrue(fresh.isRemoved(), "Leaving the arena also resets the fight");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void threePhasesAndCounterplay(GameTestHelper h) {
        var level=h.getLevel(); var boss=h.spawn(FurnaceWarden.TYPE.get(),2,2,2);
        var target=h.spawn(EntityType.IRON_GOLEM,9,2,2); boss.setTarget(target);
        var battle=boss.battle; battle.cooldown=0; battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.CANNON,"Distant targets must receive a cannon warning");
        for(int i=0;i<32;i++) battle.tick(level);
        boss.setHealth(150); battle.cooldown=0; battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.REPAIR,"65 percent threshold must unlock repair");
        for(int i=0;i<30;i++) battle.tick(level);
        var drones=level.getEntitiesOfClass(FurnaceRepairDrone.class,boss.getBoundingBox().inflate(10),d->boss.getUUID().equals(d.owner));
        h.assertTrue(drones.size()==2,"Repair deploys two destructible drones");
        var turrets=level.getEntitiesOfClass(FurnaceTurret.class,boss.getBoundingBox().inflate(24),t->boss.getUUID().equals(t.owner));
        h.assertTrue(turrets.size()==4 && turrets.stream().map(t->t.blockPosition()).distinct().count()==4,"Four distinct firing positions");
        turrets.getFirst().hurt(level.damageSources().genericKill(),1000);
        battle.enter(FurnaceBattle.Move.REPAIR,1); battle.tick(level);
        h.assertTrue(level.getEntitiesOfClass(FurnaceTurret.class,boss.getBoundingBox().inflate(24),t->boss.getUUID().equals(t.owner)&&t.isAlive()).size()==3,"Destroyed turret stays down on repeat summon");
        for(int i=0;i<20;i++) drones.getFirst().tick();
        h.assertTrue(boss.getHealth()>150,"Surviving drone heals its owner");
        drones.getFirst().hurt(level.damageSources().genericKill(),100); h.assertTrue(!drones.getFirst().isAlive(),"Repair drone can be intercepted");
        boss.setHealth(60); battle.cooldown=0; battle.tick(level);
        if(battle.move!=FurnaceBattle.Move.LEAP) { for(int i=0;i<32;i++)battle.tick(level); battle.cooldown=0; battle.tick(level); }
        h.assertTrue(battle.move==FurnaceBattle.Move.LEAP,"Overload must launch the leap");
        for(int i=0;i<36;i++) battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.RING,"Landing emits shockwave");
        for(int i=0;i<24;i++) battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.EXPOSED && battle.remaining==60,"Three second counterattack window");
        boss.hurt(level.damageSources().generic(),4); h.assertTrue(boss.getHealth()==53,"Exposed core takes amplified damage");
        for(int i=0;i<60;i++) battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.READY && !boss.isNoAi(),"Boss recovers after exposure");
        h.succeed();
    }
}
