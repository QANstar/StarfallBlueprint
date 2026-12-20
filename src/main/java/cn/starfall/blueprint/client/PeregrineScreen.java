package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import static cn.starfall.blueprint.client.StarfallUi.*;

public final class PeregrineScreen extends AbstractContainerScreen<PeregrineMenu> {
    private final StarfallButton[] weaponButtons = new StarfallButton[3];

    public PeregrineScreen(PeregrineMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 230;
        imageHeight = 240;
        inventoryLabelY = 144;
    }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < 3; i++) {
            final int action = i;
            weaponButtons[i] = addRenderableWidget(
                    new StarfallButton(leftPos + 12 + i * 70, topPos + 120, 66, 18, Haijia.text("aircraft.select." + i),
                            b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action))
                            .accent(ORANGE));
        }
        addRenderableWidget(
                new StarfallButton(leftPos + 166, topPos + 3, 56, 15, Haijia.text("aircraft.pack"),
                        b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 3))
                        .accent(SKY).hint(Haijia.text("aircraft.pack_hint")));
        syncWeapons();
    }

    private void syncWeapons() {
        int current = menu.data.get(3);
        for (int i = 0; i < 3; i++) {
            if (weaponButtons[i] != null) weaponButtons[i].selected = (current == i);
        }
    }

    @Override protected void containerTick() {
        super.containerTick();
        syncWeapons();
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        frame(g, font, x, y, imageWidth, imageHeight, "", SKY);
        card(g, x + 10, y + 25, 210, 46);
        g.drawString(font, Haijia.text("aircraft.hull", menu.data.get(2)), x + 16, y + 30, TEXT, false);
        bar(g, x + 108, y + 31, 106, 6, Math.clamp(menu.data.get(2), 0, 160) / 160.0, GREEN);
        drawFit(g, font, Haijia.text("aircraft.energy", menu.energy()).getString(), x + 16, y + 44, 140, SKY);
        drawFit(g, font, Haijia.text("aircraft.motion", menu.data.get(4) / 10f, menu.data.get(5)).getString(), x + 16, y + 57, 140, MUTED);
        drawFit(g, font, Haijia.text("aircraft.cell").getString(), x + 158, y + 50, 32, TEXT);
        well(g, x + 194, y + 46, 0xff2b5c73);

        for (int i = 0; i < 2; i++) {
            int cardX = x + 20 + i * 108;
            card(g, cardX, y + 76, 82, 38);
            g.drawString(font, Haijia.text("aircraft.slot", i + 1), cardX + 6, y + 80, TEXT, false);
            well(g, x + 42 + i * 108, y + 92, 0xff2b5c73);
            g.drawString(font, menu.slots.get(i).getItem().getCount() + "/64", cardX + 44, y + 96, SKY, false);
        }
        divider(g, x + 10, y + 141, 210);
        for (int i = 2; i < PeregrineMenu.BATTERY_SLOT; i++) {
            var slot = menu.slots.get(i);
            well(g, x + slot.x, y + slot.y);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        drawFit(g, font, title.getString(), 10, 6, 150, TEXT);
        g.drawString(font, playerInventoryTitle, 34, inventoryLabelY, MUTED, false);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        syncWeapons();
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
        if (isHovering(157, 44, 55, 20, mx, my) && !menu.getSlot(PeregrineMenu.BATTERY_SLOT).hasItem())
            g.renderTooltip(font, Haijia.text("aircraft.cell_hint"), mx, my);
        if (isHovering(20, 76, 190, 38, mx, my) && hoveredSlot == null)
            g.renderTooltip(font, Haijia.text("aircraft.ammo_hint"), mx, my);
    }
}
