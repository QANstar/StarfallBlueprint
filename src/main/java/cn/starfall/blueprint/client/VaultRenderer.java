package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

final class VaultRenderer extends MobRenderer<VaultGuard,VaultRenderer.Rig> {
    private final ResourceLocation skin;
    private static ModelLayerLocation layer(String key) { return new ModelLayerLocation(StarfallBlueprint.id(key),"main"); }
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(layer("best_piledriver"),VaultRenderer::driver);
        e.registerLayerDefinition(layer("haijia_spotter"),VaultRenderer::spotter);
        e.registerLayerDefinition(layer("lc_shadow"),VaultRenderer::shadow);
    }
    static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        for (var type : java.util.List.of(VaultGuard.HAMMER,VaultGuard.RELAY,VaultGuard.SHADE))
            e.registerEntityRenderer(type.get(),ctx -> new VaultRenderer(ctx,type.getId().getPath()));
    }
    private VaultRenderer(EntityRendererProvider.Context ctx,String id) {
        super(ctx,new Rig(ctx.bakeLayer(layer(id))),0.52F);
        skin = StarfallBlueprint.id("textures/entity/"+id+".png");
    }
    @Override public ResourceLocation getTextureLocation(VaultGuard e) { return skin; }
    static LayerDefinition driver() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("frame",CubeListBuilder.create()
                .texOffs(0,0).addBox(-7,-1,-5,14,12,10)
                .texOffs(0,32).addBox(-6,0,-6,12,5,1)
                .texOffs(0,64).addBox(-5,-6,3,10,15,4),PartPose.offset(0,2,0));
        root.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,64).addBox(-4,-6,-5,8,6,7)
                .texOffs(0,32).addBox(-5,-7,-6,10,2,9)
                .texOffs(0,96).addBox(-3,-4,-6,6,2,1),PartPose.offset(0,1,0));
        for (int s : new int[]{-1,1}) {
            root.addOrReplaceChild("arm"+s,CubeListBuilder.create()
                    .texOffs(0,32).addBox(-3,-3,-4,6,6,8)
                    .texOffs(0,64).addBox(-2,2,-2,4,9,4)
                    .texOffs(0,0).addBox(-3,8,-4,6,8,8)
                    .texOffs(0,32).addBox(-4,14,-5,8,3,10)
                    .texOffs(0,96).addBox(-2,10,-5,4,1,1),PartPose.offset(9*s,4,0));
            root.addOrReplaceChild("leg"+s,CubeListBuilder.create()
                    .texOffs(0,64).addBox(-2,0,-2,4,8,4)
                    .texOffs(0,0).addBox(-3,5,-4,6,6,7)
                    .texOffs(0,32).addBox(-3,9,-6,6,2,3),PartPose.offset(4*s,13,0));
        }
        return LayerDefinition.create(mesh,64,128);
    }
    static LayerDefinition spotter() {
        var mesh=new MeshDefinition();
        var eye=mesh.getRoot().addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,0).addBox(-4,-4,-4,8,8,8)
                .texOffs(0,64).addBox(-3,-3,-6,6,6,2)
                .texOffs(0,96).addBox(-2,-2,-7,4,4,1)
                .texOffs(0,32).addBox(-2,4,-2,4,5,4)
                .texOffs(0,96).addBox(-1,9,-1,2,2,2),PartPose.offset(0,10,0));
        for (int s : new int[]{-1,1}) {
            var sail=eye.addOrReplaceChild("sail"+s,CubeListBuilder.create()
                    .texOffs(0,64).addBox(-2,-1,-1,4,2,2)
                    .texOffs(0,0).addBox(3*s-1,-8,-2,2,16,4)
                    .texOffs(0,32).addBox(3*s-2,-9,-3,4,3,6)
                    .texOffs(0,96).addBox(3*s-1,-5,-3,2,9,1),PartPose.offset(5*s,0,0));
            sail.addOrReplaceChild("fin",CubeListBuilder.create().texOffs(0,32).addBox(-1,0,0,2,3,9),
                    PartPose.offsetAndRotation(s*3,3,1,-0.55F,0,0));
        }
        return LayerDefinition.create(mesh,64,128);
    }
    static LayerDefinition shadow() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        root.addOrReplaceChild("frame",CubeListBuilder.create()
                .texOffs(0,64).addBox(-3,0,-2,6,10,4)
                .texOffs(0,0).addBox(-4,0,-3,8,5,6)
                .texOffs(0,32).addBox(-4,-1,-3.5F,8,2,7)
                .texOffs(0,96).addBox(-1,2,-4,2,2,1),PartPose.offset(0,2,0));
        root.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,0).addBox(-3,-6,-4,6,6,6)
                .texOffs(0,96).addBox(-3,-4,-4.4F,6,1,1)
                .texOffs(0,64).addBox(-2,-3,-5,4,3,1),PartPose.offset(0,2,0));
        for (int s : new int[]{-1,1}) {
            root.addOrReplaceChild("arm"+s,CubeListBuilder.create()
                    .texOffs(0,0).addBox(-1.5F,-1,-2,3,11,4)
                    .texOffs(0,32).addBox(-2,6,-2.5F,4,4,5)
                    .texOffs(0,96).addBox(-0.5F,9,-11,1,1,9),PartPose.offset(5*s,3,0));
            root.addOrReplaceChild("leg"+s,CubeListBuilder.create()
                    .texOffs(0,64).addBox(-1.5F,0,-2,3,12,4)
                    .texOffs(0,0).addBox(-2,6,-3,4,6,5),PartPose.offset(2*s,12,0));
            root.addOrReplaceChild("cloak"+s,CubeListBuilder.create().texOffs(0,32).addBox(-2,0,0,4,17,1),
                    PartPose.offsetAndRotation(2*s,2,3,0.3F,0,-s*0.12F));
        }
        return LayerDefinition.create(mesh,64,128);
    }
    static final class Rig extends HierarchicalModel<VaultGuard> {
        final ModelPart root;
        Rig(ModelPart root) { this.root=root; }
        public ModelPart root() { return root; }
        public void setupAnim(VaultGuard e,float walk,float speed,float age,float yaw,float pitch) {
            var head=root.getChild("head");
            head.yRot=yaw*Mth.DEG_TO_RAD; head.xRot=pitch*Mth.DEG_TO_RAD;
            if (e.braced()) head.xRot+=.32f;
            if (e.staggered()) head.xRot=.86f;
            if (e.getType()==VaultGuard.RELAY.get()) {
                head.y=10+1.25F*Mth.sin(age*0.18F);
                for (int s:new int[]{-1,1}) head.getChild("sail"+s).zRot=s*(0.28F+0.16F*Mth.cos(age*0.15F));
            } else for (int s:new int[]{-1,1}) {
                float step=s*Mth.cos(walk*0.66F)*speed;
                root.getChild("leg"+s).xRot=step;
                root.getChild("arm"+s).xRot=-0.25F-step*0.6F-1.75F*Mth.sin(attackTime*Mth.PI);
                if (e.braced()) root.getChild("arm"+s).xRot=-2.48f+.07f*Mth.sin(age*.9f);
                if (e.staggered()) root.getChild("arm"+s).xRot=.24f+.07f*Mth.sin(age*.7f);
                if (e.getType()==VaultGuard.SHADE.get()) root.getChild("cloak"+s).xRot=0.3F+speed+0.1F*Mth.sin(age*0.17F+s);
            }
        }
    }
}
