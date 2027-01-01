package cn.starfall.blueprint.client;

import cn.starfall.blueprint.ChargeStand;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;

final class ChargeStandRenderer implements BlockEntityRenderer<ChargeStand.Station> {
    ChargeStandRenderer(BlockEntityRendererProvider.Context context){}
    @Override public void render(ChargeStand.Station be,float partial,PoseStack pose,MultiBufferSource out,int light,int overlay){
        var item=be.item();
        if(item.isEmpty())return;
        var port=item.getCapability(Capabilities.EnergyStorage.ITEM);
        float t=(be.getLevel().getGameTime()%3600)+partial;
        pose.pushPose();
        pose.translate(.5,.79,.5);
        var v=out.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        boolean full=port!=null && port.getEnergyStored()>=port.getMaxEnergyStored();
        BlackDogBeamRenderer.ring(v,pose,Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,0,1),.34,.014,full?0x55ff91:0x4bdfff,.85f);
        pose.translate(0,.37+.04*Math.sin(t*.1),0);
        pose.mulPose(Axis.YP.rotationDegrees(t*2));
        pose.scale(.65f,.65f,.65f);
        Minecraft.getInstance().getItemRenderer().renderStatic(item,ItemDisplayContext.FIXED,light,overlay,pose,out,be.getLevel(),0);
        pose.popPose();
    }
}
