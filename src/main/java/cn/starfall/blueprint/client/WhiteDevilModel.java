package cn.starfall.blueprint.client;

import cn.starfall.blueprint.WhiteDevil;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

final class WhiteDevilModel extends HierarchicalModel<WhiteDevil> implements ArmedModel {
    private static final int IVORY = 0;
    private static final int SILVER = 1;
    private static final int WRAP = 2;
    private static final int GRAPHITE = 3;
    private static final int LIGHT = 4;
    private static final int CLOTH = 5;
    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightForearm;
    private final ModelPart leftForearm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart rightBoot;
    private final ModelPart leftBoot;
    private final ModelPart rightCloak;
    private final ModelPart leftCloak;

    WhiteDevilModel(ModelPart root) {
        this.root = root;
        body = root.getChild("body");
        head = body.getChild("head");
        rightArm = body.getChild("right_arm");
        leftArm = body.getChild("left_arm");
        rightForearm = rightArm.getChild("forearm");
        leftForearm = leftArm.getChild("forearm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        rightBoot = rightLeg.getChild("boot");
        leftBoot = leftLeg.getChild("boot");
        rightCloak = body.getChild("right_cloak");
        leftCloak = body.getChild("left_cloak");
    }

    static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", cubes()
                .texOffs(0, row(WRAP)).addBox(-4.1F, -10, -1.9F, 8.2F, 10, 3.8F)
                .texOffs(0, row(IVORY)).addBox(-4.6F, -11, -2.45F, 9.2F, 5, 4.8F)
                .texOffs(0, row(SILVER)).addBox(-3.4F, -6.2F, -2.28F, 6.8F, 3.5F, 4.1F)
                .texOffs(0, row(GRAPHITE)).addBox(-4.35F, -2.45F, -2.15F, 8.7F, 2.5F, 4.3F)
                .texOffs(0, row(SILVER)).addBox(-1.65F, -2.37F, -2.65F, 3.3F, 2.2F, 0.75F),
                PartPose.offset(0, 10.1F, 0));
        part(body, "chest_seal", LIGHT, -0.95F, -0.95F, -0.3F, 1.9F, 1.9F, 0.6F,
                PartPose.offsetAndRotation(0, -7.8F, -2.65F, 0, 0, 0.785F));
        PartDefinition head = body.addOrReplaceChild("head", cubes()
                .texOffs(0, row(WRAP)).addBox(-2.75F, -6, -2.45F, 5.5F, 6, 5)
                .texOffs(0, row(IVORY)).addBox(-3.1F, -6.9F, -2.55F, 6.2F, 3.9F, 5.3F)
                .texOffs(0, row(GRAPHITE)).addBox(-2.55F, -4.3F, -2.85F, 5.1F, 1.55F, 0.75F)
                .texOffs(0, row(IVORY)).addBox(-2.1F, -2.75F, -2.9F, 4.2F, 2.55F, 1.3F)
                .texOffs(0, row(SILVER)).addBox(-0.75F, -2.8F, -3.15F, 1.5F, 1.6F, 0.7F)
                .texOffs(0, row(LIGHT)).addBox(-2.36F, -3.66F, -2.92F, 1.65F, 0.43F, 0.27F)
                .texOffs(0, row(LIGHT)).addBox(0.71F, -3.66F, -2.92F, 1.65F, 0.43F, 0.27F),
                PartPose.offset(0, -11.1F, 0));
        head.addOrReplaceChild("hood_crown",cubes()
                .texOffs(0,row(IVORY)).addBox(-3.94F,-7.68F,-4.05F,7.88F,1.95F,8.1F)
                .texOffs(0,row(IVORY)).addBox(-3.1F,-8.24F,-3.12F,6.2F,0.76F,6.5F)
                .texOffs(0,row(CLOTH)).addBox(-3.45F,-6.35F,2.7F,6.9F,6.2F,1.69F)
                .texOffs(0,row(WRAP)).addBox(-2.84F,-5.9F,-2.83F,5.68F,1.81F,0.55F),
                PartPose.ZERO);
        part(head,"hood_fold",IVORY,-2.55F,-1,-1.15F,5.1F,4.6F,2.3F,
                PartPose.offsetAndRotation(0,-6.1F,3.85F,0.46F,0,0));
        for (int sign : new int[]{-1, 1}) {
            String side = sign < 0 ? "right" : "left";
            head.addOrReplaceChild(side + "_hood", cubes()
                    .texOffs(0,row(IVORY)).addBox(-0.85F,-1,-3.7F,1.7F,6.8F,7.45F)
                    .texOffs(0,row(CLOTH)).addBox(-1.07F,0,-4.05F,2.14F,6.6F,1.6F)
                    .texOffs(0,row(IVORY)).addBox(-0.94F,-0.7F,-4.16F,1.88F,5.85F,0.32F)
                    .texOffs(0,row(SILVER)).addBox(-sign*0.77F-0.11F,-0.72F,-4.24F,0.22F,5.86F,0.28F)
                    .texOffs(0,row(LIGHT)).addBox(-0.32F,3.5F,-4.28F,0.64F,1.35F,0.22F),
                    PartPose.offsetAndRotation(sign*3.2F,-6,0,-0.08F,0,-sign*0.105F));
            part(head,side+"_brow",IVORY,-2.16F,-0.62F,-1,4.32F,1.24F,2,
                    PartPose.offsetAndRotation(sign*1.88F,-6.12F,-3.7F,-0.18F,0,sign*0.28F));
            part(body,side+"_cowl",CLOTH,-2.95F,-1,-1.25F,5.9F,2.1F,2.5F,
                    PartPose.offsetAndRotation(sign*2.35F,-10.04F,-2.45F,-0.18F,0,-sign*0.36F));
            part(body,side+"_mantle",IVORY,-1.72F,-0.42F,-2.53F,3.44F,1.05F,5.06F,
                    PartPose.offsetAndRotation(sign*5.18F,-10.52F,0,0,0,sign*0.32F));
            part(body,side+"_cord",SILVER,-0.18F,0,-0.18F,0.36F,4.2F,0.36F,
                    PartPose.offsetAndRotation(sign*2,-9.5F,-3.05F,0.05F,0,-sign*0.14F));
            PartDefinition arm = body.addOrReplaceChild(side + "_arm", cubes()
                    .texOffs(0, row(WRAP)).addBox(-1.48F, -1.1F, -1.45F, 2.96F, 6.5F, 2.9F)
                    .texOffs(0, row(SILVER)).addBox(-1.7F, 2.1F, -1.68F, 3.4F, 2, 3.36F),
                    PartPose.offsetAndRotation(sign * 5, -9.5F, 0, 0, 0, -sign * 0.11F));
            PartDefinition shoulder = part(arm, "shoulder", IVORY, -2.35F, -2.2F, -2.08F, 4.7F, 3.45F, 4.45F,
                    PartPose.offsetAndRotation(sign * 0.5F, 0, 0, 0.07F, sign * 0.17F, -sign * 0.22F));
            part(shoulder, "ridge", SILVER, -1.55F, -0.7F, -1.32F, 3.1F, 1.12F, 2.8F,
                    PartPose.offsetAndRotation(sign * 0.3F, -2.12F, 0.17F, 0, 0, -sign * 0.23F));
            arm.addOrReplaceChild("forearm", cubes()
                    .texOffs(0, row(IVORY)).addBox(-1.64F, -0.55F, -1.65F, 3.28F, 4.25F, 3.3F)
                    .texOffs(0, row(WRAP)).addBox(-1.27F, 3.55F, -1.17F, 2.54F, 2.75F, 2.34F)
                    .texOffs(0, row(LIGHT)).addBox(-0.26F, 0.18F, -1.76F, 0.52F, 2.65F, 0.2F),
                    PartPose.offset(0, 4.95F, 0));
            PartDefinition leg = root.addOrReplaceChild(side + "_leg", cubes()
                    .texOffs(0, row(WRAP)).addBox(-1.67F, -0.5F, -1.57F, 3.34F, 7.25F, 3.14F)
                    .texOffs(0, row(IVORY)).addBox(-1.82F, 0.18F, -1.99F, 3.64F, 4.65F, 1.35F),
                    PartPose.offset(sign * 2.12F, 10.2F, 0));
            leg.addOrReplaceChild("boot", cubes()
                    .texOffs(0, row(WRAP)).addBox(-1.58F, -0.6F, -1.54F, 3.16F, 6.6F, 3.08F)
                    .texOffs(0, row(SILVER)).addBox(-1.76F, -0.65F, -1.97F, 3.52F, 5.05F, 1.52F)
                    .texOffs(0, row(IVORY)).addBox(-1.86F, 4.75F, -2.58F, 3.72F, 2.25F, 4.35F),
                    PartPose.offset(0, 6.8F, 0));
            PartDefinition cloak = body.addOrReplaceChild(side + "_cloak", cubes()
                    .texOffs(0, row(CLOTH)).addBox(-1.9F, 0, -0.18F, 3.8F, 11.1F, 0.55F)
                    .texOffs(0, row(IVORY)).addBox(sign * 1.54F - 0.19F, 0.2F, -0.21F, 0.38F, 10.75F, 0.6F),
                    PartPose.offsetAndRotation(sign * 2.04F, -9.55F, 2.6F, 0.18F, sign * 0.05F, -sign * 0.14F));
            part(cloak,"edge",IVORY,-1.1F,0,-0.1F,2.2F,12.7F,0.36F,
                    PartPose.offsetAndRotation(sign*1.5F,1.15F,0.66F,0.09F,0,-sign*0.22F));
            part(cloak, "tail", CLOTH, -1.57F, -0.05F, -0.15F, 3.14F, 7.3F, 0.47F,
                    PartPose.offsetAndRotation(-sign * 0.13F, 10.9F, 0, 0.09F, 0, sign * 0.07F));
        }
        return LayerDefinition.create(mesh, 64, 192);
    }

    @Override
    public void setupAnim(WhiteDevil entity, float stride, float speed, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float gait = Mth.cos(stride * 0.62F) * speed;
        float breathe = Mth.sin(age * 0.12F);
        head.yRot = Mth.clamp(yaw, -57, 57) * Mth.DEG_TO_RAD;
        head.xRot = pitch * Mth.DEG_TO_RAD * 0.8F;
        body.zRot = gait * 0.045F;
        body.y += Math.abs(gait) * 0.40F;
        rightArm.xRot = -0.15F + gait * 0.60F;
        leftArm.xRot = -0.09F - gait * 0.65F;
        rightForearm.xRot = -0.25F + gait * 0.15F;
        leftForearm.xRot = -0.19F - gait * 0.12F;
        rightLeg.xRot = -gait * 0.86F;
        leftLeg.xRot = gait * 0.86F;
        rightBoot.xRot = Math.max(0, gait * 0.44F);
        leftBoot.xRot = Math.max(0, -gait * 0.44F);
        rightCloak.xRot += 0.43F * speed + breathe * 0.045F - gait * 0.12F;
        leftCloak.xRot += 0.43F * speed + breathe * 0.045F + gait * 0.12F;
        rightCloak.getChild("tail").xRot += breathe * 0.115F - gait * 0.14F;
        leftCloak.getChild("tail").xRot += breathe * 0.115F + gait * 0.14F;

        int cast = entity.castTime();
        float partial = Mth.clamp(age - entity.tickCount, 0, 1);
        if (entity.dashTime() != 0) {
            boolean launched = entity.dashTime() < 0;
            body.xRot -= launched ? 0.83F : 0.41F;
            body.y += launched ? 0.4F : 1.8F;
            head.xRot -= body.xRot * 0.8F;
            rightArm.xRot = launched ? -1.2F : 0.55F;
            rightArm.zRot = launched ? 1.1F : 0.55F;
            leftArm.xRot = 1.25F;
            rightCloak.xRot = leftCloak.xRot = launched ? 2.1F : 0.65F;
            leftLeg.xRot = -0.94F;
            rightLeg.xRot = 0.92F;
        } else if (cast != 0) {
            float draw = cast > 0 ? Mth.clamp((WhiteDevil.CHARGE_TICKS - cast + partial) / 8, 0, 1)
                    : Mth.clamp((-cast - partial) / WhiteDevil.RELEASE_TICKS, 0, 1);
            float snap = cast < 0 ? draw : 0;
            body.yRot -= 0.32F * draw;
            body.xRot += 0.18F * draw - 0.23F * snap;
            rightArm.xRot -= 0.48F * draw;
            rightForearm.xRot -= 0.36F * draw;
            leftArm.xRot -= 1.34F * draw + 0.20F * snap;
            leftArm.yRot -= 0.30F * draw;
            leftForearm.xRot -= 0.68F * draw - 0.49F * snap;
            rightCloak.xRot += 0.37F * draw;
            leftCloak.xRot += 0.37F * draw;
        } else if (attackTime > 0) {
            float slash = Mth.sin(attackTime * Mth.PI);
            body.yRot += slash * (0.58F - attackTime);
            rightArm.xRot -= slash * 1.8F;
            rightArm.zRot -= slash * 0.52F;
            rightForearm.xRot -= slash * 0.47F;
            leftArm.xRot += slash * 0.29F;
        }
        if (entity.deathTime > 0) {
            float fall = Mth.clamp((entity.deathTime + partial) / 16, 0, 1);
            body.xRot += fall * 0.60F;
            body.y += fall * 2.8F;
            head.xRot += fall * 0.38F;
            rightLeg.xRot -= fall * 0.57F;
            leftLeg.xRot -= fall * 0.86F;
        }
    }

    @Override public ModelPart root() { return root; }

    @Override
    public void translateToHand(HumanoidArm arm, PoseStack pose) {
        boolean right = arm == HumanoidArm.RIGHT;
        root.translateAndRotate(pose);
        body.translateAndRotate(pose);
        (right ? rightArm : leftArm).translateAndRotate(pose);
        (right ? rightForearm : leftForearm).translateAndRotate(pose);
        pose.translate(0, 0.05, 0);
    }

    private static PartDefinition part(PartDefinition parent, String name, int material, float x, float y, float z,
                                       float width, float height, float depth, PartPose pose) {
        return parent.addOrReplaceChild(name, cubes().texOffs(0, row(material)).addBox(x, y, z, width, height, depth), pose);
    }

    private static CubeListBuilder cubes() { return CubeListBuilder.create(); }
    private static int row(int material) { return material * 32; }
}
