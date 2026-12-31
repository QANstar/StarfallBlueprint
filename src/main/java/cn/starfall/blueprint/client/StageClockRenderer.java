package cn.starfall.blueprint.client;

import cn.starfall.blueprint.StageClock;
import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;

final class StageClockRenderer implements BlockEntityRenderer<StageClock.Panel> {
    private final Font font;
    StageClockRenderer(BlockEntityRendererProvider.Context ctx){font=ctx.getFont();}
    @Override public void render(StageClock.Panel panel,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        String text=panel.text;
        if(text.isEmpty()) return;
        boolean timer=panel.getBlockState().is(StarfallBlueprint.STAGE_TIMER.get());
        int color=!timer?0xffffebc4:text.equals("MISS")?0xffff7660:text.equals("0")?0xffffcc55:
                panel.paused?0xffffaf61:panel.running?0xffbafaff:0xff7699ad;
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-panel.getBlockState().getValue(StageClock.FACE).toYRot()));
        pose.translate(0,0,.503);
        int width=font.width(text);
        float scale=Math.min(.08f,.84f/width);
        pose.scale(scale,-scale,-.01f);
        font.drawInBatch(text,-width*.5f,-4,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
