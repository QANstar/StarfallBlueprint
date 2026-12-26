package cn.starfall.blueprint.client;

import cn.starfall.blueprint.WirelessPort;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

final class WirelessLabel implements BlockEntityRenderer<WirelessPort.Port> {
    private final Font font;
    WirelessLabel(BlockEntityRendererProvider.Context ctx) { font=ctx.getFont(); }

    @Override public void render(WirelessPort.Port port,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        String key=port.channelKey();
        if (key.length()<3) return;
        var mc=Minecraft.getInstance();
        Vec3 view=mc.gameRenderer.getMainCamera().getPosition().subtract(Vec3.atCenterOf(port.getBlockPos()));
        if (view.lengthSqr()>32*32) return;
        boolean icon=key.startsWith("i:");
        var direction=Direction.getNearest(view.x,0,view.z);
        if (view.y>0.5) {
            pose.pushPose();
            pose.translate(.5,1.006,.5);
            pose.mulPose(Axis.YP.rotationDegrees(-direction.toYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            label(port,key.substring(2),icon,pose,buffers);
            pose.popPose();
        }
        for (Direction side:Direction.Plane.HORIZONTAL) {
            if (view.dot(Vec3.atLowerCornerOf(side.getNormal()))<=.5) continue;
            pose.pushPose();
            pose.translate(.5,.53,.5);
            pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
            pose.translate(0,0,.507);
            label(port,key.substring(2),icon,pose,buffers);
            pose.popPose();
        }
    }
    private void label(WirelessPort.Port port,String value,boolean icon,PoseStack pose,MultiBufferSource buffers) {
        if (icon) {
            var id=ResourceLocation.tryParse(value);
            if (id==null) return;
            var stack=BuiltInRegistries.ITEM.get(id).getDefaultInstance();
            if (stack.isEmpty()) return;
            pose.translate(0,0,.026);
            pose.scale(.47F,.47F,.04F);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack,ItemDisplayContext.GUI,LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,pose,buffers,port.getLevel(),0);
            return;
        }
        var lines=font.split(Component.literal(value),96);
        int width=lines.stream().mapToInt(font::width).max().orElse(1);
        float scale=Math.min(.021F,Math.min(.85F/(width+4),.45F/(lines.size()*11)));
        // Font puts its backing quad at local +0.01 Z; put it behind the glyphs.
        pose.scale(scale,-scale,-.25F);
        float y=-lines.size()*5.5F;
        for (var line:lines) {
            font.drawInBatch(line,-font.width(line)*.5F,y,port.receiving()?0xffffc26a:0xff8bffed,false,
                    pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0xf010151e,LightTexture.FULL_BRIGHT);
            y+=11;
        }
    }
}
