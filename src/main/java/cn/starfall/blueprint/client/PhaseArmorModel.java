package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.world.entity.*;

/** Split ceramic shells on a flexible dark frame. Dimensions are in player-model pixels. */
final class PhaseArmorModel extends HumanoidModel<LivingEntity> {
    static final ModelLayerLocation LAYER=new ModelLayerLocation(StarfallBlueprint.id("phase_weave"),"main");
    private static final int DARK=0, WHITE=1, GLASS=2, LIGHT=3, METAL=4, EDGE=5, GOLD=6, BLACK=7;

    PhaseArmorModel(ModelPart root){super(root);}
    private static PartDefinition group(PartDefinition parent,String name,float x,float y,float z){
        return parent.addOrReplaceChild(name,CubeListBuilder.create(),PartPose.offset(x,y,z));
    }
    private static PartDefinition plate(PartDefinition parent,String name,int tone,float x,float y,float z,
                                        float w,float h,float d,float roll){
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs((tone%4)*48,(tone/4)*32)
                .addBox(-w/2,-h/2,-d/2,w,h,d),PartPose.offsetAndRotation(x,y,z,0,0,roll));
    }
    static LayerDefinition layer(){
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var head=group(root,"head",0,0,0);
        group(root,"hat",0,0,0);
        var body=group(root,"body",0,0,0);
        var chest=group(body,"chest",0,0,0);
        var belt=group(body,"belt",0,10.8f,0);
        plate(head,"seal",DARK,0,-4.1f,0,8.7f,8.6f,8.7f,0);
        plate(head,"visor",BLACK,0,-4.45f,-4.5f,8.55f,3.68f,.6f,0);
        plate(head,"cap",WHITE,0,-7.72f,.28f,8.95f,1.8f,8.96f,0);
        plate(head,"jaw",METAL,0,-1.55f,-4.44f,4.2f,2.5f,1,0);
        plate(head,"diode",LIGHT,0,-5.8f,-5.19f,1.18f,1.18f,.32f,.785f);
        plate(head,"forehead",WHITE,0,-7.1f,-4.48f,2,2,1,.785f);
        plate(head,"occipital",METAL,0,-4.1f,4.45f,7.68f,4.95f,.74f,0);
        plate(head,"link",BLACK,0,-4.2f,4.87f,6.59f,2.08f,.43f,0);
        plate(head,"neural",GLASS,0,-4.2f,5.15f,5.86f,.48f,.23f,0);
        plate(head,"port",GOLD,0,-4.2f,5.35f,1.29f,1.29f,.37f,.785f);
        plate(chest,"sleeve",DARK,0,5.16f,0,8.54f,10.35f,5.05f,0);
        plate(chest,"gorget",METAL,0,.38f,0,9,1.4f,6.2f,0);
        plate(chest,"heart",BLACK,0,3.55f,-3.91f,3.18f,3.18f,.95f,.785f);
        plate(chest,"halo",GOLD,0,3.55f,-4.45f,2.37f,2.37f,.27f,.785f);
        plate(chest,"core",GLASS,0,3.55f,-4.62f,1.98f,1.98f,.29f,.785f);
        plate(chest,"spark",LIGHT,0,3.55f,-4.8f,1.16f,1.16f,.2f,.785f);
        plate(chest,"spine",METAL,0,4.8f,3,4.2f,9.8f,2.4f,0);
        plate(chest,"cell",LIGHT,0,4.8f,4.36f,.75f,7,.35f,0);
        plate(chest,"battery",BLACK,0,4.35f,4.65f,3.84f,3.84f,.68f,.785f);
        plate(chest,"cap",EDGE,0,4.35f,5.05f,2.94f,2.94f,.42f,.785f);
        plate(chest,"lattice",GLASS,0,4.35f,5.34f,2.32f,2.32f,.28f,.785f);
        plate(chest,"node",LIGHT,0,4.35f,5.51f,1.34f,1.34f,.2f,.785f);
        plate(belt,"band",BLACK,0,0,0,9,1.96f,5.9f,0);
        plate(belt,"clasp",GOLD,0,0,-3.2f,3,1.35f,.7f,0);
        plate(belt,"display",GLASS,0,0,-3.62f,1.8f,.75f,.16f,0);
        for(int s:new int[]{-1,1}){
            plate(head,"brace"+s,WHITE,s*2.72f,-2.15f,4.82f,2.8f,.88f,.57f,-s*.38f);
            for(int j=0;j<3;j++)
                plate(chest,"scapula"+s+j,j==1?METAL:WHITE,s*3.08f,2.44f+j*2.41f,3.53f,2.55f,1.93f,1.71f,-s*.4f);
            var ear=plate(head,"ear"+s,WHITE,s*4.64f,-4.4f,.34f,1.14f,4.23f,4.38f,0);
            plate(ear,"audio",GLASS,s*.64f,0,0,.3f,2.7f,2.63f,0);
            plate(ear,"axis",LIGHT,s*.85f,0,0,.2f,1.8f,.5f,0);
            plate(ear,"crest",METAL,s*.27f,-3.1f,.9f,.83f,6,1.1f,s*.26f);
            plate(ear,"antenna",LIGHT,s*1.11f,-6,.92f,.35f,2.6f,.48f,s*.26f);
            plate(head,"brow"+s,WHITE,s*2.44f,-6.39f,-4.48f,4.55f,1.27f,1.34f,-s*.18f);
            plate(head,"eye"+s,GLASS,s*2.1f,-4.35f,-4.89f,4.14f,.97f,.22f,-s*.19f);
            plate(head,"beam"+s,LIGHT,s*2.1f,-4.38f,-5.03f,3.85f,.38f,.17f,-s*.19f);
            plate(head,"cheek"+s,WHITE,s*3.25f,-1.89f,-4.35f,2.1f,2.73f,1.34f,s*.31f);
            plate(head,"vent"+s,BLACK,s*1.2f,-1.65f,-5.04f,.42f,1.72f,.26f,s*.28f);

            var shell=plate(chest,"chest"+s,WHITE,s*2.43f,2.86f,-3.1f,4.58f,3.88f,1.51f,-s*.3f);
            plate(shell,"seam",METAL,0,.71f,-.85f,4.3f,.79f,.28f,0);
            plate(shell,"lumen",LIGHT,0,.65f,-1.03f,3.95f,.3f,.17f,0);
            for(int i=0;i<3;i++){
                plate(chest,"lamella"+s+"_"+i,i==0?EDGE:METAL,s*1.82f,5.66f+i*1.46f,-2.86f,3.7f,1.31f,.8f,-s*.21f);
                plate(chest,"rib"+s+"_"+i,WHITE,s*3.8f,5.38f+i*1.52f,-.2f,1.25f,1.22f,5.3f,s*.21f);
            }
            // Detached vanes fan out from the back. The shorter inner pair carries the emitter rails.
            for(int i=0;i<3;i++) {
                float len=12-i*2;
                var wing=plate(chest,"wing"+s+"_"+i,i==0?WHITE:METAL,s*(8.5f+i*1.68f),
                        -1.2f+i*3.96f,5.1f+i*.85f,1.38f,len,1.54f,s*(.67f+i*.31f));
                plate(wing,"rail",BLACK,s*.91f,0,0,.57f,len-1,1.15f,0);
                plate(wing,"emitter",LIGHT,s*.88f,0,-.65f,.35f,len-1,.36f,0);
                plate(wing,"vein",GLASS,-s*.12f,0,.85f,.6f,len-.5f,.36f,0);
                plate(wing,"tip",LIGHT,0,-len/2-1.51f,0,.48f,2.88f,.48f,0);
                plate(wing,"lock",GOLD,0,len*.29f,0,1.63f,.6f,1.69f,0);
            }
            plate(belt,"skirt"+s,WHITE,s*4.68f,2.74f,0,1.21f,6.5f,5.3f,-s*.14f);
            plate(belt,"key"+s,GLASS,s*4.45f,1.8f,-2.78f,.64f,3.3f,.43f,-s*.14f);
            var arm=group(root,s<0?"right_arm":"left_arm",s*5,2,0);
            plate(arm,"suit",DARK,s,4,0,4.46f,12.12f,4.45f,0);
            var shoulder=plate(arm,"shoulder",WHITE,s*1.55f,-.18f,0,5.87f,3.37f,5.89f,s*.19f);
            plate(shoulder,"rim",METAL,0,1.28f,0,5.98f,.84f,6.03f,0);
            plate(shoulder,"stripe",LIGHT,0,.65f,-3,5.47f,.4f,.28f,0);
            plate(shoulder,"fin",EDGE,s*2.7f,-.71f,0,.86f,4.22f,4.61f,s*.28f);
            plate(arm,"cuff",METAL,s,7.49f,0,4.85f,4.47f,4.88f,0);
            plate(arm,"brace",WHITE,s*2,6.6f,-.13f,3.32f,3.44f,5.19f,0);
            plate(arm,"pin",LIGHT,s*2,6.68f,-2.83f,.56f,2.97f,.35f,0);
            plate(arm,"band",GLASS,s,8.92f,0,4.98f,.61f,5,0);
            var leg=group(root,s<0?"right_leg":"left_leg",s*1.9f,12,0);
            var thigh=group(leg,"thigh",0,0,0);
            var foot=group(leg,"foot",0,0,0);
            plate(thigh,"sleeve",DARK,0,3.36f,0,4.36f,6.71f,4.43f,0);
            plate(thigh,"plate",METAL,0,2.61f,-2.41f,3.18f,3.69f,.64f,0);
            plate(thigh,"track",EDGE,s*.75f,2.41f,-2.8f,.38f,2.85f,.16f,0);
            plate(thigh,"calf",METAL,0,3.69f,2.47f,2.87f,4.56f,.71f,0);
            plate(thigh,"rear",GLASS,0,3.32f,2.91f,1.86f,.46f,.28f,0);
            plate(thigh,"knee",WHITE,0,5.7f,-2.58f,2.87f,2.87f,1.3f,.785f);
            plate(thigh,"sensor",GLASS,0,5.7f,-3.29f,1.35f,1.35f,.37f,.785f);
            plate(foot,"shaft",METAL,0,8.58f,0,4.61f,4.22f,4.75f,0);
            plate(foot,"shin",WHITE,0,8.96f,-2.48f,3.62f,3.26f,.96f,0);
            plate(foot,"toe",METAL,0,10.96f,-.61f,4.61f,1.65f,5.92f,0);
            plate(foot,"sabatons",WHITE,0,10.71f,-3.62f,3.36f,1.31f,.47f,0);
            plate(foot,"heel",EDGE,0,8.95f,2.72f,3.16f,3.77f,.75f,0);
            plate(foot,"thruster",BLACK,0,9.12f,3.17f,2.46f,2.4f,.43f,0);
            plate(foot,"burner",LIGHT,0,9.38f,3.46f,1.6f,.51f,.28f,0);
            plate(foot,"sole",BLACK,0,11.91f,-.5f,4.76f,.7f,6.11f,0);
            plate(foot,"rim",LIGHT,0,11.46f,-.5f,4.68f,.23f,6.07f,0);
            plate(foot,"jet",GLASS,s*2.28f,8.8f,.2f,.6f,3.38f,1.28f,s*.12f);
        }
        return LayerDefinition.create(mesh,192,64);
    }
    void prepare(EquipmentSlot slot,float time) {
        boolean all=slot==null;
        setAllVisible(false);
        head.visible=all || slot==EquipmentSlot.HEAD;
        rightArm.visible=leftArm.visible=all || slot==EquipmentSlot.CHEST;
        body.visible=all || slot==EquipmentSlot.CHEST || slot==EquipmentSlot.LEGS;
        var chest=body.getChild("chest");
        chest.visible=all || slot==EquipmentSlot.CHEST;
        body.getChild("belt").visible=all || slot==EquipmentSlot.LEGS;
        for(int s:new int[]{-1,1})for(int i=0;i<3;i++)
            chest.getChild("wing"+s+"_"+i).zRot=s*(.67f+i*.31f+.06f*(float)Math.sin(time*.075+i*.4));
        for(var leg:new ModelPart[]{leftLeg,rightLeg}){
            leg.visible=all || slot==EquipmentSlot.LEGS || slot==EquipmentSlot.FEET;
            leg.getChild("thigh").visible=all || slot==EquipmentSlot.LEGS;
            leg.getChild("foot").visible=all || slot==EquipmentSlot.FEET;
        }
    }
}
