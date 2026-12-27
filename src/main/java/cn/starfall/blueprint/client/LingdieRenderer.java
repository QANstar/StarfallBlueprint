package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import java.util.HashMap;
import java.util.UUID;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid=StarfallBlueprint.ID,value=Dist.CLIENT)
public final class LingdieRenderer extends EntityRenderer<LingdieBoss> {
    private static final ResourceLocation SKIN=StarfallBlueprint.id("textures/entity/lingdie.png");
    private static final ModelPart MODEL=model();
    private final ItemStack blade;
    LingdieRenderer(EntityRendererProvider.Context context) {
        super(context);
        var none=NightKatana.Fitting.NONE;
        blade=new NightKatana.Build(NightKatana.SPIRIT.get(),NightKatana.LONG.get(),none,none,none,Lingdie.Look.NATIVE).model(true);
    }
    @Override public ResourceLocation getTextureLocation(LingdieBoss entity){return SKIN;}

    // Two UV layers per body part: base fabric and slightly raised hair, embroidery and trim.
    private static CubeListBuilder layers(int u,int v,int width,int height,int depth,float y,float lift) {
        float x=-width*.5f,z=-depth*.5f;
        return CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,width,height,depth)
                .texOffs(u+2*(width+depth),v).addBox(x,y,z,width,height,depth,new CubeDeformation(lift));
    }
    private static ModelPart model() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var head=root.addOrReplaceChild("head",layers(0,0,16,16,16,-16,.65f),PartPose.offset(0,-48,0));
        root.addOrReplaceChild("dress",layers(0,32,16,24,8,-48,.42f),PartPose.ZERO);
        root.addOrReplaceChild("hem",CubeListBuilder.create().texOffs(32,160).addBox(-10,-29,-6,20,10,12),PartPose.ZERO);
        for(int s:new int[]{-1,1}){
            head.addOrReplaceChild("bun"+s,CubeListBuilder.create().texOffs(0,128).addBox(-3.5f,-3.5f,-3.5f,7,7,7),
                    PartPose.offsetAndRotation(s*8,-14,3,.18f,s*.26f,s*.35f));
            head.addOrReplaceChild("flower"+s,CubeListBuilder.create().texOffs(98,160).addBox(-4,-4,-1,8,10,2),
                    PartPose.offsetAndRotation(s*8,-12,-7,0,-s*.27f,s*.22f));
            head.addOrReplaceChild("tail"+s,CubeListBuilder.create().texOffs(0,160).addBox(-3,0,-3,6,22,6),
                    PartPose.offsetAndRotation(s*8,-12,6,.32f,0,-s*.23f));
            root.addOrReplaceChild("arm"+s,layers(s<0?0:56,64,6,24,8,-3,.37f),PartPose.offset(s*11,-45,0))
                    .addOrReplaceChild("sleeve",CubeListBuilder.create().texOffs(92,128).addBox(-4,8,-4.5f,8,11,10),PartPose.ZERO);
            root.addOrReplaceChild("leg"+s,layers(s<0?0:64,96,8,24,8,0,.22f),PartPose.offset(s*4,-24,0));
            root.addOrReplaceChild("ribbon"+s,CubeListBuilder.create().texOffs(96,32).addBox(-2,0,0,4,20,1),
                    PartPose.offsetAndRotation(s*6,-35,4.6f,.14f,0,-s*.13f));
        }
        return LayerDefinition.create(mesh,128,192).bakeRoot();
    }

    static void draw(PoseStack pose,MultiBufferSource buffers,Player player,ItemStack sword,float yaw,float time,float swing,float size) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-size,-size,size);
        float drift=Mth.sin(time*.12f);
        MODEL.getChild("head").zRot=.035f*drift;
        for(int s:new int[]{-1,1}) {
            var tail=MODEL.getChild("head").getChild("tail"+s);
            tail.xRot=.32f+.09f*drift+.32f*swing;
            tail.zRot=-s*(.23f+.045f*Mth.cos(time*.12f));
            MODEL.getChild("ribbon"+s).xRot=.26f+.10f*drift;
            MODEL.getChild("leg"+s).xRot=.04f+s*.07f*drift;
            var arm=MODEL.getChild("arm"+s);
            arm.xRot=s<0 ? -.24f-swing*1.45f:-.06f;
            arm.zRot=s<0 ? .29f-swing*.72f:-.23f-.04f*drift;
        }
        MODEL.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
        MODEL.getChild("arm-1").translateAndRotate(pose);
        pose.translate(0,1.1,0);
        pose.mulPose(Axis.XP.rotationDegrees(-88));
        pose.mulPose(Axis.ZP.rotationDegrees(24-82*swing));
        pose.scale(1.9f,1.9f,1.9f);
        pose.translate(0,.2,0);
        KatanaMotion.renderSword(sword,true,player,pose,buffers,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
    @Override public void render(LingdieBoss boss,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        var player=Minecraft.getInstance().player;
        if(player==null)return;
        pose.pushPose();
        pose.translate(0,.11+.055*Math.sin(.13*(boss.tickCount+partial)),0);
        if(boss.deathTime>0) {
            float shrink=Math.max(.01f,1-(boss.deathTime+partial)/20);
            pose.scale(shrink,shrink,shrink);
        }
        draw(pose,buffers,player,blade,yaw,boss.tickCount+partial,Mth.sin(boss.getAttackAnim(partial)*Mth.PI),.47f);
        pose.popPose();
        super.render(boss,yaw,partial,pose,buffers,light);
    }

    private static final class Companion {
        Vec3 position;
        float yaw;
        double lastFrame;
        SpiritModels.Avatar avatar;
        boolean visible;
    }
    private static final HashMap<UUID,Companion> companions=new HashMap<>();
    @SubscribeEvent public static void hideName(net.neoforged.neoforge.client.event.RenderNameTagEvent event){
        if(event.getEntity() instanceof SpiritModels.Avatar)event.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
    }
    @SubscribeEvent public static void clear(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){
        companions.clear();
    }
    @SubscribeEvent public static void companions(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null)return;
        var pose=event.getPoseStack();
        var buffers=mc.renderBuffers().bufferSource();
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye=event.getCamera().getPosition();
        boolean rendered=false;
        for(var c:companions.values())c.visible=false;
        for(var p:mc.level.players()){
            var sword=p.getMainHandItem();
            if(!p.isAlive() || p.isSpectator() || p.isInvisible() || p.distanceToSqr(eye)>4096 || !sword.is(NightKatana.SWORD.get()))continue;
            var data=CatalogueEquipment.getData(sword);
            if(!data.getBoolean("SpiritActive") || !data.getBoolean("Lingdie"))continue;
            float time=p.tickCount+partial;
            var c=companions.computeIfAbsent(p.getUUID(),id->new Companion());
            c.visible=true;
            float yaw=p.getViewYRot(partial);
            Vec3 origin=p.getPosition(partial);
            Vec3 pos=origin.add(new Vec3(1.05+.16*Math.sin(time*.06),.53+.1*Math.cos(time*.13),.47+.37*Math.cos(time*.06))
                    .yRot(-yaw*Mth.DEG_TO_RAD));
            double now=mc.level.getGameTime()+(double)partial;
            long assist=data.contains("AssistTime")?data.getLong("AssistTime"):-100;
            float age=(float)(now-assist);
            float swing=age>=0 && age<7 ? Mth.sin(Mth.PI*age/7):0;
            boolean orbit=data.contains("OrbitStart") && now-data.getLong("SpiritHit")<Lingdie.FOLLOW_TICKS;
            if(orbit && mc.level.getEntity(data.getInt("SpiritTarget")) instanceof net.minecraft.world.entity.LivingEntity target
                    && target.isAlive() && data.hasUUID("SpiritVictim") && target.getUUID().equals(data.getUUID("SpiritVictim"))){
                var center=target.getPosition(partial);
                double angle=(now-data.getLong("OrbitStart"))*.075+p.getId();
                double radius=target.getBbWidth()*.5+1.4-swing*.65;
                Vec3 offset=new Vec3(Math.cos(angle)*radius,.32+.15*Math.sin(angle*2),Math.sin(angle)*radius);
                pos=center.add(offset);
                yaw=(float)Math.toDegrees(Math.atan2(offset.x,-offset.z));
            }
            float blend=(float)(1-Math.exp(-Math.max(0,now-c.lastFrame)*.55));
            if(c.position==null || c.position.distanceToSqr(pos)>32*32 || now<c.lastFrame)blend=1;
            c.lastFrame=now;
            c.position=c.position==null ? pos:c.position.lerp(pos,blend);
            c.yaw=Mth.rotLerp(blend,c.yaw,yaw);
            pose.pushPose();
            Vec3 relative=c.position.subtract(eye);
            pose.translate(relative.x,relative.y,relative.z);
            ItemStack copy=sword.copy();
            data.putBoolean("Drawn",true);
            CatalogueEquipment.setData(copy,data);
            var look=NightKatana.Build.read(sword).look();
            if(SpiritModels.AVAILABLE && !look.equals(Lingdie.Look.NATIVE) && look.valid()){
                if(c.avatar==null || c.avatar.level()!=mc.level || !look.equals(c.avatar.look))
                    c.avatar=new SpiritModels.Avatar(mc.level,p.getUUID(),look);
                if(c.avatar.configured)c.avatar.draw(pose,buffers,copy,c.position,c.yaw,assist,partial);
                else draw(pose,buffers,p,copy,c.yaw,time,swing,.34f);
            }else{
                c.avatar=null;
                draw(pose,buffers,p,copy,c.yaw,time,swing,.34f);
            }
            pose.popPose();
            rendered=true;
        }
        companions.values().removeIf(c->!c.visible);
        if(rendered)buffers.endBatch();
    }
}
