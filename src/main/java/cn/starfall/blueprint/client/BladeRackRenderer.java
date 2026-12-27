package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;

final class BladeRackRenderer implements BlockEntityRenderer<BladeBench.Rack> {
    BladeRackRenderer(BlockEntityRendererProvider.Context context){}
    @Override public AABB getRenderBoundingBox(BladeBench.Rack rack){
        return new AABB(rack.getBlockPos()).inflate(1,.6,1);
    }
    @Override public void render(BladeBench.Rack rack,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var item=rack.item();
        var player=Minecraft.getInstance().player;
        if(item.isEmpty() || player==null)return;
        var state=rack.getBlockState();
        boolean wide=state.getValue(BladeBench.SIDE)==ChestType.LEFT;
        boolean forge=BladeBench.tempering(state);
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(BladeBench.FACING).toYRot()));
        if(wide)pose.translate(.5,0,0);
        if(item.is(NightKatana.SWORD.get())){
            float size=wide?.81f:.42f;
            var build=NightKatana.Build.read(item);
            var model=build.model(true);
            pose.translate((build.reach()?-.38:-.48)*size,wide?1.18:.59,wide?.09:.045);
            pose.mulPose(Axis.ZP.rotationDegrees(-90));
            pose.scale(size,size,size);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(22));
            KatanaMotion.renderSword(model,true,player,pose,buffers,light);
            pose.popPose();
            pose.translate(0,0,-.29);
            KatanaMotion.renderSaya(model,pose,buffers,light);
        }else{
            pose.translate(0,1.23,.06);
            pose.scale(.55f,.55f,.55f);
            Minecraft.getInstance().getItemRenderer().renderStatic(item,ItemDisplayContext.FIXED,
                    forge?LightTexture.FULL_BRIGHT:light,OverlayTexture.NO_OVERLAY,pose,buffers,rack.getLevel(),0);
        }
        pose.popPose();
    }
}
