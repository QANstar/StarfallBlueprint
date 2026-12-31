package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;
import static cn.starfall.blueprint.client.GalaFlight.*;

final class GalaShowRenderer extends EntityRenderer<GalaShow> {
    private static final ResourceLocation ARMOR = StarfallBlueprint.id("textures/models/armor/blackdog_exosuit.png");
    private static final int FULL = LightTexture.FULL_BRIGHT, OVERLAY = OverlayTexture.NO_OVERLAY;
    private final BlackDogArmorModel armor;
    private final BestMechModel[] mechs = new BestMechModel[3];

    GalaShowRenderer(EntityRendererProvider.Context context) {
        super(context);
        armor = new BlackDogArmorModel(context.bakeLayer(BlackDogArmorModel.LAYER));
        var suit = new CompoundTag();
        suit.putIntArray("ChassisTiers", new int[]{4,4,4,4,4,4,4,4});
        suit.putInt("Abilities", -1);
        armor.workstation(suit);
        for (int i=0; i<3; i++) {
            mechs[i] = new BestMechModel(context.bakeLayer(BestMechModel.LAYER));
            mechs[i].posePreview(BestMechModel.Platform.values()[i], 0);
        }
    }

    @Override public ResourceLocation getTextureLocation(GalaShow show) { return ARMOR; }

    @Override public void render(GalaShow show, float yaw, float partial, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        float t = show.seconds();
        if (t < 0 || t >= GalaShow.DURATION) return;
        pose.pushPose();
        // In stage coordinates +X is audience right, +Z points back toward the audience.
        pose.mulPose(Axis.YP.rotationDegrees(180 - show.getYRot()));
        pose.translate(0, 3, -90);
        if (planesVisible(t)) planes(pose, buffers, t);
        if (suitsVisible(t)) suits(pose, buffers, t);
        if (t > 62 && t < 103) cannons(pose, buffers, t);
        Vec3 eye=entityRenderDispatcher.camera.getPosition().subtract(show.position())
                .yRot((float)toRadians(show.getYRot()-180)).add(0,-3,90);
        new GalaEffects(new GalaMesh(pose, buffers, eye)).draw(t);
        if (t>89 && t<102) greeting(pose,buffers,t);
        pose.popPose();
    }

    private void greeting(PoseStack p,MultiBufferSource buffers,double t) {
        var font=getFont();
        String text="新 年 快 乐";
        double reveal=ease(89,92,t),fade=reveal*(1-ease(98,102,t));
        if(fade<.04) return;
        p.pushPose();
        p.translate(0,29+3*reveal,1);
        float scale=40f/font.width(text);
        p.scale(scale,-scale,-.01f);
        font.drawInBatch(text,-font.width(text)*.5f,-4,((int)(fade*255)<<24)|0xffe4a4,false,
                p.last().pose(),buffers,net.minecraft.client.gui.Font.DisplayMode.NORMAL,0,FULL);
        p.popPose();
    }

    static boolean planesVisible(double t) { return t < 35 || t >= 64 && t < 90; }
    static boolean suitsVisible(double t) { return t > 32 && t < 54 || t >= 66 && t < 91; }

    private static void planes(PoseStack p, MultiBufferSource b, float t) {
        double opacity=planeLight(t);
        var out = b.getBuffer(opacity<1 ? RenderType.entityTranslucent(PeregrineRenderer.TEXTURE)
                : RenderType.entityCutoutNoCull(PeregrineRenderer.TEXTURE));
        for (int side=-1; side<=1; side+=2) for (int i=0; i<4; i++) {
            Vec3 pos = plane(t, side, i);
            Vec3 travel = plane(t+.08, side, i).subtract(plane(t-.08,side,i));
            p.pushPose();
            p.translate(pos.x, pos.y, pos.z);
            p.mulPose(Axis.YP.rotation((float)atan2(-travel.x,-travel.z)));
            p.mulPose(Axis.XP.rotation((float)atan2(travel.y,travel.horizontalDistance())));
            p.mulPose(Axis.ZP.rotation((float)bank(t,side,i)));
            p.scale(-1.4f,-1.4f,1.4f);
            PeregrineModel.projection(p,out,FULL,opacity);
            p.popPose();
        }
    }

    private void suits(PoseStack p, MultiBufferSource b, float t) {
        var out = b.getBuffer(RenderType.entityTranslucent(ARMOR));
        for (int side=-1; side<=1; side+=2) for (int i=0; i<6; i++) {
            Vec3 pos = suit(t,side,i);
            double visibility=suitLight(t,i);
            if (visibility<=0) continue;
            Vec3 v=suit(t+.1,side,i).subtract(suit(t-.1,side,i));
            p.pushPose();
            p.translate(pos.x,pos.y+1.3,pos.z);
            p.mulPose(Axis.YP.rotation((float)atan2(v.x,v.z)));
            p.mulPose(Axis.ZP.rotationDegrees((float)(side*14*sin(.6*t+i*.4))));
            p.mulPose(Axis.XP.rotationDegrees((float)(35-28*atan2(v.y,v.horizontalDistance()))));
            p.scale(1.55f,-1.55f,-1.55f);
            armor.renderToBuffer(p,out,FULL,OVERLAY,((int)(visibility*255)<<24)|0xffffff);
            p.popPose();
        }
    }

    private void cannons(PoseStack p, MultiBufferSource b, float t) {
        var out = b.getBuffer(RenderType.entityTranslucent(BestMechModel.PALETTE_TEXTURE));
        for (int i=0; i<3; i++) {
            double age=t<74?t-66-i:t-78;
            double visibility=ease(62+i*.4,65+i*.4,t)*(1-ease(98+i*.45,102+i*.45,t));
            if(visibility<=0) continue;
            double salute=ease(84+i*.45,86+i*.45,t)*(1-ease(94+i*.3,97+i*.3,t));
            mechs[i].poseGala((float)(ease(-1.65,-.15,age)*(1-ease(.5,2.25,age))+.84*salute),
                    (float)(ease(-.04,.12,age)*(1-ease(.12,.65,age))));
            for (int side=-1; side<=1; side+=2) {
                p.pushPose();
                float scale = BestMechSize.SCALE * 1.4f;
                p.translate(side * (24 + 14 * i), 1.5 * scale, 0);
                p.scale(scale,-scale,-scale);
                mechs[i].renderToBuffer(p,out,FULL,OVERLAY,((int)(visibility*255)<<24)|0xffffff);
                p.popPose();
            }
        }
    }
}
