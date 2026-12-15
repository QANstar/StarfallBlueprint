package cn.starfall.blueprint.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import static cn.starfall.blueprint.client.BestHangarTerminal.*;

/** Keep vanilla sound, narration and keyboard navigation, with custom artwork. */
final class HangarIcon extends Button {
    private final HangarGlyph glyph;
    boolean selected;
    int accent = CYAN;

    HangarIcon(int x, int y, int w, HangarGlyph glyph, Component label, OnPress action) {
        super(x, y, w, 20, label, action, DEFAULT_NARRATION);
        this.glyph = glyph;
    }

    HangarIcon hint(Component hint) {
        setTooltip(Tooltip.create(hint));
        return this;
    }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY();
        tile(g,x,y,width,height,selected,isHoveredOrFocused(),active,accent);
        boolean compact = width < 32;
        int margin=width<46?2:4;
        glyph.draw(g,x+(compact ? (width-16)/2 : margin),y+(height-16)/2,!active);
        if (!compact) BestMechClient.drawFit(g,getMessage(),x+15+margin*2,y+(height-8)/2,width-15-margin*3,
                !active ? MUTED : selected ? accent : WHITE);
    }
}
