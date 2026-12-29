package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

/** Body-local jets follow vanilla flight banking; missile wakes stay in world space. */
final class JetEffects extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> {
    JetEffects(PlayerRenderer renderer){super(renderer);}

    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,AbstractClientPlayer player,
            float walk,float speed,float partial,float age,float yaw,float pitch){
        var chest=player.getItemBySlot(EquipmentSlot.CHEST);
        if(player.isInvisible() || !(chest.getItem() instanceof BlackDogArmor.Projection))return;
        var data=CatalogueEquipment.getData(chest);
        if(player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof BlackDogArmor.Projection){
            var lightStrip=buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
            pose.pushPose();
            getParentModel().head.translateAndRotate(pose);
            Vec3 start=new Vec3(-.246,-.333,-.298),end=new Vec3(.246,-.333,-.298);
            BlackDogBeamRenderer.tube(lightStrip,pose,start,end,.017,0xff152b,.69f,5);
            BlackDogBeamRenderer.tube(lightStrip,pose,start,end,.005,0xff8579,.96f,4);
            pose.popPose();
        }
        if(!data.getBoolean("Jets"))return;
        boolean cruise=data.getBoolean("Cruise");
        var b=buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        double thrust=cruise?1.6+Math.min(1.8,player.getDeltaMovement().length()*.64):.82;
        for(int side:new int[]{-1,1}){
            Vec3 outlet=new Vec3(side*.15,.56,.23);
            Vec3 back=new Vec3(side*(cruise?.12:.22),1,cruise?.15:.12).normalize();
            double length=thrust*(1+.065*Math.sin(age*1.83+side));
            plume(b,pose,outlet,back,length,cruise?.094:.071,cruise?0x369dff:0xff314f,cruise?0x78faff:0xffaa5b);
            for(int j=0;j<3;j++){
                double t=(age*.12+j/3.0)%1;
                Vec3 center=outlet.add(back.scale(t*length*.76));
                BlackDogBeamRenderer.ring(b,pose,center,new Vec3(1,0,0),new Vec3(0,0,1),
                        .072+t*(cruise?.12:.06),.009,cruise?0x73f6ff:0xff725b,(float)(.66*(1-t)));
            }
            if(cruise){
                var tip=outlet.add(side*.16,.02,0);
                streak(b,pose,tip,tip.add(back.scale(length*1.13)),.016,.002,0x97edff,.62f,0);
            }
        }
        pose.popPose();
        if(!cruise){
            for(int side:new int[]{-1,1}){
                pose.pushPose();
                (side<0?getParentModel().rightLeg:getParentModel().leftLeg).translateAndRotate(pose);
                Vec3 heel=new Vec3(0,.778,.031);
                plume(b,pose,heel,new Vec3(0,1,0),.43+.06*Math.cos(age*1.47+side),.061,0xff3614,0xffba43);
                pose.popPose();
            }
        }
    }

    static void missile(BlackDogMissile missile,float partial,PoseStack pose,MultiBufferSource buffers){
        Vec3 back=missile.getDeltaMovement().normalize().reverse();
        if(back.lengthSqr()<.1)return;
        var b=buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        var pos=missile.getPosition(partial);
        Vec3 nozzle=back.scale(.41);
        double flicker=Math.sin((missile.tickCount+partial)*2.49+missile.getId());
        plume(b,pose,nozzle,back,1.14+.14*flicker,.096,0xff3120,0xffb13a);
        Vec3 last=nozzle;
        for(int i=1;i<10;i++){
            var older=missile.wake(i);
            if(older==null)break;
            Vec3 point=older.lerp(missile.wake(i-1),partial).subtract(pos);
            if(point.distanceToSqr(last)>25)break;
            float fade=1-i/10f;
            streak(b,pose,last,point,.078*fade,.078*(fade-.1),0xff6624,fade*.83f,fade*.65f);
            streak(b,pose,last,point,.135,.152,0xff3d25,fade*.19f,fade*.10f);
            last=point;
        }
    }

    private static void plume(VertexConsumer b,PoseStack p,Vec3 nozzle,Vec3 axis,double length,double radius,int outer,int inner){
        var end=nozzle.add(axis.scale(length));
        streak(b,p,nozzle,end,radius*1.9,0,outer,.53f,0);
        streak(b,p,nozzle,end,radius,0,inner,.98f,.06f);
        streak(b,p,nozzle,nozzle.lerp(end,.52),radius*.65,0,0xfffbef,1,.24f);
    }
    // Two crossed, tapered ribbons with independent vertex alpha.
    private static void streak(VertexConsumer b,PoseStack p,Vec3 a,Vec3 z,double r,double s,int color,float start,float end){
        var axis=z.subtract(a).normalize();
        Vec3 u=axis.cross(Math.abs(axis.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize();
        for(int i=0;i<2;i++){
            vertex(b,p,a.add(u.scale(r)),color,start);
            vertex(b,p,a.subtract(u.scale(r)),color,start);
            vertex(b,p,z.subtract(u.scale(s)),color,end);
            vertex(b,p,z.add(u.scale(s)),color,end);
            u=u.cross(axis);
        }
    }
    private static void vertex(VertexConsumer b,PoseStack p,Vec3 v,int color,float a){
        b.addVertex(p.last().pose(),(float)v.x,(float)v.y,(float)v.z).setColor(color>>16,color>>8&255,color&255,(int)(255*a));
    }
}
