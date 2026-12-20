package cn.starfall.blueprint.client;

import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientTickEvent;

final class FieldPreview extends Screen {
    private static int ticks;
    private FieldPreview() { super(Component.empty()); }
    static void previewTick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (mc.getOverlay()!=null) return;
        if (ticks==15 || mc.screen instanceof TitleScreen) mc.setScreen(new FieldPreview());
        if (++ticks==60 && mc.screen instanceof FieldPreview)
            Screenshot.grab(mc.gameDirectory,"field.png",mc.getMainRenderTarget(),ignored->{});
        if (ticks==82 && mc.screen instanceof FieldPreview)
            Screenshot.grab(mc.gameDirectory,"air-weapons.png",mc.getMainRenderTarget(),ignored->{});
        if (ticks>=95) mc.stop();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        g.fill(0,0,width,height,0xff1a252d);
        float scale=Math.min(width/320f,height/200f);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(width*0.5F,height*0.5F,0);
        pose.scale(scale,scale,scale);
        int x=-100;
        if (ticks>=70) {
            for (var kind:cn.starfall.blueprint.AirWeapons.Kind.values()) {
                var stack=cn.starfall.blueprint.Haijia.stack(kind.id,1);
                pose.pushPose();
                pose.translate(x,-8,0);
                pose.scale(5,5,5);
                g.renderItem(stack,-8,-8);
                pose.popPose();
                pose.pushPose();
                pose.translate(x,44,0);
                float labelScale=Math.min(0.85F,88F/font.width(stack.getHoverName()));
                pose.scale(labelScale,labelScale,1);
                g.drawCenteredString(font,stack.getHoverName(),0,0,0xffe4f7ff);
                pose.popPose();
                x+=100;
            }
            pose.popPose();
            return;
        }
        for (var layer:new ModelLayerLocation[]{WhiteDevilRenderer.LAYER,SalvageRenderer.SAPPER,SalvageRenderer.SENTRY}) {
            pose.pushPose();
            pose.translate(x,-46,120);
            pose.scale(48,48,-48);
            pose.mulPose(Axis.XP.rotationDegrees(-10));
            pose.mulPose(Axis.YP.rotationDegrees(25));
            var texture=StarfallBlueprint.id("textures/entity/"+layer.getModel().getPath()+".png");
            minecraft.getEntityModels().bakeLayer(layer).render(pose,g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(texture)),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            g.flush();
            pose.popPose();
            x+=100;
        }
        x=-110;
        for (String id:new String[]{"outpost_terminal","s02","power_cell","electric_engine"}) {
            var stack=BuiltInRegistries.ITEM.get(StarfallBlueprint.id(id)).getDefaultInstance();
            pose.pushPose();
            pose.translate(x,63,0);
            pose.scale(3,3,3);
            g.renderItem(stack,-8,-8);
            pose.popPose();
            x+=73;
        }
        pose.popPose();
    }
}
