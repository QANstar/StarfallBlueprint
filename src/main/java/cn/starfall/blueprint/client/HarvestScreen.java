package cn.starfall.blueprint.client;

import cn.starfall.blueprint.HarvestMenu;
import cn.starfall.blueprint.IndustrialMech;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class HarvestScreen extends AbstractContainerScreen<HarvestMenu> {
    private Button widthButton, lengthButton, chain, smeltButton, lampButton, packButton;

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
            packButton = button(160, 4, 58, HangarGlyph.PACK, () -> send(7));
            widthButton = button(10, 82, 50, HangarGlyph.MINING, () -> send(0));
            chain = button(63, 82, 50, HangarGlyph.CHAIN, () -> send(3));
            smeltButton = button(116, 82, 50, HangarGlyph.CORE, () -> send(5));
            lampButton = button(169, 82, 47, HangarGlyph.SCAN, () -> send(6));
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
            // Top bay cards: Tool, Enchant Book, Fuel/Power
            g.fill(x + 10, y + 25, x + 78, y + 51, 0xff162938);
            g.fill(x + 82, y + 25, x + 150, y + 51, 0xff162938);
            g.fill(x + 154, y + 25, x + 216, y + 51, 0xff162938);
            // Energy & Auto-Smelt telemetry strip
            g.fill(x + 10, y + 55, x + 216, y + 77, 0xff112230);
            g.fill(x + 10, y + 55, x + 12, y + 77, 0xff58ebd8);
            // Cargo divider
            g.fill(x + 10, y + 108, x + 216, y + 109, 0xff284357);
            for (var slot : menu.slots) {
                g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xff273f52);
                g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xff09131d);
            }
            boolean manager = menu.value(6) != 0;
            widthButton.active = chain.active = smeltButton.active = lampButton.active = packButton.active = manager;
            packButton.setMessage(Component.literal("收纳"));
            widthButton.setMessage(Component.literal(menu.value(1) + "×" + menu.value(1)));
            chain.setMessage(Component.literal(menu.value(0) == 2 ? "连锁开" : "连锁关"));
            smeltButton.setMessage(Component.literal(menu.value(7) != 0 ? "自熔开" : "自熔关"));
            lampButton.setMessage(Component.literal(menu.value(8) != 0 ? "灯开" : "灯关"));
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
            g.drawString(font, title, 10, 7, cyan, false);
            g.drawString(font, "工具", 35, 29, cyan, false);
            g.drawString(font, label("tier" + menu.value(4)), 35, 40, pale, false);
            g.drawString(font, "附魔", 107, 29, cyan, false);
            g.drawString(font, "时运/精准", 107, 40, pale, false);
            g.drawString(font, "供能", 179, 29, amber, false);
            g.drawString(font, "燃料/电", 179, 40, pale, false);

            int energy = menu.energy();
            int pct = energy * 100 / IndustrialMech.CAPACITY;
            String charge = (energy / 1000) + "/" + (IndustrialMech.CAPACITY / 1000) + "kXH (" + pct + "%)";
            g.drawString(font, "能源", 16, 58, cyan, false);
            g.drawString(font, charge, 146 - font.width(charge), 58, pct < 15 ? 0xffff8654 : pale, false);
            g.fill(16, 69, 146, 73, 0xff07111a);
            if (energy > 0) g.fill(16, 69, 16 + Math.max(1, 130 * energy / IndustrialMech.CAPACITY), 73, pct < 15 ? 0xffff8654 : cyan);

            int smelt = menu.value(5);
            g.drawString(font, menu.value(7) != 0 ? "自熔" : "自熔关", 154, 58, menu.value(7) != 0 ? amber : 0xff708594, false);
            g.fill(154, 69, 211, 73, 0xff07111a);
            if (smelt > 0) g.fill(154, 69, 154 + Math.max(1, 57 * smelt / 100), 73, amber);

            g.drawString(font, "货", 11, 126, cyan, false);
            g.drawString(font, "舱", 11, 140, cyan, false);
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
        if (menu.light && hoveredSlot == null) {
            if (isHovering(10, 25, 68, 26, mx, my))
                g.renderTooltip(font, font.split(Component.literal("可放入相位采集器/挖掘臂，或铁/钻/下界合金镐（自动继承等级与效率/时运/精准附魔；装入相位采集器切换远程发射器模型并大幅提速）"), 195), mx, my);
            else if (isHovering(154, 25, 62, 26, mx, my))
                g.renderTooltip(font, font.split(label("supply_hint"), 190), mx, my);
        }
    }
}
