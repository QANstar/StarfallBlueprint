package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_rill_damage")
@PrefixGameTestTemplate(false)
public final class BestRillDamageGameTests {
    @GameTest(template="empty")
    public static void rillPilotDamageIsSharedOnce(GameTestHelper h) {
        var level=h.getLevel();
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"RillPilot");
        var p=new ServerPlayer(level.getServer(),level,profile,ClientInformation.createDefault());
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        p.connection=new ServerGamePacketListenerImpl(level.getServer(),connection,p,CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        var m=BestMechs.INDUSTRIAL.get().create(level);
        try {
            p.setGameMode(GameType.SURVIVAL);
            // A newly created ServerPlayer has a separate spawn-protection timer.
            p.setPos(h.absolutePos(new net.minecraft.core.BlockPos(1,1,1)).getCenter());
            for (int tick=0; tick<65; tick++) p.tick();
            h.assertTrue(m.getHealth()==100 && p.startRiding(m,true),"Mount full light chassis");
            var source=new net.minecraft.world.damagesource.DamageSource(
                    m.damageSources().generic().typeHolder(),EntityType.ZOMBIE.create(level));
            p.hurt(source,10);
            h.assertTrue(Math.abs(m.getHealth()-94.6f)<.001f && p.getHealth()==16,
                    "Expected pilot 16 and hull 94.6, got "+p.getHealth()+" / "+m.getHealth());
            h.assertTrue(!m.hurt(source,10) && Math.abs(m.getHealth()-94.6f)<.001f,"Do not hit hull twice");
        } finally { p.stopRiding(); m.discard(); channel.finishAndReleaseAll(); }
        h.succeed();
    }
}
