package cn.starfall.gala.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** World geometry uses the standard textured entity format and depth test, including under shader packs. */
final class GalaMesh {
    private static final int SIDES=16, ROWS=10;
    private static final Vec3[][] SKIN=new Vec3[ROWS+1][SIDES];
    private static final Vec3[][] NORMALS=new Vec3[ROWS+1][SIDES];
    private static final Vec3 UP=new Vec3(0,1,0), FRONT=new Vec3(0,0,1);
    private static final Vec3 LIGHT=new Vec3(-.48,.62,.62).normalize();
    static {
        for(int row=0;row<=ROWS;row++) {
            double phi=PI*row/ROWS, y=cos(phi), r=sin(phi)*(.84+.2*y);
            for(int i=0;i<SIDES;i++) {
                double a=2*PI*i/SIDES;
                SKIN[row][i]=new Vec3(cos(a)*r,y*1.1,sin(a)*r);
                NORMALS[row][i]=SKIN[row][i].normalize();
            }
        }
    }

    private final PoseStack.Pose matrix;
    private final MultiBufferSource source;
    private static final RenderType LIGHTS=RenderType.eyes(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(cn.starfall.gala.GalaMod.ID,"textures/entity/gala_halo.png"));
    private final Vec3 right, toward, eye,view;
    private VertexConsumer out;
    private boolean luminous;
    double fade=1;
    private final java.util.Map<Integer,int[][]> skins=new java.util.HashMap<>();

    GalaMesh(PoseStack pose, MultiBufferSource source, Vec3 eye,Vec3 view) {
        this.view=view;
        this.source=source;
        matrix=pose.last();
        toward=eye.subtract(0,20,0).normalize();
        right=UP.cross(toward).normalize();
        this.eye=eye;
        out=source.getBuffer(RenderType.entityTranslucent(cn.starfall.blueprint.StarfallBlueprint.id("textures/block/fab02/white.png")));
    }

    void luminous() {
        luminous=true;
        out=source.getBuffer(LIGHTS);
    }

    private void vertex(Vec3 p, int color, double alpha, Vec3 normal) {
        vertex(p,color,alpha,normal,.5f,.5f);
    }
    private void vertex(Vec3 p, int color, double alpha, Vec3 normal,float u,float v) {
        // The stock eyes pass adds RGB, so fade the light itself, not just the alpha channel.
        alpha*=fade;
        double brightness=luminous?clamp(alpha,0,1):1;
        out.addVertex(matrix,(float)p.x,(float)p.y,(float)p.z)
                .setColor((int)((color>>16&255)*brightness),(int)((color>>8&255)*brightness),
                        (int)((color&255)*brightness),luminous?255:(int)(clamp(alpha,0,1)*255))
                .setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(matrix,(float)normal.x,(float)normal.y,(float)normal.z);
    }

    void facet(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int base,int cap) {
        Vec3 n=b.subtract(a).cross(c.subtract(a)).normalize();
        vertex(a,base,1,n);vertex(b,base,1,n);vertex(c,cap,1,n);vertex(d,cap,1,n);
    }

    void line(Vec3 a,Vec3 b,double width,int color,double alpha) {
        streak(a,b,width,width,color,alpha,alpha);
    }
    // Adjacent strips share both vertices and irradiance; no overlapping camera-facing bars.
    void curtain(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int left,int right,double l,double r,boolean upper){
        Vec3 n=eye.subtract(a).normalize();
        vertex(a,left,upper?l:0,n);vertex(b,right,upper?r:0,n);
        vertex(c,right,upper?0:r,n);vertex(d,left,upper?0:l,n);
    }

    void streak(Vec3 a,Vec3 b,double start,double end,int color,double tail,double head) {
        Vec3 toward=eye.subtract(a).normalize();
        Vec3 span=b.subtract(a).cross(toward).normalize();
        if (span.lengthSqr()<.01) span=right;
        vertex(a.subtract(span.scale(start)),color,tail,toward);
        vertex(a.add(span.scale(start)),color,tail,toward);
        vertex(b.add(span.scale(end)),color,head,toward);
        vertex(b.subtract(span.scale(end)),color,head,toward);
    }

    boolean behind(Vec3 p,double r){return (p.x-eye.x)*view.x+(p.y-eye.y)*view.y+(p.z-eye.z)*view.z < -r;}
    void glow(Vec3 center,double size,int color,double alpha) {
        if (alpha*fade < .004 || behind(center,1.42*size)) return;
        // Only the soft halo faces the observer. Spark positions and trails stay in world space.
        Vec3 toward=eye.subtract(center).normalize();
        Vec3 dx=(abs(toward.y)>.98?FRONT:UP).cross(toward).normalize().scale(size), dy=toward.cross(dx);
        Vec3 bottom=center.subtract(dy),top=center.add(dy);
        vertex(bottom.subtract(dx),color,alpha,toward,0,1);
        vertex(bottom.add(dx),color,alpha,toward,1,1);
        vertex(top.add(dx),color,alpha,toward,1,0);
        vertex(top.subtract(dx),color,alpha,toward,0,0);
    }

    static int mix(int a,int b,double part) {
        double f=clamp(part,0,1);
        int color=0;
        for(int shift=0;shift<=16;shift+=8)
            color|=(int)(((a>>shift)&255)*(1-f)+((b>>shift)&255)*f)<<shift;
        return color;
    }

    private int[][] shade(int color) {
        int[][] shades=new int[ROWS+1][SIDES];
        Vec3 highlight=LIGHT.add(toward).normalize();
        for(int j=0;j<=ROWS;j++) for(int i=0;i<SIDES;i++) {
            Vec3 normal=NORMALS[j][i];
            int base=mix(0x380d45,color,.82+.29*normal.dot(LIGHT));
            double gloss=pow(max(0,normal.dot(highlight)),24);
            shades[j][i]=mix(base,0xffffff,.82*gloss+.21*pow(1-abs(normal.dot(toward)),3));
        }
        return shades;
    }

    void balloon(Vec3 pos,double r,int color,double phase) {
        int[][] shades=skins.computeIfAbsent(color,this::shade);
        for(int j=0;j<ROWS;j++) for(int i=0;i<SIDES;i++) {
            for(int k=0;k<4;k++) {
                int row=j+(k>=2?1:0), col=(i+(k==1||k==2?1:0))%SIDES;
                vertex(pos.add(SKIN[row][col].scale(r)),shades[row][col],1,NORMALS[row][col]);
            }
        }
        Vec3 knot=pos.add(0,-r*1.08,0);
        streak(knot,knot.add(0,-.19,0),.045,.14,color,1,1);
        Vec3 prev=knot;
        for(int n=1;n<=9;n++) {
            double f=n/9d;
            Vec3 next=knot.add(.32*f*sin(phase+f*6),-2*r*f,.23*f*cos(phase+f*5));
            line(prev,next,.038,n%3==0?0xffedbd:color,.92);
            prev=next;
        }
    }
}
