package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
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
        h.assertTrue(boss.action()==FurnaceBattle.Move.LAND && boss.isNoAi(),"Impact holds a kneeling pose");
        for(int i=0;i<22;i++) boss.battle.tick(level);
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

    private static Player armoredPlayer(GameTestHelper h) {
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.setPos(h.absolutePos(new BlockPos(3,2,3)).getCenter());
        p.setItemSlot(EquipmentSlot.HEAD, Items.NETHERITE_HELMET.getDefaultInstance());
        p.setItemSlot(EquipmentSlot.CHEST, Items.NETHERITE_CHESTPLATE.getDefaultInstance());
        p.setItemSlot(EquipmentSlot.LEGS, Items.NETHERITE_LEGGINGS.getDefaultInstance());
        p.setItemSlot(EquipmentSlot.FEET, Items.NETHERITE_BOOTS.getDefaultInstance());
        p.tick();
        h.assertTrue(p.getArmorValue()==20 && p.getHealth()==20 &&
                p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS)==12,"Full netherite required");
        return p;
    }

    @GameTest(template="combat_arena")
    public static void netheriteDamage(GameTestHelper h) {
        var boss = h.spawn(FurnaceWarden.TYPE.get(),4,2,4);
        var melee = armoredPlayer(h);
        boss.doHurtTarget(melee);
        h.assertTrue(!melee.isAlive(),"One melee hit must defeat full netherite");
        var missile = BlackDogWeapons.MISSILE.get().create(h.getLevel());
        missile.setOwner(boss);
        for (var source : java.util.List.of(boss.damageSources().mobAttack(boss), boss.damageSources().thrown(missile,boss))) {
            var target = armoredPlayer(h);
            target.hurt(source,FurnaceBattle.RANGED_DAMAGE);
            h.assertTrue(Math.abs(target.getHealth()-2.432f)<.01f,"Expected 2.43 HP after first ranged hit, got "+target.getHealth());
            target.invulnerableTime=0;
            target.hurt(source,FurnaceBattle.RANGED_DAMAGE);
            h.assertTrue(!target.isAlive(),"Second ranged hit must defeat full netherite");
        }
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

    private static ServerPlayer challenger(GameTestHelper h, int index) {
        var level=h.getLevel();
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Raid"+index);
        var p=new ServerPlayer(level.getServer(),level,profile,ClientInformation.createDefault());
        var link=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(link);
        p.connection=new ServerGamePacketListenerImpl(level.getServer(),link,p,CommonListenerCookie.createInitial(profile,false));
        p.moveTo(h.absolutePos(new BlockPos(8,2,2+index)),0,0);
        level.addNewPlayer(p);
        return p;
    }

    @GameTest(template="combat_arena",batch="warden_party")
    public static void partyScalingAndLocks(GameTestHelper h) {
        var level=h.getLevel();
        var boss=h.spawn(FurnaceWarden.TYPE.get(),2,2,2);
        var battle=boss.battle;
        var party=new java.util.ArrayList<ServerPlayer>();
        try {
            h.spawn(EntityType.IRON_GOLEM,5,2,2);
            for(int n=1;n<=5;n++) {
                party.add(challenger(h,n));
                battle.refreshRoster(level.players());
                h.assertTrue(Math.abs(battle.incomingMultiplier()-(1-.08*Math.min(3,n-1)))<.001,"Player scaling and cap: "+n);
            }
            party.getLast().setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            float hp=boss.getHealth();
            boss.hurt(level.damageSources().generic(),25);
            h.assertTrue(Math.abs(boss.getHealth()-(hp-19))<.01,"Party mitigation applies to ordinary damage");
            boss.invulnerableTime=0;
            battle.enter(FurnaceBattle.Move.EXPOSED,1);
            boss.hurt(level.damageSources().generic(),4);
            h.assertTrue(Math.abs(boss.getHealth()-(hp-26))<.01,"Exposed core still takes full 175% damage");
            battle.tick(level);
            h.assertTrue(battle.cooldown==11,"Capped recovery reduction");
            var seen=new java.util.HashSet<Player>();
            for(int round=0;round<2;round++) {
                battle.origin=boss.position(); battle.aim=party.getFirst().position();
                battle.enter(FurnaceBattle.Move.BARRAGE,32);
                for(int i=0;i<4;i++) battle.tick(level);
                var saved=new CompoundTag(); battle.save(saved); battle.load(saved);
                for(int i=0;i<12;i++) battle.tick(level);
                var shots=level.getEntitiesOfClass(BlackDogMissile.class,boss.getBoundingBox().inflate(10),m->m.getOwner()==boss);
                h.assertTrue(shots.size()==6,"Six missiles after lock reload");
                for(var shot:shots) {
                    var target=shot.trackedTarget();
                    h.assertTrue(target instanceof Player && party.contains(target) && target!=party.getLast(),"Active players take priority over summons and creative observers");
                    h.assertTrue(shots.stream().filter(m->m.trackedTarget()==target).count()==2,"Two missiles per lock");
                    seen.add((Player)target); shot.discard();
                }
                for(int i=0;i<16;i++) battle.tick(level);
            }
            h.assertTrue(seen.size()==4,"Rotate through all four challengers");
            for(int i=1;i<4;i++) party.get(i).setPos(boss.position().add(60,0,0));
            for(int i=0;i<10;i++) battle.tick(level);
            h.assertTrue(battle.incomingMultiplier()==1,"Restore solo balance when others leave");
        } finally { party.forEach(Player::discard); }
        h.succeed();
    }

    @GameTest(template="combat_arena",batch="warden_wave")
    public static void groupWaveAndLostLock(GameTestHelper h) {
        var level=h.getLevel();
        var boss=h.spawn(FurnaceWarden.TYPE.get(),2,2,2);
        var battle=boss.battle;
        var left=h.spawn(EntityType.IRON_GOLEM,6,2,2);
        var right=h.spawn(EntityType.IRON_GOLEM,2,2,6);
        battle.aim=boss.position();
        battle.enter(FurnaceBattle.Move.RING,24);
        for(int tick=0;tick<24;tick++) {
            left.invulnerableTime=right.invulnerableTime=0;
            battle.tick(level);
        }
        h.assertTrue(left.getHealth()==left.getMaxHealth()-FurnaceBattle.RANGED_DAMAGE && right.getHealth()==left.getHealth(),
                "Wave strikes each defender exactly once even without damage immunity");
        battle.origin=boss.position(); battle.aim=left.position();
        battle.enter(FurnaceBattle.Move.BARRAGE,32);
        for(int tick=0;tick<4;tick++) battle.tick(level);
        right.discard();
        var late=h.spawn(EntityType.IRON_GOLEM,2,2,8);
        for(int tick=0;tick<12;tick++) battle.tick(level);
        var shots=level.getEntitiesOfClass(BlackDogMissile.class,boss.getBoundingBox().inflate(10),m->m.getOwner()==boss);
        h.assertTrue(shots.size()==3 && shots.stream().allMatch(m->m.trackedTarget()==left),
                "Only three missiles remain: no redirects to survivor or unwarned late arrival");
        shots.forEach(BlackDogMissile::discard);
        late.discard();
        h.succeed();
    }

    @GameTest(template="combat_arena",batch="warden_ordnance")
    public static void turretAndMissileHitDefenders(GameTestHelper h) {
        var level=h.getLevel();
        var boss=h.spawn(FurnaceWarden.TYPE.get(),2,2,2);
        var turret=h.spawn(FurnaceWarden.TURRET.get(),4,2,5);
        turret.owner=boss.getUUID(); turret.setNoGravity(true);
        var iron=h.spawn(EntityType.IRON_GOLEM,9,2,5);
        for(int i=0;i<56;i++) turret.tick();
        h.assertTrue(turret.getTarget()==iron && iron.getHealth()<iron.getMaxHealth(),"Turret acquires and hits defender");
        var nearby=h.spawn(EntityType.IRON_GOLEM,9,2,7);
        var missile=BlackDogWeapons.MISSILE.get().create(level);
        missile.setOwner(boss);
        missile.setPos(iron.position().add(-1.4,1,0));
        missile.setDeltaMovement(1.5,0,0);
        level.addFreshEntity(missile);
        iron.invulnerableTime=0;
        float before=iron.getHealth();
        missile.tick();
        h.assertTrue(missile.isRemoved() && iron.getHealth()<before,"Missile direct damage");
        h.assertTrue(nearby.getHealth()<nearby.getMaxHealth(),"Missile splash hits second defender");
        h.succeed();
    }

    @GameTest(template="combat_arena",batch="warden_defenders")
    public static void defendersAndBystanders(GameTestHelper h) {
        var level=h.getLevel();
        var boss=h.spawn(FurnaceWarden.TYPE.get(),2,2,2);
        var cow=h.spawn(EntityType.COW,4,2,2);
        var villager=h.spawn(EntityType.VILLAGER,4,2,3);
        var iron=h.spawn(EntityType.IRON_GOLEM,6,2,2);
        var snow=h.spawn(EntityType.SNOW_GOLEM,2,2,7);
        var battle=boss.battle;
        battle.cooldown=0; battle.tick(level);
        h.assertTrue(boss.getTarget()==iron && battle.move==FurnaceBattle.Move.SWEEP,"Select nearest defender, not civilians");
        for(int i=0;i<16;i++) battle.tick(level);
        h.assertTrue(iron.getHealth()<iron.getMaxHealth() && !snow.isAlive(),"Sweep damages both golems");
        h.assertTrue(cow.getHealth()==cow.getMaxHealth() && villager.getHealth()==villager.getMaxHealth(),"Bystanders unharmed");
        iron.discard();
        var replacement=h.spawn(EntityType.SNOW_GOLEM,6,2,2);
        battle.tick(level);
        h.assertTrue(boss.getTarget()==replacement,"Reacquire snow golem after target loss");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void threePhasesAndCounterplay(GameTestHelper h) {
        var level=h.getLevel(); var boss=h.spawn(FurnaceWarden.TYPE.get(),2,2,2);
        var target=h.spawn(EntityType.IRON_GOLEM,9,2,2);
        var battle=boss.battle; battle.cooldown=0; battle.tick(level);
        h.assertTrue(boss.getTarget()==target,"Auto-acquire iron golem without a player");
        h.assertTrue(battle.move==FurnaceBattle.Move.CANNON,"Distant targets must receive a cannon warning");
        h.assertTrue(battle.remaining==12,"Short cannon tell");
        for(int i=0;i<12;i++) battle.tick(level);
        h.assertTrue(target.getHealth()<target.getMaxHealth(),"Cannon hits iron golem");
        battle.cooldown=0; battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.BARRAGE,"Second attack launches barrage");
        double floor=boss.getY();
        for(int i=0;i<16;i++) battle.tick(level);
        var salvo=level.getEntitiesOfClass(BlackDogMissile.class,boss.getBoundingBox().inflate(5),m->m.getOwner()==boss);
        h.assertTrue(salvo.size()==6 && boss.getY()>floor+8,"Simultaneous six-missile launch at apex");
        salvo.forEach(m->m.discard());
        for(int i=0;i<16;i++) battle.tick(level);
        boss.setHealth(450); battle.cooldown=0; battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.REPAIR,"65 percent threshold must unlock repair");
        for(int i=0;i<30;i++) battle.tick(level);
        var drones=level.getEntitiesOfClass(FurnaceRepairDrone.class,boss.getBoundingBox().inflate(10),d->boss.getUUID().equals(d.owner));
        h.assertTrue(drones.size()==2,"Repair deploys two destructible drones");
        var turrets=level.getEntitiesOfClass(FurnaceTurret.class,boss.getBoundingBox().inflate(24),t->boss.getUUID().equals(t.owner));
        h.assertTrue(turrets.size()==7 && turrets.stream().map(t->t.blockPosition()).distinct().count()==7 && turrets.stream().allMatch(t->t.getMaxHealth()==80),"Seven reinforced firing positions");
        for(int i=0;i<42;i++) battle.tick(level);
        var saved=new CompoundTag(); battle.save(saved); battle.load(saved);
        h.assertTrue(battle.turrets.size()==7 && battle.move==FurnaceBattle.Move.HOVER,"Save preserves gun ownership and hover");
        battle.tick(level);
        h.assertTrue(level.getEntitiesOfClass(BlackDogMissile.class,boss.getBoundingBox().inflate(6),m->m.getOwner()==boss).size()==6,"Hover salvo repeats after reload");
        for(int i=0;i<6;i++) turrets.get(i).hurt(level.damageSources().genericKill(),1000);
        for(int i=0;i<64;i++) battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.HOVER && boss.getY()>floor+9 && battle.turrets.size()==1,"Last live gun keeps boss airborne");
        turrets.getLast().hurt(level.damageSources().genericKill(),1000);
        for(int i=0;i<37;i++) battle.tick(level);
        h.assertTrue(battle.move==FurnaceBattle.Move.READY && !boss.isNoGravity() && Math.abs(boss.getY()-floor)<.01,"Final gun triggers descent and recovery");
        battle.enter(FurnaceBattle.Move.REPAIR,1); battle.tick(level);
        h.assertTrue(level.getEntitiesOfClass(FurnaceTurret.class,boss.getBoundingBox().inflate(24),t->boss.getUUID().equals(t.owner)&&t.isAlive()).isEmpty(),"Destroyed turrets stay down");
        for(int i=0;i<20;i++) drones.getFirst().tick();
        h.assertTrue(boss.getHealth()>450,"Surviving drone heals its owner");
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

    @GameTest(template="combat_arena")
    public static void breachBudgetSharedByAttacks(GameTestHelper h) {
        var level=h.getLevel();
        var boss=h.spawn(FurnaceWarden.TYPE.get(),2,2,2);
        var center=h.absolutePos(new BlockPos(6,5,6));
        for(var pos:BlockPos.betweenClosed(center.offset(-2,-2,-2),center.offset(2,2,2)))
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        int first=boss.battle.breachSphere(level,center,3,17,center.getY()-2);
        int next=boss.battle.breachSphere(level,center,3,17,center.getY()-2);
        h.assertTrue(first==17 && next==7,"Default 24-block budget shared across simultaneous attacks");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void breachesPlayerWallsAndProtectsHardBlocks(GameTestHelper h) {
        var level = h.getLevel();
        var boss = h.spawn(FurnaceWarden.TYPE.get(), 2, 2, 2);
        var wall = h.absolutePos(new BlockPos(5, 4, 2));
        var obsidian = h.absolutePos(new BlockPos(5, 5, 2));
        var chest = h.absolutePos(new BlockPos(5, 6, 2));
        level.setBlockAndUpdate(wall, Blocks.COBBLESTONE.defaultBlockState());
        level.setBlockAndUpdate(obsidian, Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        h.assertTrue(boss.battle.canBreachBlock(level, wall), "Ordinary player walls are breachable");
        h.assertTrue(!boss.battle.canBreachBlock(level, obsidian), "Obsidian is protected from breaching");
        h.assertTrue(!boss.battle.canBreachBlock(level, chest), "BlockEntity containers are protected from breaching");
        var target = h.spawn(EntityType.IRON_GOLEM, 9, 2, 2);
        boss.setTarget(target);
        boss.battle.aim = wall.getCenter();
        boss.battle.enter(FurnaceBattle.Move.CANNON, 1);
        boss.battle.tick(level);
        h.assertTrue(level.getBlockState(wall).isAir(), "Piercing cannon blasts through ordinary player walls");
        h.assertTrue(level.getBlockState(obsidian).is(Blocks.OBSIDIAN) && level.getBlockState(chest).is(Blocks.CHEST),
                "Protected blocks remain intact");
        boss.discard(); target.discard();
        h.succeed();
    }
}
