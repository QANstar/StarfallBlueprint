package cn.starfall.blueprint.client;

import cn.starfall.blueprint.HarvestMenu;
import cn.starfall.blueprint.IndustrialMech;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class HarvestScreen extends AbstractContainerScreen<HarvestMenu> {
    private Button widthButton, lengthButton, chain, smeltButton, lampButton, packButton, unload, magnet, filter;

    private void page(boolean settings) {
        if (!menu.getCarried().isEmpty()) return;
        menu.settingsPage = settings;
        hoveredSlot = null;
        rebuildWidgets();
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 && menu.settingsPage) { page(false); return true; }
        return super.keyPressed(key, scan, mods);
    }

    private static Component r(String key, Object... args) { return Component.translatable("rill." + key, args); }

    private static Component label(String key, Object... args) {
        return Component.translatable("harvest.starfall_blueprint." + key, args);
    }

    public HarvestScreen(HarvestMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = menu.light ? 226 : 220;
        imageHeight = menu.light ? 256 : 186;
    }

    private void send(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id); }

    private Button button(int x, int y, int w, HangarGlyph icon, Runnable click) {
        var button = new HangarIcon(leftPos + x, topPos + y, w, icon, Component.empty(), b -> click.run());
        button.setHeight(y <= 6 ? 16 : 20);
        return addRenderableWidget(button);
    }

    @Override protected void init() {
        super.init();
        if (menu.light) {
            if (menu.settingsPage) {
                button(148, 4, 68, HangarGlyph.BACK, () -> page(false)).setMessage(label("back"));
                widthButton = button(10, 26, 101, HangarGlyph.MINING, () -> send(0));
                chain = button(115, 26, 101, HangarGlyph.CHAIN, () -> send(3));
                smeltButton = button(10, 52, 101, HangarGlyph.CORE, () -> send(5));
                filter = button(115, 52, 101, HangarGlyph.CHIP, () -> send(9));
                lampButton = button(10, 78, 101, HangarGlyph.SCAN, () -> send(6));
                magnet = button(115, 78, 101, HangarGlyph.UNLOAD, () -> send(8));
            } else {
                button(148, 4, 68, HangarGlyph.SETTINGS, () -> page(true)).setMessage(r("settings"));
                unload = button(76, 82, 68, HangarGlyph.UNLOAD, () -> send(10));
                unload.setMessage(r("unload"));
                packButton = button(148, 82, 68, HangarGlyph.PACK, () -> send(7));
                packButton.setMessage(r("pack"));
            }
        } else {
            widthButton = button(9, 54, 47, HangarGlyph.WIDTH, () -> send(0));
            lengthButton = button(58, 54, 47, HangarGlyph.LENGTH, () -> send(1));
            chain = button(108, 54, 103, HangarGlyph.CHAIN, () -> send(menu.value(0) == 0 ? 2 : 3));
            button(157, 4, 55, HangarGlyph.BACK, () -> send(4)).setMessage(label("back"));
        }
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        if (menu.light) {
            BestHangarTerminal.frame(g, font, x, y, imageWidth, imageHeight, "L-01");
            boolean manager = menu.value(6) != 0 && menu.getCarried().isEmpty();
            if (menu.settingsPage) {
                widthButton.active = chain.active = smeltButton.active = lampButton.active = magnet.active = filter.active = manager;
                widthButton.setMessage(r("area", menu.value(1), menu.value(1)));
                chain.setMessage(r("chain", r(menu.value(0) == 2 ? "on" : "off")));
                smeltButton.setMessage(r("smelt", r(menu.value(7) != 0 ? "on" : "off")));
                lampButton.setMessage(r("lamp", r(menu.value(8) != 0 ? "on" : "off")));
                magnet.setMessage(r("magnet", r(menu.value(10) != 0 ? "on" : "off")));
                filter.setMessage(r(menu.value(11) != 0 ? "raw" : "all"));
            } else {
                unload.active = packButton.active = manager;
                for (int i = 0; i < 4; i++) g.fill(x + 10 + i * 52, y + 25, x + 60 + i * 52, y + 51, 0xff162938);
                g.fill(x + 10, y + 55, x + 216, y + 77, 0xff112230);
                g.fill(x + 10, y + 55, x + 12, y + 77, 0xff58ebd8);
            }
            // Cargo divider
            g.fill(x + 10, y + 108, x + 216, y + 109, 0xff284357);
            for (var slot : menu.slots) {
                if (!slot.isActive()) continue;
                g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xff273f52);
                g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xff09131d);
            }
        } else {
            g.fill(x, y, x + imageWidth, y + imageHeight, 0xff101e2b);
            g.fill(x, y, x + imageWidth, y + 2, 0xff58ebd8);
            g.fill(x + 8, y + 26, x + 212, y + 50, 0xff193448);
            boolean manager = menu.value(6) != 0;
            chain.active = widthButton.active = manager;
            for (var slot : menu.slots) g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 16, y + slot.y + 16, 0xff08141e);
            widthButton.setMessage(label("width").copy().append("" + menu.value(1)));
            lengthButton.setMessage(label("length").copy().append("" + menu.value(2)));
            chain.setMessage(label(switch (menu.value(0)) { case 0 -> "unlock"; case 1 -> "off"; default -> "on"; }));
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        int cyan = 0xff7ef6e6, pale = 0xffc3d9e9, amber = 0xffffc44d;
        if (menu.light) {
            g.drawString(font, menu.settingsPage ? r("settings") : title, 10, 7, cyan, false);
            if (menu.settingsPage) return;
            String[] names = {"tool", "book", "power", "build"};
            for (int i = 0; i < names.length; i++)
                BestMechClient.drawFit(g, r(names[i]), 30 + i * 52, 34, 28, i == 2 ? amber : cyan);
            int used = 0;
            for (int i = 4; i < 4 + IndustrialMech.HOLD_SIZE; i++) if (menu.getSlot(i).hasItem()) used++;
            BestMechClient.drawFit(g, r("cargo", used), 11, 88, 62, used == IndustrialMech.HOLD_SIZE ? amber : pale);
            int energy = menu.energy();
            int pct = energy * 100 / IndustrialMech.CAPACITY;
            String charge = (energy / 1000) + "/" + (IndustrialMech.CAPACITY / 1000) + "kXH (" + pct + "%)";
            g.drawString(font, r("power"), 16, 58, cyan, false);
            g.drawString(font, charge, 146 - font.width(charge), 58, pct < 15 ? 0xffff8654 : pale, false);
            g.fill(16, 69, 146, 73, 0xff07111a);
            if (energy > 0) g.fill(16, 69, 16 + Math.max(1, 130 * energy / IndustrialMech.CAPACITY), 73, pct < 15 ? 0xffff8654 : cyan);

            int smelt = menu.value(5);
            g.drawString(font, r(menu.value(7) != 0 ? "furnace" : "idle"), 154, 58, menu.value(7) != 0 ? amber : 0xff708594, false);
            g.fill(154, 69, 211, 73, 0xff07111a);
            if (smelt > 0) g.fill(154, 69, 154 + Math.max(1, 57 * smelt / 100), 73, amber);

        } else {
            g.drawString(font, title, 10, 9, cyan, false);
            g.drawString(font, label("tool"), 33, 28, cyan, false);
            g.drawString(font, label("tier" + menu.value(4)).copy().append(" · " + menu.value(5) / 10.0), 33, 39, pale, false);
            g.drawString(font, label("book"), 138, 28, cyan, false);
            g.drawString(font, label("effect"), 138, 39, pale, false);
            g.drawCenteredString(font, menu.value(0) == 0 ? label("materials") : label("limit", 64, menu.value(3)), 110, 80, pale);
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
        if (menu.light && !menu.settingsPage && (hoveredSlot == null || !hoveredSlot.hasItem())) {
            Component[] hints = {r("tool_hint", label("tier" + menu.value(4))), label("effect"), label("supply_hint"), r("build_hint")};
            for (int i = 0; i < 4; i++) if (isHovering(10 + i * 52, 25, 50, 26, mx, my))
                g.renderTooltip(font, font.split(hints[i], 190), mx, my);
            if (isHovering(10, 55, 136, 22, mx, my)) {
                int heat = (menu.value(12) & 65535) | (menu.value(13) << 16);
                g.renderTooltip(font, r("heat", heat, menu.energy() / 1600), mx, my);
            }
        }
    }
}
