package cn.starfall.blueprint.client;

import cn.starfall.blueprint.FurnaceBattle.Move;
import cn.starfall.blueprint.FurnaceWarden;
import cn.starfall.blueprint.StarfallBlueprint;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class FurnaceWardenRenderer extends MobRenderer<FurnaceWarden, FurnaceWardenRenderer.Model> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(StarfallBlueprint.id("furnace_warden"), "main");
    private static final ResourceLocation TEXTURE = StarfallBlueprint.id("textures/entity/furnace_warden.png");
    private static final RenderType GLOW = RenderType.eyes(StarfallBlueprint.id("textures/entity/furnace_warden_glow.png"));

    FurnaceWardenRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 2.25f);
        addLayer(new EyesLayer<>(this) {
            @Override public RenderType renderType() { return GLOW; }
        });
    }
    @Override public ResourceLocation getTextureLocation(FurnaceWarden entity) { return TEXTURE; }
    @Override protected float getFlipDegrees(FurnaceWarden entity) { return 0; }
    @Override protected void scale(FurnaceWarden entity, PoseStack pose, float partialTick) { pose.scale(2.5f, 2.5f, 2.5f); }

    // Boxes use [material stripe, x, y, z, width, height, depth]. Pivots and neutral rotations are parent-relative.
    private record Joint(String name, String parent, float[] pivot, float[] rotation, float[][] boxes) {}
    static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        parts.put("root", mesh.getRoot());
        var id = StarfallBlueprint.id("rigs/furnace_warden.json");
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(id)) {
            for (Joint joint : new Gson().fromJson(reader, Joint[].class)) {
                CubeListBuilder cubes = CubeListBuilder.create();
                for (float[] box : joint.boxes()) {
                    cubes.texOffs(0, 32 * (int) box[0]).addBox(box[1], box[2], box[3], box[4], box[5], box[6]);
                }
                float[] p = joint.pivot(), r = joint.rotation();
                var pose = PartPose.offsetAndRotation(p[0], p[1], p[2], r[0]*Mth.DEG_TO_RAD, r[1]*Mth.DEG_TO_RAD, r[2]*Mth.DEG_TO_RAD);
                parts.put(joint.name(), parts.get(joint.parent()).addOrReplaceChild(joint.name(), cubes, pose));
            }
        } catch (IOException error) { throw new IllegalStateException("Unable to bake " + id, error); }
        return LayerDefinition.create(mesh, 128, 256);
    }

    static class Model extends HierarchicalModel<FurnaceWarden> {
        private final ModelPart root, body, hull, bridge, reactor, mount, ram, leftArm, rightArm, leftVent, rightVent;
        private final Leg leftLeg, rightLeg;
        private final ModelPart portPlate, starPlate, cannon, charge, rack, knuckles, breach;
        Model(ModelPart root) {
            this.root = root;
            body = root.getChild("body"); hull = body.getChild("hull"); bridge = hull.getChild("bridge");
            reactor = hull.getChild("reactor"); mount = hull.getChild("mount");
            portPlate = hull.getChild("port_cheek"); starPlate = hull.getChild("star_cheek");
            cannon = mount.getChild("cannon"); charge = cannon.getChild("charge");
            rack = hull.getChild("rack"); breach = hull.getChild("breach");
            leftArm = hull.getChild("port_arm"); rightArm = hull.getChild("star_arm"); ram = leftArm.getChild("ram");
            knuckles = ram.getChild("knuckles");
            leftVent = hull.getChild("port_pack").getChild("port_louver");
            rightVent = hull.getChild("star_pack").getChild("star_louver");
            leftLeg = new Leg(body, "port"); rightLeg = new Leg(body, "star");
        }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(FurnaceWarden entity, float stride, float speed, float age, float yaw, float pitch) {
            float partial = Mth.clamp(age - entity.tickCount, 0, 1);
            pose(entity.action(), entity.actionRemaining(partial), stride, speed, age, yaw, pitch,
                    1 - entity.getHealth() / entity.getMaxHealth(), entity.hurtTime,
                    entity.deathTime > 0 ? entity.deathTime + partial : 0);
        }
        private void pose(Move move, float remaining, float stride, float speed, float age, float yaw,
                          float pitch, float heat, int hurt, float death) {
            root.getAllParts().forEach(ModelPart::resetPose);
            charge.visible = breach.visible = false;
            if (death > 0) {
                float t = death;
                float fold = (float)Mth.smoothstep(Mth.clamp((t-8)/20f, 0, 1));
                float slump = (float)Mth.smoothstep(Mth.clamp((t-24)/24f, 0, 1));
                body.y += 10 * fold;
                leftLeg.kneel(fold); rightLeg.kneel(fold * .85f);
                hull.xRot += .92f * slump;
                hull.zRot += .42f * slump + .06f * Mth.sin(t*1.6f) * (1-fold);
                bridge.xRot += .35f * slump;
                leftArm.xRot -= .65f * fold; rightArm.zRot += .25f * slump;
                mount.xRot += .62f * slump;
                leftVent.xRot = rightVent.xRot = .85f * (1-slump);
                reactor.zRot += 1.6f * fold;
                return;
            }
            float load = move == Move.READY ? Math.min(1, speed) : 0, phase = stride * 0.55f;
            float gait = Mth.sin(phase) * load;
            float breathe = Mth.sin(age * 0.095f);
            float swing = move == Move.READY ? Mth.sin(Mth.sqrt(attackTime) * Mth.PI) : 0;
            body.y += 1.6f + Math.abs(gait) * 0.8f;
            body.zRot += gait * 0.05f;
            hull.yRot += gait * 0.018f - swing * 0.58f;
            hull.xRot += breathe * 0.018f - swing * 0.16f;
            bridge.yRot += Mth.clamp(yaw, -55, 55) * Mth.DEG_TO_RAD;
            bridge.xRot += Mth.clamp(pitch, -25, 25) * Mth.DEG_TO_RAD;
            mount.yRot += Mth.clamp(bridge.yRot * .45f, -.38f, .14f);
            mount.xRot += Mth.clamp(pitch * Mth.DEG_TO_RAD * .5f, -.2f, .16f);
            leftVent.xRot = rightVent.xRot = .1f + (breathe + 1) * .08f + heat * .28f;
            reactor.zRot += breathe * .055f;
            leftLeg.step(gait, load); rightLeg.step(-gait, load);
            leftArm.xRot += gait * 0.27f - swing * 1.55f;
            leftArm.zRot += swing * 0.4f;
            ram.xRot -= swing * .25f;
            rightArm.xRot -= gait * 0.27f - swing * 0.4f;
            switch (move) {
                case DROP, DESCEND, LAND -> {
                    float contact = move == Move.LAND ? 1 : (float)Mth.smoothstep(Mth.clamp((6-remaining)/6,0,1));
                    float hold = move == Move.LAND ? (float)Mth.smoothstep(Mth.clamp(remaining/12,0,1)) : 1;
                    float slam = hold * contact;
                    float wind = hold - slam;
                    body.y += 13.8f*slam;
                    hull.xRot = Mth.lerp(hold,hull.xRot,.38f+.52f*contact);
                    bridge.xRot -= .65f*slam;
                    // Fold the trailing shin flat and plant the opposite boot ahead of the hip.
                    leftLeg.plant(hold,-.18f,1.60f,-1.28f);
                    rightLeg.plant(hold,-1.72f,1.16f,.56f);
                    leftArm.zRot *= 1-hold;
                    leftArm.xRot = Mth.lerp(hold,leftArm.xRot,-hull.xRot-1.3f*wind);
                    ram.xRot = Mth.lerp(hold,ram.xRot,-.8f*wind);
                    knuckles.y += 2.5f*slam;
                    rightArm.xRot += .6f*hold;
                    rightArm.zRot -= .65f*hold;
                    leftVent.xRot += .7f*hold; rightVent.xRot += .7f*hold;
                }
                case HOVER, BARRAGE -> {
                    float flight = move == Move.HOVER ? 1 : Mth.sin(Mth.PI*Mth.clamp(remaining/32,0,1));
                    leftLeg.kneel(.75f*flight); rightLeg.kneel(.45f*flight);
                    hull.xRot += .35f*flight; mount.xRot += .3f*flight;
                    rack.y -= 4*flight; rack.xRot -= .55f*flight;
                    leftArm.zRot += .46f*flight; rightArm.zRot -= .46f*flight;
                    leftVent.xRot += flight; rightVent.xRot += flight;
                }
                case SWEEP -> {
                    float wind = Mth.clamp((16-remaining)/8,0,1);
                    float cut = (float)Mth.smoothstep(Mth.clamp((7-remaining)/6,0,1));
                    hull.yRot += wind*(1.15f-2.6f*cut);
                    leftArm.xRot -= wind*(1.2f+.6f*cut); leftArm.zRot += wind*(.6f-1.1f*cut);
                    knuckles.y += 2.5f * cut;
                }
                case CANNON -> {
                    float brace = Mth.clamp((12-remaining)/6,0,1);
                    leftLeg.kneel(.4f*brace); rightLeg.kneel(.4f*brace);
                    body.y += 2.3f * brace;
                    leftVent.xRot += brace*.55f; rightVent.xRot += brace*.55f;
                    float kick = Mth.clamp(1-remaining,0,1);
                    hull.xRot += brace*(.08f-.12f*kick);
                    mount.y -= 1.5f * brace;
                    cannon.z += -3*brace + 4*kick;
                    charge.visible = remaining < 12;
                    charge.xScale = charge.yScale = .45f + .75f * Mth.clamp((12-remaining)/11,0,1);
                }
                case LEAP, RING -> {
                    float fold = move == Move.LEAP ? Mth.clamp((36-remaining)/12,0,1)
                            : (float)Mth.smoothstep(Mth.clamp(remaining/20,0,1));
                    body.y += 7 * fold;
                    leftLeg.kneel(.95f*fold); rightLeg.kneel(.88f*fold); hull.xRot += .56f*fold;
                    leftArm.zRot += .65f*fold; rightArm.zRot -= .65f*fold;
                }
                case EXPOSED -> {
                    float open = (float)Mth.smoothstep(Mth.clamp(Math.min(60-remaining,remaining)/7,0,1));
                    portPlate.x -= 2*open; starPlate.x += 2*open;
                    portPlate.zRot += .38f*open; starPlate.zRot -= .38f*open;
                    leftArm.zRot += .22f*open; rightArm.zRot -= .22f*open;
                    reactor.z -= open*(2 + .25f*Mth.sin(age*.55f));
                    reactor.zRot += (60-remaining)*Mth.TWO_PI/60;
                    breach.visible = open > .3f;
                    leftVent.xRot += open*.7f; rightVent.xRot += open*.7f;
                }
                case REPAIR -> {
                    float deploy = Mth.clamp(Math.min(30-remaining,remaining)/6,0,1);
                    rack.y -= 3*deploy; rack.xRot -= .5f*deploy;
                    rightArm.xRot -= .65f*deploy;
                    leftVent.xRot += .6f*deploy; rightVent.xRot += .6f*deploy;
                }
                default -> { }
            }
            hull.zRot += Mth.sin(hurt * 1.9f) * hurt * 0.009f;
        }
        private record Leg(ModelPart thigh, ModelPart shin, ModelPart foot) {
            Leg(ModelPart body, String side) { this(body.getChild(side+"_thigh"), body.getChild(side+"_thigh").getChild(side+"_shin"), body.getChild(side+"_thigh").getChild(side+"_shin").getChild(side+"_foot")); }
            void plant(float weight,float hip,float knee,float ankle) {
                thigh.xRot=Mth.lerp(weight,thigh.xRot,hip);
                shin.xRot=Mth.lerp(weight,shin.xRot,knee);
                foot.xRot=Mth.lerp(weight,foot.xRot,ankle);
            }
            void kneel(float depth) { thigh.xRot -= .85f * depth; shin.xRot += 1.55f * depth; foot.xRot -= .7f * depth; }
            void step(float gait, float load) {
                float fold = Math.max(0, gait) * 0.55f;
                thigh.xRot += gait * 0.48f;
                shin.xRot += fold;
                foot.xRot -= gait * 0.34f + fold * 0.8f;
            }
        }
    }
}
