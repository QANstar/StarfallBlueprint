package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_mech_combat")
@PrefixGameTestTemplate(false)
public final class BestMechFinalCombatGameTests {
    private static ServerPlayer pilot(GameTestHelper h) {
        var profile=new GameProfile(java.util.UUID.randomUUID(),"FinalCombatTest");
        var p=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),profile,ClientInformation.createDefault());
        var connection=new Connection(PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        p.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),connection,p,CommonListenerCookie.createInitial(profile,false));
        var knowledge=new CompoundTag(); knowledge.putBoolean("confluence",true); p.getPersistentData().put("BestModuleKnowledge",knowledge);
        return p;
    }
    private static void equipWeapon(BestMechEntity m, String key) {
        int slot = switch (key) {
            case BestMechCombatSystems.MELEE -> BestMechEntity.RACK_MELEE;
            case BestMechCombatSystems.MACHINE_GUN -> BestMechEntity.RACK_MACHINE_GUN;
            case BestMechCombatSystems.SNIPER -> BestMechEntity.RACK_SNIPER;
            case BestMechCombatSystems.LASER -> BestMechEntity.RACK_LASER;
            case BestMechCombatSystems.EXPLOSIVE -> BestMechEntity.RACK_EXPLOSIVE;
            default -> -1;
        };
        if (slot >= 0) m.rack().setItem(slot, CatalogueContent.stack(key, 1));
    }
    @GameTest(template="combat_arena")
    public static void finalWeaponsPayRealCosts(GameTestHelper h) {
        String[] weapons={BestMechCombatSystems.MELEE,BestMechCombatSystems.MACHINE_GUN,BestMechCombatSystems.SNIPER,BestMechCombatSystems.LASER,BestMechCombatSystems.EXPLOSIVE};
        int[] costs={500,500,500,500,500};
        int[] cooldowns={14,3,24,8,24};
        int[] slots={13,14,15,16,17};
        var p=pilot(h);
        for(int i=0;i<weapons.length;i++) {
            var mech=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
            var state=new CompoundTag(); state.putInt("Energy",100000); state.putFloat("Health",100); state.putInt("UpgradeMask",BestMechProgression.TIANPU);
            mech.loadState(state); equipWeapon(mech, weapons[i]);
            var pos=h.absolutePos(new BlockPos(3,1,3)); mech.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0); h.getLevel().addFreshEntity(mech);
            p.moveTo(mech.getX(),mech.getY()+2,mech.getZ(),0,0); p.startRiding(mech,true); mech.positionRider(p); p.setYRot(0); p.setXRot(0);
            mech.selectGear(p, 2, slots[i]);
            String ammo=BestMechCombatSystems.ammunition(weapons[i]);
            h.assertTrue(mech.combatSystems().fire(p),"Final weapon fires: "+weapons[i]);
            h.assertTrue(mech.energy()==100000-costs[i]*4/5,"Only energy is charged: "+weapons[i]);
            h.assertTrue(mech.combatSystems().cooldown()==cooldowns[i],"Final cooldown: "+weapons[i]);
            if(!ammo.isEmpty()) h.assertTrue(mech.cargo().getItem(0).isEmpty(),"Final weapon needs no ammunition: "+weapons[i]);
            h.assertTrue(!mech.combatSystems().fire(p),"Cooldown prevents another shot: "+weapons[i]);
            p.stopRiding(); mech.discard();
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="sequential_launch")
    public static void sixTubesAndPilotExit(GameTestHelper h) {
        for (int count : new int[]{6,2}) {
            var p=pilot(h); var m=BestMechs.COMBAT_TYPE.get().create(h.getLevel());
            var state=new CompoundTag(); state.putInt("Energy",100000);
            m.loadState(state); equipWeapon(m, BestMechCombatSystems.EXPLOSIVE);
            var pos=h.absolutePos(new BlockPos(4,1,2)); m.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            h.getLevel().addFreshEntity(m);p.startRiding(m,true);m.positionRider(p);m.selectGear(p,2,17);
            m.cargo().setItem(0,CatalogueContent.stack(BestMechCombatSystems.EXPLOSIVE_ROUND,6));
            h.assertTrue(m.fireWeapon(p,true,false),"salvo starts");
            for (int i=1;i<=11;i++) {
                if(i==count*2) p.stopRiding();
                m.combatSystems().tick();
                int n=Math.min(count,1+i/2);
                h.assertTrue(m.firedTubes()==(1<<n)-1 && m.energy()==100000-1600*n && m.cargo().getItem(0).getCount()==6-n,"exact tube payment at tick "+i);
            }
            p.stopRiding();m.discard();
        }
        h.succeed();
    }

    @GameTest(template="combat_arena",batch="rail_area")
    public static void railSplashAndChargeSwitch(GameTestHelper h) {
        for (boolean over : new boolean[]{false,true}) {
            var p=pilot(h);var m=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
            var state=new CompoundTag();state.putInt("Energy",100000);state.putInt("UpgradeMask",BestMechProgression.TIANPU);m.loadState(state);
            if (m.isDroneEnabled(BestMechDrones.Kind.ATTACK)) m.toggleDrone(BestMechDrones.Kind.ATTACK);
            var pos=h.absolutePos(new BlockPos(4,1,2));m.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            h.getLevel().addFreshEntity(m);p.startRiding(m,true);m.positionRider(p);m.selectGear(p,2,18);
            p.moveTo(m.getX(),m.getY(),m.getZ(),0,0);
            var direct=h.spawn(net.minecraft.world.entity.EntityType.RAVAGER,new BlockPos(4,1,9)); direct.setNoAi(true);
            var side=h.spawn(net.minecraft.world.entity.EntityType.HUSK,new BlockPos(6,1,8)); side.setNoAi(true);
            var hidden=h.spawn(net.minecraft.world.entity.EntityType.HUSK,new BlockPos(2,1,8)); hidden.setNoAi(true);
            for(int z=6;z<=11;z++) for(int y=1;y<=7;y++) h.setBlock(new BlockPos(3,y,z),net.minecraft.world.level.block.Blocks.STONE);
            try {
                m.positionRider(p);
                var toTarget=direct.getBoundingBox().getCenter().subtract(p.getEyePosition());
                p.setYRot((float)Math.toDegrees(Math.atan2(-toTarget.x,toTarget.z)));
                p.setXRot((float)-Math.toDegrees(Math.atan2(toTarget.y,toTarget.horizontalDistance())));
                // Direct fire packets must not advance railgun charge; only server pilot tick charges.
                h.assertTrue(!m.fireWeapon(p,over,false),"direct packet cannot charge railgun");
                if (!over) m.combatSystems().toggleWeaponMode(p); // start on opposite mode first
                for(int i=0;i<8;i++) { m.setPilotInput(p, BestMechEntity.INPUT_SECONDARY); m.tick(); }
                m.combatSystems().toggleWeaponMode(p); // switch to target mode -> resets charge
                for(int i=1;i<(over?32:16);i++) { m.setPilotInput(p, BestMechEntity.INPUT_SECONDARY); m.tick(); }
                h.assertTrue(m.energy()==100000 && direct.getHealth()==direct.getMaxHealth(),
                        "changed mode requires fresh charge over="+over+" e="+m.energy()+" hp="+direct.getHealth()+"/"+direct.getMaxHealth()+" chg="+m.railgunChargeSynced());
                m.setPilotInput(p, BestMechEntity.INPUT_SECONDARY); m.tick();
                m.setPilotInput(p, 0);
                h.assertTrue(m.energy()==(over?95200:98000) && m.railDelay()==(over?54:30),
                        "charge cost and cooldown over="+over+" e="+m.energy()+" delay="+m.railDelay());
                h.assertTrue(direct.getHealth()<direct.getMaxHealth() && side.getHealth()<side.getMaxHealth() && hidden.getHealth()==hidden.getMaxHealth(),"direct, splash and cover "+over+" hp "+direct.getHealth()+"/"+side.getHealth()+"/"+hidden.getHealth());
            } finally { direct.discard();side.discard();hidden.discard();p.stopRiding();m.discard(); }
        }
        h.succeed();
    }

    @GameTest(template="combat_arena",batch="laser_interval")
    public static void laserChargeInterval(GameTestHelper h) {
        var p=pilot(h);var m=BestMechs.COMBAT_TYPE.get().create(h.getLevel());
        var state=new CompoundTag(); state.putInt("Energy",3840);m.loadState(state);
        var pos=h.absolutePos(new BlockPos(4,1,2));m.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(m);p.startRiding(m,true);m.positionRider(p);m.selectGear(p,2,16);
        for(int i=0;i<4;i++) {
            m.fireWeapon(p,true,false);
            h.assertTrue(m.energy()==(i<3?1920:0),"beam payment tick "+i);
            m.combatSystems().tick();
        }
        h.assertTrue(!m.fireWeapon(p,true,false),"no free beam at zero energy");
        p.stopRiding();m.discard();h.succeed();
    }

    @GameTest(template="combat_arena", batch="missile_cargo")
    public static void missileCargo(GameTestHelper h) {
        var mech=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
        var state=new CompoundTag(); state.putInt("Energy",100000);
        var data=new CompoundTag();
        data.putInt("MissileMode",-1); state.put(BestMechCombatSystems.STATE,data); mech.loadState(state); equipWeapon(mech, BestMechCombatSystems.EXPLOSIVE);
        var system=mech.combatSystems();
        h.assertTrue(system.missiles().code()==0,"Invalid mode restores manual blast");
        var pos=h.absolutePos(new BlockPos(4,1,2)); mech.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(mech); var p=pilot(h); p.startRiding(mech,true); mech.positionRider(p);
        mech.selectGear(p,2,17);
        system.cycleMissiles(p,true); system.cycleMissiles(p,false);
        h.assertTrue(system.missiles().cruise() && system.missiles().round()==BestMissileMode.Round.CLUSTER,"Select cruise cluster");
        var saved=mech.stateTag(); mech.loadState(saved);
        h.assertTrue(system.missiles().code()==5,"Mode survives reload");
        // Switch back to manual cluster (code 1) to test partial volley cargo payment without target lock.
        system.cycleMissiles(p,false);
        mech.cargo().setItem(0,Haijia.stack("hj_missile",5));
        h.assertTrue(system.currentAmmoCount()==0 && !system.fire(p) && mech.energy()==100000,"Wrong cargo cannot pay for launch");
        mech.cargo().setItem(1,Haijia.stack("hj_cluster_missile",2));
        h.assertTrue(system.currentAmmoCount()==2 && system.fire(p,true,false),"Partial volley launches");
        h.assertTrue(system.currentAmmoCount()==1 && mech.energy()==98400,"Second tube waits for its launch tick");
        for(int i=0;i<4;i++) system.tick();
        h.assertTrue(system.currentAmmoCount()==0 && mech.cargo().getItem(0).getCount()==5 && mech.energy()==96800,"Only two available rounds charged");
        p.stopRiding(); mech.discard(); h.succeed();
    }
    @GameTest(template="combat_arena", batch="missile_pulse")
    public static void pulseCruise(GameTestHelper h) {
        var mech=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
        var state=new CompoundTag(); state.putInt("Energy",100000); state.putInt("UpgradeMask",BestMechProgression.TIANPU);
        var data=new CompoundTag(); data.putInt("MissileMode",6);
        state.put(BestMechCombatSystems.STATE,data); mech.loadState(state); equipWeapon(mech, BestMechCombatSystems.EXPLOSIVE);
        var pos=h.absolutePos(new BlockPos(4,1,2)); mech.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(mech); mech.setNoGravity(true);
        var p=pilot(h); p.moveTo(mech.position()); h.getLevel().addNewPlayer(p); p.startRiding(mech,true); mech.positionRider(p);
        var mob=h.spawn(net.minecraft.world.entity.EntityType.HUSK,new BlockPos(7,1,8)); mob.setNoAi(true);
        mech.selectGear(p,2,17); p.setYRot(-24); p.setXRot(30);
        h.assertTrue(!mech.fireWeapon(p),"Cruise refuses launch before lock completes");
        for(int i=0;i<14;i++) mech.tick();
        h.assertTrue(mech.missileLocks().length>0 && mech.fireWeapon(p),"Cruise launch");
        h.runAfterDelay(24,()->{
            h.assertTrue(mob.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN) && mob.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING),"Off-axis hostile receives pulse");
            p.stopRiding(); p.discard(); mech.discard(); h.succeed();
        });
    }
    @GameTest(template="combat_arena",batch="blast_area")
    public static void blastArea(GameTestHelper h) { animalArea(h,4); }
    @GameTest(template="combat_arena",batch="cluster_area")
    public static void clusterArea(GameTestHelper h) { animalArea(h,5); }
    @GameTest(template="combat_arena",batch="pulse_area")
    public static void pulseArea(GameTestHelper h) { animalArea(h,6); }
    private static void animalArea(GameTestHelper h,int mode) {
        var mech=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
        var state=new CompoundTag(); state.putInt("Energy",100000); state.putInt("UpgradeMask",BestMechProgression.TIANPU);
        var data=new CompoundTag(); data.putInt("MissileMode",mode);
        state.put(BestMechCombatSystems.STATE,data); mech.loadState(state); equipWeapon(mech, BestMechCombatSystems.EXPLOSIVE);
        var pos=h.absolutePos(new BlockPos(4,1,2)); mech.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(mech); mech.setNoGravity(true);
        var p=pilot(h); p.moveTo(mech.position()); h.getLevel().addNewPlayer(p); p.startRiding(mech,true); mech.positionRider(p);
        var cow=h.spawn(net.minecraft.world.entity.EntityType.COW,new BlockPos(4,1,8)); cow.setNoAi(true);
        var sheep=h.spawn(net.minecraft.world.entity.EntityType.SHEEP,new BlockPos(6,1,8)); sheep.setNoAi(true);
        var protectedMob=h.spawn(net.minecraft.world.entity.EntityType.SHEEP,new BlockPos(2,1,8)); protectedMob.setNoAi(true);
        for(int y=1;y<=4;y++) for(int z=6;z<=9;z++) h.setBlock(new BlockPos(3,y,z),net.minecraft.world.level.block.Blocks.STONE);
        mech.selectGear(p,2,17); p.setYRot(0); p.setXRot(22);
        var combat=mech.combatSystems();
        h.assertTrue(!combat.cruiseTargets(p).contains(cow),"Neutral protected by default");
        combat.setFriendlyFire(true);
        var locks=combat.cruiseTargets(p);
        h.assertTrue(locks.contains(cow) && locks.contains(sheep) && !locks.contains(protectedMob),"Locks on visible animals only: "+locks);
        for(int i=0;i<14;i++) mech.tick();
        h.assertTrue(mech.fireWeapon(p),"Launch at animals");
        h.runAfterDelay(12,()->{
            h.assertTrue(cow.getHealth()<cow.getMaxHealth() && sheep.getHealth()<sheep.getMaxHealth(),"Direct and area damage on animals "+cow.getHealth()+"/"+sheep.getHealth());
            h.assertTrue(protectedMob.getHealth()==protectedMob.getMaxHealth(),"Wall blocks splash");
            p.stopRiding(); p.discard(); mech.discard(); h.succeed();
        });
    }
    @GameTest(template="combat_arena", batch="terrain_destruction")
    public static void terrainDestructionRequiresSwitch(GameTestHelper h) {
        var p=pilot(h); var mech=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
        var state=new CompoundTag(); state.putInt("Energy",100000); state.putInt("UpgradeMask",BestMechProgression.TIANPU);
        mech.loadState(state); equipWeapon(mech, BestMechCombatSystems.EXPLOSIVE);
        var pos=h.absolutePos(new BlockPos(4,1,2)); mech.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0); h.getLevel().addFreshEntity(mech);
        p.moveTo(mech.getX(),mech.getY(),mech.getZ(),0,0); h.getLevel().addNewPlayer(p); p.startRiding(mech,true); mech.positionRider(p); p.setYRot(0); p.setXRot(0);
        mech.setNoGravity(true); var block=BlockPos.containing(p.getEyePosition().add(0,0,3)); h.getLevel().setBlockAndUpdate(block,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        mech.selectGear(p,2,17);
        h.assertTrue(mech.fireWeapon(p),"Missile launches with terrain damage disabled");
        h.runAfterDelay(8, () -> {
            h.assertTrue(!h.getLevel().getBlockState(block).isAir(),"Terrain survives missile impact with switch off");
            mech.combatSystems().setTerrainDamage(true); var saved=mech.stateTag(); saved.putInt("WeaponCooldown",0); saved.getCompound(BestMechCombatSystems.STATE).putInt("Cooldown",0); saved.getCompound(BestMechCombatSystems.STATE).putInt("MissileCooldown",0); mech.loadState(saved);
            h.assertTrue(mech.combatSystems().terrainDamage(),"Terrain switch survives state roundtrip");
            h.assertTrue(mech.fireWeapon(p),"Missile launches with terrain damage enabled");
            h.runAfterDelay(8, () -> {
                h.assertTrue(h.getLevel().getBlockState(block).isAir(),"Terrain is broken after missile impact when enabled");
                p.stopRiding(); p.discard(); mech.discard(); h.succeed();
            });
        });
    }
    @GameTest(template="combat_arena")
    public static void friendlyBodyStopsShotWithoutCharge(GameTestHelper h) {
        var p=pilot(h); var mech=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
        var state=new CompoundTag(); state.putInt("Energy",100000); state.putFloat("Health",100); state.putInt("UpgradeMask",BestMechProgression.TIANPU);
        mech.loadState(state); equipWeapon(mech, BestMechCombatSystems.MACHINE_GUN);
        var pos=h.absolutePos(new BlockPos(3,1,3)); mech.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0); h.getLevel().addFreshEntity(mech);
        p.moveTo(mech.getX(),mech.getY()+2,mech.getZ(),0,0); p.startRiding(mech,true); mech.positionRider(p); p.setYRot(0); p.setXRot(0);
        var friend=net.minecraft.world.entity.EntityType.WOLF.create(h.getLevel()); friend.setTame(true,true); friend.setOwnerUUID(p.getUUID());
        var eye=p.getEyePosition(); friend.moveTo(eye.x,eye.y-.4,eye.z+2,0,0); h.getLevel().addFreshEntity(friend);
        float health=friend.getHealth();
        h.assertTrue(mech.combatSystems().fire(p) && friend.getHealth()==health && mech.energy()==99600,"Shot fires without friendly damage by default");
        mech.combatSystems().setFriendlyFire(true); var saved=mech.stateTag(); saved.putInt("WeaponCooldown",0); saved.getCompound(BestMechCombatSystems.STATE).putInt("Cooldown",0); mech.loadState(saved);
        h.assertTrue(mech.combatSystems().friendlyFire(),"Friendly fire survives state roundtrip");
        h.assertTrue(mech.combatSystems().fire(p) && friend.getHealth()<health && mech.energy()==99200,"Enabled friendly fire damages ally");
        friend.discard(); p.stopRiding(); mech.discard(); h.succeed();
    }
}
