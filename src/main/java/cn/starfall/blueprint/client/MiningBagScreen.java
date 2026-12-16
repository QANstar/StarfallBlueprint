package cn.starfall.blueprint.client;

import cn.starfall.blueprint.MiningBagMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import static cn.starfall.blueprint.client.StarfallUi.*;

public final class MiningBagScreen extends AbstractContainerScreen<MiningBagMenu> {
    private StarfallButton autoButton;

    public MiningBagScreen(MiningBagMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 194;
        inventoryLabelY = 101;
    }

    @Override protected void init() {
        super.init();
        autoButton = addRenderableWidget(new StarfallButton(leftPos + 8, topPos + 26, 48, 20, Component.literal("自动"),
                b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
                .accent(TEAL).hint(Component.literal("切换自动收纳过滤槽中的物品")));
        syncAutoButton();
    }

    private void syncAutoButton() {
        if (autoButton == null) return;
        boolean on = menu.autoCollect();
        autoButton.selected = on;
        autoButton.setMessage(Component.literal(on ? "自动:开" : "自动:关"));
    }

    @Override protected void containerTick() {
        super.containerTick();
        syncAutoButton();
    }

    @Override protected void renderBg(GuiGraphics g, float p, int mx, int my) {
        int x = leftPos, y = topPos;
        frame(g, font, x, y, imageWidth, imageHeight, "BAG", TEAL);
        divider(g, x + 7, y + 102, 162);
        for (var s : menu.slots) {
            well(g, x + s.x, y + s.y, s.index >= 45 ? 0xff2d6d68 : 0);
        }
        g.drawString(font, Component.literal("过滤"), x + 32, y + 88, MUTED, false);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        drawFit(g, font, title.getString(), 9, 6, 120, TEXT);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, MUTED, false);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        syncAutoButton();
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
        if (menu.getCarried().isEmpty() && hoveredSlot != null && hoveredSlot.index >= 45 && !hoveredSlot.hasItem()) {
            g.renderTooltip(font, Component.literal("过滤槽：持物点击设置，空手点击清除"), mx, my);
        }
    }
}
