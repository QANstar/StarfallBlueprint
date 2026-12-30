package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SalvageRenderer extends MobRenderer<SalvageBot,SalvageRenderer.Rig> {
    static final ModelLayerLocation SAPPER = new ModelLayerLocation(StarfallBlueprint.id("best_sapper"),"main");
    static final ModelLayerLocation SENTRY = new ModelLayerLocation(StarfallBlueprint.id("haijia_sentry"),"main");
    private final ResourceLocation texture;
    SalvageRenderer(EntityRendererProvider.Context ctx,ModelLayerLocation layer) {
        super(ctx,new Rig(ctx.bakeLayer(layer)),0.55F);
        texture=StarfallBlueprint.id("textures/entity/"+layer.getModel().getPath()+".png");
    }
    @Override public ResourceLocation getTextureLocation(SalvageBot bot) { return texture; }

    static LayerDefinition sapper() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("hull",CubeListBuilder.create()
                .texOffs(0,0).addBox(-6,-5,-4,12,10,8)
                .texOffs(0,24).addBox(-5,-4,-5,10,6,1)
                .texOffs(0,48).addBox(-4,-4,4,8,9,3)
                .texOffs(0,72).addBox(-3,-3,-5.2F,6,1,1),PartPose.offset(0,11,0));
        root.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,48).addBox(-4,-5,-4,8,5,7)
                .texOffs(0,24).addBox(-5,-6,-5,10,2,9)
                .texOffs(0,72).addBox(-2,-3,-4.5F,4,2,1),PartPose.offset(0,6,0));
        for (int i : new int[]{-1,1}) {
            root.addOrReplaceChild("leg"+i,CubeListBuilder.create()
                    .texOffs(0,48).addBox(-2,0,-2,4,7,4)
                    .texOffs(0,0).addBox(-2.5F,3,-3,5,4,6)
                    .texOffs(0,24).addBox(-2.5F,6,-4,5,2,7),PartPose.offset(i*3,16,0));
            root.addOrReplaceChild("arm"+i,CubeListBuilder.create()
                    .texOffs(0,24).addBox(-2.5F,-2,-3,5,5,6)
                    .texOffs(0,48).addBox(-1.5F,2,-1.5F,3,7,3)
                    .texOffs(0,0).addBox(-2.5F,6,-4,5,5,6)
                    .texOffs(0,24).addBox(-2,7,-6,4,4,2)
                    .texOffs(0,48).addBox(-1,8,-9,2,2,3),PartPose.offset(i*7.8F,7,0));
        }
        return LayerDefinition.create(mesh,64,96);
    }

    static LayerDefinition sentry() {
        var mesh=new MeshDefinition();
        var turret=mesh.getRoot().addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,0).addBox(-5,-4,-5,10,7,10)
                .texOffs(0,48).addBox(-4,-3,-6,8,5,2)
                .texOffs(0,72).addBox(-3,-2,-6.25F,6,2,1)
                .texOffs(0,24).addBox(-2,3,-2,4,2,4)
                .texOffs(0,48).addBox(-1,-7,3,2,4,1),PartPose.offset(0,14,0));
        for (int i : new int[]{-1,1}) {
            turret.addOrReplaceChild("wing"+i,CubeListBuilder.create()
                    .texOffs(0,48).addBox(-3,-1,-3,6,3,8)
                    .texOffs(0,0).addBox(-2,-2,-4,4,3,10)
                    .texOffs(0,24).addBox(-2,-2.1F,2,4,3,1)
                    .texOffs(0,48).addBox(-1,1,-7,2,2,8)
                    .texOffs(0,72).addBox(-1,1,-7.3F,2,2,1)
                    .texOffs(0,72).addBox(-1.5F,2,2,3,1,3),PartPose.offset(i*7,0,0));
        }
        return LayerDefinition.create(mesh,64,96);
    }
    static final class Rig extends HierarchicalModel<SalvageBot> {
        private final ModelPart root;
        Rig(ModelPart root) { this.root=root; }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(SalvageBot bot,float walk,float speed,float age,float yaw,float pitch) {
            var head=root.getChild("head");
            head.yRot=yaw*Mth.DEG_TO_RAD;
            head.xRot=pitch*Mth.DEG_TO_RAD;
            if (bot.sentry()) {
                head.y=14+Mth.sin(age*0.18F)*1.3F;
                for(int i : new int[]{-1,1}) head.getChild("wing"+i).zRot=i*(0.18F+speed*0.25F);
            } else {
                float gait=Mth.cos(walk*0.65F)*speed;
                if (bot.staggered()) head.xRot=.9f;
                for(int i : new int[]{-1,1}) {
                    root.getChild("leg"+i).xRot=i*gait;
                    root.getChild("arm"+i).xRot=-i*gait*0.55F-0.25F-Mth.sin(attackTime*Mth.PI)*1.25F;
                    if (bot.staggered()) root.getChild("arm"+i).xRot=.2f+i*.12f*Mth.sin(age*.7f);
                }
            }
        }
    }
}
