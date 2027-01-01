package cn.starfall.blueprint.client;

import cn.starfall.blueprint.FrostTitan;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Chamfered ice plates around a luminous core. The visor faces local +Z. */
final class FrostTitanRenderer extends EntityRenderer<FrostTitan> {
    FrostTitanRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=.86f;}
    @Override public ResourceLocation getTextureLocation(FrostTitan entity){
        return net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
    }
    @Override public void render(FrostTitan entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        super.render(entity,yaw,partial,pose,buffers,light);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,entity.yBodyRotO,entity.yBodyRot)));
        float stride=Mth.cos(entity.walkAnimation.position(partial)*.55f)*entity.walkAnimation.speed(partial);
        draw(pose,buffers.getBuffer(RenderType.debugStructureQuads()),stride,entity.getAttackAnim(partial),entity.tickCount+partial);
        pose.popPose();
    }
    private static final int DEEP=0xff23527a, BLUE=0xff388dc2, ICE=0xff8ae5f8, GLOW=0xffefffff;
    private static final float[] X={-.62f,.62f,1,1,.62f,-.62f,-1,-1};
    private static final float[] Z={1,1,.55f,-.55f,-1,-1,-.55f,.55f};
    private static void plate(PoseStack s,VertexConsumer b,float x,float y,float z,float w,float h,float d,
                              float taper,int dark,int face,int rim) {
        var m=s.last().pose();
        for(int i=0;i<8;i++){
            int j=(i+1)%8;
            int tone=i==0 || i==4?face:i==1 || i==5?rim:dark;
            b.addVertex(m,x+w*X[i]*taper,y+h,z+d*Z[i]*taper).setColor(tone);
            b.addVertex(m,x+w*X[j]*taper,y+h,z+d*Z[j]*taper).setColor(tone);
            b.addVertex(m,x+w*X[j],y,z+d*Z[j]).setColor(dark);
            b.addVertex(m,x+w*X[i],y,z+d*Z[i]).setColor(dark);
            for(int k=0;k<2;k++) {
                float a=k==0?1:taper,top=y+h*k;
                int color=k==0?dark:rim;
                b.addVertex(m,x,top,z).setColor(color);
                b.addVertex(m,x+w*X[i]*a,top,z+d*Z[i]*a).setColor(color);
                b.addVertex(m,x+w*X[j]*a,top,z+d*Z[j]*a).setColor(color);
                b.addVertex(m,x,top,z).setColor(color);
            }
        }
    }
    static void draw(PoseStack s,VertexConsumer b,float stride,float swing,float age){
        float lift=.03f*Mth.sin(age*.095f);
        float smash=Mth.sin(swing*Mth.PI);
        for(int side=-1;side<=1;side+=2){
            s.pushPose();
            s.translate(.34*side,1.16,0);
            s.mulPose(Axis.XP.rotationDegrees(stride*side*26));
            plate(s,b,0,-1.15f,.045f,.31f,.82f,.36f,.77f,DEEP,BLUE,ICE);
            plate(s,b,0,-1.16f,.12f,.325f,.25f,.4f,.9f,DEEP,BLUE,ICE);
            plate(s,b,0,-.54f,.04f,.28f,.12f,.31f,1.06f,BLUE,ICE,GLOW);
            plate(s,b,0,-.44f,0,.23f,.55f,.25f,1,DEEP,DEEP,BLUE);
            s.popPose();
        }
        s.translate(0,lift-.14*smash,0);
        plate(s,b,0,1.08f,0,.43f,.94f,.31f,1.18f,DEEP,BLUE,ICE);
        plate(s,b,0,1.23f,0,.56f,.18f,.36f,.93f,DEEP,BLUE,ICE);
        plate(s,b,0,1.6f,0,.47f,1.04f,.37f,1.55f,BLUE,ICE,GLOW);
        plate(s,b,0,2.23f,.51f,.2f,.31f,.13f,0,ICE,GLOW,GLOW);
        plate(s,b,0,2.23f,.51f,.2f,-.38f,.13f,0,ICE,GLOW,GLOW);
        plate(s,b,0,2.64f,.08f,.34f,.56f,.32f,1.08f,DEEP,BLUE,ICE);
        plate(s,b,0,2.89f,.4f,.29f,.07f,.05f,1,ICE,GLOW,GLOW);
        plate(s,b,0,2.98f,.07f,.405f,.26f,.395f,.76f,BLUE,ICE,GLOW);
        for(int side=-1;side<=1;side+=2){
            s.pushPose();
            s.translate(.88*side,2.41,0);
            s.mulPose(Axis.XP.rotationDegrees(stride*side*-19-115*smash));
            plate(s,b,0,-1.37f,0,.36f,.83f,.38f,.76f,DEEP,BLUE,ICE);
            plate(s,b,0,-1.18f,0,.365f,.11f,.39f,.94f,BLUE,ICE,GLOW);
            plate(s,b,0,-.81f,0,.33f,.18f,.37f,1.04f,DEEP,BLUE,ICE);
            plate(s,b,0,-.61f,0,.2f,.72f,.21f,1.15f,DEEP,BLUE,ICE);
            plate(s,b,0,-.29f,0,.37f,.59f,.4f,1.09f,BLUE,ICE,GLOW);
            s.mulPose(Axis.ZP.rotationDegrees(-side*19));
            plate(s,b,0,.2f,0,.26f,.64f,.29f,0,BLUE,ICE,GLOW);
            s.popPose();
        }
    }
}
