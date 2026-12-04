package cn.starfall.blueprint.client;

import cn.starfall.blueprint.CatalogueContent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Small terminal control; the accessible name remains readable to the narrator. */
final class HangarIcon extends Button {
    private final ItemStack icon;

    HangarIcon(int x, int y, String item, Component name, OnPress action, boolean showTip) {
        super(x, y, 22, 20, name, action, DEFAULT_NARRATION);
        icon = CatalogueContent.stack(item, 1);
        if (showTip) setTooltip(Tooltip.create(name));
    }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY();
        boolean focus = isHoveredOrFocused();
        g.fill(x, y, x + width, y + height, focus ? 0xff27414b : 0xff15262f);
        g.fill(x, y + height - 1, x + width, y + height, focus ? 0xffffbb66 : active ? 0xff6cc9c3 : 0xff415863);
        g.renderItem(icon, x + 3, y + 1);
        if (!active && !focus) g.fill(x, y, x + width, y + height - 1, 0x5511222b);
    }
}
