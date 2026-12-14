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
    private String label = "";

    void caption(String text) {
        label = text;
        setWidth(50);
    }

    HangarIcon(int x, int y, String item, Component name, OnPress action, boolean showTip) {
        super(x, y, 22, 20, name, action, DEFAULT_NARRATION);
        icon = item.equals("transfer_to_pack") ? ItemStack.EMPTY : CatalogueContent.stack(item, 1);
        if (showTip) setTooltip(Tooltip.create(name));
    }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY();
        boolean focus = isHoveredOrFocused();
        g.fill(x, y, x + width, y + height, focus ? 0xff27414b : 0xff15262f);
        g.fill(x, y + height - 1, x + width, y + height, focus ? 0xffffbb66 : active ? 0xff6cc9c3 : 0xff415863);
        if (!icon.isEmpty()) g.renderItem(icon, x + 3, y + 1);
        else {
            int aqua = 0xff9cf4df;
            g.fill(x+4,y+9,x+18,y+17,0xff547b88);
            g.fill(x+6,y+9,x+16,y+14,0xff203d48);
            g.fill(x+10,y+2,x+12,y+10,aqua);
            g.fill(x+7,y+7,x+15,y+9,aqua);
            g.fill(x+9,y+9,x+13,y+11,aqua);
            g.fill(x+10,y+11,x+12,y+12,aqua);
        }
        if (!active && !focus) g.fill(x, y, x + width, y + height - 1, 0x5511222b);
        if (!label.isEmpty()) g.drawString(net.minecraft.client.Minecraft.getInstance().font, label, x + 23, y + 6, 0xffedf5ef, false);
    }
}
