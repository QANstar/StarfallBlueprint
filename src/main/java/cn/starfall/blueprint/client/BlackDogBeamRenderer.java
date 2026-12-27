package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Additive volumetric cores, spiral rails and expanding impact rings, independent of particle settings. */
public final class BlackDogBeamRenderer extends EntityRenderer<BlackDogBeam> {
    private static final class EffectTypes extends RenderStateShard {
        private EffectTypes() { super("", () -> {}, () -> {}); }
        /** Additive glow without depth writes (MAIN_TARGET so it renders cleanly in 1st/3rd person and never erases water). */
        static final RenderType ADDITIVE = RenderType.create(
                "starfall_additive_energy",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        /** Standard alpha-blended energy without depth writes (preserves colour for rose shields). */
        static final RenderType ALPHA = RenderType.create(
                "starfall_alpha_energy",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
    }
    public static final RenderType ADDITIVE_ENERGY = EffectTypes.ADDITIVE;
    public static final RenderType ALPHA_ENERGY = EffectTypes.ALPHA;
    public BlackDogBeamRenderer(EntityRendererProvider.Context context){super(context);}
    public ResourceLocation getTextureLocation(BlackDogBeam entity){return StarfallBlueprint.id("textures/models/armor/blackdog_exosuit.png");}
    @Override public void render(BlackDogBeam beam,float yaw,float partial,PoseStack pose,MultiBufferSource source,int light){
        if (beam.tracer()) {
            renderTracer(beam,beam.tickCount+partial,pose,source);
            return;
        }
        var buffer=source.getBuffer(beam.style()==3?BlackDogShieldEffects.RENDER_TYPE:ADDITIVE_ENERGY);float age=beam.tickCount+partial,alpha=Math.max(0,1-age/beam.lifetime());
        int style=beam.style();Vec3 end=beam.end();int color=style==1?0x70ddff:style==2?0xffce65:style==3?0xe44d76:style==4?0xff8a45:style==5?0x83e7ff:0xff4868;
        if(style==BlackDogBeam.BARRAGE_IMPACT){
            renderBarrageImpact(buffer,pose,age,alpha);
            return;
        }
        if(style==3){
            var mc=net.minecraft.client.Minecraft.getInstance();if(mc.player!=null&&mc.options.getCameraType().isFirstPerson()&&beam.shieldOwner()==mc.player.getId())return;
            BlackDogShieldEffects.impact(buffer,pose,end,age);
            return;
        }
        if(style==4){sphere(buffer,pose,Vec3.ZERO,1+age*.07,color,alpha*.65f);return;}
        if(style==6){renderBlastExplosion(buffer,pose,age,alpha);return;}
        if(style==7){renderClusterExplosion(buffer,pose,age,alpha);return;}
        if(style==8){renderPulseExplosion(buffer,pose,age,alpha);return;}
        if(style==9||style==10){renderRailgunBeam(buffer,pose,end,age,alpha,style==10);return;}
        double radius=style==5?.6:style==1?.16:style==2?.035:.045;
        tube(buffer,pose,Vec3.ZERO,end,radius*3.4,color,alpha*.16f,8);
        tube(buffer,pose,Vec3.ZERO,end,radius,color,alpha*.75f,8);
        tube(buffer,pose,Vec3.ZERO,end,radius*.28,0xffffff,alpha,6);
        Vec3 axis=end.normalize(),right=axis.cross(new Vec3(0,1,0)).normalize();if(right.lengthSqr()<.01)right=new Vec3(1,0,0);Vec3 up=right.cross(axis).normalize();
        if(style==5){
            laserImpact(buffer,pose,end,axis,right,up,age,alpha,color,0xd5faff,false);
        }
        if(style==1){
            for(double distance=1;distance<end.length();distance+=2.5)ring(buffer,pose,axis.scale(distance),right,up,.45+age*.018,.025,color,alpha*.6f);
            for(int rail=0;rail<2;rail++){
                Vec3 last=null;int steps=(int)(end.length()*4);
                for(int i=0;i<=steps;i++){double t=i/4d,angle=t*2+age*.35+rail*Math.PI;Vec3 point=axis.scale(t).add(right.scale(Math.cos(angle)*.34)).add(up.scale(Math.sin(angle)*.34));if(last!=null)tube(buffer,pose,last,point,.015,0xddf9ff,alpha*.8f,4);last=point;}
            }
            ring(buffer,pose,end,right,up,1.1+age*.08,.06,color,alpha*.8f);
        }else if(style!=5){ring(buffer,pose,Vec3.ZERO,right,up,.18+age*.01,.02,color,alpha);ring(buffer,pose,end,right,up,.2+age*.07,.04,color,alpha);}
    }
    private static void renderTracer(BlackDogBeam shot, float age, PoseStack pose, MultiBufferSource source) {
        Vec3 end=shot.end();
        double length=end.length(), flight=shot.flightTicks();
        if (length<.001) return;
        Vec3 axis=end.normalize();
        Vec3 side=Math.abs(axis.y)>.995 ? new Vec3(1,0,0) : axis.cross(new Vec3(0,1,0)).normalize();
        Vec3 up=side.cross(axis);
        double seed=shot.getId()*2.399963;
        double distance=net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(shot.position());
        var glow=source.getBuffer(ADDITIVE_ENERGY);
        if (distance>64*64 && age<flight) {
            double head=length*age/flight;
            tube(glow,pose,axis.scale(Math.max(0,head-1.4)),axis.scale(head),.06,0xffc55b,.9f,4);
            return;
        }
        if (age<1.6f) {
            float power=1-age/1.6f;
            Vec3 center=axis.scale(.18);
            disc(glow,pose,center,side,up,.38*power,10,0xfff7b2,power,0xff650d,0);
            for(int i=0;i<5;i++) {
                double a=seed+i*2*Math.PI/5;
                Vec3 spoke=side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                flareSpike(glow,pose,center,spoke.add(axis.scale(.6)),axis.cross(spoke),
                        (.35+.14*Math.cos(seed+i*4))*power,.095,0xff9b24,power);
            }
            tube(glow,pose,Vec3.ZERO,axis.scale(.65*power),.095,0xffe785,power,6);
        }
        if (age<flight) {
            double head=length*age/flight;
            Vec3 tip=axis.scale(head), base=axis.scale(Math.max(0,head-.46));
            tube(glow,pose,axis.scale(Math.max(0,head-1.58)),base,.039,0xff4809,.55f,5);
            tube(glow,pose,base,tip,.075,0xff980e,.82f,6);
            tube(glow,pose,base,tip,.042,0xfff4b1,1,5);
            disc(glow,pose,base,side,up,.115,8,0xffec80,1,0xff6814,0);
        } else if (shot.style()!=BlackDogBeam.TRACER_MISS && age<flight+2.7) {
            double t=age-flight;
            for(int i=0;i<8;i++) {
                double a=seed+2.4*i;
                Vec3 velocity=side.scale(Math.cos(a)).add(up.scale(Math.sin(a))).scale(.14+.09*Math.sin(3*a))
                        .subtract(axis.scale(.16+.12*Math.cos(a)));
                Vec3 spark=end.add(velocity.scale(t)).add(0,-.035*t*t,0);
                tube(glow,pose,spark,spark.add(velocity.scale(.58)),.017,i%3==0?0xffec98:0xff8014,(float)(1-t/2.7),4);
            }
        }
        // Tumble an inert brass case locally, without creating item entities.
        if (distance<32*32 && Math.sin(seed)>0 && age<7.8) {
            Vec3 center=axis.scale(-.55-.06*age).add(side.scale(.18+.17*age)).add(0,.16*age-.048*age*age,0);
            if (age>3 && !shot.level().getBlockState(net.minecraft.core.BlockPos.containing(shot.position().add(center))).isAir()) return;
            Vec3 spin=axis.scale(Math.cos(age*1.5)).add(up.scale(Math.sin(age*1.5)));
            var brass=source.getBuffer(ALPHA_ENERGY);
            float opacity=Math.min(1,7.8f-age);
            tube(brass,pose,center,center.add(spin.scale(.19)),.045,0xc78331,opacity,6);
            tube(brass,pose,center,center.subtract(spin.scale(.035)),.054,0xffd579,opacity,6);
        }
    }
    // Local effects never participate in server tracking or item drops.
    private static int localId=Integer.MIN_VALUE;
    public static void receive(cn.starfall.blueprint.BlackDogNetworking.Tracer shot) {
        var mc=net.minecraft.client.Minecraft.getInstance();
        var level=mc.level;
        if(level==null || shot.style()<11 || shot.style()>13 || !shot.delta().isFinite()) return;
        var camera=mc.gameRenderer.getMainCamera().getPosition();
        double distance=camera.distanceToSqr(shot.start());
        if(distance>128*128 && camera.distanceToSqr(shot.start().add(new Vec3(shot.delta())))>96*96) return;
        var beam=cn.starfall.blueprint.BlackDogWeapons.BEAM.get().create(level);
        if(beam==null || !level.hasChunkAt(net.minecraft.core.BlockPos.containing(shot.start()))) return;
        while(level.getEntity(localId)!=null) localId++;
        beam.setId(localId++);
        beam.moveTo(shot.start());
        beam.configure(new Vec3(shot.delta()),shot.style());
        level.addEntity(beam);
    }
    private static void vertex(VertexConsumer b,PoseStack p,Vec3 v,int color,float alpha){b.addVertex(p.last().pose(),(float)v.x,(float)v.y,(float)v.z).setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,alpha);}
    public static void tube(VertexConsumer b,PoseStack p,Vec3 from,Vec3 to,double radius,int color,float alpha,int sides){
        Vec3 axis=to.subtract(from).normalize();if(axis.lengthSqr()<.001)return;Vec3 u=axis.cross(new Vec3(0,1,0)).normalize();if(u.lengthSqr()<.001)u=new Vec3(1,0,0);Vec3 v=u.cross(axis).normalize();
        for(int i=0;i<sides;i++){double a=i*Math.PI*2/sides,c=(i+1)*Math.PI*2/sides;Vec3 one=u.scale(Math.cos(a)*radius).add(v.scale(Math.sin(a)*radius)),two=u.scale(Math.cos(c)*radius).add(v.scale(Math.sin(c)*radius));vertex(b,p,from.add(one),color,alpha);vertex(b,p,to.add(one),color,alpha);vertex(b,p,to.add(two),color,alpha);vertex(b,p,from.add(two),color,alpha);}
    }
    public static void ring(VertexConsumer b,PoseStack p,Vec3 center,Vec3 right,Vec3 up,double radius,double thickness,int color,float alpha){
        for(int i=0;i<32;i++){double a=i*Math.PI/16,c=(i+1)*Math.PI/16;Vec3 from=center.add(right.scale(Math.cos(a)*radius)).add(up.scale(Math.sin(a)*radius)),to=center.add(right.scale(Math.cos(c)*radius)).add(up.scale(Math.sin(c)*radius));tube(b,p,from,to,thickness,color,alpha,4);}
    }
    /** Sharp flat quad spike (diamond ray) used for futuristic non-spherical laser impact flares. */
    public static void flareSpike(VertexConsumer b,PoseStack p,Vec3 center,Vec3 dir,Vec3 perp,double length,double halfWidth,int color,float alpha){
        Vec3 tipA=center.add(dir.scale(length)), tipB=center.subtract(dir.scale(length));
        Vec3 sideA=center.add(perp.scale(halfWidth)), sideB=center.subtract(perp.scale(halfWidth));
        vertex(b,p,tipA,color,0f); vertex(b,p,sideA,color,alpha);
        vertex(b,p,tipB,color,0f); vertex(b,p,sideB,color,alpha);
    }
    /** Flat polygonal plasma disc perpendicular to the beam axis (sharp sci-fi bloom without sphere wireframe/facets). */
    public static void disc(VertexConsumer b,PoseStack p,Vec3 center,Vec3 right,Vec3 up,double radius,int sides,int centerColor,float centerAlpha,int edgeColor,float edgeAlpha){
        for(int i=0;i<sides;i++){
            double a0=i*Math.PI*2/sides, a1=(i+1)*Math.PI*2/sides;
            Vec3 v0=center.add(right.scale(Math.cos(a0)*radius)).add(up.scale(Math.sin(a0)*radius));
            Vec3 v1=center.add(right.scale(Math.cos(a1)*radius)).add(up.scale(Math.sin(a1)*radius));
            vertex(b,p,center,centerColor,centerAlpha); vertex(b,p,v0,edgeColor,edgeAlpha);
            vertex(b,p,v1,edgeColor,edgeAlpha); vertex(b,p,center,centerColor,centerAlpha);
        }
    }
    /** Crisp non-spherical laser impact: plasma flash disc, rotating 4-point cross flare, hexagonal pulse ring & ricochet streaks. */
    public static void laserImpact(VertexConsumer b,PoseStack p,Vec3 impact,Vec3 axis,Vec3 right,Vec3 up,float age,float alpha,int outerColor,int coreColor,boolean continuous){
        Vec3 spot=impact.subtract(axis.scale(0.05));
        double pulse=continuous ? (0.94 + 0.10 * Math.sin(age * 1.15)) : Math.max(0.25, 1.15 - age * 0.08);
        // 1. Flat additive surface scorch glow disc (no low-poly sphere!).
        disc(b,p,spot,right,up,(continuous?0.68:0.95)*pulse,12,coreColor,alpha*0.55f,outerColor,0f);
        disc(b,p,spot,right,up,(continuous?0.26:0.38)*pulse,10,0xffffff,Math.min(1f,alpha*0.95f),coreColor,0f);
        // 2. Razor-sharp rotating 4-point cross star flare + anamorphic streak.
        double rot=continuous ? age * 0.18 : age * 0.12 + 0.35;
        Vec3 r1=right.scale(Math.cos(rot)).add(up.scale(Math.sin(rot)));
        Vec3 u1=right.scale(-Math.sin(rot)).add(up.scale(Math.cos(rot)));
        double starLen=(continuous ? 0.95 : 1.55) * pulse;
        flareSpike(b,p,spot,r1,u1,starLen,continuous?0.09:0.13,coreColor,alpha*0.92f);
        flareSpike(b,p,spot,u1,r1,starLen*0.85,continuous?0.09:0.13,coreColor,alpha*0.92f);
        flareSpike(b,p,spot,right,up,starLen*1.25,continuous?0.05:0.075,0xffffff,Math.min(1f,alpha*0.95f));
        // Secondary diagonal micro-cross.
        double rot2=rot + Math.PI / 4.0;
        Vec3 r2=right.scale(Math.cos(rot2)).add(up.scale(Math.sin(rot2)));
        Vec3 u2=right.scale(-Math.sin(rot2)).add(up.scale(Math.cos(rot2)));
        flareSpike(b,p,spot,r2,u2,starLen*0.55,0.045,outerColor,alpha*0.75f);
        flareSpike(b,p,spot,u2,r2,starLen*0.55,0.045,outerColor,alpha*0.75f);
        // 3. Expanding sharp shockwave rings (hexagonal tech ripple + outer shock ring).
        int ripples=continuous ? 2 : 2;
        for(int k=0;k<ripples;k++){
            double rip=continuous ? ((age * 0.16) + k * 0.5) % 1.0 : Math.min(1.0, (age + k * 2.2) / 10.0);
            float ra=(float)((1.0 - rip) * alpha * (k == 0 ? 0.90 : 0.65));
            if(ra <= 0.03f) continue;
            double rr=(continuous ? 0.18 : 0.28) + rip * (continuous ? 0.85 : 1.35);
            double thick=(continuous ? 0.028 : 0.045) * (1.0 - rip * 0.55);
            int sides=k == 0 ? 6 : 16;
            double ringRot=k == 0 ? rot * 0.7 : 0;
            for(int i=0;i<sides;i++){
                double a0=ringRot + i * Math.PI * 2 / sides, a1=ringRot + (i + 1) * Math.PI * 2 / sides;
                Vec3 v0=spot.add(right.scale(Math.cos(a0)*rr)).add(up.scale(Math.sin(a0)*rr));
                Vec3 v1=spot.add(right.scale(Math.cos(a1)*rr)).add(up.scale(Math.sin(a1)*rr));
                tube(b,p,v0,v1,thick,k == 0 ? coreColor : outerColor,ra,3);
            }
        }
        // 4. Conical outward-flying plasma spark streaks bouncing off the impact plane.
        int sparks=continuous ? 6 : 8;
        for(int i=0;i<sparks;i++){
            double phase=continuous ? ((age * 0.22) + i * 0.37) % 1.0 : Math.min(1.0, age / 7.5);
            float sa=(float)((1.0 - phase) * alpha * 0.90);
            if(sa <= 0.04f) continue;
            int cycle=continuous ? (int)((age * 0.22) + i * 0.37) : 0;
            double ang=i * (Math.PI * 2 / sparks) + cycle * 1.618 + Math.sin(i * 3.7) * 0.28;
            double spread=0.55 + ((i * 5 + cycle * 3) % 4) * 0.18;
            double back=0.32 + ((i * 3 + cycle) % 3) * 0.22;
            Vec3 dir=right.scale(Math.cos(ang)*spread).add(up.scale(Math.sin(ang)*spread)).subtract(axis.scale(back)).normalize();
            double travel=(continuous ? 1.15 : 1.75) * Math.sqrt(phase);
            double tailLen=(continuous ? 0.28 : 0.42) * (1.0 - phase * 0.45);
            Vec3 head=spot.add(dir.scale(travel));
            Vec3 tail=spot.add(dir.scale(Math.max(0.0, travel - tailLen)));
            tube(b,p,tail,head,0.018 * (1.0 - phase * 0.3),i % 2 == 0 ? 0xffffff : coreColor,sa,3);
        }
    }
    public static void arc(VertexConsumer b,PoseStack p,Vec3 center,double radius,double start,double length,int color,float alpha){
        for(int i=0;i<10;i++){double a=start+length*i/10,c=start+length*(i+1)/10;tube(b,p,center.add(Math.cos(a)*radius,0,Math.sin(a)*radius),center.add(Math.cos(c)*radius,0,Math.sin(c)*radius),.006,color,alpha,3);}
    }
    public static void sphere(VertexConsumer b,PoseStack p,Vec3 center,double radius,int color,float alpha){
        for(int i=0;i<7;i++){double angle=(i-3)*Math.PI/8,y=Math.sin(angle)*radius,r=Math.cos(angle)*radius;ring(b,p,center.add(0,y,0),new Vec3(1,0,0),new Vec3(0,0,1),r,.008,color,alpha);}
        for(int i=0;i<6;i++){double a=i*Math.PI/6;ring(b,p,center,new Vec3(Math.cos(a),0,Math.sin(a)),new Vec3(0,1,0),radius,.008,color,alpha);}
    }
    private static void renderBarrageImpact(VertexConsumer b,PoseStack p,float age,float alpha){
        double radius=.35+8.65*(1-alpha*alpha);
        if(age<7) filledSphere(b,p,new Vec3(0,.3+age*.1,0),.6+age*.38,0xff952a,.65f*(1-age/7));
        // Two concentric, sloped ribbons stay visible from both ground level and above.
        for(int i=0;i<48;i++){
            double angle=i*Math.PI/24;
            Vec3 a=new Vec3(Math.cos(angle),0,Math.sin(angle));
            Vec3 c=new Vec3(Math.cos(angle+Math.PI/24),0,Math.sin(angle+Math.PI/24));
            Vec3 edgeA=a.scale(radius).add(0,.24,0),edgeB=c.scale(radius).add(0,.24,0);
            Vec3 crestA=a.scale(radius*.94).add(0,.42+alpha*.42,0);
            Vec3 crestB=c.scale(radius*.94).add(0,.42+alpha*.42,0);
            vertex(b,p,edgeA,0xff6420,alpha);
            vertex(b,p,edgeB,0xff6420,alpha);
            vertex(b,p,crestB,0xfff2ad,alpha);
            vertex(b,p,crestA,0xfff2ad,alpha);
            vertex(b,p,crestA,0xff8124,alpha*.75f);
            vertex(b,p,crestB,0xff8124,alpha*.75f);
            vertex(b,p,c.scale(radius*.62).add(0,.12,0),0xe5210e,0);
            vertex(b,p,a.scale(radius*.62).add(0,.12,0),0xe5210e,0);
        }
    }
    public static void filledSphere(VertexConsumer b,PoseStack p,Vec3 center,double radius,int color,float alpha){
        int rings=7, segs=12;
        for(int i=0;i<rings;i++){
            double lat0=Math.PI*(-0.5+(double)i/rings), lat1=Math.PI*(-0.5+(double)(i+1)/rings);
            double y0=Math.sin(lat0)*radius, r0=Math.cos(lat0)*radius;
            double y1=Math.sin(lat1)*radius, r1=Math.cos(lat1)*radius;
            for(int j=0;j<segs;j++){
                double a0=2*Math.PI*j/segs, a1=2*Math.PI*(j+1)/segs;
                Vec3 v00=center.add(Math.cos(a0)*r0,y0,Math.sin(a0)*r0);
                Vec3 v01=center.add(Math.cos(a1)*r0,y0,Math.sin(a1)*r0);
                Vec3 v11=center.add(Math.cos(a1)*r1,y1,Math.sin(a1)*r1);
                Vec3 v10=center.add(Math.cos(a0)*r1,y1,Math.sin(a0)*r1);
                vertex(b,p,v00,color,alpha); vertex(b,p,v01,color,alpha);
                vertex(b,p,v11,color,alpha); vertex(b,p,v10,color,alpha);
            }
        }
    }
    /** Heavy HE Blast: incandescent fireball core + crimson shock dome + dual blast rings. */
    private static void renderBlastExplosion(VertexConsumer b,PoseStack p,float age,float alpha){
        float t=Math.min(1f,age/16f);
        double grow=Math.sqrt(t);
        float coreAlpha=Math.max(0f,1f-t*1.45f);
        if(coreAlpha>0.02f) filledSphere(b,p,Vec3.ZERO,0.75+grow*2.15,0xfff2b8,coreAlpha*0.92f);
        filledSphere(b,p,Vec3.ZERO,1.15+grow*3.35,0xff6e1a,alpha*0.62f);
        filledSphere(b,p,Vec3.ZERO,1.5+grow*4.45,0xd42b10,alpha*0.28f);
        ring(b,p,Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,0,1),1.2+grow*6.6,0.16*alpha+0.04,0xffb340,alpha*0.92f);
        Vec3 tiltU=new Vec3(0.866,0.5,0), tiltV=new Vec3(-0.35,0.61,0.71).normalize();
        ring(b,p,Vec3.ZERO,tiltU,tiltV,0.9+grow*5.1,0.10*alpha+0.03,0xff5a18,alpha*0.68f);
    }
    /** Cluster Airburst: central golden flash + 8 radial sub-munition scatter streaks & secondary detonations. */
    private static void renderClusterExplosion(VertexConsumer b,PoseStack p,float age,float alpha){
        float t=Math.min(1f,age/20f);
        double grow=Math.sqrt(t);
        float coreAlpha=Math.max(0f,1f-t*1.65f);
        if(coreAlpha>0.02f) filledSphere(b,p,Vec3.ZERO,0.8+grow*2.35,0xfff39e,coreAlpha*0.88f);
        ring(b,p,Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,0,1),1.4+grow*7.2,0.11*alpha+0.03,0xffcf40,alpha*0.78f);
        for(int i=0;i<8;i++){
            double ang=i*(Math.PI/4)+0.32;
            double elev=((i%3)-1)*0.48;
            double maxDist=2.6+(i%3)*1.45;
            Vec3 dir=new Vec3(Math.cos(ang),elev,Math.sin(ang)).normalize();
            float delay=1.8f+(i%3)*1.7f;
            float travel=Math.min(1f,age/(delay+2.5f));
            Vec3 subPos=dir.scale(maxDist*travel);
            if(t<0.65f){
                float streakAlpha=Math.max(0f,(0.65f-t)/0.65f)*0.85f;
                tube(b,p,Vec3.ZERO,subPos,0.055,0xffe46b,streakAlpha,5);
            }
            float subAge=age-delay;
            if(subAge>0f){
                float subT=Math.min(1f,subAge/11f);
                float subAlpha=Math.max(0f,1f-subT);
                double subGrow=Math.sqrt(subT);
                filledSphere(b,p,subPos,0.35+subGrow*1.45,0xff9426,subAlpha*0.68f);
                if(subAlpha>0.35f) filledSphere(b,p,subPos,0.22+subGrow*0.75,0xfff7b8,(subAlpha-0.35f)*1.3f);
                ring(b,p,subPos,new Vec3(1,0,0),new Vec3(0,0,1),0.45+subGrow*2.25,0.06*subAlpha+0.02,0xffd24d,subAlpha*0.85f);
            }
        }
    }
    /** EMP Pulse Detonation: cyan-violet electromagnetic field dome + triple gyro rings + 8 crackling 3D lightning arcs. */
    private static void renderPulseExplosion(VertexConsumer b,PoseStack p,float age,float alpha){
        float t=Math.min(1f,age/18f);
        double grow=Math.sqrt(t);
        float coreAlpha=Math.max(0f,1f-t*1.7f);
        if(coreAlpha>0.02f) filledSphere(b,p,Vec3.ZERO,0.65+grow*1.9,0xdcfdff,coreAlpha*0.92f);
        filledSphere(b,p,Vec3.ZERO,0.95+grow*4.6,0x2cd4ff,alpha*0.36f);
        filledSphere(b,p,Vec3.ZERO,1.15+grow*5.5,0x8a52ff,alpha*0.20f);
        ring(b,p,Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,0,1),1.0+grow*6.2,0.14*alpha+0.03,0x4de8ff,alpha*0.92f);
        ring(b,p,Vec3.ZERO,new Vec3(0.707,0.707,0),new Vec3(0,0,1),0.9+grow*5.4,0.09*alpha+0.025,0xa46eff,alpha*0.80f);
        ring(b,p,Vec3.ZERO,new Vec3(0.707,-0.707,0),new Vec3(0,0,1),0.9+grow*5.4,0.09*alpha+0.025,0x58e4ff,alpha*0.80f);
        int seed=(int)(age*1.5f);
        double arcReach=1.6+grow*4.8;
        for(int i=0;i<8;i++){
            double baseYaw=i*(Math.PI/4)+seed*0.41;
            double basePitch=((i%3)-1)*0.55+Math.sin(seed+i*1.7)*0.25;
            Vec3 dir=new Vec3(Math.cos(baseYaw)*Math.cos(basePitch),Math.sin(basePitch),Math.sin(baseYaw)*Math.cos(basePitch)).normalize();
            Vec3 u=dir.cross(new Vec3(0,1,0)); if(u.lengthSqr()<0.01) u=new Vec3(1,0,0); else u=u.normalize();
            Vec3 v=u.cross(dir).normalize();
            Vec3 prev=Vec3.ZERO;
            for(int seg=1;seg<=4;seg++){
                double frac=seg/4.0;
                double j1=Math.sin(seed*3.1+i*5.3+seg*2.7)*0.55*(1.0-Math.abs(frac-0.5));
                double j2=Math.cos(seed*2.3+i*4.1+seg*3.9)*0.55*(1.0-Math.abs(frac-0.5));
                Vec3 next=dir.scale(arcReach*frac).add(u.scale(j1)).add(v.scale(j2));
                tube(b,p,prev,next,0.052*alpha+0.018,seg%2==0?0xffffff:0x5ceeff,alpha*0.95f,4);
                prev=next;
            }
        }
    }
    /** Heavy Shoulder Railgun: brutal golden-white kinetic-EM blast with Mach shockwave cones & colossal impact dome. */
    private static void renderRailgunBeam(VertexConsumer b,PoseStack p,Vec3 end,float age,float alpha,boolean overcharge){
        double len=end.length();
        if(len<0.05)return;
        Vec3 axis=end.scale(1.0/len);
        Vec3 right=axis.cross(new Vec3(0,1,0));
        if(right.lengthSqr()<0.01) right=new Vec3(1,0,0); else right=right.normalize();
        Vec3 up=right.cross(axis).normalize();

        float life=overcharge?34f:26f;
        float t=Math.min(1f,age/life);
        double grow=Math.sqrt(t);
        // Distinct solar-gold & fiery-amber kinetic palette (unmistakably heavier than the cyan laser).
        int outerColor=overcharge?0xff5418:0xff8c24;
        int midColor=overcharge?0xffd054:0xffe07a;
        int coreColor=0xfffbe8;
        double baseR=overcharge?1.05:0.62;
        double shrink=Math.max(0.18,1.0-t*0.58);

        // Colossal kinetic plasma wake, fiery sheath, and blinding white-gold tungsten core.
        tube(b,p,Vec3.ZERO,end,baseR*2.9*shrink,outerColor,alpha*0.22f,12);
        tube(b,p,Vec3.ZERO,end,baseR*1.15*shrink,midColor,alpha*0.84f,10);
        tube(b,p,Vec3.ZERO,end,baseR*0.44*shrink,coreColor,Math.min(1f,alpha*1.25f),8);

        // Dense expanding Mach shockwave rings breaking the sound barrier along the entire 160m shot.
        double step=overcharge?3.4:4.2;
        double maxRenderDist=Math.min(len,160.0);
        for(double d=1.8;d<maxRenderDist-1.0;d+=step){
            double ringR=(overcharge?1.45:0.95)+grow*(overcharge?3.6:2.3);
            double thick=(overcharge?0.14:0.095)*alpha+0.025;
            int ringColor=((int)(d/step)%2==0)?midColor:outerColor;
            ring(b,p,axis.scale(d),right,up,ringR,thick,ringColor,alpha*0.85f);
        }

        // Twin high-voltage golden-white helical plasma shock trails.
        double spiralLen=Math.min(len,110.0);
        int steps=Math.max(10,(int)(spiralLen*1.8));
        double coilR=(overcharge?1.35:0.85)*(1.0+t*0.55);
        for(int rail=0;rail<2;rail++){
            Vec3 last=null;
            for(int i=0;i<=steps;i++){
                double dist=spiralLen*i/steps;
                double ang=dist*0.65+age*0.6+rail*Math.PI;
                Vec3 pt=axis.scale(dist).add(right.scale(Math.cos(ang)*coilR)).add(up.scale(Math.sin(ang)*coilR));
                if(last!=null) tube(b,p,last,pt,overcharge?0.095:0.058,rail==0?coreColor:outerColor,alpha*0.88f,4);
                last=pt;
            }
        }

        // Violent muzzle blast rings & incandescent breech flash.
        ring(b,p,Vec3.ZERO,right,up,(overcharge?1.4:0.9)+grow*(overcharge?3.8:2.4),overcharge?0.16:0.11,midColor,alpha*0.95f);
        ring(b,p,axis.scale(1.6),right,up,(overcharge?1.0:0.65)+grow*(overcharge?2.9:1.8),overcharge?0.12:0.08,outerColor,alpha*0.85f);
        if(t<0.5f) {
            float mAlpha=(1f-t/0.5f);
            filledSphere(b,p,Vec3.ZERO,(overcharge?2.2:1.4)*(0.4+0.6*mAlpha),midColor,mAlpha*0.72f);
            filledSphere(b,p,Vec3.ZERO,(overcharge?1.15:0.75)*mAlpha,coreColor,mAlpha*0.95f);
        }

        // Earth-shattering terminal kinetic impact dome, vertical plasma pillar, and ground shockwaves.
        double domeR=(overcharge?1.8:1.1)+grow*(overcharge?6.8:4.0);
        filledSphere(b,p,end,domeR,outerColor,alpha*0.42f);
        filledSphere(b,p,end,domeR*0.65,midColor,alpha*0.68f);
        if(t<0.65f) filledSphere(b,p,end,domeR*0.38,coreColor,(1f-t/0.65f)*0.95f);
        ring(b,p,end,new Vec3(1,0,0),new Vec3(0,0,1),(overcharge?2.0:1.2)+grow*(overcharge?10.5:6.2),overcharge?0.24:0.15,midColor,alpha*0.95f);
        ring(b,p,end,right,up,(overcharge?1.8:1.1)+grow*(overcharge?8.2:4.8),overcharge?0.18:0.12,outerColor,alpha*0.88f);
        // Towering vertical shock pillar erupting from impact.
        double pillarH=(overcharge?22.0:12.0)*Math.min(1.0,grow*1.3);
        tube(b,p,end,end.add(0,pillarH,0),(overcharge?1.4:0.75)*shrink,outerColor,alpha*0.32f,10);
        tube(b,p,end,end.add(0,pillarH*0.85,0),(overcharge?0.55:0.30)*shrink,coreColor,alpha*0.75f,8);
    }
}
