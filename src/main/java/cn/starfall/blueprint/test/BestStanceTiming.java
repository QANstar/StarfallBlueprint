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

@GameTestHolder("starfall_blueprint_stance_timing")
@PrefixGameTestTemplate(false)
public final class BestStanceTiming {
    @GameTest(template="combat_arena")
    public static void timing(GameTestHelper h) {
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
        var pos=h.absolutePos(new BlockPos(5,1,4));
        var m=BestMechs.COMBAT_TYPE.get().create(level);
        var state=m.stateTag();state.putInt("Energy",5_000_000);m.loadState(state);
        m.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);level.addFreshEntity(m);
        var zombie=EntityType.ZOMBIE.create(level);
        try {
            pilot.moveTo(m.getX(),m.getY(),m.getZ(),0,0);pilot.startRiding(m,true);m.positionRider(pilot);m.tick();m.tick();
            m.rack().setItem(BestMechEntity.RACK_EXPLOSIVE,CatalogueContent.stack(BestMechCombatSystems.EXPLOSIVE,1));
            m.selectGear(pilot,2,17);m.combatSystems().cycleMissiles(pilot,false);
            zombie.moveTo(pilot.getX(),pilot.getEyeY()-1,pilot.getZ()+6,0,0);level.addFreshEntity(zombie);
            for(int ticks:new int[]{14,10}) {
                if(ticks==10)h.assertTrue(m.toggleSupport(pilot),"Deploy");
                for(int i=1;i<ticks;i++){m.tick();h.assertTrue(m.missileLocks().length==0,"No premature lock");}
                m.tick();h.assertTrue(m.missileLocks().length==1,"Lock at "+ticks);
                m.selectGear(pilot,0,0);m.tick();m.selectGear(pilot,2,17);
            }
            zombie.discard();m.toggleSupport(pilot);
            m.rack().setItem(BestMechEntity.RACK_SNIPER,CatalogueContent.stack(BestMechCombatSystems.SNIPER,1));
            m.selectGear(pilot,2,15);m.cargo().setItem(0,CatalogueContent.stack(BestMechCombatSystems.ammunition(BestMechCombatSystems.SNIPER),5));
            h.assertTrue(m.toggleSupport(pilot),"Sniper stance");int elapsed=0;
            for(int i=0;i<5;i++) {
                h.assertTrue(m.fireWeapon(pilot),"Fire sniper");
                while(m.combatSystems().cooldown()>0 && elapsed<200){elapsed++;m.tick();}
            }
            h.assertTrue(elapsed==120,"Five reloads: "+elapsed);
            h.assertTrue(m.toggleSupport(pilot) && m.toggleFlight(pilot),"Launch");
            int before=m.energy();for(int i=0;i<200;i++)m.tick();
            h.assertTrue(m.flying() && m.energy()<before,"200 powered flight ticks");
        } finally { pilot.stopRiding();m.discard();zombie.discard();channel.finishAndReleaseAll(); }
        h.succeed();
    }
}
