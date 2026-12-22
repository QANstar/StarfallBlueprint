package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestMechProgression;
import cn.starfall.blueprint.IndustrialMech;
import cn.starfall.blueprint.StarfallBlueprint;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Defaults to a zoomed-out third-person camera on mount, while allowing free F5 switching to the enclosed cockpit. */
@EventBusSubscriber(modid = StarfallBlueprint.ID, value = Dist.CLIENT)
public final class BestCockpitCamera {
    private static CameraType previousView;
    private static CameraType preAimView;
    private static boolean wasAiming;
    private static BestMechEntity activeVehicle;
    private static float detachedDistance = 7.0f;
    private static float aimZoom = 0.0f;

    static float aimZoom() { return aimZoom; }

    static BestMechEntity cockpit(Player player) {
        return player != null && player.isAlive() && player.getVehicle() instanceof BestMechEntity mech
                && mech.isAlive() && mech.getControllingPassenger() == player ? mech : null;
    }

    static IndustrialMech lightCockpit(Player player) {
        return player != null && player.isAlive() && player.getVehicle() instanceof IndustrialMech mech
                && mech.isAlive() && mech.getControllingPassenger() == player ? mech : null;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var mech = cockpit(mc.player);
        if (mech == null) {
            activeVehicle = null;
            preAimView = null;
            wasAiming = false;
            aimZoom = 0.0f;
            restoreView();
        } else if (activeVehicle == mech) {
            boolean aiming = BestPilotBar.isRangedAiming(mech);
            if (aiming && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) {
                if (!wasAiming) {
                    preAimView = CameraType.THIRD_PERSON_FRONT;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                } else {
                    // Skip front view while F5-cycling during ADS so the player can reach first-person cleanly.
                    preAimView = null;
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            } else if (!aiming && preAimView != null) {
                if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
                    mc.options.setCameraType(preAimView);
                    aimZoom = 0.0f;
                }
                preAimView = null;
            } else if (aiming && preAimView != null && mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
                preAimView = null;
            }
            wasAiming = aiming;
            boolean validAim = aiming && mc.options.getCameraType() != CameraType.THIRD_PERSON_FRONT;
            aimZoom = Mth.lerp(0.32f, aimZoom, validAim ? 1.0f : 0.0f);
            if (aimZoom < 0.005f) aimZoom = 0.0f;
            float pull = (float) Math.min(1.2, mech.getDeltaMovement().horizontalDistance());
            float target = baseDistance(mech) + pull + (mech.boosting() ? .75f : 0) + (mech.flying() ? .55f : 0);
            detachedDistance = Mth.lerp(.22f, detachedDistance, target);
        } else {
            activeVehicle = mech;
            preAimView = null;
            wasAiming = false;
            aimZoom = 0.0f;
            if (previousView == null) previousView = mc.options.getCameraType();
            detachedDistance = baseDistance(mech);
            // Switch once on mount so the player can immediately see their mech, while F5 remains freely toggleable.
            if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        }
    }

    private static float baseDistance(BestMechEntity mech) {
        return cn.starfall.blueprint.BestMechSize.SCALE * switch (mech.platformType()) {
            case BestMechProgression.UNIVERSAL -> 8.5f;
            case BestMechProgression.COMBAT -> 7.2f;
            default -> 6.5f;
        };
    }

    @SubscribeEvent
    public static void detachedDistance(CalculateDetachedCameraDistanceEvent event) {
        var mc = Minecraft.getInstance();
        var mech = cockpit(mc.player);
        if (mech == null) return;
        if (mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) {
            event.setDistance(detachedDistance);
            return;
        }
        int rangedId = BestPilotBar.activeRangedId(mech);
        float targetDist = (rangedId == 15 || rangedId == 18) ? 1.35f : 2.25f;
        event.setDistance(Mth.lerp(aimZoom, detachedDistance, targetDist));
    }

    @SubscribeEvent
    public static void computeFov(ViewportEvent.ComputeFov event) {
        if (aimZoom <= 0.005f) return;
        var mc = Minecraft.getInstance();
        var mech = cockpit(mc.player);
        if (mech == null || mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) return;
        event.setFOV(Mth.lerp(aimZoom, event.getFOV(), event.getFOV() * BestPilotBar.aimFovScale(mech)));
    }

    private static void restoreView() {
        if (previousView != null) {
            Minecraft.getInstance().options.setCameraType(previousView);
            previousView = null;
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        activeVehicle = null;
        preAimView = null;
        restoreView();
    }

    @SubscribeEvent
    public static void hidePilot(RenderPlayerEvent.Pre event) {
        if (cockpit(event.getEntity()) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hideHands(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (cockpit(player) != null || lightCockpit(player) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hideExterior(RenderLivingEvent.Pre<?, ?> event) {
        var mc = Minecraft.getInstance();
        if (mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson()
                && !BestMechLoadoutScreen.renderingPreview
                && (event.getEntity() == cockpit(mc.player) || event.getEntity() == lightCockpit(mc.player))) {
            event.setCanceled(true);
        }
    }
}
