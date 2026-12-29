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

/** Accelerated, deterministic 60-second duty cycles; no client packets or wall-clock timing. */
@GameTestHolder("starfall_blueprint_duty")
@PrefixGameTestTemplate(false)
public final class BestDutyGameTests {
    private enum Duty { SPRINT, MINE, PULSE, FUSION }
    private static final int TICKS=1200;

    @GameTest(template="combat_arena")
    public static void mechDutyCycles(GameTestHelper h) {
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
        try {
            for(var duty:Duty.values())run(h,pilot,duty);
        } finally { channel.finishAndReleaseAll(); }
        h.succeed();
    }

    private static void run(GameTestHelper h,ServerPlayer pilot,Duty duty) {
        var level=h.getLevel();
        var type=switch(duty){case FUSION->BestMechs.UNIVERSAL_TYPE;case PULSE->BestMechs.COMBAT_TYPE;default->BestMechs.TYPE;};
        var m=type.get().create(level);
        var base=h.absolutePos(new BlockPos(5,1,4));
        var tag=m.stateTag();
        tag.putInt("Energy",duty==Duty.FUSION?0:10_000_000);
        if(duty==Duty.FUSION)tag.putString(BestMechCores.STATE,BestMechCores.FUSION);
        m.loadState(tag);
        if(duty==Duty.FUSION)m.cargo().setItem(0,CatalogueContent.stack(BestMechPowerSystems.FUEL,1));
        if(duty==Duty.PULSE)m.rack().setItem(BestMechEntity.RACK_LASER,CatalogueContent.stack(BestMechCombatSystems.LASER,1));
        m.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);
        level.addFreshEntity(m);
        int initial=m.energy(),events=0;
        double distance=0,damage=0;
        var target=net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        BlockPos rock=null;
        try {
            if(duty!=Duty.FUSION) {
                pilot.moveTo(m.getX(),m.getY(),m.getZ(),0,0);
                h.assertTrue(pilot.startRiding(m,true),"Mount "+duty);
                pilot.setPlayerInput(0,0,false,false);
                m.positionRider(pilot);
                if(duty==Duty.MINE)m.selectGear(pilot,1,9);
                if(duty==Duty.PULSE){
                    m.selectGear(pilot,2,16);
                    target.setNoAi(true);target.setNoGravity(true);
                    target.moveTo(pilot.getX(),pilot.getEyeY()-1,pilot.getZ()+6,0,0);
                    level.addFreshEntity(target);
                }
            }
            for(int i=0;i<TICKS;i++) {
                if(duty==Duty.SPRINT) {
                    // Reuse a flat runway, excluding each teleport from distance.
                    if(i%5==0){m.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);m.setDeltaMovement(Vec3.ZERO);}
                    pilot.setPlayerInput(0,1,false,false);
                    m.setPilotInput(pilot,BestMechEntity.INPUT_SPRINT);
                }
                var before=m.position();int charge=m.energy();
                m.tick();
                if(duty!=Duty.FUSION)m.positionRider(pilot);
                switch(duty) {
                    case SPRINT -> {double step=m.position().subtract(before).horizontalDistance();distance+=step;if(step>1e-5)events++;}
                    case MINE -> {
                        rock=BlockPos.containing(pilot.getEyePosition().add(0,0,4));
                        if(level.isEmptyBlock(rock))level.setBlockAndUpdate(rock,Blocks.STONE.defaultBlockState());
                        if(m.work(pilot)&&level.isEmptyBlock(rock))events++;
                    }
                    case PULSE -> {
                        if(target.invulnerableTime>0)target.invulnerableTime--;
                        float hp=target.getHealth();
                        if(m.fireWeapon(pilot))events++;
                        damage+=hp-target.getHealth();target.setHealth(hp);
                    }
                    case FUSION -> {if(m.energy()>charge)events++;}
                }
            }
            com.mojang.logging.LogUtils.getLogger().info("BEST_DUTY {} events={} deltaXH={} distance={} damage={}",duty,events,m.energy()-initial,distance,damage);
            h.assertTrue(events>10 && m.energy()!=initial,"Duty must perform sustained paid work: "+duty);
            if(duty==Duty.PULSE)h.assertTrue(damage>0,"Laser hits with paid energy");
            if(duty==Duty.SPRINT)h.assertTrue(distance>600 && m.ready(0),"Sustained movement");
            if(duty==Duty.FUSION)h.assertTrue(m.energy()==24_000_000 && m.powerSystems().fusionFuelTicks()==10_800,"Paid fusion output");
            if(duty==Duty.MINE){
                var fresh=m.stateTag();fresh.putInt("DrillCooldown",0);m.loadState(fresh);
                m.selectGear(pilot,1,9);
                for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)level.setBlockAndUpdate(rock.offset(x,y,0),Blocks.STONE.defaultBlockState());
                int power=m.energy();
                h.assertTrue(m.work(pilot) && power-m.energy()==9*m.actionEnergy(m.workCost()),
                        "Nine blocks pay nine energy charges, delta="+(power-m.energy()));
            }
        } finally {
            if(rock!=null)level.removeBlock(rock,false);
            pilot.stopRiding();m.discard();target.discard();
        }
    }
}
