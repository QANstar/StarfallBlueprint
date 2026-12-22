package cn.starfall.blueprint.client;

import cn.starfall.blueprint.IndustrialMech;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class IndustrialRenderer extends EntityRenderer<IndustrialMech> {
    private static final Block DARK = Blocks.GRAY_CONCRETE, ARMOR = Blocks.YELLOW_CONCRETE,
            JOINT = Blocks.BLACK_CONCRETE, STEEL = Blocks.IRON_BLOCK, GLASS = Blocks.CYAN_CONCRETE,
            LIGHT = Blocks.SEA_LANTERN;
    public IndustrialRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius = .64f; }
    @Override public ResourceLocation getTextureLocation(IndustrialMech m) { return TextureAtlas.LOCATION_BLOCKS; }

    // Sixteenths, front +Z. Keep the central sightline and tandem seats clear.
    private record Frame(PoseStack pose, MultiBufferSource buffers, int light) {
        void box(Block block, float x, float y, float z, float w, float h, float d) {
            pose.pushPose();
            pose.translate(x-w/2,y,z-d/2);
            pose.scale(w,h,d);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(), pose, buffers,
                    block == LIGHT || block == GLASS ? 0xf000f0 : light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        void hull() {
            box(JOINT,0,8,0,14,4,20);
            box(DARK,0,11,0,13,2,19);
            // Sloped sensor cowl, recessed cyan optics and a striped impact bumper.
            pose.pushPose();
            pose.translate(0,10,11);
            pose.mulPose(Axis.XP.rotationDegrees(-18));
            box(ARMOR,0,0,0,14.75f,10,4);
            box(JOINT,0,3,2,13,6,1);
            box(GLASS,0,4,2.6f,11,4,.4f);
            box(LIGHT,0,6.6f,2.9f,9,.6f,.3f);
            // Inset trim on every shared axis: overlapping box faces fight in the depth buffer.
            box(DARK,0,.25f,2,14,2,1);
            for (int x=-4;x<=4;x+=4) box(ARMOR,x,.5f,2.6f,2,1.5f,.5f);
            pose.popPose();
            // Rear power spine with an exposed luminous cell and heat fins.
            box(DARK,0,9,-11,13.5f,15,4);
            box(ARMOR,0,21,-11,11,4,5);
            box(JOINT,0,12,-13,7,10,2);
            box(GLASS,0,13,-14,5,8,1);
            for (int y=14;y<=20;y+=3) box(LIGHT,0,y,-14.6f,4,.75f,.4f);
        }

        void limb(int side, float stride, float reach) {
            float lift = Math.max(0,stride)*2;
            pose.pushPose();
            pose.translate(side*4.5f,lift,stride*3);
            box(JOINT,0,0,1,7,2,11);
            box(DARK,0,1.75f,1,6,2.5f,10);
            box(ARMOR,0,2.25f,4,6.5f,2.25f,5.5f);
            box(STEEL,0,3.75f,-1,4,6.75f,4);
            box(DARK,0,4,2,5.5f,6,4);
            box(ARMOR,0,5,4,4.5f,4,2);
            box(LIGHT,0,7,5,3,.7f,.5f);
            pose.popPose();

            // Swept pylons frame the pilot rather than crossing the camera.
            pose.pushPose();
            pose.translate(side*7,11,-6);
            pose.mulPose(Axis.XP.rotationDegrees(-12));
            box(DARK,0,0,0,2.5f,18,5);
            box(ARMOR,0,10,0,4,7,6);
            box(JOINT,0,12,3,3,4,1);
            box(LIGHT,0,13,3.5f,2,2,.5f);
            box(GLASS,side*2,11,0,.5f,5,2);
            pose.popPose();
            box(DARK,side*7,11,0,3,6,17);
            box(ARMOR,side*7,16,0,3.5f,2,15);
            box(JOINT,side*9,13,0,4,6,9);
            pose.pushPose();
            pose.translate(side*9,17,0);
            pose.mulPose(Axis.ZP.rotationDegrees(-side*19));
            box(ARMOR,0,-1,0,6,5,11);
            box(STEEL,0,4,0,4,1,8);
            box(GLASS,side*3,0,0,.5f,2,8);
            pose.popPose();

            float x=side*10;
            box(STEEL,x,10,2,2.5f,5,5.5f);
            box(JOINT,x,9,6,4,4,8+reach);
            box(ARMOR,x,8,8+reach,5,6,6);
            box(DARK,x,7.75f,11+reach,5.5f,6.5f,2);
            box(LIGHT,x,13.75f,10+reach,3,1,1);
            if (side==1) {
                for (int i=0;i<4;i++) box(i%2==0?STEEL:DARK,x,8.5f+i*.6f,12.5f+reach+i*1.5f,5-i,5-i*1.2f,1.75f);
            } else {
                for (int tooth=-1;tooth<=1;tooth+=2) {
                    box(STEEL,x,10+tooth*2,14+reach,3,1.5f,5);
                    box(DARK,x,9.75f+tooth*1.5f,16+reach,3.5f,2,1.5f);
                }
            }
        }
    }
    @Override public void render(IndustrialMech m, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,m.yRotO,m.getYRot())));
        pose.scale(.0625f,.0625f,.0625f);
        Frame f = new Frame(pose,buffers,light);
        f.hull();
        float stride = Mth.sin(m.walkAnimation.position(partial))*m.walkAnimation.speed(partial);
        float reach = m.stroke()%2==0 ? 0 : 2;
        f.limb(-1,-stride,reach);
        f.limb(1,stride,reach);
        pose.popPose();
        super.render(m,yaw,partial,pose,buffers,light);
    }
}
