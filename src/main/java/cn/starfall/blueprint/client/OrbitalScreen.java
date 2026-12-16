package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import static cn.starfall.blueprint.client.StarfallUi.*;

/** Explicit charging, targeting and weather actions; satellite quantities and costs stay visible. */
public final class OrbitalScreen extends AbstractContainerScreen<OrbitalMenu> {
    private int kind = -1, shownLaser = -1, shownRod = -1;
    private StarfallButton charging, destruction, fleet, compute;
    private final Map<Integer, StarfallButton> modes = new HashMap<>();
    private final List<StarfallButton> assembly = new ArrayList<>();
    private final List<StarfallButton> weather = new ArrayList<>();

    public OrbitalScreen(OrbitalMenu m, Inventory i, Component t) {
        super(m, i, t);
        imageWidth = 352;
        imageHeight = 280;
        inventoryLabelX = 96;
        inventoryLabelY = 186;
    }

    private void action(int id) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private StarfallButton button(Component text, int x, int y, int w, int h, int action, Component tooltip) {
        var b = new StarfallButton(leftPos + x, topPos + y, w, h, text, who -> action(action)).accent(SKY);
        if (tooltip != null) b.hint(tooltip);
        return addRenderableWidget(b);
    }

    @Override protected void init() {
        super.init();
        kind = menu.info[0];
        shownLaser = menu.info[19];
        shownRod = menu.info[20];
        modes.clear();
        assembly.clear();
        weather.clear();
        charging = null;
        destruction = null;
        fleet = null;
        compute = null;
        addFleetButtons();
        if (kind == 1) {
            for (int i = 0; i < OrbitalMenu.RECIPES.size(); i++) {
                var r = OrbitalMenu.RECIPES.get(i);
                assembly.add(button(Component.translatable("item.starfall_blueprint." + r.output()), 12, 45 + i * 16, 328, 15, i, cost(r)));
            }
        } else if (kind == 2) {
            for (int i = 0; i < 7; i++) {
                button(Haijia.text(i < 4 ? "launch." + OrbitalFleet.TYPES[i] : "launch.upgrade." + OrbitalFleet.TYPES[i - 4]),
                        12, 43 + i * 15, 328, 14, 100 + i, Haijia.text(i < 4 ? "ui.launch_cost" : "ui.upgrade_cost"));
            }
            button(Esper.label("orbit_launch"), 12, 148, 328, 16, OrbitalMenu.LAUNCH_COMPUTE, Haijia.text("ui.launch_cost"));
        } else {
            charging = button(Haijia.text("ui.charge_enable"), 18, 76, 142, 18, 110, Haijia.text("ui.charge_hint")).accent(ORANGE);
            compute = button(Esper.label("orbit_enable", 0), 18, 114, 142, 18, OrbitalMenu.TOGGLE_COMPUTE, Esper.label("orbit_hint")).accent(SKY);
            modes.put(1, button(Haijia.text("ui.select_laser"), 184, 52, 150, 18, 201,
                    Haijia.text("ui.laser_hint").copy().append("\n").append(Haijia.text("ui.upgrade_level", menu.info[19]))).accent(ORANGE));
            modes.put(2, button(Haijia.text("ui.select_rod"), 184, 94, 150, 18, 202,
                    Haijia.text("ui.rod_hint").copy().append("\n").append(Haijia.text("ui.upgrade_level", menu.info[20]))).accent(ORANGE));
            weather.add(button(Haijia.text("weather.clear"), 82, 145, 80, 18, 120, Haijia.text("ui.weather_hint")));
            weather.add(button(Haijia.text("weather.rain"), 170, 145, 80, 18, 121, Haijia.text("ui.weather_hint")));
            weather.add(button(Haijia.text("weather.thunder"), 258, 145, 80, 18, 122, Haijia.text("ui.weather_hint")));
        }
    }

    private void addFleetButtons() {
        if (kind >= 3)
            destruction = button(Haijia.text("ui.destruction_off"), 12, 166, 158, 17, 210, Haijia.text("ui.destruction_hint")).accent(ORANGE);
        if (kind >= 2)
            fleet = button(Haijia.text("ui.fleet_personal"), 176, 166, 164, 17, 211, Haijia.text("ui.fleet_hint")).accent(ORANGE);
    }

    private Component cost(OrbitalMenu.Recipe r) {
        var text = Component.empty();
        r.inputs().forEach((key, n) -> text.append(CatalogueContent.stack(key, n).getHoverName()).append(" ×" + n + "\n"));
        return text.append(Haijia.text("assembly_cost", r.energy())).append("\n").append(Haijia.text("research." + r.knowledge()));
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (kind != menu.info[0] || shownLaser != menu.info[19] || shownRod != menu.info[20]) rebuildWidgets();
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, Haijia.text(kind == 1 ? "assembler" : kind == 2 ? "launchpad" : kind == 4 ? "terminal" : "console"), 10, 6, TEXT, false);
        g.drawString(font, playerInventoryTitle, 96, 186, MUTED, false);
    }

    private void line(GuiGraphics g, Component text, int x, int y, int color, int width) {
        drawFit(g, font, text.getString(), leftPos + x, topPos + y, width, color);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        frame(g, font, leftPos, topPos, imageWidth, imageHeight, "ORBITAL", ORANGE);
        card(g, leftPos + 8, topPos + 23, 336, 18);
        if (kind >= 3) {
            line(g, Haijia.text("ui.energy", menu.info[9] & 65535, menu.info[16] & 65535), 14, 28, SKY, 205);
            line(g, Haijia.text("ui.satellite_summary", menu.info[1] + menu.info[2] + menu.info[3] + menu.info[4]), 228, 28, MUTED, 112);
            card(g, leftPos + 10, topPos + 45, 158, 95);
            card(g, leftPos + 176, topPos + 45, 166, 95);
            line(g, Haijia.text("ui.charge_title"), 18, 50, TEXT, 142);
            line(g, Haijia.text(menu.info[1] == 0 ? "ui.no_charge_sat" : menu.info[5] != 0 ? "ui.charging_on" : "ui.charging_off"),
                    18, 63, menu.info[1] > 0 && menu.info[5] != 0 ? SKY : ORANGE, 142);
            line(g, Haijia.text("ui.charge_count", menu.info[1], menu.info[21]), 18, 100, MUTED, 142);
            line(g, Haijia.text("ui.laser_status", menu.info[2], menu.info[19], menu.info[11]), 184, 74, MUTED, 150);
            line(g, Haijia.text("ui.rod_status", menu.info[10], menu.info[20], menu.info[12]), 184, 116, MUTED, 150);
            line(g, Haijia.text(menu.info[4] == 0 ? "ui.no_weather_sat" : menu.info[13] > 0 ? "ui.weather_wait" : "ui.weather_title", menu.info[13]),
                    12, 150, TEXT, 66);
        } else {
            line(g, Haijia.text("station_energy", menu.info[14]), 14, 28, SKY, 324);
        }
        divider(g, leftPos + 10, topPos + 184, 332);
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 9; col++) {
                well(g, leftPos + 96 + col * 18, topPos + (row == 3 ? 256 : 198 + row * 18));
            }
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (compute != null) {
            compute.active = menu.info[25] > 0;
            compute.selected = compute.active && menu.info[26] != 0;
            compute.setMessage(Esper.label(compute.selected ? "orbit_disable" : "orbit_enable", menu.info[25]));
        }
        if (charging != null) {
            charging.active = menu.info[1] > 0;
            charging.selected = menu.info[1] > 0 && menu.info[5] != 0;
            charging.setMessage(Haijia.text(menu.info[1] == 0 ? "ui.no_charge_sat" : menu.info[5] != 0 ? "ui.charge_disable" : "ui.charge_enable"));
        }
        if (destruction != null) {
            destruction.selected = menu.info[22] != 0;
            destruction.setMessage(Haijia.text(menu.info[22] != 0 ? "ui.destruction_on" : "ui.destruction_off"));
        }
        if (fleet != null) {
            fleet.selected = menu.info[23] != 0;
            fleet.active = (menu.info[24] != 0 || menu.info[23] != 0) && !OrbitalTerminalItem.creativeAccess(minecraft.player);
            fleet.setMessage(Haijia.text(menu.info[23] != 0 ? "ui.fleet_team" : "ui.fleet_personal"));
        }
        for (var entry : modes.entrySet()) {
            entry.getValue().selected = menu.info[15] == entry.getKey();
            entry.getValue().active = menu.info[entry.getKey() + 1] > 0;
        }
        for (var b : weather) b.active = menu.info[4] > 0 && menu.info[13] == 0;
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
    }
}
