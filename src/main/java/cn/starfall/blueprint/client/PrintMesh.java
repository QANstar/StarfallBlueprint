package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/** Local-space mesh, captured once without spawning a vehicle. Y=0 is the build plate. */
final class PrintMesh implements VertexConsumer {
    static final ResourceLocation WHITE=StarfallBlueprint.id("textures/block/fab02/white.png");
    private static final Map<Integer,PrintMesh> CACHE=new HashMap<>();
    static PrintMesh of(Fabrication job){return CACHE.computeIfAbsent(job.action(),PrintMesh::new);}
    static void clear(){CACHE.clear();}
    private static final int FULL=LightTexture.FULL_BRIGHT, OVER=OverlayTexture.NO_OVERLAY;
    private final List<V> points=new ArrayList<>();
    private final V[] polygon=new V[8];
    private V current;
    private final ResourceLocation texture;
    final float height;
    private static class V {
        float x,y,z,u,v,nx,ny,nz;
        int color=-1;
        V(float x,float y,float z){this.x=x;this.y=y;this.z=z;}
        V cut(V b,float h){
            float t=(h-y)/(b.y-y);
            V a=new V(x+t*(b.x-x),h,z+t*(b.z-z));
            a.u=u+t*(b.u-u);a.v=v+t*(b.v-v);a.nx=nx;a.ny=ny;a.nz=nz;a.color=color;return a;
        }
        void emit(VertexConsumer out,PoseStack.Pose pose,int light,boolean ghost){
            out.addVertex(pose,x,y,z).setColor(ghost?0x2142d9ff:color).setUv(u,v).setOverlay(OVER)
                    .setLight(ghost?FULL:light).setNormal(pose,nx,ny,nz);
        }
    }
    @Override public VertexConsumer addVertex(float x,float y,float z){current=new V(x,y,z);points.add(current);return this;}
    @Override public VertexConsumer setColor(int r,int g,int b,int a){current.color=a<<24|r<<16|g<<8|b;return this;}
    @Override public VertexConsumer setUv(float u,float v){current.u=u;current.v=v;return this;}
    @Override public VertexConsumer setUv1(int u,int v){return this;}
    @Override public VertexConsumer setUv2(int u,int v){return this;}
    @Override public VertexConsumer setNormal(float x,float y,float z){current.nx=x;current.ny=y;current.nz=z;return this;}

    private PrintMesh(int action){
        var models=Minecraft.getInstance().getEntityModels();var pose=new PoseStack();
        boolean mech=action==2||action==18||action==54||action==55;
        texture=mech?BestMechModel.PALETTE_TEXTURE:WHITE;
        if(mech){
            pose.scale(-1,-1,1);
            if(action==2)new IndustrialRenderer.Model(models.bakeLayer(IndustrialRenderer.LAYER)).renderToBuffer(pose,this,FULL,OVER,-1);
            else{
                var model=new BestMechModel(models.bakeLayer(BestMechModel.LAYER));
                model.posePreview(switch(action){case 54->BestMechModel.Platform.COMBAT;case 55->BestMechModel.Platform.UNIVERSAL;default->BestMechModel.Platform.ENGINEERING;},0);
                model.renderToBuffer(pose,this,FULL,OVER,-1);
            }
        }else component(action);
        float x0=Float.MAX_VALUE,y0=x0,z0=x0,x1=-x0,y1=x1,z1=x1;
        for(var v:points){x0=Math.min(x0,v.x);y0=Math.min(y0,v.y);z0=Math.min(z0,v.z);x1=Math.max(x1,v.x);y1=Math.max(y1,v.y);z1=Math.max(z1,v.z);}
        float scale=1f/Math.max(y1-y0,(float)Math.hypot(x1-x0,z1-z0)*.86f);
        height=(y1-y0)*scale;
        for(var v:points){v.x=(v.x-(x0+x1)*.5f)*scale;v.z=(v.z-(z0+z1)*.5f)*scale;v.y=(v.y-y0)*scale;}
    }
    // Dedicated shop-floor shapes for the components whose inventory sprites are flat.
    private void component(int id){
        int dark=0xff213043,metal=0xff80949f,white=0xffd4ded9,orange=0xfffc8124;
        int accent=id>=46&&id<=48?0xffffcf54:id>=43&&id<=45?0xffff5940:0xff4fe9f8;
        if(id==3||id==21||id==40){
            box(-5,1,0,5,4,4,dark);box(-3,1,0,4,3,3,orange);box(0,1,0,2,3.5f,3.5f,metal);
            for(int i=0;i<5;i++)box(1+i,1,0,1.18f,3-i*.53f,3-i*.53f,i%2==0?white:metal);
            if(id==3)box(-5,-2,0,2,3,2,dark);else box(-7,1,0,2,5,5,orange);
        }else if(id==6||id==14||id==49){
            box(0,0,0,8,5,4,dark);box(0,.6f,2,6,2.8f,.4f,id==6?white:accent);
            for(int x:new int[]{-3,3})box(x,0,0,1,5.4f,4.4f,orange);
            box(0,3,0,4,1,1,metal);box(0,-1.5f,2,3,.5f,.5f,accent);
            if(id==6){box(0,.6f,2.3f,.6f,2,.3f,orange);box(0,.6f,2.3f,2,.6f,.3f,orange);}
            if(id==49)box(3,4,0,.4f,4,.4f,metal);
        }else if(id==19||id==51){
            box(0,0,0,8,5,2,dark);for(int i=-4;i<=4;i++)box(i,0,0,.48f,5,3,metal);
            for(int y:new int[]{-3,3})box(0,y,0,9,1,3,id==19?orange:accent);
        }else if(id==9||id==20||id==25||id==41){
            box(0,0,0,7,2,3,dark);
            for(int x:new int[]{-3,3}){
                box(x,1,0,2,6,3,metal);box(x,2,0,2.4f,2,3.5f,orange);
                box(x,-2,0,3,2,5,dark);box(x,-2,2.5f,2,.5f,.2f,accent);
                if(id==25)for(int z:new int[]{-2,2})box(x,-3,z,3.4f,2,2,metal);
            }
        }else if(id==23||id==50||id==44){
            box(0,0,0,6,7,3,dark);for(int x:new int[]{-3,3})box(x,1,0,3,6,4,white);
            for(int i=0;i<3;i++)box(0,2-i*2,2,6-i,1.6f,1,i==0?orange:metal);
        }else{
            int bands=id==24?5:id>=46&&id<=48?4:3;
            box(0,0,0,4,8,4,accent);
            for(int i=0;i<bands;i++)box(0,-4+8f*i/(bands-1),0,6,1,6,i==0||i==bands-1?dark:metal);
            for(int x:new int[]{-3,3})for(int z:new int[]{-2,2})box(x,0,z,1,8,1,id>=46&&id<=48?white:orange);
            for(int i=0;i<1+id%3;i++)box(i*1.3f-1.3f,4.9f,0,.7f,1,2,accent);
        }
    }
    private void box(float x,float y,float z,float w,float h,float d,int color){
        cube(this,new PoseStack(),x,y,z,w,h,d,color,FULL);
    }
    private static final int[][] FACES={{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}};
    static void cube(VertexConsumer out,PoseStack stack,float x,float y,float z,float w,float h,float d,int argb,int light){
        var p=stack.last();
        for(int i=0;i<6;i++){
            int sign=(i&1)*2-1;
            for(int k:FACES[i])out.addVertex(p,x+((k&1)-.5f)*w,y+(((k>>1)&1)-.5f)*h,z+((k>>2)-.5f)*d)
                    .setColor(argb).setUv(.5f,.5f).setOverlay(OVER).setLight(light).setNormal(p,i/2==0?sign:0,i/2==1?sign:0,i/2==2?sign:0);
        }
    }
    void draw(PoseStack pose,MultiBufferSource buffers,float progress,int light,boolean ghost){
        float plane=height*progress;
        if(progress>0)pass(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(texture)),plane,light,false);
        if(progress<1&&ghost)pass(pose.last(),buffers.getBuffer(RenderType.entityTranslucent(WHITE)),plane,FULL,true);
    }
    // Clip each quad to the horizontal plane. Triangles use a repeated last vertex on the QUADS pipeline.
    private void pass(PoseStack.Pose pose,VertexConsumer out,float plane,int light,boolean ghost){
        for(int i=0;i+3<points.size();i+=4){
            int n=0;V prev=points.get(i+3);boolean inside=(prev.y<=plane)!=ghost;
            for(int k=0;k<4;k++){
                V v=points.get(i+k);boolean keep=(v.y<=plane)!=ghost;
                if(inside!=keep)polygon[n++]=prev.cut(v,plane);
                if(keep)polygon[n++]=v;
                prev=v;inside=keep;
            }
            if(n<3)continue;
            if(n==4){for(int k=0;k<4;k++)polygon[k].emit(out,pose,light,ghost);continue;}
            for(int k=1;k<n-1;k++){
                polygon[0].emit(out,pose,light,ghost);polygon[k].emit(out,pose,light,ghost);
                polygon[k+1].emit(out,pose,light,ghost);polygon[k+1].emit(out,pose,light,ghost);
            }
        }
    }
}
