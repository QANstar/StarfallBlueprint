package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;

final class NightwatchPreview extends Screen {
    private int ticks;
    private NightwatchPreview() { super(Component.literal("Nightwatch")); }
    static void previewTick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (mc.getOverlay()!=null) return;
        if(mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith("build/lingdie-review")){
            if(mc.screen instanceof BackupConfirmScreen && ++forgeTicks==30)
                mc.screen.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                        .map(net.minecraft.client.gui.components.Button.class::cast).findFirst().orElseThrow().onPress();
            if(mc.player!=null && mc.getSingleplayerServer()!=null)lingdieTest(mc);
            return;
        }
        if(mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith("build/blade-review")){
            if(mc.screen instanceof BackupConfirmScreen && ++step==30)
                mc.screen.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                        .map(net.minecraft.client.gui.components.Button.class::cast).findFirst().orElseThrow().onPress();
            if(mc.player!=null && mc.getSingleplayerServer()!=null)forgeTest(mc);
            return;
        }
        if (mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith("build/nightwatch-motion")) {
            motionTest(mc);
            return;
        }
        if (mc.screen instanceof TitleScreen) mc.setScreen(new NightwatchPreview());
        if (mc.screen instanceof NightwatchPreview view) {
            if (++view.ticks==25) Screenshot.grab(mc.gameDirectory,"nightwatch.png",mc.getMainRenderTarget(),m -> {});
            if (view.ticks==40) Screenshot.grab(mc.gameDirectory,"nightwatch-slashes.png",mc.getMainRenderTarget(),m -> {});
            if (view.ticks==55) mc.stop();
        }
    }
    // Only run in the disposable build/nightwatch-motion copy of the playtest world.
    private static int step;
    private static int forgeTicks;
    private static void forgeTest(Minecraft mc){
        int tick=++forgeTicks;
        if(tick==1 || tick==115 || tick==201){
            mc.options.pauseOnLostFocus=false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            var server=mc.getSingleplayerServer();
            var id=mc.player.getUUID();
            server.execute(()->NightwatchGameTests.previewForges(server.getPlayerList().getPlayer(id),tick!=1));
        }
        if(tick<110){
            mc.player.getInventory().selected=0;
            mc.player.setYRot(180);
            mc.player.setXRot(11);
        }
        if(tick==150 && mc.screen instanceof BladeTemperingScreen screen)
            screen.mouseClicked(screen.getGuiLeft()+239,screen.getGuiTop()+210,0);
        if(tick==177 || tick==224)mc.player.closeContainer();
        if(tick==108 || tick==141 || tick==168 || tick==194 || tick==218 || tick==256)
            Screenshot.grab(mc.gameDirectory,"forge-"+tick+".png",mc.getMainRenderTarget(),m->{});
        if(tick==229){
            mc.player.getInventory().selected=1;
            mc.player.setXRot(-65);
        }
        if(tick==237 || tick==241 || tick==245)
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new NightKatana.Press(true));
        if(tick>=245 && tick<=260)org.slf4j.LoggerFactory.getLogger(NightwatchPreview.class)
                .info("Flurry QA {} client position {}",tick,mc.player.position());
        if(tick==260 && mc.player.getY()<158)
            org.slf4j.LoggerFactory.getLogger(NightwatchPreview.class).error("Flurry QA: upward dash failed");
        if(tick==285)mc.stop();
    }
    private static void lingdieTest(Minecraft mc) {
        if(SpiritModels.AVAILABLE && mc.player.tickCount<180){
            mc.options.pauseOnLostFocus=false;
            return;
        }
        int tick=++step;
        if(tick==1){
            mc.options.pauseOnLostFocus=false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setScreen(null);
            var server=mc.getSingleplayerServer();
            var id=mc.player.getUUID();
            server.execute(()->{
                var p=server.getPlayerList().getPlayer(id);
                NightwatchGameTests.previewForges(p,false);
                p.teleportTo(6.5,146,7.5);
                var level=p.serverLevel();
                var blade=new NightKatana.Build(NightKatana.SPIRIT.get(),NightKatana.LOOT.get(),
                        NightKatana.Fitting.FOCUS,NightKatana.Fitting.PURE,NightKatana.Fitting.WITHER,
                        SpiritModels.AVAILABLE?new Lingdie.Look("wine_fox/14_momo","skin_green"):Lingdie.Look.NATIVE).model(true);
                var data=CatalogueEquipment.getData(blade);
                data.putInt("Souls",100);
                CatalogueEquipment.setData(blade,data);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,blade);
                for(var old:level.getEntitiesOfClass(LingdieBoss.class,p.getBoundingBox().inflate(16)))old.discard();
                for(int i:new int[]{0,1}){
                    var boss=ButterflyShrine.BOSS.get().create(level);
                    boss.setNoAi(true);
                    boss.moveTo(5.5+i*2,146,4.7,i*180,0);
                    level.addFreshEntity(boss);
                }
            });
        }
        mc.player.setYRot(180);
        mc.player.setXRot(tick<60?12:4);
        if(tick==25)mc.options.hideGui=true;
        if(tick==56) {
            mc.options.hideGui=false;
            var server=mc.getSingleplayerServer();
            var id=mc.player.getUUID();
            server.execute(()->{
                var p=server.getPlayerList().getPlayer(id);
                for(var boss:p.serverLevel().getEntitiesOfClass(LingdieBoss.class,p.getBoundingBox().inflate(8))){
                    if(boss.getX()>6.5)boss.discard();
                    else boss.teleportTo(6.5,146,.5);
                }
            });
        }
        if(tick==52 || tick==116 || tick==119 || tick==122)
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new Lingdie.Middle(true));
        if(tick==64 || tick==117 || tick==120 || tick==123)
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new Lingdie.Middle(false));
        if(tick==70)mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if(tick==98)mc.options.setCameraType(CameraType.FIRST_PERSON);
        if(tick==88)net.neoforged.neoforge.network.PacketDistributor.sendToServer(new NightKatana.Press(false));
        if(tick==45 || tick==65 || tick==85 || tick==91 || tick==131 || tick==149 || tick==156 || tick==166)
            Screenshot.grab(mc.gameDirectory,"lingdie-"+tick+".png",mc.getMainRenderTarget(),m->{});
        if(tick==180)mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if(tick==186 || tick==205 || tick==227)
            Screenshot.grab(mc.gameDirectory,"lingdie-"+tick+".png",mc.getMainRenderTarget(),m->{});
        if(tick==236){
            var server=mc.getSingleplayerServer();
            var id=mc.player.getUUID();
            server.execute(()->NightwatchGameTests.previewWorkbench(server.getPlayerList().getPlayer(id)));
        }
        if(mc.screen instanceof BladeScreen bench && SpiritModels.AVAILABLE){
            if(tick==248)bench.mouseClicked(bench.getGuiLeft()+115,bench.getGuiTop()+130,0);
            if(tick==274)bench.mouseClicked(bench.getGuiLeft()+75,bench.getGuiTop()+215,0);
            if(tick==296){
                bench.mouseClicked(bench.getGuiLeft()+190,bench.getGuiTop()+36,0);
                bench.charTyped('灵',0);
                bench.charTyped('蝶',0);
            }
            if(tick==300)bench.mouseClicked(bench.getGuiLeft()+201,bench.getGuiTop()+58,0);
            if(tick==315){
                int x=bench.getGuiLeft()+75,y=bench.getGuiTop()+110;
                bench.mouseClicked(x,y,0);
                bench.mouseDragged(x+100,y,0,100,0);
                bench.mouseReleased(x+100,y,0);
                bench.mouseScrolled(x,y,0,1);
            }
            if(tick==328)bench.mouseClicked(bench.getGuiLeft()+245,bench.getGuiTop()+216,0);
            if(tick==254 || tick==270 || tick==293 || tick==310 || tick==322 || tick==337)
                Screenshot.grab(mc.gameDirectory,"lingdie-"+tick+".png",mc.getMainRenderTarget(),m->{});
        }
        if(tick==341)mc.stop();
    }
    private static void motionTest(Minecraft mc) {
        if (mc.player==null || mc.getSingleplayerServer()==null) return;
        if (++step==1) {
            mc.options.pauseOnLostFocus=false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.renderDistance().set(5);
            mc.setScreen(null);
            var server=mc.getSingleplayerServer();
            var id=mc.player.getUUID();
            server.execute(() -> {
                var p=server.getPlayerList().getPlayer(id);
                if (p==null) return;
                var watch=BlackDogArmor.active(p);
                if (!watch.isEmpty()) BlackDogArmor.recall(p,watch);
                p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                p.serverLevel().setDayTime(6000);
                p.serverLevel().setWeatherParameters(6000,0,false,false);
                NightwatchGameTests.preparePreview(p);
                p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
            });
        }
        if (step<40) { mc.player.setYRot(0); mc.player.setXRot(0); }
        if (step==61 || step==103 || step==121 || step==139)
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new NightKatana.Press(false));
        if (step==165) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (step==192) mc.player.setYRot(80);
        if (step==217) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new NightKatana.Press(true));
        if (step==60 || step>=63 && step<=69 || step==96 || step>=105 && step<=109 || step==185 || step==193 || step==239)
            Screenshot.grab(mc.gameDirectory,"motion-"+step+".png",mc.getMainRenderTarget(),m -> {});
        if (step==245) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setXRot(19);
            mc.player.setYRot(0);
        }
        if (step==264 || step==270 || step==276 || step==300 || step==312 || step==336)
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new NightKatana.Press(true));
        if (step==306) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new NightKatana.Press(false));
        if (step==368) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new NightKatana.Press(true,true));
        if (step==263) mc.player.setXRot(4);
        if (step==388) {
            var server=mc.getSingleplayerServer();
            var id=mc.player.getUUID();
            server.execute(() -> NightwatchGameTests.previewWorkbench(server.getPlayerList().getPlayer(id)));
        }
        if (mc.screen instanceof BladeScreen bench) {
            int left=bench.getGuiLeft(),top=bench.getGuiTop();
            if (step==409) bench.mouseClicked(left+224,top+46,0);
            if (step==420) bench.mouseClicked(left+229,top+200,0);
            if (step==432) bench.mouseClicked(left+270,top+14,0);
            if (step==433) bench.mouseClicked(left+190,top+14,0);
            if (step==434) bench.mouseClicked(left+281,top+160,0);
        }
        if (step==260 || step==282 || step==318 || step==365 || step==374 || step==403 || step==415 || step==426 || step==442)
            Screenshot.grab(mc.gameDirectory,"kit-"+step+".png",mc.getMainRenderTarget(),m -> {});
        if (step==450) mc.stop();
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        g.fill(0,0,width,height,0xff191c23);
        if (ticks>30) {
            var moves=java.util.List.of(NightKatana.Move.DASH,NightKatana.Move.BLAZE,NightKatana.Move.FROST,NightKatana.Move.BREAK);
            for (int i=0;i<moves.size();i++) {
                g.pose().pushPose();
                g.pose().translate(width*(0.25F+0.5F*(i%2)),height*(0.25F+0.5F*(i/2)),200);
                float scale=Math.min(width/21F,height/19F);
                g.pose().scale(scale,-scale,scale);
                g.pose().mulPose(Axis.XP.rotationDegrees(18));
                g.pose().mulPose(Axis.YP.rotationDegrees(12));
                KatanaLight.preview(g,moves.get(i),i%2==1);
                g.pose().popPose();
            }
            return;
        }
        String[] names={"best_piledriver","haijia_spotter","lc_shadow"};
        for (int i=0;i<3;i++) {
            String id=names[i];
            var root=minecraft.getEntityModels().bakeLayer(new ModelLayerLocation(StarfallBlueprint.id(id),"main"));
            var skin=StarfallBlueprint.id("textures/entity/"+id+".png");
            Lighting.setupFor3DItems();
            float scale=Math.min(width/9F,height/4F);
            g.pose().pushPose();
            g.pose().translate(width*(i+0.5F)/3,height*0.55F,200);
            g.pose().scale(scale,scale,scale);
            g.pose().mulPose(Axis.YP.rotationDegrees(152));
            g.pose().translate(0,-1.5,0);
            root.render(g.pose(),g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(skin)),15728880,OverlayTexture.NO_OVERLAY);
            g.flush();
            g.pose().popPose();
            Lighting.setupForFlatItems();
        }
        for (int i=0;i<8;i++) {
            var sword=new ItemStack(NightKatana.SWORD.get());
            var data=CatalogueEquipment.getData(sword);
            data.putBoolean("Drawn",i>=4);
            data.putBoolean("Ember",(i&2)!=0);
            data.putBoolean("Reach",(i&1)!=0);
            CatalogueEquipment.setData(sword,data);
            float scale=Math.min(width/144F,height/50F);
            g.pose().pushPose();
            g.pose().translate(width*(i+0.5F)/8-8*scale,height*0.77F-8*scale,200);
            g.pose().scale(scale,scale,scale);
            g.renderItem(sword,0,0);
            g.pose().popPose();
        }
    }
}
