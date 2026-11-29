package cn.starfall.blueprint;

import java.nio.file.Files;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Opt-in integrated-server check of actual camera packets, movement input and restoration. */
@EventBusSubscriber(modid = StarfallBlueprint.ID, value = Dist.CLIENT)
public final class EsperProjectionPlaytest {
    private static int phase, ticks, elapsed, startupTicks;
    private static Vec3 body, destination;
    private static volatile boolean gravityRestored;
    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
    private static void server(java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> work) {
        var mc = Minecraft.getInstance(); var server = mc.getSingleplayerServer(); var id = mc.player.getUUID();
        server.execute(() -> work.accept(server.getPlayerList().getPlayer(id)));
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("starfall.projectionPlaytest")) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getOverlay() != null) {
            if (++startupTicks % 100 == 0) org.slf4j.LoggerFactory.getLogger(EsperProjectionPlaytest.class)
                    .info("Projection startup screen: {}", mc.screen == null ? "none" : mc.screen.getClass().getName());
            return;
        }
        require(mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith("esper-projection-review"),
                "Projection playtest requires its isolated directory");
        try {
            require(++elapsed < 900, "Timed out in phase " + phase);
            ticks++;
            if (phase == 0) {
                mc.options.pauseOnLostFocus = false; mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); mc.setScreen(null);
                server(p -> {
                    p.setGameMode(GameType.SURVIVAL); p.setHealth(20); p.getFoodData().setFoodLevel(20);
                    for (int x = -3; x <= 3; x++) for (int z = -3; z <= 26; z++)
                        p.serverLevel().setBlockAndUpdate(new BlockPos(x, 100, z), Blocks.SMOOTH_STONE.defaultBlockState());
                    p.teleportTo(.5, 101, .5); p.setYRot(0); p.setXRot(0);
                    var d = Esper.data(p); Esper.activate(d, Esper.School.SPACE);
                    d.putInt("Rank_SPACE", 7); d.putInt("Power", 200); d.putBoolean("Mode", true);
                    for (var skill : Esper.School.SPACE.skills()) d.putInt("Level_" + skill.key, 5);
                    Esper.equip(p, Esper.Skill.PROJECTION.ordinal(), 0); Esper.equip(p, Esper.Skill.BLINK.ordinal(), 1);
                    EsperNetworking.sync(p, d, p.serverLevel().getGameTime());
                });
                phase++; ticks = 0;
            } else if (phase == 1 && ticks > 40) {
                mc.player.setYRot(0); mc.player.setXRot(0);
                body = mc.player.position();
                server(p -> {
                    var d = Esper.data(p); long now = p.serverLevel().getServer().overworld().getGameTime();
                    org.slf4j.LoggerFactory.getLogger(EsperProjectionPlaytest.class).info(
                            "Projection cast setup: mode={} rank={} level={} slot={} power={} next={} ready={} now={} allowed={}",
                            d.getBoolean("Mode"), Esper.rank(d), Esper.level(d, Esper.Skill.PROJECTION), Esper.slot(d, 0),
                            d.getInt("Power"), d.getLong("NextCast"), d.getLong("Ready_projection"), now, Esper.canCast(p));
                });
                PacketDistributor.sendToServer(new Esper.Cast(0)); phase++; ticks = 0;
            } else if (phase == 2 && mc.getCameraEntity() != mc.player && ticks > 10) {
                require(mc.options.getCameraType() == CameraType.FIRST_PERSON, "Projection must use a detached first-person camera");
                mc.options.keyUp.setDown(true); phase++; ticks = 0;
            } else if (phase == 3 && ticks > 25) {
                mc.options.keyUp.setDown(false);
                require(mc.player.position().distanceToSqr(body) < .01, "Moving the camera must not move the body");
                require(mc.gameRenderer.getMainCamera().getPosition().distanceTo(mc.player.getEyePosition()) > 10,
                        "Actual movement input must move the detached view");
                destination = mc.getCameraEntity().getEyePosition().add(0, -mc.player.getEyeHeight(), 0);
                Screenshot.grab(mc.gameDirectory, "projection-remote.png", mc.getMainRenderTarget(), message -> {});
                PacketDistributor.sendToServer(new Esper.Cast(1)); phase++; ticks = 0;
            } else if (phase == 4 && mc.getCameraEntity() == mc.player && ticks > 20) {
                require(mc.player.position().distanceTo(destination) < 1, "Blink must move the real body to the remote view");
                require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "Blink must restore the previous camera type");
                PacketDistributor.sendToServer(new Esper.Cast(0)); phase++; ticks = 0;
            } else if (phase == 5 && mc.getCameraEntity() != mc.player && ticks > 10) {
                server(p -> { p.hurt(p.damageSources().generic(), 1); gravityRestored = !p.isNoGravity(); });
                phase++; ticks = 0;
            } else if (phase == 6 && mc.getCameraEntity() == mc.player && ticks > 10) {
                require(gravityRestored && mc.player.getHealth() < 20, "Taking real damage exits projection and restores gravity");
                require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "Damage restores the previous camera type");
                Files.writeString(mc.gameDirectory.toPath().resolve("projection-result.txt"),
                        "PASS: real cast packets, detached camera, keyboard flight with stationary body, Blink to remote view, damage exit and original camera restoration.");
                mc.stop(); phase++;
            }
        } catch (Exception error) {
            mc.options.keyUp.setDown(false);
            org.slf4j.LoggerFactory.getLogger(EsperProjectionPlaytest.class).error("PROJECTION QA FAILED", error);
            try { Files.writeString(mc.gameDirectory.toPath().resolve("projection-result.txt"), "FAIL: " + error); }
            catch (Exception ignored) {}
            mc.stop();
        }
    }
    private EsperProjectionPlaytest() {}
}
