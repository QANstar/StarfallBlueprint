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
