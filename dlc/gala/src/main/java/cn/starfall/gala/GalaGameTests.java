package cn.starfall.gala;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class GalaGameTests {
    @GameTest(template="combat_arena")
    public static void directorRecovery(GameTestHelper h) {
        var level=h.getLevel();
        var pos=Vec3.atCenterOf(h.absolutePos(new BlockPos(6,4,6)));
        var area=new net.minecraft.world.phys.AABB(pos,pos).inflate(2);
        var operator=h.makeMockPlayer(GameType.CREATIVE);
        operator.setPos(pos);
        var plan=new GalaDirector();
        long start=GalaClock.PREMIERE;
        h.assertTrue(plan.arm(level,pos,123,operator.getUUID(),start-60_000),"Book the stage");
        h.assertTrue(!plan.arm(level,pos,90,operator.getUUID(),start-59_000),"No double booking");
        var tag=plan.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());
        var loaded=GalaDirector.load(tag,level.registryAccess());
        loaded.advance(level,start-25_000);
        h.assertTrue(level.getEntitiesOfClass(GalaShow.class,area).isEmpty(),"Preload without playing early");
        loaded.advance(level,start+64_000);
        loaded.advance(level,start+64_100);
        var actors=level.getEntitiesOfClass(GalaShow.class,area);
        h.assertTrue(actors.size()==1 && actors.getFirst().getYRot()==123 && actors.getFirst().seconds()>=64,"One projection restored in phase");
        loaded.advance(level,start+105_000);
        h.assertTrue(!actors.getFirst().isRemoved() && loaded.near(pos),"Keep the live finale until stopped");
        h.assertTrue(loaded.stopOwned(level,operator) && actors.getFirst().isRemoved() && !loaded.near(pos),"Stop releases stage");
        var cancelled=GalaDirector.load(tag,level.registryAccess());
        h.assertTrue(cancelled.stopOwned(level,operator) && !cancelled.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess()).hasUUID("Owner"),"Cancel removes booking");
        var dispatcher=level.getServer().getCommands().getDispatcher();
        var source=level.getServer().createCommandSourceStack().withLevel(level);
        h.assertTrue(dispatcher.parse("gala play 92",source.withPermission(2)).getReader().getRemaining().isEmpty()
                && dispatcher.parse("gala play 105",source.withPermission(2)).getReader().canRead()
                && dispatcher.parse("gala stop",source.withPermission(0)).getReader().canRead(),"Bounded seek and operator permissions");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void premiereTiming(GameTestHelper h) {
        long midnight=java.time.Instant.parse("2026-12-31T16:00:00Z").toEpochMilli();
        long start=midnight-60_000;
        h.assertTrue(GalaClock.scheduled(start-1)==-1 && GalaClock.scheduled(start)==0,"Beijing 23:59 start");
        var viewer=new GalaClock();
        viewer.sample(-100,0);
        h.assertTrue(viewer.elapsed(99_999_999)==-1 && viewer.elapsed(100_000_000)==0,"No premature frame");
        var slow=new GalaClock();
        slow.sample(GalaClock.scheduled(start+175),0);
        h.assertTrue(slow.elapsed(59_825_000_000L)==60_000 && GalaClock.scheduled(midnight)==60_000,"Slow start retains midnight");
        h.assertTrue(GalaClock.scheduled(midnight+45_000)==GalaClock.RESUME_UNTIL,"Recovery window closes at 00:00:45");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void realtimeAudience(GameTestHelper h) {
        var server = new GalaClock();
        var front = new GalaClock();
        var late = new GalaClock();
        server.sample(0, 0);
        h.assertTrue(late.elapsed(0) < 0, "No opening frame before the spawn snapshot");
        for (int tick = 0; tick <= 1050; tick++) { // 10 TPS, independent JVM clock origins
            long now = tick * 100_000_000L;
            int ms = server.elapsed(now);
            front.sample(ms, now + 123_000_000L);
            if (tick == 587) late.sample(ms, now - 900_000_000L);
            if (tick == 590) late.sample(58_800, now - 900_000_000L);
            h.assertTrue(ms == tick * 100 && front.elapsed(now + 123_000_000L) == ms, "Real seconds at 10 TPS");
            if (tick >= 587) h.assertTrue(late.elapsed(now - 900_000_000L) == ms, "Late viewer stays in phase even without packets");
        }
        h.assertTrue(server.elapsed(110_000_000_000L) == 98_000, "Finale repeats without replaying the show");
        h.succeed();
    }

    @GameTest(template="combat_arena")
    public static void creativeReel(GameTestHelper h) {
        var level=h.getLevel();
        var pos=Vec3.atCenterOf(h.absolutePos(new BlockPos(4,2,4)));
        var hand=InteractionHand.MAIN_HAND;
        var reel=GalaShow.REEL.get();
        var viewer=h.makeMockPlayer(GameType.SURVIVAL);
        viewer.setPos(pos);
        viewer.setItemInHand(hand,reel.getDefaultInstance());
        var area=viewer.getBoundingBox().inflate(5);
        reel.use(level,viewer,hand);
        h.assertTrue(level.getEntitiesOfClass(GalaShow.class,area).isEmpty(),"Survival cannot play a transferred reel");
        var director=h.makeMockPlayer(GameType.CREATIVE);
        director.setPos(pos);
        director.setItemInHand(hand,reel.getDefaultInstance());
        reel.use(level,director,hand);
        reel.use(level,director,hand);
        var shows=level.getEntitiesOfClass(GalaShow.class,area);
        h.assertTrue(shows.size()==1 && !shows.getFirst().isPickable(),"One projection, no duplicate actors");
        var guest=h.makeMockPlayer(GameType.CREATIVE);
        guest.setPos(pos);
        guest.setItemInHand(hand,reel.getDefaultInstance());
        guest.setShiftKeyDown(true);
        reel.use(level,guest,hand);
        h.assertTrue(!shows.getFirst().isRemoved(),"Another player cannot stop the director's projection");
        director.setShiftKeyDown(true);
        reel.use(level,director,hand);
        h.assertTrue(shows.getFirst().isRemoved() && director.getItemInHand(hand).is(reel),"Stop without consuming the reel");
        h.succeed();
    }
}
