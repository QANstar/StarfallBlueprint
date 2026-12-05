package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BlackDogArmor;
import cn.starfall.blueprint.PeregrineEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Visibility policy shared by vanilla events and the renderer-independent entry points. */
public final class PlayerRenderVisibility {
    public static boolean enclosedPilot(Player player) {
        return player.getVehicle() instanceof PeregrineEntity || BestCockpitCamera.cockpit(player) != null;
    }

    public static boolean cloaked(Player player) {
        var watch = BlackDogArmor.active(player);
        return player.isInvisible() && BlackDogArmor.deployed(watch) && BlackDogArmor.has(watch, "cloak");
    }

    public static boolean hideEntity(Entity entity) {
        return entity instanceof Player player && (enclosedPilot(player) || cloaked(player));
    }

    public static boolean hideHands() {
        var player = Minecraft.getInstance().player;
        return EsperProjectionClient.active() || player != null && enclosedPilot(player);
    }

    /** Count actual dispatches, including renderers which bypass RenderPlayerEvent. */
    public static void hidden(Entity entity) {
        if (entity.getVehicle() instanceof PeregrineEntity && Boolean.getBoolean("starfall.haijiaFlightCheck")) {
            OrbitalClient.hiddenPilotFrames++;
        }
    }

    private PlayerRenderVisibility() {}
}
