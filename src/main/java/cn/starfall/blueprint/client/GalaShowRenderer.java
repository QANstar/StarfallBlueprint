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
        float t = show.seconds(partial);
        if (t >= 90) return;
        pose.pushPose();
        // In stage coordinates +X is audience right, +Z points back toward the audience.
        pose.mulPose(Axis.YP.rotationDegrees(180 - show.getYRot()));
        pose.translate(0, 3, -90);
        if (planesVisible(t)) planes(pose, buffers, t);
        if (suitsVisible(t)) suits(pose, buffers, t);
        if (t >= 66 && t < 86) cannons(pose, buffers, t);
        Vec3 eye=entityRenderDispatcher.camera.getPosition().subtract(show.position())
                .yRot((float)toRadians(show.getYRot()-180)).add(0,-3,90);
        new GalaEffects(new GalaMesh(pose, buffers, eye)).draw(t);
        pose.popPose();
    }

    static boolean planesVisible(double t) { return t < 28 || t >= 72 && t < 86; }
    static boolean suitsVisible(double t) { return t >= 36 && t < 51 || t >= 72 && t < 86; }

    static Vec3 plane(double t, int side, int i) {
        double x, y, z;
        if (t < 36) {
            double spread = min(1, max(0, t / 10));
            x = 4 + i * 5 + spread * (15 + i * 5) + 4 * sin(t * .48);
            y = 19 + min(1, t / 8) * (23 - i * 3);
            z = -50 + t * 3 - i * 4;
            if (t > 23) x += (t - 23) * 14;
        } else {
            x = 5 + i * 11 + max(0, 78 - t) * 14 + max(0,t-78)*3 + max(0,t-82)*13;
            y = 50 - i + (t-78)*2.3;
            z = -20 + (t - 72) * 3 - i * 1.5;
        }
        return new Vec3(side*x, y, z);
    }

    static Vec3 suit(double t, int side, int i) {
        if (t < 60) {
            double dt = t - (38 + 4 * (i / 2));
            return new Vec3(side * (16 + i * 6 + 6 * sin(dt * .7)),
                    15 + 4 * (i % 2) + 2.1 * dt * dt, -9 + 3 * dt);
        }
        double x = 5 + i * 8 + max(0, 78 - t) * 11 + max(0, t - 82) * 15;
        return new Vec3(side * x, 22 + 5 * sin(i * .65 + (t - 78) * .8), -4 + (t - 78) * 2);
    }

    private static void planes(PoseStack p, MultiBufferSource b, float t) {
        var out = b.getBuffer(RenderType.entityCutoutNoCull(PeregrineRenderer.TEXTURE));
        for (int side=-1; side<=1; side+=2) for (int i=0; i<4; i++) {
            Vec3 pos = plane(t, side, i);
            Vec3 travel = plane(t+.05, side, i).subtract(pos);
            p.pushPose();
            p.translate(pos.x, pos.y, pos.z);
            p.mulPose(Axis.YP.rotation((float)atan2(-travel.x,-travel.z)));
            p.mulPose(Axis.XP.rotation((float)atan2(travel.y,travel.horizontalDistance())));
            p.mulPose(Axis.ZP.rotationDegrees((float)(side * 15 * sin(t * .7))));
            p.scale(-1.4f,-1.4f,1.4f);
            PeregrineModel.render(p,out,FULL,false);
            p.popPose();
        }
    }

    private void suits(PoseStack p, MultiBufferSource b, float t) {
        var out = b.getBuffer(RenderType.entityCutoutNoCull(ARMOR));
        for (int side=-1; side<=1; side+=2) for (int i=0; i<6; i++) {
            Vec3 pos = suit(t,side,i);
            if (pos.y > 65) continue;
            p.pushPose();
            p.translate(pos.x,pos.y+1.3,pos.z);
            p.mulPose(Axis.ZP.rotationDegrees(side * 18));
            p.mulPose(Axis.XP.rotationDegrees(t < 60 ? 48 : 25));
            p.scale(1.55f,-1.55f,-1.55f);
            armor.renderToBuffer(p,out,FULL,OVERLAY);
            p.popPose();
        }
    }

    private void cannons(PoseStack p, MultiBufferSource b, float t) {
        var out = b.getBuffer(RenderType.entityCutoutNoCull(BestMechModel.PALETTE_TEXTURE));
        for (int i=0; i<3; i++) {
            float age = t < 77 ? t - 66 - i : t - 78;
            mechs[i].poseActionPreview(max(0, age * 20));
            for (int side=-1; side<=1; side+=2) {
                p.pushPose();
                float scale = BestMechSize.SCALE * 1.4f;
                p.translate(side * (24 + 14 * i), 1.5 * scale, 0);
                p.scale(scale,-scale,-scale);
                mechs[i].renderToBuffer(p,out,FULL,OVERLAY,-1);
                p.popPose();
            }
        }
    }
}
