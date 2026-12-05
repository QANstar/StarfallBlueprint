package cn.starfall.blueprint.client;

import cn.starfall.blueprint.Esper;
import cn.starfall.blueprint.EsperNetworking;
import cn.starfall.blueprint.StarfallBlueprint;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = StarfallBlueprint.ID, value = Dist.CLIENT)
public final class EsperProjectionClient {
    private static ArmorStand camera;
    private static CameraType previousView;
    private static Vec3 target = Vec3.ZERO;
    private static int age;
    private static float range;

    static boolean active() { return camera != null; }

    public static void receive(EsperNetworking.ViewState state) {
        Minecraft mc = Minecraft.getInstance();
        if (!state.enabled() || mc.level == null || mc.player == null || !mc.player.isAlive()) { stop(); return; }
        if (camera != null && camera.level() != mc.level) stop();
        target = state.eye(); range = state.range(); age = 0;
        if (camera == null) {
            previousView = mc.options.getCameraType();
            camera = new ArmorStand(mc.level, target.x, target.y, target.z);
            camera.noPhysics = true;
            camera.setInvisible(true);
            position();
            camera.setOldPosAndRot();
            mc.setCameraEntity(camera);
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }
    private static void position() {
        camera.setPos(target.x, target.y - camera.getEyeHeight(), target.z);
        var player = Minecraft.getInstance().player;
        if (player != null) { camera.setYRot(player.getYRot()); camera.setXRot(player.getXRot()); }
    }
    private static void stop() {
        Minecraft mc = Minecraft.getInstance();
        if (camera != null && mc.getCameraEntity() == camera) mc.setCameraEntity(mc.player);
        camera = null;
        if (previousView != null) mc.options.setCameraType(previousView);
        previousView = null;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Pre event) {
        if (camera == null) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || camera.level() != mc.level
                || mc.player.isSpectator() || mc.getCameraEntity() != camera || ++age > 40) { stop(); return; }
        camera.setOldPosAndRot();
        position();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }
    @SubscribeEvent public static void input(MovementInputUpdateEvent event) {
        if (camera == null) return;
        var mc = Minecraft.getInstance();
        if (event.getEntity() != mc.player) return;
        var input = event.getInput();
        Vec3 motion = Vec3.ZERO;
        if (mc.screen == null) {
            Vec3 forward = mc.player.getLookAngle();
            Vec3 left = Vec3.directionFromRotation(0, mc.player.getYRot() - 90);
            motion = forward.scale(input.forwardImpulse).add(left.scale(input.leftImpulse))
                    .add(0, (input.jumping ? 1 : 0) - (input.shiftKeyDown ? 1 : 0), 0);
            if (motion.lengthSqr() > 1) motion = motion.normalize();
        }
        PacketDistributor.sendToServer(new EsperNetworking.ViewInput(motion, mc.player.getYRot(), mc.player.getXRot()));
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
        mc.player.setDeltaMovement(Vec3.ZERO);
        mc.player.setSprinting(false);
    }
    @SubscribeEvent public static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        if (camera != null) { event.setCanceled(true); event.setSwingHand(false); }
    }
    @SubscribeEvent public static void hand(RenderHandEvent event) {
        if (camera != null) event.setCanceled(true);
    }
    @SubscribeEvent public static void angles(ViewportEvent.ComputeCameraAngles event) {
        var mc = Minecraft.getInstance();
        if (camera != null && mc.player != null) {
            event.setYaw(mc.player.getYRot()); event.setPitch(mc.player.getXRot()); event.setRoll(0);
        }
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { stop(); }
    static void draw(net.minecraft.client.gui.GuiGraphics g) {
        if (camera == null) return;
        var mc = Minecraft.getInstance();
        var text = Esper.label("projection.hud", (int) range);
        int width = mc.font.width(text), x = (g.guiWidth() - width) / 2, y = g.guiHeight() - 82;
        g.fill(x - 5, y, x + width + 5, y + 16, 0xd41a2530);
        g.drawString(mc.font, text, x, y + 4, 0xffb1e9e6, false);
    }
    private EsperProjectionClient() {}
}
