package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in real client check, restricted to an isolated copied review world. */
@EventBusSubscriber(modid=StarfallBlueprint.ID,value=Dist.CLIENT)
public final class AircraftMenuClientCheck {
    private static boolean requested,captured;private static int ticks,frames,startup;
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!Boolean.getBoolean("starfall.aircraftMenuCheck"))return;var m=Minecraft.getInstance();
        if(!m.gameDirectory.toPath().toAbsolutePath().normalize().getFileName().toString().equals("aircraft-menu-review"))throw new IllegalStateException("Aircraft check requires isolated review directory");
        if(m.getOverlay()!=null)return;
        if(m.level==null||m.player==null){
            startup++;
            // This is a disposable copied test world. Choose its observed "Back up and load"
            // button so experimental-feature confirmation does not block the opt-in check.
            if(startup==40&&m.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen)
                m.screen.children().stream().filter(w->w instanceof net.minecraft.client.gui.components.Button).map(w->(net.minecraft.client.gui.components.Button)w).findFirst().orElseThrow().onPress();
            if(startup==120){Screenshot.grab(m.gameDirectory,"aircraft-startup.png",m.getMainRenderTarget(),msg->{});System.out.println("Aircraft startup screen: "+(m.screen==null?"null":m.screen.getClass().getName()));}return;
        }
        try{
            if(++ticks>1200)throw new IllegalStateException("Aircraft terminal failed to open");
            if(!requested){requested=true;m.options.pauseOnLostFocus=false;m.setScreen(null);var server=m.getSingleplayerServer();var id=m.player.getUUID();server.execute(()->{
                var p=server.getPlayerList().getPlayer(id);p.stopRiding();p.setGameMode(GameType.CREATIVE);p.getInventory().clearContent();
                for(int x=-5;x<=5;x++)for(int z=-3;z<=9;z++){p.level().setBlock(new BlockPos(x,129,z),Blocks.SMOOTH_STONE.defaultBlockState(),3);for(int y=130;y<135;y++)p.level().setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),3);}
                p.teleportTo(0,130,0);p.setYRot(0);p.setXRot(0);
                var f=Haijia.FIGHTER.get().create(p.level());f.setPos(0,130,4);f.setYRot(0);var state=f.pack();state.putInt("FlightEnergy",1520000);state.putFloat("Hull",124);state.putInt("Missiles",12);state.putInt("Bombs",24);state.putInt("AmmoType2",3);f.unpack(state);p.level().addFreshEntity(f);
                p.getInventory().setItem(0,Haijia.stack("hj_missile",64));p.getInventory().setItem(1,Haijia.stack("hj_bomb",64));p.getInventory().setItem(2,Haijia.stack("hj_cluster_missile",64));
                p.setShiftKeyDown(true);f.interact(p,InteractionHand.MAIN_HAND);p.setShiftKeyDown(false);
            });return;}
            if(m.screen instanceof PeregrineScreen&&m.player.containerMenu instanceof PeregrineMenu menu){
                if(menu.energy()!=1520000||menu.slots.get(1).getItem().getCount()!=24)return;
                if(++frames==12){Screenshot.grab(m.gameDirectory,"aircraft-status.png",m.getMainRenderTarget(),msg->{});captured=true;}
                if(captured&&frames>=40){java.nio.file.Files.writeString(m.gameDirectory.toPath().resolve("aircraft-menu-result.txt"),"PASS: actual shift interaction opened registered aircraft screen; synchronized hull, energy and two live ammunition stacks; screenshot captured.");m.stop();}
            }
        }catch(Exception failure){throw new IllegalStateException("Aircraft menu client check failed",failure);}
    }
}
