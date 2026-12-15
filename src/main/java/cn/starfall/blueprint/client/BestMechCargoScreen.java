package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechCargoMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Standard vanilla inventory interactions over a live mech cargo container. */
public final class BestMechCargoScreen extends AbstractContainerScreen<BestMechCargoMenu> {
    public BestMechCargoScreen(BestMechCargoMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176; imageHeight = menu.inventoryTop() + 81;
        titleLabelX = 8; titleLabelY = 7;
        inventoryLabelX = 8; inventoryLabelY = menu.inventoryTop() - 12;
    }
    @Override protected void init() {
        super.init();
        Component transfer = Component.translatableWithFallback("ui.starfall_blueprint.mech_cargo_transfer", "To Inventory");
        addRenderableWidget(new HangarIcon(leftPos+145, topPos+menu.inventoryTop()-24, 24, HangarGlyph.UNLOAD, transfer, button -> {
            if(minecraft != null && minecraft.gameMode != null && menu.getCarried().isEmpty())
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, BestMechCargoMenu.TRANSFER_TO_INVENTORY);
        }).hint(transfer));
    }
    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        BestHangarTerminal.frame(graphics, font, x, y, imageWidth, imageHeight, "BAY / " + menu.cargoSlots());
        for(var slot : menu.slots) {
            int sx = x + slot.x, sy = y + slot.y;
            BestHangarTerminal.well(graphics,sx,sy);
        }
    }
    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        BestMechClient.drawFit(graphics, title, titleLabelX, titleLabelY, 98, BestHangarTerminal.WHITE);
        Component hint = Component.translatable("ui.starfall_blueprint.mech_cargo_hint");
        BestMechClient.drawFit(graphics,hint,8,menu.inventoryTop()-24,132,BestHangarTerminal.MUTED);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xff85e0d1, false);
    }
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
