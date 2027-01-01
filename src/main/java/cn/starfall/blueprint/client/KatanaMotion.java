package cn.starfall.blueprint.client;
import cn.starfall.blueprint.PhaseBlade;
import net.minecraft.world.entity.LivingEntity;

import cn.starfall.blueprint.*;
import cn.starfall.blueprint.NightKatana.Move;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid=StarfallBlueprint.ID,value=Dist.CLIENT)
public final class KatanaMotion {
    private static boolean held;
    static boolean soulMeter(net.minecraft.client.gui.GuiGraphics g,net.minecraft.client.gui.Font font,ItemStack sword,int x,int y){
        int souls=Lingdie.energy(sword);
        if(souls==0 || !NightKatana.Build.read(sword).spirit())return false;
        g.pose().pushPose();
        g.pose().translate(0,0,200);
        g.fill(x+2,y+11,x+15,y+13,0xff090911);
        g.fill(x+2,y+11,x+2+Math.round(13f*souls/Lingdie.CAP),y+12,souls==Lingdie.CAP?0xffffd6f6:0xffb698da);
        g.pose().popPose();
        return true;
    }
    static void properties() {
        ItemProperties.register(NightKatana.SWORD.get(),StarfallBlueprint.id("blade_form"),(stack,level,e,seed) -> {
            var data=CatalogueEquipment.getData(stack);
            int id=(data.getBoolean("Drawn")?4:0)+(data.getBoolean("Ember")?2:0)+(data.getBoolean("Reach")?1:0);
            if(data.getBoolean("Lingdie"))id=8+(id&1)+(id>=4?2:0);
            return id/16F;
        });
    }
    @SubscribeEvent public static void middle(InputEvent.MouseButton.Pre event) {
        var mc=Minecraft.getInstance();
        if(event.getButton()!=2 || mc.screen!=null || mc.player==null || mc.player.isSpectator() || !mc.mouseHandler.isMouseGrabbed())return;
        var item=mc.player.getMainHandItem();
        if(!item.is(NightKatana.SWORD.get()) || !NightKatana.Build.read(item).spirit())return;
        if(event.getAction()!=org.lwjgl.glfw.GLFW.GLFW_REPEAT) {
            event.setCanceled(true);
            PacketDistributor.sendToServer(new Lingdie.Middle(event.getAction()==org.lwjgl.glfw.GLFW.GLFW_PRESS));
        }
    }
    @SubscribeEvent public static void input(InputEvent.InteractionKeyMappingTriggered event) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.screen!=null || mc.player.isSpectator() || !mc.player.getMainHandItem().is(NightKatana.SWORD.get())
                || !(event.isAttack() || event.isUseItem()) || (event.isUseItem() && mc.player.isShiftKeyDown())) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.getHand()!=InteractionHand.MAIN_HAND || event.isUseItem() && held) return;
        if (event.isUseItem()) held=true;
        PacketDistributor.sendToServer(new NightKatana.Press(event.isUseItem()));
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (held && !mc.options.keyUse.isDown()) {
            held=false;
            if (mc.player!=null && mc.player.getMainHandItem().is(NightKatana.SWORD.get()))
                PacketDistributor.sendToServer(new NightKatana.Press(true,true));
        }
        KatanaLight.tick(mc.level);
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent e) {
        var stack=e.getItemStack();
        boolean sword=stack.is(NightKatana.SWORD.get());
        if(!sword && BladeTempering.slot(stack)==0)return;
        for(int i=1;i<=5;i++){
            int rank=BladeTempering.rank(stack,i);
            if(rank>0){
                var piece=BladeTempering.component(stack,i);
                if(!piece.isEmpty())e.getToolTip().add(Component.literal(piece.getHoverName().getString()+"  +"+rank+"  "+
                        BladeTempering.effect(piece,rank)).withColor(0xffbd66));
            }
        }
        if(stack.is(NightKatana.LOOT.get()))e.getToolTip().add(Component.literal("刀柄 / 抢夺 +5，每次强化额外 +1").withColor(0xffd28d));
        if(stack.is(PhaseBlade.GRIP.get()))e.getToolTip().add(Component.literal("刀柄 / 相钥装填 · 轻按轮换，长按选择").withColor(0x72ecdc));
        if(stack.is(NightKatana.SPIRIT.get())) {
            e.getToolTip().add(Component.literal("刀身 / 命中摄取灵魂、削弱攻击，积满灵能可施放归蝶").withColor(0xd5b1ff));
            e.getToolTip().add(Component.literal("末地 · 灵蝶祠 / 击败灵蝶").withColor(0xb2a3ce));
        }
        var part=NightKatana.Fitting.of(stack);
        if (part!=NightKatana.Fitting.NONE) {
            e.getToolTip().add(Component.literal(switch(part) {
                case GALE -> "刀鞘 / 右右左  突进至 7 格并加速";
                case FOCUS -> "刀鞘 / 右键蓄满 1.5 秒，松开施放居合·一线";
                case PURE -> "刀镡 / 右左右  灭火、解毒、解除凋零并获得抗火";
                case STORM -> "刀镡 / 右左右  引雷轰击瞄准点";
                case IRON -> "刀镡 / 右左右  震退并获得抗性";
                case MOON -> "刀绪 / 右右右  贯穿剑气";
                case LIFE -> "刀绪 / 右右右  斩击吸取生命";
                case WITHER -> "刀绪 / 右右右  向准星突进五连斩，可对空，基础冷却 3 秒";
                default -> "";
            }).withColor(0xffd28d));
            return;
        }
        if (!sword) return;
        var build=NightKatana.Build.read(stack);
        var lines=e.getToolTip();
        int power=NightKatana.power(stack);
        lines.add(Component.literal("电力 "+power+" / "+NightKatana.CAPACITY+" FE"+
                (power<NightKatana.BASIC?" · 应急斩击":power<NightKatana.SKILL?" · 技能停用":""))
                .withColor(power<NightKatana.SKILL?0xff8569:0x62e7ff));
        if(Screen.hasShiftDown())lines.add(Component.literal("普攻 100 · 攻击技 1000 FE / 刀匠台或卫星终端充电").withColor(0x92a1b2));
        lines.add(Component.literal(build.parts()).withColor(build.spirit()?0xd9bcff:build.fire()?0xff905d:0x6ceeff));
        if (build.phase() && PhaseBlade.loaded(stack)>=0)
            lines.add(PhaseBlade.chip(PhaseBlade.loaded(stack)).getHoverName().copy().withColor(0x72ecdc));
        if (build.spirit()) lines.add(Component.literal("灵能 "+Lingdie.energy(stack)+" / "+Lingdie.CAP+
                (Lingdie.energy(stack)==Lingdie.CAP ? "  ·  归蝶就绪":"")).withColor(0xc8abef));
        if (build.spirit() && Screen.hasShiftDown() && !build.look().equals(Lingdie.Look.NATIVE))
            lines.add(Component.literal("刀灵 · "+build.look().model()+" / "+build.look().texture()).withColor(0x8fdace));
        var fittings=new java.util.StringJoiner(" / ");
        for (int i=3;i<=5;i++) if (build.fitting(i)!=NightKatana.Fitting.NONE) fittings.add(build.fitting(i).label);
        if (fittings.length()>0) lines.add(Component.literal(fittings.toString()).withColor(0xffd28d));
        if (Screen.hasShiftDown()) {
            for (var line:build.chart()) lines.add(Component.literal(line).withColor(0xdce4e8));
            lines.add(Component.literal("招间 0.8 秒内  /  潜行右键可交互").withColor(0x92a1b2));
        } else lines.add(Component.literal("Shift · 查看招式").withColor(0xeac580));
    }

    // Camera space: guard position, clockwise angle from vertical, pitch toward the target.
    // In model space +Y points down the blade, not along the grip.
    private record Pose(float x,float y,float depth,float angle,float pitch) {
        Pose toward(Pose next,float t) {
            return new Pose(Mth.lerp(t,x,next.x),Mth.lerp(t,y,next.y),Mth.lerp(t,depth,next.depth),
                    angle+Mth.wrapDegrees(next.angle-angle)*t,Mth.lerp(t,pitch,next.pitch));
        }
        void rotate(PoseStack stack) {
            stack.mulPose(Axis.ZP.rotationDegrees(-angle));
            stack.mulPose(Axis.XP.rotationDegrees(-pitch));
        }
    }
    private static final Pose HIP=new Pose(-.49F,-.27F,.77F,-146,-12);
    private static final Pose HIGH=new Pose(.56F,.29F,.83F,-101,57);
    private static final Pose PULL=new Pose(-.42F,-.18F,.78F,-142,-5);
    private static final Pose LOW_LEFT=new Pose(-.47F,-.35F,.82F,-126,26);
    private static final Pose LOW_RIGHT=new Pose(.54F,-.34F,.83F,120,26);
    private static final Pose CENTER=new Pose(0,-.13F,1.03F,0,83);
    private static final Pose RIGHT=new Pose(.62F,.18F,.82F,65,23);
    private static final Pose LEFT=new Pose(-.61F,.18F,.82F,-65,23);
    private static final Pose OVERHEAD=new Pose(.24F,.46F,.74F,15,12);
    private static final Pose DOWN=new Pose(-.19F,-.4F,.98F,-164,41);
    private static final Pose MOUTH=new Pose(.13F,-.04F,1.18F,-90,0);
    private static final Pose ALIGN=new Pose(.89F,-.04F,1.18F,-90,0);

    private record Swing(Move move,int start,Pose initial) {
        private Pose arc(float age, Pose wind,Pose cross,Pose end,Pose rest) {
            // Hold the windup, pass the crosshair at maximum speed, then brake beyond the hit.
            if (age<1.35F) return initial.toward(wind,ease(age/1.35F));
            if (age<2.55F) return wind.toward(cross,Mth.square((age-1.35F)/1.2F));
            if (age<3.95F) return cross.toward(end,1-Mth.square((3.95F-age)/1.4F));
            return end.toward(rest,ease((age-4.6F)/6.4F));
        }
        Pose at(float age) {
            return switch(move) {
                case SHEATHE -> age<2 ? initial.toward(LOW_LEFT,ease(age/2)) : LOW_LEFT.toward(HIP,ease((age-2)/3));
                case DRAW,DASH -> arc(age,PULL,new Pose(-.04F,-.15F,1.01F,-69,76),RIGHT,HIGH);
                case CHARGE -> arc(age,COIL,new Pose(.01F,-.13F,1.04F,-90,85),new Pose(.69F,-.12F,.85F,90,12),HIGH);
                case THUNDER -> arc(age,OVERHEAD,CENTER,LOW_RIGHT,HIGH);
                case WAVE -> arc(age,LOW_LEFT,CENTER,RIGHT,HIGH);
                case DRAIN,WARD,PURIFY,BUTTERFLY -> arc(age,RIGHT,CENTER,LEFT,HIGH);
                case PETAL -> arc(age*1.55F,RIGHT,CENTER,LOW_LEFT,HIGH);
                case RETURN -> age<5 ? initial.toward(ALIGN,ease(age/5)) : age<Lingdie.RETURN_TICKS ?
                        ALIGN.toward(MOUTH,ease((age-5)/(Lingdie.RETURN_TICKS-5))) : MOUTH.toward(HIP,ease((age-Lingdie.RETURN_TICKS-2)/6));
                case FLURRY -> arc(age%3*3,RIGHT,CENTER,LOW_LEFT,HIGH);
                case FIRST -> arc(age,RIGHT,CENTER,LOW_LEFT,HIGH);
                case SECOND,BLAZE -> arc(age,LOW_LEFT,new Pose(0,-.21F,1.06F,0,85),RIGHT,HIGH);
                case THIRD -> arc(age,OVERHEAD,CENTER,DOWN,HIGH);
                case BREAK -> arc(age,OVERHEAD,CENTER,DOWN,HIP);
                case WIND -> arc(age,RIGHT,CENTER,LOW_LEFT,HIP);
                case FROST -> arc(age,LEFT,CENTER,LOW_RIGHT,HIGH);
            };
        }
        private static float ease(float t) { return (float)Mth.smoothstep(Mth.clamp(t,0,1)); }
        boolean blade(float age) {
            return switch(move) {
                case SHEATHE -> age<2;
                case RETURN -> age<Lingdie.RETURN_TICKS;
                case BREAK,WIND -> age<8;
                case DASH,DRAW,CHARGE -> age>=1.35F;
                default -> true;
            };
        }
    }

    private static final java.util.Map<Player,Swing> swings=new java.util.WeakHashMap<>();
    static void start(Player p,Move move) {
        var last=swings.get(p);
        Pose initial=last==null ? HIGH : last.at(p.tickCount-last.start);
        if (move==Move.DRAW || move==Move.DASH) initial=HIP;
        if (move==Move.CHARGE)initial=COIL;
        if (move==Move.SHEATHE && last!=null && !last.blade(p.tickCount-last.start)) return;
        swings.put(p,new Swing(move,p.tickCount,initial));
    }

    private static final Pose COIL=new Pose(-.27F,-.14F,.91F,-111,-27);
    private record Frame(Pose pose,boolean blade,float charge) {
        Frame(Pose pose,boolean blade){this(pose,blade,0);}
    }
    private static Frame frame(LivingEntity p,float partial) {
        if (p instanceof cn.starfall.blueprint.PhaseEcho echo && echo.cut()>=0) {
            float age=p.level().getGameTime()-(echo.cut()>>6)+partial;
            if (age>=0 && age<11) {
                var swing=new Swing(Move.values()[(int)(echo.cut()&63)],0,HIGH);
                return new Frame(swing.at(age),swing.blade(age));
            }
        }
        var data=CatalogueEquipment.getData(p.getMainHandItem());
        if(data.contains("FocusStart")){
            float elapsed=p.level().getGameTime()-data.getLong("FocusStart")+partial;
            if(elapsed>=5 && elapsed<=121){
                float pull=Swing.ease((elapsed-5)/25);
                return new Frame(HIP.toward(COIL,pull),false,pull);
            }
        }
        var action=swings.get(p);
        if (action!=null) {
            float age=p.tickCount-action.start+partial;
            if (age>=0 && age<(action.move==Move.RETURN?Lingdie.RETURN_TICKS+8:11)) return new Frame(action.at(age),action.blade(age));
        }
        boolean drawn=CatalogueEquipment.getData(p.getMainHandItem()).getBoolean("Drawn");
        Pose rest=drawn ? HIGH:HIP;
        float breath=Mth.sin((p.tickCount+partial)*.12F);
        return new Frame(new Pose(rest.x,rest.y+.007F*breath,rest.depth,rest.angle+0.8F*breath,rest.pitch),drawn);
    }

    static ModelResourceLocation saya(boolean fire) {
        return ModelResourceLocation.standalone(StarfallBlueprint.id("item/"+(fire ? "ember_saya":"rime_saya")));
    }
    static ModelResourceLocation mount(NightKatana.Fitting part) {
        return ModelResourceLocation.standalone(StarfallBlueprint.id("item/"+part.id+"_mount"));
    }
    private static void attachment(NightKatana.Fitting part,ItemStack sword,PoseStack stack,MultiBufferSource buffers,int light) {
        if (part==NightKatana.Fitting.NONE) return;
        var mc=Minecraft.getInstance();
        var model=mc.getModelManager().getModel(mount(part));
        mc.getItemRenderer().render(sword,ItemDisplayContext.NONE,false,stack,buffers,light,OverlayTexture.NO_OVERLAY,model);
    }
    static void renderSaya(ItemStack item,PoseStack stack,MultiBufferSource buffers,int light) {
        var mc=Minecraft.getInstance();
        var kit=NightKatana.Build.read(item);
        var model=mc.getModelManager().getModel(kit.spirit()?ModelResourceLocation.standalone(StarfallBlueprint.id("item/lingdie_saya")):saya(kit.fire()));
        stack.translate(0,(8-6.25)/16,0);
        mc.getItemRenderer().render(item,ItemDisplayContext.NONE,false,stack,buffers,light,OverlayTexture.NO_OVERLAY,model);
        attachment(NightKatana.Build.read(item).saya(),item,stack,buffers,light);
    }
    private static void renderBlade(LivingEntity p,Frame frame,PoseStack stack,MultiBufferSource buffers,int light) {
        var item=p.getMainHandItem();
        var data=CatalogueEquipment.getData(item);
        if (frame.blade!=data.getBoolean("Drawn")) {
            item=item.copy();
            data.putBoolean("Drawn",frame.blade);
            CatalogueEquipment.setData(item,data);
        }
        if(frame.charge>0)discharge(stack,buffers,p.tickCount,frame.charge);
        renderSword(item,frame.blade,p,stack,buffers,light);
    }
    private static void discharge(PoseStack pose,MultiBufferSource buffers,int time,float charge){
        var b=buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        for(int i=0;i<(charge>.8f?4:2);i++){
            Vec3 last=Vec3.ZERO;
            for(int n=1;n<=11;n++){
                double seed=time*12.47+i*19.13+n*4.7;
                double angle=i*Math.PI*.5+n*.46+time*.37+Math.sin(seed);
                double r=(.04+.055*charge)*(1+.36*Math.cos(seed*3));
                var point=new Vec3(Math.cos(angle)*r,n*(.035+.052*charge),Math.sin(angle)*r);
                BlackDogBeamRenderer.tube(b,pose,last,point,.012,0x367cff,.43f*charge,4);
                BlackDogBeamRenderer.tube(b,pose,last,point,.004,0xc5ffff,charge,4);
                last=point;
            }
        }
        if(charge>.96f)BlackDogBeamRenderer.ring(b,pose,Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,0,1),
                .105+.012*Math.sin(time),.006,0x6deaff,.95f);
    }
    static void renderSword(ItemStack item,boolean drawn,LivingEntity p,PoseStack stack,MultiBufferSource buffers,int light) {
        stack.translate(0,(8-6.25)/16,0);
        Minecraft.getInstance().getItemRenderer().renderStatic(p,item,ItemDisplayContext.NONE,false,stack,buffers,
                p.level(),light,OverlayTexture.NO_OVERLAY,p.getId());
        var build=NightKatana.Build.read(item);
        if (!drawn) attachment(build.saya(),item,stack,buffers,light);
        if (build.phase() && PhaseBlade.loaded(item)>=0) {
            float left=Mth.clamp((PhaseBlade.ready(item)-p.level().getGameTime()
                    -Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false))/12f,0,1);
            stack.pushPose();
            // Pommel sits at model y=-2.6. Slide the contacts in along the local grip axis.
            stack.translate(0,-.68-.44*left*left,0);
            stack.scale(.19f,.24f,.28f);
            Minecraft.getInstance().getItemRenderer().renderStatic(p,PhaseBlade.chip(PhaseBlade.loaded(item)),
                    ItemDisplayContext.NONE,false,stack,buffers,p.level(),light,OverlayTexture.NO_OVERLAY,p.getId());
            stack.popPose();
            if (drawn && left<=0) PhaseGeometry.blade(stack,buffers,PhaseBlade.loaded(item),
                    p.tickCount+Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        }
        attachment(build.guard(),item,stack,buffers,light);
        if (build.reach()) stack.translate(0,-3/16F,0);
        attachment(build.knot(),item,stack,buffers,light);
    }

    @SubscribeEvent public static void hand(RenderHandEvent e) {
        var p=Minecraft.getInstance().player;
        if (p==null || e.getHand()!=InteractionHand.MAIN_HAND || !p.getMainHandItem().is(NightKatana.SWORD.get())) return;
        e.setCanceled(true);
        var frame=frame(p,e.getPartialTick());
        var a=frame.pose;
        var sword=p.getMainHandItem();
        float remaining=PhaseBlade.ready(sword)-p.level().getGameTime()-e.getPartialTick();
        if (remaining>0 && remaining<=12)
            a=a.toward(new Pose(.32f,.10f,1.03f,75,0),Mth.clamp(Math.min(remaining,12-remaining)/2,0,1));
        PoseStack stack=e.getPoseStack();
        var swing=swings.get(p);
        float age=swing==null ? 11 : p.tickCount-swing.start+e.getPartialTick();
        boolean closing=swing!=null && swing.move==Move.RETURN && age<Lingdie.RETURN_TICKS+8;
        float scale=closing ? .76F-.24F*Swing.ease(age/5)*Swing.ease((Lingdie.RETURN_TICKS+8-age)/6) : .76F;
        if (frame.blade) {
            float retract=swing!=null && (swing.move==Move.DRAW || swing.move==Move.DASH || swing.move==Move.CHARGE) ?
                    Swing.ease((age-1.35F)/2.8F) : 1;
            stack.pushPose();
            var sheath=new Pose(HIP.x-.16F*retract,HIP.y-.14F*retract,HIP.depth,HIP.angle,HIP.pitch);
            if(closing)sheath=sheath.toward(MOUTH,Swing.ease(age/5));
            stack.translate(sheath.x,sheath.y,-sheath.depth);
            sheath.rotate(stack);
            stack.scale(scale,scale,scale);
            renderSaya(p.getMainHandItem(),stack,e.getMultiBufferSource(),e.getPackedLight());
            stack.popPose();
        }
        stack.pushPose();
        stack.translate(a.x,a.y,-a.depth);
        a.rotate(stack);
        stack.scale(scale,scale,scale);
        renderBlade(p,frame,stack,e.getMultiBufferSource(),e.getPackedLight());
        stack.popPose();
    }

    private static boolean posing(LivingEntity p) {
        return p.getMainHandItem().is(NightKatana.SWORD.get()) && !p.isSwimming() && !p.isFallFlying() && !p.isSleeping();
    }
    // Humanoid model coordinates are sixteenths, +Y down, -Z forward.
    private record Grip(float x,float y,float z,float angle,float pitch) {
        static final Grip BELT=new Grip(5.5F,10,-3,-168,-49);
        static Grip from(Frame frame) {
            Pose a=frame.pose;
            if (!frame.blade){
                float t=frame.charge;
                return new Grip(5.5f-3*t,10-t,-3-4*t,-168+41*t,-49+19*t);
            }
            return new Grip(-a.x*10,1-a.y*20,-10-(a.depth-.83F)*12,a.angle,
                    a.pitch+Math.min(23,Math.max(0,(a.y-.06F)*100)));
        }
        void transform(PoseStack stack,int side) {
            stack.translate(side*x/16,y/16,z/16);
            stack.mulPose(Axis.ZP.rotationDegrees(180-side*angle));
            stack.mulPose(Axis.XP.rotationDegrees(-pitch));
        }
        void reach(net.minecraft.client.model.geom.ModelPart arm,float offset) {
            float dx=x+offset*Mth.sin(angle*Mth.DEG_TO_RAD)*Mth.cos(pitch*Mth.DEG_TO_RAD)-arm.x;
            float dy=y+offset*Mth.cos(angle*Mth.DEG_TO_RAD)*Mth.cos(pitch*Mth.DEG_TO_RAD)-arm.y;
            float dz=z+offset*Mth.sin(pitch*Mth.DEG_TO_RAD)-arm.z;
            arm.xRot=(float)Math.atan2(dz,Math.hypot(dx,dy));
            arm.yRot=0;
            arm.zRot=(float)Math.atan2(-dx,dy);
        }
    }
    public static void thirdPerson(HumanoidModel<?> model,LivingEntity p,float age) {
        if (!posing(p)) return;
        var frame=frame(p,age-p.tickCount);
        var grip=Grip.from(frame);
        boolean right=p.getMainArm()==HumanoidArm.RIGHT;
        if(frame.charge>0){
            model.body.yRot+=(right?-.42f:.42f)*frame.charge;
            model.body.xRot+=.18f*frame.charge;
            model.rightLeg.xRot+=.28f*frame.charge;
            model.leftLeg.xRot-=.28f*frame.charge;
        }
        var main=right ? model.rightArm:model.leftArm;
        var support=right ? model.leftArm:model.rightArm;
        if (!right) grip=new Grip(-grip.x,grip.y,grip.z,-grip.angle,grip.pitch);
        grip.reach(main,1);
        if (p.getOffhandItem().isEmpty()) grip.reach(support,frame.blade ? 4.2F:-1);
    }
    public static boolean thirdPersonItem(LivingEntity p,HumanoidArm arm,PoseStack stack,MultiBufferSource buffers,int light) {
        if (arm!=p.getMainArm() || !posing(p)) return false;
        var frame=frame(p,Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        var grip=Grip.from(frame);
        int side=arm==HumanoidArm.RIGHT ? 1:-1;
        if (frame.blade) {
            stack.pushPose();
            Grip.BELT.transform(stack,side);
            renderSaya(p.getMainHandItem(),stack,buffers,light);
            stack.popPose();
        }
        stack.pushPose();
        grip.transform(stack,side);
        renderBlade(p,frame,stack,buffers,light);
        stack.popPose();
        return true;
    }
}
