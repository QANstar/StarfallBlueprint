package cn.starfall.blueprint.client;

import cn.starfall.blueprint.AlloyFurnaceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import static cn.starfall.blueprint.client.StarfallUi.*;

public final class AlloyFurnaceScreen extends AbstractContainerScreen<AlloyFurnaceMenu> {
    public AlloyFurnaceScreen(AlloyFurnaceMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 202;
        inventoryLabelY = 108;
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        frame(g, font, x, y, imageWidth, imageHeight, "ALLOY", AMBER);
        card(g, x + 8, y + 24, 160, 76);
        divider(g, x + 7, y + 104, 162);
        for (var slot : menu.slots) {
            int tint = slot.index == 3 ? 0xff2f6d55 : slot.index == 2 ? 0xff7a5528 : 0;
            well(g, x + slot.x, y + slot.y, tint);
        }
        g.drawString(font, Component.translatable("gui.starfall_blueprint.alloy.material"), x + 36, y + 25, MUTED, false);
        g.drawString(font, Component.translatable("gui.starfall_blueprint.fuel"), x + 48, y + 90, MUTED, false);

        g.drawString(font, (menu.data.get(4) * 200) + " XH", x + 84, y + 90, 0xff85ded2, false);
        boolean burning = menu.data.get(3) == 1;
        g.fill(x + 52, y + 56, x + 64, y + 66, EDGE_SOFT);
        g.fill(x + 53, y + 57, x + 63, y + 65, SLOT_DARK);
        if (burning) {
            g.fill(x + 54, y + 58, x + 62, y + 64, ORANGE);
            g.fill(x + 56, y + 59, x + 60, y + 63, 0xffffe38a);
        }

        double ratio = (double) menu.data.get(0) / Math.max(1, menu.data.get(1));
        bar(g, x + 85, y + 51, 30, 6, ratio, AMBER);
        g.drawString(font, Component.translatable("gui.starfall_blueprint.alloy.state." + menu.data.get(3)),
                x + 84, y + 78, burning ? AMBER : MUTED, false);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        drawFit(g, font, title.getString(), 9, 6, 118, TEXT);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, MUTED, false);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
    }
}
