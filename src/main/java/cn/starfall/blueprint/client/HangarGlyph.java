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
    RAILGUN, REPAIR_BEAM, SHIELD, SETTINGS,
    ATTACK_DRONE, DEFENSE_DRONE, MAINTENANCE_DRONE, HEALING_DRONE, WIDTH, LENGTH, CHAIN, ACCESS;

    private static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath(StarfallBlueprint.ID, "textures/gui/best_glyphs.png");
    private static final HangarGlyph[] ALL = values();
    static HangarGlyph pilot(int id) {
        if (id == 18) return RAILGUN;
        if (id == 19) return REPAIR_BEAM;
        if (id == 20) return SHIELD;
        if (id == 21) return EMPTY;
        return ALL[id];
    }
    static HangarGlyph upgrade(int index) { return ALL[EXTENSION.ordinal()+index]; }

    void draw(GuiGraphics g, int x, int y, boolean muted) {
        // 32 px sprites occupy a single vanilla slot, including at GUI scale 1.
        int rows = (ALL.length + 15) / 16;
        int row = ordinal() / 16 + (muted ? rows : 0);
        g.blit(SHEET, x, y, 16, 16, ordinal() % 16 * 32, row * 32, 32, 32, 512, rows * 64);
    }
}
