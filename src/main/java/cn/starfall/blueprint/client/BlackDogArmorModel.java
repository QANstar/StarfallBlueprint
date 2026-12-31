package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;

/** Articulated hard-surface armour: geometry follows the humanoid bones, not a flat skin overlay. */
public final class BlackDogArmorModel extends HumanoidModel<LivingEntity> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(StarfallBlueprint.id("blackdog_exosuit"),"main");
    private final ModelPart torso,belt,flight,cloak,shield,heavy,laser,cannon,leftMissile,rightMissile,leftTurret,rightTurret,crown;
    public BlackDogArmorModel(ModelPart root){
        super(root);torso=body.getChild("torso");belt=body.getChild("belt");flight=body.getChild("flight");cloak=body.getChild("cloak");shield=body.getChild("shield");heavy=body.getChild("heavy");
        laser=rightArm.getChild("laser");cannon=rightArm.getChild("cannon");leftMissile=leftArm.getChild("missile");rightMissile=rightArm.getChild("missile");leftTurret=leftArm.getChild("turret");rightTurret=rightArm.getChild("turret");crown=head.getChild("crown");
    }
    private static CubeListBuilder box(int u,float x,float y,float z,float w,float h,float d){return CubeListBuilder.create().texOffs(u%128,u/128*32).addBox(x,y,z,w,h,d);}
    private static CubeListBuilder face(float x,float y,float z,float w,float h,float d){return CubeListBuilder.create().texOffs(0,64).addBox(x,y,z,w,h,d);}
    private static void part(PartDefinition parent,String name,int u,float x,float y,float z,float w,float h,float d){parent.addOrReplaceChild(name,box(u,x,y,z,w,h,d),PartPose.ZERO);}
    public static LayerDefinition layer(){return layer(false);}
    // The isolated stage rig adds knee joints without changing equipment or player models.
    static BlackDogArmorModel solo(){
        var model=new BlackDogArmorModel(layer(true).bakeRoot());
        model.young=false;
        model.laser.visible=model.cannon.visible=model.leftMissile.visible=model.rightMissile.visible=false;
        model.leftTurret.visible=model.rightTurret.visible=model.cloak.visible=false;
        model.body.getChild("barrage").visible=false;
        return model;
    }
    private static LayerDefinition layer(boolean jointed){
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var head=root.addOrReplaceChild("head",face(-4.25f,-8.5f,-4.25f,8.5f,8.6f,8.5f),PartPose.ZERO);
        root.addOrReplaceChild("hat",CubeListBuilder.create(),PartPose.ZERO);
        // A continuous smoked visor recessed between the brow and the lower ceramic guard.
        part(head,"glass",128,-4.08f,-6.55f,-4.56f,8.16f,3.3f,.5f);
        part(head,"optic",64,-3.97f,-5.49f,-4.67f,7.94f,.38f,.16f);
        part(head,"hotline",192,-2.5f,-5.44f,-4.72f,5,.12f,.08f);
        head.addOrReplaceChild("brow",box(32,-3.9f,-.86f,-.5f,7.8f,1.72f,1.2f),PartPose.offsetAndRotation(0,-7.1f,-4.22f,.34f,0,0));
        part(head,"rim",96,-3.85f,-6.44f,-5.02f,7.7f,.2f,.5f);
        head.addOrReplaceChild("guard",box(0,-3.78f,-1.48f,-.38f,7.56f,2.96f,.86f),PartPose.offsetAndRotation(0,-1.98f,-4.34f,-.12f,0,0));
        for(int sign:new int[]{-1,1}){
            var cheek=head.addOrReplaceChild("cheek"+sign,box(32,-.74f,-1.86f,-.38f,1.48f,3.72f,.9f),
                    PartPose.offsetAndRotation(sign*3.08f,-2.35f,-4.39f,0,-sign*.19f,sign*.47f));
            for(int i=0;i<3;i++)part(cheek,"vent"+i,128,-.46f,-.86f+i*.62f,-.45f,.92f,.31f,.16f);
            part(head,"temple"+sign,128,sign<0?-4.62f:4.1f,-6.4f,-4.1f,.52f,4.95f,7);
            part(head,"wrap"+sign,64,sign<0?-4.7f:4.6f,-5.49f,-4.1f,.1f,.38f,3.8f);
            var comm=head.addOrReplaceChild("comm"+sign,box(32,-.39f,-1.72f,-2, .78f,3.44f,4),
                    PartPose.offsetAndRotation(sign*4.65f,-4,-.1f,-.27f,0,0));
            part(comm,"rim",96,sign*.4f-.08f,-1.32f,-1.48f,.16f,2.64f,2.96f);
            part(comm,"inset",128,sign*.5f-.06f,-1.1f,-1.25f,.12f,2.2f,2.5f);
            part(comm,"id",64,sign*.56f-.05f,-.64f,-.72f,.1f,1.28f,.35f);
            part(head,"skid"+sign,32,sign*2.98f-.61f,-8.78f,-3.7f,1.22f,.42f,7.25f);
            part(head,"nape"+sign,96,sign*2.5f-1,-6.3f,4.18f,2,4.7f,.44f);
        }
        part(head,"chin",32,-2.56f,-.94f,-4.65f,5.12f,.85f,.65f);
        part(head,"rear_seal",128,-3.75f,-2.85f,4.23f,7.5f,2.55f,.7f);
        part(head,"registry",64,-1.43f,-2.46f,4.9f,2.86f,.28f,.1f);
        part(head,"crown",64,-.3f,-8.65f,-1.4f,.6f,.2f,2.8f);
        var body=root.addOrReplaceChild("body",CubeListBuilder.create(),PartPose.ZERO);
        var torso=body.addOrReplaceChild("torso",box(0,-4.5f,.3f,-2.7f,9,10,5.4f),PartPose.ZERO);
        for(int sign:new int[]{-1,1}){
            var plate=torso.addOrReplaceChild("pectoral"+sign,box(32,-1.88f,-1.75f,-.5f,3.76f,3.8f,1.1f),PartPose.offsetAndRotation(sign*2.3f,2.91f,-3.15f,0,-sign*.1f,-sign*.22f));
            part(plate,"flange",96,-1.85f,-1.78f,-.59f,3.7f,.38f,.33f);
            part(plate,"cut",128,-1.76f,-.23f,-.58f,3.52f,.87f,.2f);
            part(plate,"collar_light",64,-1.64f,.05f,-.65f,3.28f,.28f,.14f);
            part(plate,"lower",0,-1.63f,1.01f,-.69f,3.26f,1.23f,.4f);
            part(torso,"rib"+sign,0,sign<0?-4.4f:3.15f,5.1f,-2.95f,1.25f,4.5f,.65f);
            part(torso,"rib_light"+sign,64,sign<0?-3.8f:3.5f,6.5f,-3.65f,.3f,2.4f,.25f);
        }
        torso.addOrReplaceChild("core_housing",box(128,-1,-1,-.25f,2,2,.52f),PartPose.offsetAndRotation(0,3.6f,-3.92f,0,0,.7854f));
        torso.addOrReplaceChild("reactor",box(64,-.55f,-.55f,-.15f,1.1f,1.1f,.35f),PartPose.offsetAndRotation(0,3.6f,-4.22f,0,0,.7854f));
        for(int n=0;n<3;n++)torso.addOrReplaceChild("abdomen"+n,box(32,-2.8f+n*.2f,-.63f,-.35f,5.6f-n*.4f,1.26f,.73f),
                PartPose.offsetAndRotation(0,6.27f+n*1.38f,-3.01f,.26f,0,0));
        part(torso,"backpack",0,-1.9f,1.8f,2.7f,3.8f,7.8f,1.7f);part(torso,"back_reactor",64,-.3f,3,4.45f,.6f,4.8f,.2f);
        var belt=body.addOrReplaceChild("belt",box(128,-4.25f,10,-2.8f,8.5f,2,5.6f),PartPose.ZERO);
        part(belt,"buckle",96,-1.34f,10.12f,-3.12f,2.68f,1.72f,.45f);
        part(belt,"lock",0,-1.05f,10.36f,-3.19f,2.1f,1.24f,.19f);
        for(int s:new int[]{-1,1})part(belt,"clip"+s,32,s*3-1,9.9f,-3.23f,2,2.25f,.72f);
        var flight=body.addOrReplaceChild("flight",CubeListBuilder.create(),PartPose.ZERO);
        for(int sign:new int[]{-1,1}){
            var pod=flight.addOrReplaceChild("pod"+sign,box(0,-1.1f,-3.8f,-1.1f,2.2f,7.8f,2.2f),PartPose.offsetAndRotation(sign*3.3f,5,4.05f,-.1f,0,sign*.22f));
            part(pod,"nozzle",96,-1.2f,3.2f,-1.2f,2.4f,.9f,2.4f);part(pod,"exhaust",64,-.8f,4,-.8f,1.6f,.25f,1.6f);
            pod.addOrReplaceChild("fairing",box(0,-1.5f,-2.5f,-.4f,3,5,.8f),PartPose.offsetAndRotation(sign*.5f,-1.5f,1.2f,.15f,0,-sign*.12f));
        }
        var rack=body.addOrReplaceChild("barrage",box(96,-3,3,4.8f,6,3,1.4f),PartPose.ZERO);
        for(int sign:new int[]{-1,1}){
            var bank=rack.addOrReplaceChild("bank"+sign,box(0,-1.65f,-5,-1.5f,3.3f,10,3),
                    PartPose.offsetAndRotation(sign*3.45f,2,7.1f,-.16f,0,sign*.2f));
            part(bank,"band",96,-1.8f,-3.4f,-1.65f,3.6f,.9f,3.3f);
            part(bank,"stripe",64,-1.2f,-2,1.5f,2.4f,.4f,.15f);
            for(int n=0;n<4;n++)part(bank,"warhead"+n,64,-1.22f+n%2*1.45f,-5.45f,-1.18f+n/2*1.4f,1,.5f,1);
        }
        part(body,"cloak",64,-2.8f,1.8f,4.65f,5.6f,.3f,.2f);
        var shield=body.addOrReplaceChild("shield",CubeListBuilder.create(),PartPose.ZERO);
        part(shield,"left",64,4.45f,3.2f,-1.8f,.25f,3.5f,.5f);part(shield,"right",64,-4.7f,3.2f,-1.8f,.25f,3.5f,.5f);
        var heavy=body.addOrReplaceChild("heavy",CubeListBuilder.create(),PartPose.ZERO);
        for(int sign:new int[]{-1,1})heavy.addOrReplaceChild("flank"+sign,box(0,-1.05f,-2,-.5f,2.1f,4,1),PartPose.offsetAndRotation(sign*3.9f,7.5f,-2.8f,0,0,sign*.15f));
        for(int sign:new int[]{-1,1}){
            float center=sign<0?-1:1;
            var arm=root.addOrReplaceChild(sign<0?"right_arm":"left_arm",box(0,center-2.1f,-2,-2.15f,4.2f,12,4.3f),PartPose.offset(sign*5,2,0));
            var cap=arm.addOrReplaceChild("pauldron",box(32,-2.5f,-1.6f,-2.7f,5,3.2f,5.4f),PartPose.offsetAndRotation(center,-.85f,0,0,0,sign*.17f));
            part(cap,"lip",96,-2.35f,-1.6f,-2.82f,4.7f,.45f,5.64f);
            part(cap,"guard",0,sign*2.34f-.59f,-1.25f,-2.86f,1.18f,4.14f,5.72f);
            for(int i=0;i<3;i++)part(cap,"signature"+i,i==0?64:96,sign*2.95f-.07f,-.75f+i*.81f,-1.85f,.14f,.4f,3.7f-i*.65f);
            part(arm,"shoulder_stripe",64,center-1.7f,-2.2f,-2.9f,3.4f,.3f,.25f);
            var cuff=arm.addOrReplaceChild("gauntlet",box(32,center-2.25f,6.1f,-2.4f,4.5f,4.3f,4.8f),PartPose.ZERO);
            part(cuff,"wrist",128,center-2.34f,9.46f,-2.49f,4.68f,.7f,4.98f);
            part(cuff,"brace",0,center+sign*2.28f-.38f,5.2f,-2,.76f,4.05f,4);
            part(arm,"forearm_seam",96,center-1.5f,9.8f,-2.55f,3,.35f,.2f);
            part(arm,"forearm_light",64,center-.25f,7,-2.7f,.5f,2,.2f);
            var missile=arm.addOrReplaceChild("missile",box(0,center-2.3f,-4,-1.6f,4.6f,1.6f,4.2f),PartPose.ZERO);
            for(int n=0;n<3;n++)part(missile,"port"+n,64,center-1.6f+n*1.25f,-3.6f,-1.9f,.7f,.5f,.3f);
            part(arm,"turret",0,center-.9f,-5.2f,-.7f,1.8f,1.4f,1.8f);
            if(sign<0){
                part(arm,"laser",64,center-1.2f,9,-2.95f,2.4f,.4f,.45f);
                var cannon=arm.addOrReplaceChild("cannon",CubeListBuilder.create(),PartPose.ZERO);
                for(int rail:new int[]{-1,1}){part(cannon,"rail"+rail,0,center+rail*1.1f-.6f,6.4f,-5,.9f,2.5f,3);part(cannon,"emitter"+rail,64,center+rail*1.1f-.5f,7.2f,-5.2f,.7f,.7f,.2f);}
            }
        }
        for(int sign:new int[]{-1,1}){
            var leg=root.addOrReplaceChild(sign<0?"right_leg":"left_leg",box(0,-1.85f,0,-2.1f,3.7f,jointed?6:12,4.2f),PartPose.offset(sign*1.9f,12,0));
            part(leg,"thigh",0,-2.05f,.2f,-2.35f,4.1f,4.3f,4.7f);
            var knee=leg.addOrReplaceChild("knee",box(32,-1.82f,-1.18f,-.62f,3.64f,2.36f,1.24f),PartPose.offsetAndRotation(0,5.55f,-2.54f,-.17f,0,0));
            part(knee,"edge",96,-1.52f,-1.14f,-.78f,3.04f,.49f,.27f);
            if(jointed){
                var lower=leg.addOrReplaceChild("lower",box(0,-1.85f,0,-2.1f,3.7f,6,4.2f),PartPose.offset(0,6,0));
                leg=lower.addOrReplaceChild("trim",CubeListBuilder.create(),PartPose.offset(0,-6,0));
            }
            var shin=leg.addOrReplaceChild("shin",box(32,-1.85f,7,-2.5f,3.7f,4.5f,.6f),PartPose.ZERO);
            part(shin,"side",0,sign*1.96f-.36f,6.86f,-2.28f,.72f,3.72f,4.5f);
            part(leg,"shin_stripe",64,sign<0?-1.6f:1.3f,7.4f,-2.8f,.3f,3.8f,.2f);
            part(leg,"boot",0,-2,10.4f,-3.6f,4,2,6);
            var sole=leg.addOrReplaceChild("sole",box(96,-2.1f,12,-3.7f,4.2f,.45f,6.2f),PartPose.ZERO);
            part(sole,"stabilizer",128,-1.33f,12.32f,-.83f,2.66f,.2f,2.66f);
            part(sole,"grid",64,-.83f,12.46f,-.33f,1.66f,.14f,1.66f);
        }
        return LayerDefinition.create(mesh,128,128);
    }
    public void prepare(EquipmentSlot slot,CompoundTag data){
        setAllVisible(false);head.visible=slot==EquipmentSlot.HEAD;body.visible=slot==EquipmentSlot.CHEST||slot==EquipmentSlot.LEGS;
        leftArm.visible=rightArm.visible=slot==EquipmentSlot.CHEST;leftLeg.visible=rightLeg.visible=slot==EquipmentSlot.LEGS||slot==EquipmentSlot.FEET;
        torso.visible=slot==EquipmentSlot.CHEST;belt.visible=slot==EquipmentSlot.LEGS;
        int mask=data.getInt("Abilities");
        flight.visible=slot==EquipmentSlot.CHEST&&ability(mask,"flight");cloak.visible=slot==EquipmentSlot.CHEST&&ability(mask,"cloak");shield.visible=slot==EquipmentSlot.CHEST&&ability(mask,"shield");heavy.visible=slot==EquipmentSlot.CHEST&&ability(mask,"heavy");
        laser.visible=ability(mask,"laser");cannon.visible=ability(mask,"cannon");leftMissile.visible=rightMissile.visible=ability(mask,"missile")||ability(mask,"swarm");leftTurret.visible=rightTurret.visible=ability(mask,"turret");
        var tiers=data.getIntArray("ChassisTiers");crown.visible=tiers.length==8&&tiers[0]>=3;
        body.getChild("barrage").visible=slot==EquipmentSlot.CHEST&&ability(mask,"barrage");
        for(var leg:new ModelPart[]{leftLeg,rightLeg}){
            // Base cubes are drawn once with leggings; boots retain their own rigid geometry.
            leg.skipDraw=slot!=EquipmentSlot.LEGS;
            for(String name:new String[]{"thigh","knee","shin","shin_stripe"})leg.getChild(name).visible=slot==EquipmentSlot.LEGS;
            leg.getChild("boot").visible=leg.getChild("sole").visible=slot==EquipmentSlot.FEET;
        }
    }
    public void preview(CompoundTag data){young=false;riding=false;crouching=false;attackTime=0;prepare(EquipmentSlot.CHEST,data);head.visible=true;body.visible=true;belt.visible=true;leftLeg.visible=rightLeg.visible=true;for(var leg:new ModelPart[]{leftLeg,rightLeg}){leg.skipDraw=false;leg.getAllParts().forEach(p->p.visible=true);}head.yRot=-.12f;rightArm.zRot=.08f;leftArm.zRot=-.08f;}
    public void workstation(CompoundTag data){
        preview(data);int[] tiers=data.getIntArray("ChassisTiers");if(tiers.length!=8){setAllVisible(false);return;}
        head.visible=tiers[0]>0;torso.visible=tiers[1]>0||tiers[2]>0;torso.skipDraw=tiers[1]==0;belt.visible=tiers[3]>0;
        for(var part:torso.getAllParts().toList())if(part!=torso)part.visible=tiers[1]>0;
        torso.getChild("core_housing").visible=torso.getChild("reactor").visible=tiers[2]>0;
        leftArm.visible=rightArm.visible=tiers[5]>0||tiers[7]>0;
        for(var arm:new ModelPart[]{leftArm,rightArm}){arm.skipDraw=tiers[5]==0;arm.getChild("pauldron").visible=arm.getChild("shoulder_stripe").visible=tiers[7]>0;arm.getChild("gauntlet").visible=arm.getChild("forearm_light").visible=arm.getChild("forearm_seam").visible=tiers[5]>0;}
        for(var leg:new ModelPart[]{leftLeg,rightLeg}){leg.visible=tiers[3]>0||tiers[4]>0;leg.skipDraw=tiers[3]==0;for(String name:new String[]{"thigh","knee","shin","shin_stripe"})leg.getChild(name).visible=tiers[3]>0;leg.getChild("boot").visible=leg.getChild("sole").visible=tiers[4]>0;}
    }
    private static boolean ability(int mask,String key){return (mask&(1<<Lingchuan.ABILITIES.indexOf(key)))!=0;}
}
