package cn.starfall.gala.client;

import cn.starfall.gala.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=GalaMod.ID, value=Dist.CLIENT)
public final class GalaClient {
    @SubscribeEvent public static void stripTint(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state,level,pos,index)->{
            var dye=state.getValue(StageStrip.COLOR);
            int rgb=dye==net.minecraft.world.item.DyeColor.WHITE?0xffe7ba:dye.getTextureDiffuseColor();
            if(!state.getValue(StageStrip.LIT)) rgb=(rgb&0xfcfcfc)>>2;
            return 0xff000000|rgb;
        }, GalaMod.STRIP.get());
    }
    @SubscribeEvent
    public static void renderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(GalaShow.TYPE.get(), GalaShowRenderer::new);
        event.registerBlockEntityRenderer(GalaMod.CLOCK_ENTITY.get(),StageClockRenderer::new);
    }
}
