package cn.starfall.blueprint;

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
        director.setShiftKeyDown(true);
        reel.use(level,director,hand);
        h.assertTrue(shows.getFirst().isRemoved() && director.getItemInHand(hand).is(reel),"Stop without consuming the reel");
        h.succeed();
    }
}
