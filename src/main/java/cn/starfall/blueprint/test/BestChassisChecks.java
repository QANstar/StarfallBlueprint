package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.core.Direction;

final class BestChassisChecks {
    static void run(GameTestHelper h,String key) throws Exception {
        var level=h.getLevel();
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"DutyPilot");
        var pilot=new ServerPlayer(level.getServer(),level,profile,ClientInformation.createDefault());
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        pilot.connection=new ServerGamePacketListenerImpl(level.getServer(),connection,pilot,CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        pilot.setGameMode(GameType.SURVIVAL);
        for(int x=0;x<12;x++)for(int z=0;z<12;z++)h.setBlock(new BlockPos(x,0,z),Blocks.STONE);
        var pad=h.absolutePos(new BlockPos(5,0,3));
        pilot.moveTo(pad.getX()-4,pad.getY()+1,pad.getZ(),0,0);
        var stack=CatalogueContent.stack(key,1);
        if(stack.getItem() instanceof BestMechItem){
            var data=BestMechItem.state(stack);data.putInt("Energy",5_000_000);BestMechItem.setState(stack,data);
        }
        pilot.setItemInHand(InteractionHand.MAIN_HAND,stack);
        try {
            var ctx=new UseOnContext(pilot,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pad),Direction.UP,pad,false));
            h.assertTrue(stack.getItem().useOn(ctx).consumesAction() && stack.isEmpty(),"Deploy "+key);
            var unit=level.getEntitiesOfClass(Mob.class,new AABB(pad).inflate(3),e->e instanceof IndustrialMech || e instanceof BestMechEntity).getFirst();
            unit.tick(); unit.tick();
            h.assertTrue(pilot.startRiding(unit,true),"Mount "+key);unit.positionRider(pilot);
            if(unit instanceof IndustrialMech light) {
                light.selectMode(pilot,IndustrialMech.MODE_DEFEND);
                light.cargo().setItem(0,CatalogueContent.stack(IndustrialMech.RIVET,3));
                var cow=EntityType.COW.create(level);cow.moveTo(pilot.getX(),pilot.getEyeY()-.6,pilot.getZ()+6,0,0);level.addFreshEntity(cow);
                light.input(pilot,4);light.tick();
                h.assertTrue(cow.getHealth()==4 && light.cargo().getItem(0).getCount()==2,"Rivet hit: "+cow.getHealth()+" / "+light.cargo().getItem(0));
                var wall=BlockPos.containing(pilot.getEyePosition().add(0,0,3));level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
                for(int i=0;i<5;i++)light.tick();
                h.assertTrue(light.cargo().getItem(0).getCount()==2,"No early shot");
                light.input(pilot,4);light.tick();light.input(pilot,0);
                h.assertTrue(light.cargo().getItem(0).getCount()==1 && cow.getHealth()==4,"Six-tick repeat and cover");
                level.removeBlock(wall,false);cow.discard();
            } else {
                var m=(BestMechEntity)unit;
                if(m.supportsParkingSupport()) {
                    h.assertTrue(m.toggleSupport(pilot),"Begin anchor "+m.onGround());
                    var start=m.position();pilot.setPlayerInput(0,1,false,false);
                    for(int i=0;i<15;i++)m.tick();h.assertTrue(!m.supportDeployed(),"No early bonus");m.tick();m.tick();
                    h.assertTrue(m.supportDeployed() && m.position().distanceToSqr(start)<.001 && m.workCost()==3200,"Anchor at 16: "+m.stanceTicks()+"/"+m.position());
                    pilot.setPlayerInput(0,0,false,false);
                    var enemy=EntityType.ZOMBIE.create(level);enemy.moveTo(m.getX(),m.getY(),m.getZ()+4,0,0);level.addFreshEntity(enemy);
                    var source=new net.minecraft.world.damagesource.DamageSource(m.damageSources().generic().typeHolder(),enemy);
                    m.hurt(source,20);h.assertTrue(Math.abs(m.getHealth()-165.55)<.01,"Front plates: "+m.getHealth());
                    h.assertTrue(m.sweep(pilot) && !enemy.isAlive() && !m.sweep(pilot),"Sweep and cooldown: "+enemy.getHealth());enemy.discard();
                    h.assertTrue(m.toggleSupport(pilot),"Retract");for(int i=0;i<16;i++)m.tick();h.assertTrue(!m.supportDeployed(),"Retracted");
                } else if (BestMechProgression.COMBAT.equals(m.platformType())) {
                    float speed=m.movementSpeed();h.assertTrue(m.toggleSupport(pilot) && m.fireDeployed() && !m.toggleFlight(pilot) && Math.abs(m.movementSpeed()/speed-.35)<.001,"Fire stance");
                    m.rack().setItem(BestMechEntity.RACK_MACHINE_GUN,CatalogueContent.stack(BestMechCombatSystems.MACHINE_GUN,1));
                    m.cargo().setItem(0,CatalogueContent.stack(BestMechCombatSystems.ammunition(BestMechCombatSystems.MACHINE_GUN),32));m.selectGear(pilot,2,14);
                    for(int i=0;i<25;i++) {
                        h.assertTrue(m.fireWeapon(pilot) && m.combatSystems().cooldown()==4,"Deployed MG "+i+" / "+m.visualWeaponKey());
                        for(int t=0;t<4;t++)m.tick();
                    }
                    h.assertTrue(m.toggleSupport(pilot),"100 firing ticks");
                } else {
                    h.assertTrue(!m.toggleSupport(pilot),"No inherited stance");
                }
                h.assertTrue(m.ready(0),"Healthy chassis ready for travel");
            }
            for(int x=1;x<11;x++)for(int z=6;z<12;z++)h.setBlock(new BlockPos(x,1,z),Blocks.STONE);
            double y=unit.getY();pilot.setPlayerInput(0,1,false,false);
            for(int t=0;t<24 && unit.getZ()<pad.getZ()+4;t++)unit.tick();
            h.assertTrue(unit.getY()>y+.9 && unit.getZ()>pad.getZ()+3,"Cross one block: "+unit.position()+" from "+pad);
            pilot.setPlayerInput(0,0,false,false);for(int i=0;i<6;i++)unit.tick();unit.positionRider(pilot);pilot.stopRiding();
            unit.hurt(unit.damageSources().generic(),5000);
            if(unit instanceof BestMechEntity m) {
                h.assertTrue(m.wrecked(),"Wreck");
                pilot.setItemInHand(InteractionHand.MAIN_HAND,CatalogueContent.stack("steel",1));
                var method=BestMechEntity.class.getDeclaredMethod("repairWithSteel",ServerPlayer.class);method.setAccessible(true);method.invoke(m,pilot);
                h.assertTrue(!m.wrecked() && m.hullHealth()==5 && pilot.getMainHandItem().isEmpty(),"Steel repair");
                h.assertTrue(m.pack(pilot) && !m.pack(pilot),"Pack once");
            } else {
                var light=(IndustrialMech)unit;h.assertTrue(light.wrecked(),"Light wreck");
                pilot.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_INGOT));light.mobInteract(pilot,InteractionHand.MAIN_HAND);
                h.assertTrue(!light.wrecked() && light.getHealth()==15 && pilot.getMainHandItem().isEmpty(),"Iron repair");
                h.assertTrue(light.pack(pilot) && !light.pack(pilot),"Light pack once");
            }
            h.assertTrue(pilot.getInventory().countItem(CatalogueContent.item(key))==1,"Return single chassis");
        } finally { pilot.stopRiding();channel.finishAndReleaseAll(); }
        h.succeed();
    }
}
