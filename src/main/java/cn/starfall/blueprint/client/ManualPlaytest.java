package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in real screen registration and setting-packet regression, isolated from user saves. */
@EventBusSubscriber(modid=StarfallBlueprint.ID, value=Dist.CLIENT)
public final class ManualPlaytest {
    private static int phase, ticks;
    private static boolean esper, dog;
    private static void server(java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) {
        var mc=Minecraft.getInstance(); var server=mc.getSingleplayerServer(); var id=mc.player.getUUID();
        server.execute(()->action.accept(server.getPlayerList().getPlayer(id)));
    }
    private static void require(boolean value, String reason) { if(!value) throw new IllegalStateException(reason); }
    private static void shot(String name) {
        var mc=Minecraft.getInstance(); Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->{});
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("starfall.manualPlaytest"))return;
        var mc=Minecraft.getInstance(); if(mc.getOverlay()!=null||mc.player==null||mc.level==null)return;
        require(mc.gameDirectory.toPath().toAbsolutePath().normalize().getFileName().toString().equals("manual-review"),"Use an isolated manual-review directory");
        try {
            ticks++;
            if(phase==0) {
                mc.options.pauseOnLostFocus=false; mc.setScreen(null);
                server(p->{p.closeContainer();p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PlayerManual.ITEM.get()));
                    PlayerManual.ITEM.get().use(p.level(),p,InteractionHand.MAIN_HAND);});
                phase=1;ticks=0;
            } else if(phase==1 && ticks>30 && mc.screen instanceof ProgressionScreen screen) {
                require(ManualArticles.entries().stream().anyMatch(a->a.category().equals("camp")),"Camp articles must remain available");
                for(var article:ManualArticles.entries()) require(!(article.title().getString()+article.description().getString())
                        .matches("(?s).*(学习|研究解锁|缴纳|前置学习|[Ll]earn|[Uu]nlock).*"),"Study text in article "+article.id());
                require(screen.getMenu().slots.isEmpty(), "Reader must have no inventory slots");
                shot("manual-articles.png");
                press(screen, "category.guide");
                var entries = ManualArticles.entries();
                require(entries.stream().map(ManualArticles.Article::id).distinct().count()==entries.size(), "Duplicate article ID");
                require(entries.stream().noneMatch(a -> a.title().getString().matches("^0[1-9]  .*")), "Step number repeated in title");
                require(entries.stream().filter(ManualArticles.Article::shaped).allMatch(a -> a.grid().size()==9), "Incomplete recipe grid");
                require(screen.resultCount() == 8 && entries.stream().filter(a -> a.type().equals("guide"))
                        .allMatch(a -> a.category().equals("camp")), "Only common steps belong in the introduction");
                var best = entries.stream().filter(a -> a.category().equals("best")).toList();
                require(best.stream().limit(4).map(ManualArticles.Article::id).toList().equals(ManualArticles.ROUTE), "Incorrect route");
                require(best.stream().map(a -> a.description().getString()).distinct().count() == best.size(), "Duplicate Best copy");
                for (var a : best) require(!a.icon().isEmpty() && !a.materials().isEmpty() && a.materials().stream().noneMatch(net.minecraft.world.item.ItemStack::isEmpty)
                        && !a.description().getString().contains("manual.starfall_blueprint"), "Incomplete page: " + a.id());
                for (String id : java.util.List.of("zhenyuan", "tianpu", "changchuan"))
                    require(best.stream().filter(a -> a.id().equals("best:"+id)).count() == 1, "Duplicate or missing " + id);
                press(screen, "next");
                press(screen, "next");
                phase=6;ticks=0;
            } else if (phase==6 && ticks>12 && mc.screen instanceof ProgressionScreen screen) {
                shot("manual-crafting.png");
                for (int i=3; i<8; i++) press(screen, "next");
                require(screen.children().stream().noneMatch(w -> w instanceof Button b && b.visible
                        && b.getMessage().equals(ProgressionInventoryTab.text("next"))), "Do not auto-select a faction");
                phase=14;ticks=0;
            } else if (phase==14 && ticks>8 && mc.screen instanceof ProgressionScreen screen) {
                shot("manual-branches.png");
                press(screen, "by_faction");
                for (String faction : java.util.List.of("lingchuan", "haijia", "best")) {
                    press(screen, "category." + faction);
                    require(screen.resultCount()>0 && screen.resultCount()==ManualArticles.entries().stream()
                            .filter(a -> a.category().equals(faction)).count(), "Wrong faction directory: " + faction);
                }
                phase=7;ticks=0;
            } else if (phase>=7 && phase<=10 && ticks>8 && mc.screen instanceof ProgressionScreen screen) {
                shot("manual-best-" + (phase-6) + ".png");
                if (phase<10) { press(screen,"next"); phase++; ticks=0; return; }
                for (int i=1; i<ManualArticles.ROUTE.size(); i++) press(screen, "previous");
                press(screen, "category.all");
                var field = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                        .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
                field.setValue("best:zhenyuan");phase=11;ticks=0;
            } else if (phase>=11 && phase<=13 && ticks>8 && mc.screen instanceof ProgressionScreen screen) {
                require(screen.resultCount()==1, "Final component must have exactly one page");
                shot("manual-final-" + (phase-10) + ".png");
                var field = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                        .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
                if (phase<13) { field.setValue(phase==11 ? "best:tianpu" : "best:changchuan"); phase++; ticks=0; return; }
                field.setValue("BEST:DRILLING");
                require(screen.resultCount() == 1, "Search must match IDs regardless of case");
                field.setValue("camp:9");
                phase=15;ticks=0;
            } else if (phase==15 && ticks>8 && mc.screen instanceof ProgressionScreen screen) {
                shot("manual-grid.png");
                var field = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                        .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
                screen.mouseClicked(field.getX()+field.getWidth()+9,field.getY()+3,0);
                require(field.getValue().isEmpty() && screen.resultCount()==ManualArticles.entries().size(), "Clear search restores the directory");
                field.setValue("BEST:DRILLING");
                press(screen, "by_faction");
                press(screen, "category.camp");
                require(screen.resultCount() == 0, "Faction must narrow the current query");
                press(screen, "category.best");
                require(screen.resultCount() == 1, "Query must survive changing faction");
                press(screen, "by_type");
                press(screen, "category.gear");
                require(screen.resultCount() == 0, "Common equipment should not include Best tools");
                Button settings=null;
                for(var child:screen.children()) if(child instanceof Button button && button.getMessage().equals(ProgressionInventoryTab.text("category.settings"))) settings=button;
                require(settings!=null,"Personal settings must be present on the registered screen");settings.onPress();phase=2;ticks=0;
            } else if(phase==2 && ticks==20) {
                var screen=(ProgressionScreen)mc.screen;esper=screen.getMenu().allows(PlayerManual.ESPER);dog=screen.getMenu().allows(PlayerManual.BLACK_DOG);
                shot("manual-personal-settings.png");
                int clicked=0;
                for(var child:screen.children())if(child instanceof Button button && button.visible && button.getHeight()==22){button.onPress();clicked++;}
                require(clicked==2,"Exactly two personal toggles must be visible");phase=3;ticks=0;
            } else if(phase==3 && ticks==30) {
                var menu=((ProgressionScreen)mc.screen).getMenu();
                require(menu.allows(PlayerManual.ESPER)!=esper && menu.allows(PlayerManual.BLACK_DOG)!=dog,"Both setting packets must update synchronized state");
                mc.player.closeContainer();mc.setScreen(null);
                server(p->{p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PlayerManual.ITEM.get()));PlayerManual.ITEM.get().use(p.level(),p,InteractionHand.MAIN_HAND);});
                phase=4;ticks=0;
            } else if(phase==4 && ticks>20 && mc.screen instanceof ProgressionScreen) {
                Files.writeString(mc.gameDirectory.toPath().resolve("manual-result.txt"),"PASS: both books open the registered manual; articles, visible settings and both real server toggles verified.");mc.stop();phase=5;
            }
            if(ticks>300)throw new IllegalStateException("Manual screen did not open");
        } catch(Exception error) {
            org.slf4j.LoggerFactory.getLogger(ManualPlaytest.class).error("MANUAL QA FAILED",error);
            try {Files.writeString(mc.gameDirectory.toPath().resolve("manual-result.txt"),"FAIL: "+error);}catch(Exception ignored){}
            mc.stop();
        }
    }
    private static void press(ProgressionScreen screen, String key) {
        screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.visible && button.active && button.getMessage().equals(ProgressionInventoryTab.text(key)))
                .findFirst().orElseThrow().onPress();
    }
    private ManualPlaytest() {}
}
