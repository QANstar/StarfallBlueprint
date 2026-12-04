package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Exercises a real server mount, local camera transition and normal dismount in a copied world. */
@EventBusSubscriber(modid = StarfallBlueprint.ID, value = Dist.CLIENT)
public final class BestCockpitCheck {
    private static int phase, ticks, elapsed, index;
    private static final String[] PLATFORMS={BestMechProgression.ENGINEERING, BestMechProgression.COMBAT, BestMechProgression.UNIVERSAL};
    private static net.minecraft.world.phys.Vec3 launchPosition;
    private static boolean checkingFlight;
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("starfall.bestCockpitCheck")) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getOverlay() != null) return;
        var dir = mc.gameDirectory.toPath().toAbsolutePath().normalize();
        if (!dir.endsWith("best-cockpit-review")) throw new IllegalStateException("Use an isolated review save");
        if (++elapsed > 1500) throw new IllegalStateException("Cockpit check timed out at phase " + phase);
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        if (phase == 0) {
            mc.setScreen(null);
            mc.options.pauseOnLostFocus = false;
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                var level = p.serverLevel();
                p.stopRiding();
                for (var previous : level.getEntitiesOfClass(BestMechEntity.class, p.getBoundingBox().inflate(64))) previous.discard();
                p.setGameMode(GameType.CREATIVE);
                level.setDayTime(1000);
                var pos = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.blockPosition());
                level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
                p.teleportTo(pos.getX()+.5, pos.getY()+1, pos.getZ()+.5);
                var mech = switch(index) {
                    case 0 -> BestMechs.TYPE.get().create(level);
                    case 1 -> BestMechs.COMBAT_TYPE.get().create(level);
                    default -> BestMechs.UNIVERSAL_TYPE.get().create(level);
                };
                mech.loadState(BestMechItem.state(BestMechItem.creativeStack(PLATFORMS[index])));
                int last = mech.cargoSlots() - 1;
                if (last < 26 || !mech.cargo().canPlaceItem(last, new net.minecraft.world.item.ItemStack(Blocks.STONE)))
                    throw new IllegalStateException("Last cargo cell inaccessible: " + last);
                mech.cargo().setItem(last, new net.minecraft.world.item.ItemStack(Blocks.STONE, 7));
                mech.loadState(mech.stateTag());
                if (mech.cargo().getItem(last).getCount() != 7) throw new IllegalStateException("Last cargo cell lost on reload");
                mech.moveTo(p.getX(),p.getY(),p.getZ(),p.getYRot(),0);
                level.addFreshEntity(mech);
                p.startRiding(mech, true);
            });
            phase++;
        } else if (phase == 1 && mc.player.getVehicle() instanceof BestMechEntity mech) {
            ++ticks;
            if (!checkingFlight && (ticks == 10 || ticks == 28)) {
                boolean expected = ticks == 28;
                if (mech.handToolsOut() != expected) throw new IllegalStateException("Wrong hand tool state before toggle: " + ticks);
                net.minecraft.client.KeyMapping.click(BestMechClient.HAND_TOOLS.getKey());
            }
            if (!checkingFlight && ticks == 44 && mech.handToolsOut()) throw new IllegalStateException("Tools did not retract");
            if (ticks <= (checkingFlight ? 14 : 45)) return;
            if (!checkingFlight) {
                if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) throw new IllegalStateException("Mount did not default to third-person view");
                launchPosition = mech.position();
                checkingFlight = true;
                ticks = 0;
                Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-third-person.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new BestMechNetworking.Action(9));
                mc.options.keyJump.setDown(true);
                mc.options.keyRight.setDown(true);
                return;
            }
            mc.options.keyJump.setDown(false);
            mc.options.keyRight.setDown(false);
            var travel = mech.position().subtract(launchPosition);
            if (!mech.flying() || travel.y < .5 || travel.horizontalDistance() < 1.5) {
                throw new IllegalStateException("Side flight was not reached: " + travel);
            }
            Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-flight.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new BestMechNetworking.Action(9));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            net.minecraft.client.KeyMapping.click(BestMechClient.HAND_TOOLS.getKey());
            phase++; ticks=0;
        } else if (phase == 2 && mc.player.getVehicle() instanceof BestMechEntity mech && ++ticks > 55) {
            if (!mc.options.getCameraType().isFirstPerson()) throw new IllegalStateException("F5/first-person toggle was overridden");
            if (!mech.handToolsOut()) throw new IllegalStateException("Sight needs deployed tool");
            double height = mc.gameRenderer.getMainCamera().getPosition().y - mech.getY();
            if (Math.abs(height - BestMechSize.of(mech.platformType()).seatHeight() - mc.player.getEyeHeight()) > .18) throw new IllegalStateException("Unexpected mounted camera height " + height);
            Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-optics.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            server.execute(() -> {
                var pilot=server.getPlayerList().getPlayer(id);
                var vehicle=pilot.getVehicle();
                if (vehicle == null) throw new IllegalStateException("Vehicle disappeared before dismount");
                pilot.stopRiding();
                pilot.setGameMode(GameType.SPECTATOR);
                pilot.teleportTo(vehicle.getX()+8,vehicle.getY()+3,vehicle.getZ()+12);
                pilot.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,vehicle.position().add(0,vehicle.getBbHeight()*.54,0));
            });
            phase++; ticks=0;
        } else if (phase == 3 && mc.player.getVehicle()==null && ++ticks > 24) {
            if (mc.options.getCameraType()!=CameraType.FIRST_PERSON) throw new IllegalStateException("Prior view not restored");
            Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-observer.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            if (++index < PLATFORMS.length) { phase=0; ticks=0; checkingFlight=false; return; }
            var previewMech = BestMechs.COMBAT_TYPE.get().create(mc.level);
            previewMech.loadState(BestMechItem.state(BestMechItem.creativeStack(BestMechProgression.COMBAT)));
            var inventory = mc.player.getInventory();
            var menu = new BestMechLoadoutMenu(0, inventory, previewMech);
            mc.setScreen(new BestMechLoadoutScreen(menu, inventory, net.minecraft.network.chat.Component.translatable("menu.starfall_blueprint.best_mech_loadout")));
            phase++; ticks=0;
        } else if (phase == 4 && ++ticks > 20) {
            Screenshot.grab(mc.gameDirectory,"loadout-panel.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            var inventory = mc.player.getInventory();
            var screen = new BestWorkbenchScreen(new BestWorkbenchMenu(0, inventory), inventory, net.minecraft.network.chat.Component.translatable("block.starfall_blueprint.best_workbench"));
            mc.setScreen(screen); screen.selectPage(3);
            phase++; ticks=0;
        } else if (phase == 5 && ++ticks > 20) {
            Screenshot.grab(mc.gameDirectory,"workbench-panel.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            phase++; ticks=0;
        } else if (phase == 6 && ++ticks > 15) {
            Files.writeString(dir.resolve("cockpit-result.txt"),"PASS: engineering, combat and universal each boarded, hand tools toggled out and in via bound key, lateral powered flight and third-person pose synchronized, first-person optics at cockpit height, dismounted, prior view restored, loadout and workbench screens rendered");
            phase++; mc.stop();
        }
    }
}
