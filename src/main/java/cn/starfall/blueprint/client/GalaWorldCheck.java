package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in single-player QA in an isolated test world. */
@EventBusSubscriber(modid=StarfallBlueprint.ID,value=Dist.CLIENT)
public final class GalaWorldCheck {
    private static int ticks, index;
    private static final float[] TIMES={7,21,28,43,59,60.2f,63,69,78.1f,80.2f,83.2f,89,93,96,100,104};
    private static int lastSecond=-1;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static boolean side, started;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("starfall.galaCheck")) return;
        var mc=Minecraft.getInstance();
        if (!mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith("build/gala-world"))
            throw new IllegalStateException("Gala check needs an isolated game directory");
        if (++ticks>3600) {mc.stop(); return;}
        var server=mc.getSingleplayerServer();
        if (mc.level==null || mc.player==null || server==null || mc.getOverlay()!=null) return;
        var id=mc.player.getUUID();
        if (!started) {
            started=true;
            mc.options.hideGui=true;
            mc.options.pauseOnLostFocus=false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setScreen(null);
            server.execute(()->{
                var p=server.getPlayerList().getPlayer(id);
                p.setGameMode(GameType.CREATIVE);
                server.tickRateManager().setTickRate(10);
                p.serverLevel().setDayTime(17700);
                p.serverLevel().setWeatherParameters(6000,0,false,false);
                for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) {
                    p.level().setBlockAndUpdate(new BlockPos(x,169,z),Blocks.STONE.defaultBlockState());
                    p.level().setBlockAndUpdate(new BlockPos(x+39,169,z-23),Blocks.STONE.defaultBlockState());
                }
                p.teleportTo(0,170,0);
                p.setYRot(180);
                p.setXRot(-14);
                p.setItemInHand(InteractionHand.MAIN_HAND,GalaShow.REEL.get().getDefaultInstance());
                GalaShow.REEL.get().use(p.level(),p,InteractionHand.MAIN_HAND);
            });
        }
        var shows=mc.level.getEntitiesOfClass(GalaShow.class,mc.player.getBoundingBox().inflate(120));
        if (shows.isEmpty()) {
            if(index==TIMES.length) {
                LOG.info("GALA cleanup: projection removed after second {}",lastSecond);
                mc.stop();
            }
            return;
        }
        float age=shows.getFirst().seconds();
        if ((int)age != lastSecond) {
            lastSecond=(int)age;
            LOG.info("GALA second={} fps={} targetTPS={}",lastSecond,mc.getFps(),server.tickRateManager().tickrate());
        }
        boolean move=age>=26.5 && age<30 || age>=81.5 && age<85;
        if (move!=side) {
            side=move;
            server.execute(()->server.getPlayerList().getPlayer(id).teleportTo(move?39:0,170,move?-23:0));
        }
        mc.player.setYRot(side?150:180);
        mc.player.setXRot(-14);
        if(index<TIMES.length && age>=TIMES[index]) {
            Screenshot.grab(mc.gameDirectory,"gala-"+index+".png",mc.getMainRenderTarget(),ignored->{});
            index++;
        }
    }
}
