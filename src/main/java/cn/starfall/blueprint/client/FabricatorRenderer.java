package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

final class FabricatorRenderer implements BlockEntityRenderer<Fabricator> {
    FabricatorRenderer(BlockEntityRendererProvider.Context context){PrintMesh.clear();}
    @Override public AABB getRenderBoundingBox(Fabricator f){return new AABB(f.getBlockPos()).inflate(1);}
    @Override public boolean shouldRender(Fabricator f,net.minecraft.world.phys.Vec3 camera){
        return f.getBlockState().getValue(BestWorkbenchBlock.PART)==0&&f.getBlockPos().getCenter().distanceToSqr(camera)<4096;
    }
    private static void beam(VertexConsumer out,PoseStack p,float x,float y,float z,float u,float v,float w,float radius,int color){
        var delta=new Vector3f(u-x,v-y,w-z);float length=delta.length();if(length<.0001f)return;
        p.pushPose();p.translate(x,y,z);p.mulPose(new org.joml.Quaternionf().rotationTo(new Vector3f(0,1,0),delta.normalize()));
        PrintMesh.cube(out,p,0,length/2,0,radius,length,radius,color,LightTexture.FULL_BRIGHT);p.popPose();
    }
    static float fraction(float paid,int total){return Mth.clamp((paid/total-.05f)/.92f,0,1);}
    @Override public void render(Fabricator f,float partial,PoseStack p,MultiBufferSource buffers,int light,int overlay){
        var level=f.getLevel();if(level==null||f.getBlockState().getValue(BestWorkbenchBlock.PART)!=0)return;
        var dir=f.getBlockState().getValue(BestWorkbenchBlock.FACING);
        var center=f.getBlockPos().getCenter().add(net.minecraft.world.phys.Vec3.atLowerCornerOf(LargeMachineBlock.offset(dir,3)).scale(.5));
        double dist=center.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        p.pushPose();p.translate(.5,0,.5);p.mulPose(Axis.YP.rotationDegrees(-dir.toYRot()));p.translate(-.5,0,-.5);
        float now=(level.getGameTime()%7200)+partial;
        float paid=f.paid()+(f.status()==Fabricator.PRINTING?Math.min(5,Math.max(0,level.getGameTime()-f.syncTime+partial))*f.rate():0);
        draw(p,buffers,light,f.plan(),f.status(),now,paid,dist);
        p.popPose();
    }
    static void draw(PoseStack p,MultiBufferSource buffers,int light,Fabrication plan,int status,float now,float paid,double dist){
        p.pushPose();
        boolean live=status==Fabricator.PRINTING;
        int tint=switch(status){
            case Fabricator.PRINTING -> 0xff48efff;
            case Fabricator.DONE -> 0xff55ff99;
            case Fabricator.IDLE -> 0xff43677e;
            default -> 0xffff8b39;
        };
        float stage=plan==null?0:fraction(paid,plan.total());
        float time=plan==null?0:paid/plan.watts();
        float y=.39f;
        if(plan!=null&&dist<1024){
            var mesh=PrintMesh.of(plan);
            p.pushPose();p.translate(0,y,0);
            p.mulPose(Axis.YP.rotationDegrees(153+(status==Fabricator.LOADING||status==Fabricator.DONE?now*.6f:0)));
            p.scale(1.08f,1.08f,1.08f);mesh.draw(p,buffers,stage,light,true);p.popPose();
            y+=mesh.height*1.08f*stage;
        }
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(PrintMesh.WHITE));int full=LightTexture.FULL_BRIGHT;
        PrintMesh.cube(out,p,-.39f,.331f,1,.56f,.037f,.025f,tint,full);
        for(int i=0;i<14;i++)PrintMesh.cube(out,p,-.77f+.117f*i,1.727f,.949f,.094f,.025f,.04f,i*1f/14<stage?tint:0xff273645,full);
        for(int side:new int[]{-1,1}){
            float x=side*(plan==null||status==Fabricator.DONE?.64f:.49f+.15f*Mth.sin(time*.15f));
            float z=side*.28f;
            PrintMesh.cube(out,p,x,1.71f,z,.25f,.14f,.2f,0xffe7802b,light);
            PrintMesh.cube(out,p,x,1.6f,z,.16f,.11f,.16f,0xff344457,light);
            PrintMesh.cube(out,p,x,1.53f,z,.075f,.04f,.075f,tint,full);
            if(!live||dist>=1024)continue;
            float tx=side*(.26f+.14f*Mth.cos(time*.24f)),tz=.19f+.14f*Mth.sin(time*.19f+side);
            beam(out,p,x,1.51f,z,tx,y,tz,.021f,0xff69ffff);
            if(dist<256)for(int i=0;i<5;i++){
                float t=(time*.12f+i*.2f)%1;
                PrintMesh.cube(out,p,tx+.11f*t*Mth.sin(i*7),y+.12f*t*(1-t)*4,tz+.12f*t*Mth.cos(i*7),.012f,.014f,.012f,i%2==0?tint:0xffffb25e,full);
            }
        }
        if(live&&dist<1024){
            var glow=buffers.getBuffer(RenderType.entityTranslucent(PrintMesh.WHITE));
            PrintMesh.cube(glow,p,0,y,0,1.12f,.003f,1.12f,0x203ce6ff,full);
            for(int i=0;i<4;i++){
                p.mulPose(Axis.YP.rotationDegrees(90));PrintMesh.cube(glow,p,0,y,.56f,1.12f,.012f,.012f,0xaa6afaff,full);
            }
        }
        p.popPose();
    }
}
