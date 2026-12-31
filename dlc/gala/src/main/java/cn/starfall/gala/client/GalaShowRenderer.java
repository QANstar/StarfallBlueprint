package cn.starfall.gala.client;

import cn.starfall.gala.*;
import cn.starfall.blueprint.client.*;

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
import static cn.starfall.gala.client.GalaFlight.*;

final class GalaShowRenderer extends EntityRenderer<GalaShow> {
    private static final ResourceLocation ARMOR = StarfallBlueprint.id("textures/models/armor/blackdog_exosuit.png");
    private static final int FULL = LightTexture.FULL_BRIGHT, OVERLAY = OverlayTexture.NO_OVERLAY;
    private final BlackDogArmorModel armor;
    private final BlackDogArmorModel lead=solo();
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
        float elapsed=show.seconds();
        if (elapsed<0) return;
        float t=min(elapsed,GalaShow.HOLD);
        pose.pushPose();
        // In stage coordinates +X is audience right, +Z points back toward the audience.
        pose.mulPose(Axis.YP.rotationDegrees(180 - show.getYRot()));
        pose.translate(0, 3, -90);
        if (planesVisible(t)) planes(pose, buffers, t);
        GalaArena.flypast(pose,buffers,t);
        if (suitsVisible(t)) suits(pose, buffers, t);
        if(t>=79) landing(pose,buffers,t);
        if (t > MARCH_START) mechFormation(pose, buffers, t);
        Vec3 eye=entityRenderDispatcher.camera.getPosition().subtract(show.position())
                .yRot((float)toRadians(show.getYRot()-180)).add(0,-3,90);
        var camera=entityRenderDispatcher.camera;
        Vec3 view=Vec3.directionFromRotation(camera.getXRot(),camera.getYRot()).yRot((float)toRadians(show.getYRot()-180));
        new GalaEffects(new GalaMesh(pose, buffers, eye,view)).draw(elapsed);
        pose.popPose();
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
            if(side==1 && i==0 && t>=79)continue;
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

    private static BlackDogArmorModel solo(){
        var model=new BlackDogArmorModel(BlackDogArmorModel.layer(true).bakeRoot());
        model.young=false;
        for(var arm:java.util.List.of(model.leftArm,model.rightArm)) {
            arm.getChild("missile").visible=false;
            arm.getChild("turret").visible=false;
        }
        model.rightArm.getChild("laser").visible=model.rightArm.getChild("cannon").visible=false;
        model.body.getChild("cloak").visible=model.body.getChild("barrage").visible=false;
        return model;
    }

    private static void choreograph(BestMechModel mech,float lift,float kick,float phase,float amount,float spread,float punch){
        if(amount<=0){
            mech.poseCustom(lift,-1.22f*lift,kick,0,0,0,.5f*lift,0);
            return;
        }
        float swing=(float)sin(phase*2*PI);
        float down=.5f-.5f*(float)cos(phase*4*PI);
        mech.poseCustom(lift,-1.22f*lift,kick,phase,.9f*amount,1.25f*down*amount,.5f*amount,phase*20);
        mech.upperBody(.17f*swing*amount,18*swing*amount,amount*(.12f*down-.07f),
                amount*(.38f+.7f*punch)*(1-lift),amount*.69f*swing*(1-lift),amount*spread*(1-lift));
    }

    private void landing(PoseStack p,MultiBufferSource b,double t){
        Vec3 pos=GalaFlight.lead(t);
        double focus=ease(79,81.5,t), dive=focus*(1-ease(81.56,82,t));
        double crouch=ease(81.68,82.09,t)*(1-ease(83.35,84.72,t));
        double salute=ease(94,95,t)*(1-ease(97.5,99,t));
        float bend=(float)(1.19*crouch),scale=(float)(1.55+2.2*focus);
        float neckY=12-12*(float)cos(bend),neckZ=-12*(float)sin(bend);
        lead.body.setPos(0,neckY,neckZ);lead.body.xRot=bend;
        lead.head.setPos(0,neckY,neckZ);
        lead.head.xRot=(float)(.83*crouch*(1-ease(82.25,83.17,t))-.18*salute);
        lead.head.yRot=(float)(-.12*(1-focus)+.27*sin((t-84)*1.7)*ease(84,85,t));
        lead.leftLeg.xRot=(float)(-1.52*crouch-.39*dive);
        lead.leftLeg.getChild("lower").xRot=(float)(1.52*crouch+.76*dive);
        lead.rightLeg.xRot=(float)(.12*crouch+.33*dive);
        lead.rightLeg.getChild("lower").xRot=(float)(1.43*crouch+.35*dive);
        lead.leftLeg.zRot=(float)(-.23*focus);lead.rightLeg.zRot=(float)(.17*focus);
        lead.rightArm.setPos(-5,neckY+2*(float)cos(bend),neckZ+2*(float)sin(bend));
        lead.leftArm.setPos(5,lead.rightArm.y,lead.rightArm.z);
        lead.rightArm.xRot=(float)(.58*dive-.17*crouch-2.34*salute);
        lead.leftArm.xRot=(float)(.62*dive+1.35*crouch);
        lead.rightArm.zRot=(float)(.08+.47*dive+.28*salute);
        lead.leftArm.zRot=(float)(-.08-.65*dive-.64*crouch);
        double soles=12+6*cos(1.52*crouch)+6.58;
        p.pushPose();p.translate(pos.x,pos.y+1.3+(soles*scale/16-1.3)*focus,pos.z);
        Vec3 v=suit(79.1,1,0).subtract(suit(78.9,1,0));
        p.mulPose(Axis.YP.rotation((float)(atan2(v.x,v.z)*(1-focus)+.33*crouch)));
        p.mulPose(Axis.XP.rotation((float)(toRadians(35-28*atan2(v.y,v.horizontalDistance()))*(1-focus)+.46*dive)));
        p.scale(scale,-scale,-scale);
        lead.renderToBuffer(p,b.getBuffer(RenderType.entityTranslucent(ARMOR)),FULL,OVERLAY,((int)(255*(1-ease(98,101,t)))<<24)|0xffffff);
        p.popPose();
    }

    private void mechFormation(PoseStack p, MultiBufferSource b, float t) {
        var out = b.getBuffer(RenderType.entityTranslucent(BestMechModel.PALETTE_TEXTURE));
        float scale=BestMechSize.SCALE*1.3f;
        double shot=t<82?78:85+4*floor((t-83)/4);
        for (int i=0; i<MECHS_PER_SIDE; i++) {
            BestMechModel mech=mechs[i%mechs.length];
            double age=t-shot-.14*(i/2);
            double salute=ease(94+i*.2,95.4+i*.2,t);
            double lift=max(ease(-1.2,-.15,age)*(1-ease(.28,1.35,age)),.94*salute);
            for (int side=-1; side<=1; side+=2) {
                March entry=march(t,side,i);
                if(entry.opacity()<=0) continue;
                double dance=ease(80.4+i*.28,81.55+i*.28,t)*(1-ease(93,94.3,t));
                double phase=(t-81)/1.2-.16*i*(1-ease(85,87,t))+(side<0?.5:0);
                double spread=.24+.94*ease(84,86,t)*(.5+.5*cos(phase*4*PI));
                double punch=pow(max(0,cos(phase*4*PI)),3);
                if(entry.pace()>0) {
                    // Match the three leg rigs' stance travel in model pixels.
                    double stride=switch(i%3){case 0->4.5;case 1->6.5;default->6.2;};
                    float step=(float)(entry.distance()*.67*16/(2*stride*scale)+(side<0?.5:0));
                    mech.poseCustom(0,0,0,step,(float)entry.pace(),0,0,t*20);
                } else choreograph(mech,(float)lift,
                        t>=GalaShow.HOLD?0:(float)(ease(0,.12,age)*(1-ease(.12,.65,age))),
                        (float)phase,(float)dance,(float)spread,(float)punch);
                p.pushPose();
                p.translate(entry.position().x+dance*.85*sin(phase*2*PI),1.5*scale,entry.position().z);
                p.mulPose(Axis.YP.rotation((float)(entry.yaw()+dance*.32*sin(phase*2*PI))));
                p.scale(scale,-scale,-scale);
                mech.renderToBuffer(p,out,FULL,OVERLAY,((int)(entry.opacity()*255)<<24)|0xffffff);
                p.popPose();
            }
        }
    }
}
