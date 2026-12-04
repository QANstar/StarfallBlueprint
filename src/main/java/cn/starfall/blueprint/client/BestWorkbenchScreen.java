package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestEngineering;
import cn.starfall.blueprint.BestMechAssembly;
import cn.starfall.blueprint.BestWorkbenchMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Vanilla widgets and solid fills, organized into 4 readable hangar tabs while preserving page indices 0..9. */
public final class BestWorkbenchScreen extends AbstractContainerScreen<BestWorkbenchMenu> {
    private int page;
    private int selectedMechAction = 18;
    private int selectedArmAction = 21;
    private final List<ActionButton> actionButtons = new ArrayList<>();
    private record ActionButton(int action, Button button) {}

    public BestWorkbenchScreen(BestWorkbenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 300;
        imageHeight = 248;
        titleLabelX = 10;
        titleLabelY = 7;
        inventoryLabelX = 70;
        inventoryLabelY = 155;
    }

    /** Fixture/accessibility entry point: 0..2 light engineering, 3 chassis & fusion, 4..6 parts, 7..9 upgrades. */
    public void selectPage(int page) {
        if (page < 0 || page > 9) throw new IllegalArgumentException("page must be 0..9");
        this.page = page;
        if (page >= 7) selectedMechAction = page == 7 ? 40 : page == 8 ? 100 : 120;
        else if (page == 3) selectedMechAction = 18;
        if (minecraft != null) rebuildWidgets();
    }
    public int page() { return page; }
    /** Select the material table independently of execution, including disabled learned actions. */
    public void selectMechAction(int action) {
        if (!BestMechAssembly.handles(action) && (action < 17 || (action > 20 && action != 23 && action != 26))) throw new IllegalArgumentException("mech action must be 17..20, 23 or 26");
        selectedMechAction = action;
    }
    public int selectedMechAction() { return selectedMechAction; }
    public void selectArmAction(int action) {
        if ((action < 21 || action > 22) && action != 27 && action != 28 && action != 24 && action != 25) {
            throw new IllegalArgumentException("arm/part action must be 21..22, 24..25, 27 or 28");
        }
        selectedArmAction = action;
    }
    private int materialAction() { return page == 6 ? 25 : page == 5 ? 24 : page == 4 ? selectedArmAction : selectedMechAction; }
    private void selectMaterialAction(int action) {
        if (action == 24 || action == 25) { selectedArmAction = action; return; }
        if (BestMechAssembly.handles(action)) { selectedMechAction = action; return; }
        if (action == 21 || action == 22 || action == 27 || action == 28) selectArmAction(action);
        else selectMechAction(action);
    }
    private static Component text(String key, Object... args) {
        return Component.translatable("ui.starfall_blueprint.best_" + key, args);
    }

    @Override protected void init() {
        super.init();
        actionButtons.clear();
        String[] groupLabels = {"轻型工务", "机体与融合", "配装部件", "成长组件"};
        int[] groupDefaults = {0, 3, 4, 7};
        int activeGroup = page <= 2 ? 0 : page == 3 ? 1 : page <= 6 ? 2 : 3;
        String[] groupItems = {"best_frame", "best_mech", "best_mech_drill_arm", "best_zhenyuan_module"};
        for (int g = 0; g < groupLabels.length; g++) {
            int target = groupDefaults[g];
            var tab = addRenderableWidget(new HangarIcon(leftPos + 8 + 26 * g, topPos + 22,
                    groupItems[g], Component.literal(groupLabels[g]), b -> selectPage(target), true));
            tab.active = g != activeGroup;
        }
        addRenderableWidget(new HangarIcon(leftPos + 268, topPos + 22, "best_diagnostic_tool",
                ProgressionInventoryTab.text("open"), b -> ProgressionInventoryTab.open(), true));
        int gridTop = topPos + 52;
        if (activeGroup == 3) {
            String[] modes = {"制造组件", "主手安装", "主手拆卸"};
            String[] icons = {"best_cutter", "best_service_kit", "best_diagnostic_tool"};
            for (int i = 0; i < modes.length; i++) {
                int target = i + 7;
                var mode = addRenderableWidget(new HangarIcon(leftPos + 148 + i * 26, topPos + 22,
                        icons[i], Component.literal(modes[i]), b -> selectPage(target), true));
                mode.active = page != target;
            }
        }
        int[] actions = switch (activeGroup) {
            case 0 -> new int[]{2, 3, 6, 4, 7, 9, 10, 11, 12, 14, 15, 16};
            case 1 -> new int[]{18, 54, 55, 52, 53, 29, 19, 20, 23};
            case 2 -> new int[]{21, 22, 27, 28, 24, 25};
            default -> switch (page) {
                case 8 -> new int[]{100, 101, 102, 103, 104, 105, 106, 107, 108};
                case 9 -> new int[]{120, 121, 122, 123, 124, 125, 126, 127, 128};
                default -> new int[]{40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51};
            };
        };
        int columns = (actions.length + 1) / 2;
        for (int i = 0; i < actions.length; i++) {
            int action = actions[i];
            Button button = addRenderableWidget(new HangarIcon(leftPos + 100 + i % columns * 31, gridTop + i / columns * 23, iconFor(action), BestMechAssembly.handles(action) ? BestMechAssembly.label(action) : text("action_" + action), clicked -> {
                if (action >= 17 && action != 29) selectMaterialAction(action);
                if (minecraft != null && minecraft.gameMode != null && (action == 29 || menu.preview(action).executable()))
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
            }, false));
            actionButtons.add(new ActionButton(action, button));
        }
        updateActions();
    }

    private static String iconFor(int action) {
        if (BestMechAssembly.handles(action)) {
            int index = action >= 120 ? action - 120 : action >= 100 ? action - 100 : action - 40;
            return BestMechAssembly.RECIPES.get(index).output();
        }
        return switch (action) {
            case 2 -> "best_frame";
            case 3 -> "best_cutter";
            case 4, 6, 29 -> "best_service_kit";
            case 7, 19 -> "best_mech_radiator";
            case 9 -> "best_stride_module";
            case 10 -> "steel_fix";
            case 11, 25 -> "best_mech_cruise_wheels";
            case 12, 14 -> "best_diagnostic_tool";
            case 15 -> "sheath";
            case 16 -> "conductor";
            case 18 -> "best_mech";
            case 20 -> "best_mech_drive";
            case 21 -> "best_mech_drill_arm";
            case 22 -> "best_mech_excavator_arm";
            case 23 -> "best_mech_reinforced_body";
            case 24 -> "best_mech_generator_core";
            case 27 -> "best_mech_heavy_drill_arm";
            case 28 -> "best_mech_heavy_excavator_arm";
            default -> throw new IllegalArgumentException("Unknown terminal action " + action);
        };
    }

    private void updateActions() {
        for (ActionButton entry : actionButtons) entry.button().active = entry.action() == 29 || menu.preview(entry.action()).executable();
    }
    private boolean hovered(Button button, int mouseX, int mouseY) {
        return mouseX >= button.getX() && mouseX < button.getX() + button.getWidth()
                && mouseY >= button.getY() && mouseY < button.getY() + button.getHeight();
    }
    private void fitted(GuiGraphics graphics, Component value, int x, int y, int width, int color) {
        float scale = Math.min(1f, (float) width / Math.max(1, font.width(value)));
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, value, 0, 0, color, false);
        graphics.pose().popPose();
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        int activeGroup = page <= 2 ? 1 : page == 3 ? 2 : page <= 6 ? 3 : 4;
        BestHangarTerminal.frame(graphics, font, x, y, imageWidth, imageHeight, "装配台");
        graphics.fill(x + 5, y + 100, x + imageWidth - 5, y + 153, BestHangarTerminal.PANEL);
        for (var slot : menu.slots) {
            int sx = x + slot.x, sy = y + slot.y;
            BestHangarTerminal.well(graphics, sx, sy);
        }
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        fitted(graphics, title, titleLabelX, titleLabelY, 280, 0xffedf4eb);
        String section = page < 3 ? "轻型工务" : page == 3 ? "机体与融合" : page < 7 ? "配装部件" : page == 7 ? "成长组件 / 制造" : page == 8 ? "成长组件 / 安装" : "成长组件 / 拆卸";
        graphics.drawString(font, section, 10, 57, BestHangarTerminal.CYAN, false);
        graphics.drawString(font, "悬停查看配方", 10, 76, 0xffa7bdc5, false);
        graphics.fill(89, 52, 90, 95, BestHangarTerminal.EDGE);
        if (page >= 3) {
            BestEngineering.Preview preview = menu.preview(materialAction());
            fitted(graphics, text("materials_for", BestMechAssembly.handles(materialAction()) ? BestMechAssembly.label(materialAction()) : text("material_action_" + materialAction()), preview.reason()), 10, 103, 280, preview.executable() ? 0xffadf2c5 : 0xffffb377);
            List<BestEngineering.MaterialRequirement> materials = preview.materials();
            for (int i = 0; i < materials.size(); i++) {
                var material = materials.get(i);
                int x = 10 + i % 6 * 47, y = 116 + i / 6 * 18;
                graphics.renderItem(material.item(), x, y);
                fitted(graphics, text("material_count", material.available(), material.required()), x + 17, y + 4, 29,
                        material.available() >= material.required() ? 0xffadf2c5 : 0xffff998b);
            }
        }
        if (page < 3) fitted(graphics, text("hint_" + page), 10, 106, 280, 0xffbed4d9);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xff85e0d1, false);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateActions();
        for (ActionButton entry : actionButtons) {
            if (page >= 3 && entry.action() != 29 && hovered(entry.button(), mouseX, mouseY)) selectMaterialAction(entry.action());
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        for (ActionButton entry : actionButtons) {
            if (hovered(entry.button(), mouseX, mouseY)) {
                if (entry.action() == 29) {
                    graphics.renderTooltip(font, font.split(text("service_detail"), Math.min(280, width - 20)), mouseX, mouseY);
                    return;
                }
                var preview = menu.preview(entry.action());
                Component tooltip = (BestMechAssembly.handles(entry.action()) ? BestMechAssembly.label(entry.action()) : text("action_" + entry.action())).copy().append("\n").append(preview.reason());
                if (entry.action() == 26) tooltip = tooltip.copy().append("\n").append(BestEngineering.actionCostComponent(26));
                if (entry.action() == 55) tooltip = tooltip.copy().append("\n涓流与激湍各一台：须隔离、存活、货舱清空；两机与所列材料全部消耗，已装组件及配装返还。能源与损伤保留，返还空间不足则整笔不变。");
                for (var material : preview.materials())
                    tooltip = tooltip.copy().append("\n").append(text("cost_entry", material.item().getHoverName(), material.available(), material.required()));
                if (preview.materials().isEmpty()) tooltip = tooltip.copy().append("\n").append(text("no_materials"));
                if (entry.action() == 4 || entry.action() == 7 || entry.action() == 10 || entry.action() == 11 || entry.action() == 12)
                    tooltip = tooltip.copy().append("\n").append(text("detail_" + entry.action()));
                graphics.renderTooltip(font, font.split(tooltip, Math.min(280, width - 20)), mouseX, mouseY);
                return;
            }
        }
        if (page >= 3) {
            List<BestEngineering.MaterialRequirement> materials = menu.preview(materialAction()).materials();
            for (int i = 0; i < materials.size(); i++) {
                int x = leftPos + 10 + i % 6 * 47, y = topPos + 116 + i / 6 * 18;
                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    graphics.renderTooltip(font, materials.get(i).item(), mouseX, mouseY);
                    return;
                }
            }
        }
    }
}
