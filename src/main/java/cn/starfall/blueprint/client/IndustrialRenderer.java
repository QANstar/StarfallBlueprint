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
    private static final Block DARK = Blocks.POLISHED_DEEPSLATE, ARMOR = Blocks.YELLOW_CONCRETE,
            STEEL = Blocks.IRON_BLOCK, LIGHT = Blocks.SEA_LANTERN;
    public IndustrialRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius = .5f; }
    @Override public ResourceLocation getTextureLocation(IndustrialMech m) { return TextureAtlas.LOCATION_BLOCKS; }
    // Local units are sixteenths. Front is +Z, leaving the upper cab open for both riders.
    private record Frame(PoseStack pose, MultiBufferSource buffers, int light) {
        void box(Block block, float x, float y, float z, float w, float h, float d) {
            pose.pushPose();
            pose.translate(x-w/2,y,z-d/2);
            pose.scale(w,h,d);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(), pose, buffers,
                    block == LIGHT ? 0xf000f0 : light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
    @Override public void render(IndustrialMech m, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,m.yRotO,m.getYRot())));
        pose.scale(.0625f,.0625f,.0625f);
        Frame f = new Frame(pose,buffers,light);
        f.box(DARK,0,6,0,13,3,16);
        f.box(ARMOR,0,8,7,13,5,2);
        f.box(DARK,0,10,8,9,2,1);
        f.box(LIGHT,0,10,8.6f,6,1,1);
        f.box(Blocks.CUT_COPPER,0,8,-8,12,8,4);
        f.box(DARK,0,16,-8,13,1,4);
        f.box(STEEL,0,12,-10,3,3,1);
        float motion = m.walkAnimation.speed(partial);
        for (int side : new int[]{-1,1}) {
            float stride = side*Mth.sin(m.walkAnimation.position(partial)) * motion;
            float lift = Math.max(0,stride)*2;
            f.box(DARK,side*4,lift,stride*3,6,2,9);
            f.box(STEEL,side*4,2+lift,stride,3,5,3);
            f.box(ARMOR,side*4,3+lift,stride+2,5,3,3);
            f.box(DARK,side*6,9,-6,2,14,2);
            f.box(ARMOR,side*6,20,-5,2,3,4);
            f.box(LIGHT,side*6,21,-2.9f,1,1,1);
            f.box(STEEL,side*6,14,0,1,1,13);
            f.box(DARK,side*6,9,5,2,6,2);
            f.box(ARMOR,side*7,10,0,3,4,7);
            float reach = (m.stroke() % 2 == 0 ? 0 : 2);
            f.box(STEEL,side*7,8,4+reach,2,2,7);
            f.box(DARK,side*7,7,7+reach,3,4,3);
            if (side == 1) {
                for(int i=0;i<3;i++) f.box(i==1?DARK:STEEL,7,7+i*.5f,9+reach+i,3-i,3-i,1);
            } else for(int tooth : new int[]{-1,1}) f.box(STEEL,-7,8+tooth*1.5f,10+reach,2,1,4);
        }
        pose.popPose();
        super.render(m,yaw,partial,pose,buffers,light);
    }
}
