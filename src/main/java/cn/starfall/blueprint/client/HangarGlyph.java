package cn.starfall.blueprint.client;

import cn.starfall.blueprint.StarfallBlueprint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Rows in tools/draw_best_icons.py. Pilot IDs and upgrade indices map directly into the sheet. */
enum HangarGlyph {
    HAND, TOOLS, WEAPONS, LIFT, MINING, FLIGHT, TERMINAL, GUIDE, GAUGE,
    DRILL, SCOOP, HEAVY_DRILL, HEAVY_SCOOP, BLADE, BURST, SCOPE, BEAM, BLAST,
    EMPTY, SERVICE, PACK, UNLOAD, BAR, BACK, NEXT, APPLY, RESET, CLEAR, INSTALL, REMOVE, UPGRADE, CHIP,
    ENGINEER, COMBAT, UNIVERSAL, BODY, CORE, LEGS, DRONE, RADIO, COOL, DRIVE, SCAN, OFF, ON, FRAME, BUS, COMBAT_BUS,
    EXTENSION, MOBILITY, ENDURANCE, CONTROL, ARMOR, SUSTAIN, ABYSS, SKY, RIVER, TARGET, PLATE, RADIATOR,
    RAILGUN, REPAIR_BEAM;

    private static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath(StarfallBlueprint.ID, "textures/gui/best_glyphs.png");
    private static final HangarGlyph[] ALL = values();
    static HangarGlyph pilot(int id) {
        if (id == 18) return RAILGUN;
        if (id == 19) return REPAIR_BEAM;
        if (id == 20) return ARMOR;
        if (id == 21) return EMPTY;
        return ALL[id];
    }
    static HangarGlyph upgrade(int index) { return ALL[EXTENSION.ordinal()+index]; }

    void draw(GuiGraphics g, int x, int y, boolean muted) {
        g.blit(SHEET, x, y, ordinal()%16*16, ordinal()/16*16 + (muted ? 64 : 0), 16, 16, 256, 128);
    }
}
