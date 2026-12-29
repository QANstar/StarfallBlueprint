package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;

@EventBusSubscriber(modid=StarfallBlueprint.ID,value=Dist.CLIENT)
public final class FireControlMotion {
    private record Cycle(String mode,float age,float progress,float lift,float roll,float kick,int rgb){}
    private static final Cycle IDLE=new Cycle("",0,0,0,0,0,0);
    private static Cycle cycle(Player p,HumanoidArm arm,float partial){
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        if(!(chest.getItem() instanceof BlackDogArmor.Projection))return IDLE;
        var tag=CatalogueEquipment.getData(chest);
        if((arm!=p.getMainArm())!=tag.getBoolean("OffTrigger"))return IDLE;
        float age=p.level().getGameTime()-tag.getLong("FiredAt")+partial;
        int span=tag.getInt("Cycle");
        if(age<0 || age>=span)return IDLE;
        String mode=tag.getString("Firing");
        float t=age/span, hold=Math.min(1,Math.min(age/2,(span-age)/4));
        float kick=(float)Math.sin(Math.PI*Math.sqrt(t))*(1-t);
        float pulse=(float)Math.sin(age*2.094)*hold;
        return switch(mode){
            case "laser" -> new Cycle(mode,age,t,4*hold,0,.035f*kick,0x46edff);
            case "missile" -> new Cycle(mode,age,t,25*kick,-11*hold,.12f*kick,0xff6532);
            case "cannon" -> new Cycle(mode,age,t,36*kick-6*hold,8*kick,.23f*kick,0xffbb44);
            case "swarm" -> new Cycle(mode,age,t,13*hold+3*pulse,13*pulse,.045f*(hold+pulse),0xff4459);
            case "barrage" -> new Cycle(mode,age,t,33*hold+3*pulse,-17*hold,.05f*(hold+pulse),0xff392e);
            case "shield" -> new Cycle(mode,age,t,18*hold,62*hold,.14f*hold,0xff7997);
            case "cloak" -> new Cycle(mode,age,t,-24*hold,-54*hold,.11f*hold,0x9c8aff);
            case "turret" -> new Cycle(mode,age,t,32*hold,39*kick,.08f*kick,0x72ffc4);
            default -> IDLE;
        };
    }
    public static void pose(HumanoidModel<?> m,Player p,float partial){
        if(!BlackDogArmor.holdingTerminal(p) || p.isSleeping() || p.isSwimming())return;
        boolean main=p.getMainHandItem().getItem() instanceof BlackDogArmor.FireControl;
        var arm=main?p.getMainArm():p.getMainArm().getOpposite();
        var c=cycle(p,arm,partial);
        int s=arm==HumanoidArm.RIGHT?1:-1;
        var hand=s==1?m.rightArm:m.leftArm;
        var other=s==1?m.leftArm:m.rightArm;
        if(c==IDLE){
            if(!p.isUsingItem() && !p.isFallFlying() && p.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof BlackDogArmor.Projection){
                hand.xRot=-1.08f+m.head.xRot*.48f;
                hand.yRot=-s*.31f;
                if((main?p.getOffhandItem():p.getMainHandItem()).isEmpty()){
                    other.xRot=-1.07f+m.head.xRot*.48f;
                    other.yRot=s*.86f;
                }
            }
            return;
        }
        hand.xRot=m.head.xRot-1.48f-c.lift*.01745f;
        hand.yRot=m.head.yRot-s*(.19f+c.roll*.006f);
        hand.zRot=s*c.roll*.009f;
        float accent=(float)Math.sin(c.progress*Math.PI);
        m.body.yRot=s*(c.kick+c.roll*.004f);
        if(!(main?p.getOffhandItem():p.getMainHandItem()).isEmpty())return;
        other.xRot=m.head.xRot-1.32f;
        other.yRot=m.head.yRot+s*.64f;
        switch(c.mode){
            case "laser" -> other.xRot-=.18f*accent;
            case "cannon" -> {other.xRot-=c.kick*2; m.body.xRot-=c.kick; m.leftLeg.xRot+=.3f*accent;}
            case "missile" -> other.zRot=-s*.55f*accent;
            case "swarm" -> other.yRot+=s*c.roll*.025f;
            case "barrage" -> {other.xRot=-2.46f;other.yRot=s*.25f;m.body.xRot=.18f*accent;}
            case "shield" -> {other.xRot=-1.57f;other.yRot=s*1.08f;}
            case "cloak" -> other.xRot+=1.2f*accent;
            case "turret" -> {other.yRot=0;other.zRot=-s*accent;}
        }
    }
    @SubscribeEvent public static void hand(RenderHandEvent e){
        if(!(e.getItemStack().getItem() instanceof BlackDogArmor.FireControl))return;
        var p=Minecraft.getInstance().player;
        if(p==null)return;
        e.setCanceled(true);
        var arm=e.getHand()==InteractionHand.MAIN_HAND?p.getMainArm():p.getMainArm().getOpposite();
        var pose=e.getPoseStack();
        pose.pushPose();
        int side=arm==HumanoidArm.RIGHT?1:-1;
        pose.translate(side*.355,-.325-e.getEquipProgress()*.52,-.73);
        pose.mulPose(Axis.YP.rotationDegrees(side*15));
        render(p,arm,e.getItemStack(),pose,e.getMultiBufferSource(),e.getPackedLight(),true);
        pose.popPose();
    }
    public static void render(Player p,HumanoidArm arm,ItemStack item,PoseStack pose,MultiBufferSource buffers,int light,boolean first){
        var mc=Minecraft.getInstance();
        var c=cycle(p,arm,mc.getTimer().getGameTimeDeltaPartialTick(false));
        int s=arm==HumanoidArm.RIGHT?1:-1;
        pose.translate(0,first?-.18*c.kick:.085,c.kick*(first?.74:.32));
        pose.mulPose(Axis.XP.rotationDegrees((first?.63f:.2f)*c.lift));
        pose.mulPose(Axis.ZP.rotationDegrees(s*(first?c.roll-5:c.roll*.46f)));
        float scale=first?.59f:.78f;
        pose.scale(scale,scale,scale);
        mc.getItemRenderer().renderStatic(p,item,ItemDisplayContext.NONE,false,pose,buffers,p.level(),light,OverlayTexture.NO_OVERLAY,p.getId());
        if(c==IDLE)return;
        var b=buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        float a=Math.min(1,(1-c.progress)*4);
        boolean ripple=c.mode.equals("swarm") || c.mode.equals("barrage");
        double phase=ripple?c.age%3/3:c.progress;
        for(int i:new int[]{-1,1}){
            var port=new Vec3(.166*i,.05,-.73);
            var rail=new Vec3(.23*i,.055,-.30);
            BlackDogBeamRenderer.tube(b,pose,rail,rail.add(0,0,.39*(1-phase)),.019,c.rgb,a,5);
            if(ripple && (int)(c.age/3)%2!=(i+1)/2)continue;
            if(ripple || c.mode.equals("laser") || c.mode.equals("missile") || c.mode.equals("cannon")){
                double radius=c.mode.equals("cannon")?.085:c.mode.equals("laser")?.017:.045;
                BlackDogBeamRenderer.tube(b,pose,port,port.add(0,0,-.48*(1-phase)),radius,c.rgb,(float)(1-phase),6);
            }
        }
        var center=new Vec3(0,.055,-.73-phase*.25);
        BlackDogBeamRenderer.ring(b,pose,center,new Vec3(1,0,0),new Vec3(0,1,0),
                c.mode.equals("cloak")?.32*(1-phase):.09+.25*phase,.012,c.rgb,a*.82f);
    }
}
