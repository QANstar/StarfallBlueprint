package cn.starfall.blueprint.client;

import cn.starfall.blueprint.IndustryMenu;
import cn.starfall.blueprint.IndustryBlockEntity;
import cn.starfall.blueprint.AutomaticCrafting;
import cn.starfall.blueprint.MachineUpgrades;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import static cn.starfall.blueprint.client.StarfallUi.*;

/** Decluttered industrial machine console: visual zone grouping, compact gauges and on-hover help. */
public final class IndustryScreen extends AbstractContainerScreen<IndustryMenu> {
    private static final Set<String> FLUID_MACHINES = Set.of(
            "phase_extractor", "prep", "refiner", "bio_processor", "bio_reactor", "industrial_pump", "pump", "dew", "g05", "plant_cultivator");
    private final List<Button> craftingButtons = new ArrayList<>();
    private Button previousUpgradePage, nextUpgradePage;
    private int previewIndex = Integer.MIN_VALUE, previewChoiceCount;
    private Level previewLevel;
    private RecipeHolder<?> previewRecipe;
    private ItemStack previewResult = ItemStack.EMPTY;
    private List<Ingredient> previewCells = List.of();
    private String previewPosition = "";

    public IndustryScreen(IndustryMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 256;
        inventoryLabelY = 163;
    }

    @Override protected void init() {
        super.init();
        craftingButtons.clear();
        addCraftingButton("‹", 0, 8, 22, "上一个配方");
        addCraftingButton("›", 1, 150, 22, "下一个配方");
        addCraftingButton("‹", 16, 132, 116, "上一页原料库存");
        addCraftingButton("›", 17, 150, 116, "下一页原料库存");
        previousUpgradePage = addUpgradePageButton("‹", 18, -64, "上一页升级模块");
        nextUpgradePage = addUpgradePageButton("›", 19, -24, "下一页升级模块");
        updateButtons();
    }

    private void addCraftingButton(String label, int id, int x, int y, String tip) {
        craftingButtons.add(addRenderableWidget(
                new StarfallButton(leftPos + x, topPos + y, 18, 16, Component.literal(label),
                        b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
                        .accent(TEAL).hint(Component.literal(tip))));
    }

    private Button addUpgradePageButton(String label, int id, int x, String tip) {
        return addRenderableWidget(
                new StarfallButton(leftPos + x, topPos + 122, 12, 14, Component.literal(label),
                        b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
                        .accent(TEAL).hint(Component.literal(tip)));
    }

    private void updateButtons() {
        boolean crafting = menu.kind().equals("autocrafter"),
                stonecutting = menu.kind().equals("auto_stonecutter"),
                sample = !menu.container.getItem(IndustryBlockEntity.CRAFTING_SAMPLE).isEmpty();
        int stonecuttingChoices = stonecutting ? menu.stonecuttingChoices(minecraft.level).size() : 0;
        int sidebar = MachineUpgrades.supports(menu.kind()) ? 68 : 0;
        leftPos = Math.max(4 + sidebar, (width - (crafting ? 324 : 176) - sidebar) / 2 + sidebar);
        refreshPreview();
        for (int i = 0; i < craftingButtons.size(); i++) {
            craftingButtons.get(i).setX(leftPos + (i == 0 ? 8 : i == 1 ? (crafting || stonecutting ? 28 : 150) : i == 2 ? 132 : 150));
            craftingButtons.get(i).active = i >= 2 || !crafting && !stonecutting || (crafting ? previewChoiceCount : stonecuttingChoices) > 1 && menu.data.get(2) == 0;
        }
        for (int i = 0; i < craftingButtons.size(); i++)
            craftingButtons.get(i).visible = i < 2 ? menu.canSelectRecipe() && (!crafting || sample) : crafting;
        craftingButtons.get(1).setX(leftPos + (crafting || stonecutting ? 28 : 150));
        for (int i = 0; i < 2; i++)
            craftingButtons.get(i).setTooltip(Tooltip.create(Component.literal(
                    crafting ? "切换该样品的其他工作台配方" : stonecutting ? "切换该成品的其他切石配方" : "切换加工配方")));
        previousUpgradePage.setX(leftPos - 64);
        nextUpgradePage.setX(leftPos - 24);
        boolean pagedUpgrades = sidebar > 0 && menu.upgradePages() > 1;
        previousUpgradePage.visible = pagedUpgrades;
        nextUpgradePage.visible = pagedUpgrades;
        previousUpgradePage.active = menu.upgradePage() > 0;
        nextUpgradePage.active = menu.upgradePage() + 1 < menu.upgradePages();
    }

    private void refreshPreview() {
        if (!menu.kind().equals("autocrafter") || minecraft.level == null) return;
        int selected = menu.data.get(12);
        if (previewLevel == minecraft.level && previewIndex == selected) return;
        previewLevel = minecraft.level;
        previewIndex = selected;
        var recipes = AutomaticCrafting.recipes(minecraft.level);
        previewRecipe = selected >= 0 && selected < recipes.size() ? recipes.get(selected) : null;
        previewCells = previewRecipe == null ? List.of() : AutomaticCrafting.previewGrid(previewRecipe.value());
        previewResult = previewRecipe == null ? ItemStack.EMPTY : previewRecipe.value().getResultItem(minecraft.level.registryAccess()).copy();
        var choices = AutomaticCrafting.forResult(minecraft.level, previewResult);
        previewChoiceCount = choices.size();
        previewPosition = previewRecipe == null ? "" : (choices.indexOf(previewRecipe) + 1) + " / " + choices.size();
    }

    /** Isolated native-client visual fixture, never used by a player menu. */
    void reviewRecipe(RecipeHolder<?> recipe, ItemStack result, String position, int choices) {
        if (!Boolean.getBoolean("starfall.visualCheck")) throw new IllegalStateException("Visual review not enabled");
        previewRecipe = recipe;
        previewCells = AutomaticCrafting.previewGrid(recipe.value());
        previewResult = result.copy();
        previewPosition = position;
        previewChoiceCount = choices;
    }

    private ItemStack ingredientExample(Ingredient ingredient) {
        var items = ingredient.getItems();
        return items.length == 0 ? ItemStack.EMPTY : items[(int) (System.currentTimeMillis() / 1000 % items.length)];
    }

    private void renderCraftingPreview(GuiGraphics g) {
        if (!menu.kind().equals("autocrafter")) return;
        int x = leftPos + 184, y = topPos;
        subframe(g, font, x, y, 140, 142, "配方预览", TEAL);
        if (!previewPosition.isEmpty()) g.drawString(font, previewPosition, x + 132 - font.width(previewPosition), y + 23, TEAL, false);
        for (int i = 0; i < 9; i++) {
            int cx = x + 10 + i % 3 * 18, cy = y + 40 + i / 3 * 18;
            well(g, cx, cy);
            if (i < previewCells.size()) g.renderItem(ingredientExample(previewCells.get(i)), cx, cy);
        }
        g.drawString(font, "→", x + 72, y + 63, MUTED, false);
        well(g, x + 104, y + 58, 0xff2f6d55);
        if (!previewResult.isEmpty()) {
            g.renderItem(previewResult, x + 104, y + 58);
            g.renderItemDecorations(font, previewResult, x + 104, y + 58);
        }
        String name = previewResult.isEmpty()
                ? (menu.container.getItem(IndustryBlockEntity.CRAFTING_SAMPLE).isEmpty() ? "请放入目标成品" : "无工作台配方")
                : previewResult.getHoverName().getString();
        drawFit(g, font, name, x + 8, y + 108, 124, previewResult.isEmpty() ? MUTED : TEXT);
    }

    private void previewTooltip(GuiGraphics g, int mx, int my) {
        if (!menu.kind().equals("autocrafter")) return;
        int x = leftPos + 184, y = topPos;
        for (int i = 0; i < previewCells.size(); i++) {
            int cx = x + 10 + i % 3 * 18, cy = y + 40 + i / 3 * 18;
            if (mx >= cx && mx < cx + 16 && my >= cy && my < cy + 16) {
                var stack = ingredientExample(previewCells.get(i));
                if (!stack.isEmpty()) g.renderTooltip(font, stack, mx, my);
                return;
            }
        }
        if (mx >= x + 104 && mx < x + 120 && my >= y + 58 && my < y + 74 && !previewResult.isEmpty())
            g.renderTooltip(font, previewResult, mx, my);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (menu.kind().equals("autocrafter") && mx >= leftPos + 184 && mx < leftPos + 324 && my >= topPos && my < topPos + 142) return true;
        return super.mouseClicked(mx, my, button);
    }

    @Override protected boolean hasClickedOutside(double mx, double my, int left, int top, int button) {
        if (MachineUpgrades.supports(menu.kind()) && mx >= left - 68 && mx < left - 8 && my >= top && my < top + 144) return false;
        return super.hasClickedOutside(mx, my, left, top, button);
    }

    private void text(GuiGraphics g, String value, int x, int y, int color) {
        g.drawString(font, value, leftPos + x, topPos + y, color, false);
    }

    private static String compactXh(long value) {
        if (value >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        if (value >= 10_000) return String.format(Locale.ROOT, "%.1fk", value / 1_000.0);
        return Long.toString(value);
    }

    private void renderUpgrades(GuiGraphics g) {
        if (!MachineUpgrades.supports(menu.kind())) return;
        int x = leftPos - 68, y = topPos;
        subframe(g, font, x, y, 60, 144, "升级", TEAL);
        // Clean compact '?' help marker in upgrade sidebar header
        g.drawString(font, "?", x + 50, y + 5, MUTED, false);
        if (menu.upgradePages() > 1) {
            String page = (menu.upgradePage() + 1) + "/" + menu.upgradePages();
            text(g, page, -38 - font.width(page) / 2, 125, TEAL);
        }
    }

    private void drawHelpBadge(GuiGraphics g, int x, int y, int mx, int my) {
        boolean hover = mx >= x && mx < x + 13 && my >= y && my < y + 12;
        g.fill(x, y, x + 13, y + 12, hover ? TEAL : EDGE);
        g.fill(x + 1, y + 1, x + 12, y + 11, hover ? 0xff244354 : PANEL);
        g.drawString(font, "?", x + 4, y + 2, hover ? TEAL : MUTED, false);
    }

    private long total(int i){
        return (menu.data.get(i)&65535L)|((menu.data.get(i+1)&65535L)<<16)|((menu.data.get(i+2)&65535L)<<32);
    }
    private void meter(GuiGraphics g,int y,long amount,long max,int color){
        int width=(int)Math.clamp(amount*144/Math.max(1,max),0L,144L);
        g.fill(leftPos+16,topPos+y,leftPos+160,topPos+y+5,0xff172839);
        g.fill(leftPos+16,topPos+y,leftPos+16+width,topPos+y+5,color|0xff000000);
    }
    private void dashboard(GuiGraphics g){
        var d=menu.data;
        card(g,leftPos+8,topPos+23,160,128);
        if(!menu.kind().equals("grid_monitor")){
            int amount=d.get(9),cap=Math.max(1,menu.fluidCapacity());
            var fluid=net.minecraft.core.registries.BuiltInRegistries.FLUID.byId(d.get(10));
            drawFit(g,font,amount==0||fluid==null?"空罐":new net.neoforged.neoforge.fluids.FluidStack(fluid,amount).getHoverName().getString(),leftPos+16,topPos+34,144,SKY);
            text(g,"液位  "+(100L*amount/cap)+"%",16,57,TEAL);
            meter(g,73,amount,cap,SKY);
            text(g,amount+" / "+cap+" mB",16,87,TEXT);
            text(g,d.get(4)==8?"红石锁定":"单一流体 · 可双向输送",16,121,MUTED);
            return;
        }
        int limit=d.get(2),sent=d.get(11);
        if(limit==0){text(g,"未检测到运行中的电网",16,53,AMBER);text(g,"将背面贴紧输电线路",16,78,MUTED);return;}
        int color=sent>=limit?AMBER:TEAL;
        drawFit(g,font,(d.get(1)==1?"混线降档":"在线")+" · "+d.get(0)+" 台 · 负载 "+sent*100/limit+"%",leftPos+16,topPos+31,144,d.get(1)==1?AMBER:color);
        meter(g,45,sent,limit,color);
        text(g,sent+" / "+limit+" XH/t",16,55,TEXT);
        text(g,"电源送出   "+d.get(9)+" XH/t",16,72,SKY);
        text(g,"负载接收   "+d.get(10)+" XH/t",16,86,SKY);
        long stored=total(12),cap=total(5);
        text(g,cap==0?"未接储能":"储能 "+stored*100/cap+"%  ·  "+(d.get(9)-d.get(10))+" XH/t",16,104,TEAL);
        meter(g,118,stored,cap,TEAL);
        drawFit(g,font,stored+" / "+cap+" XH",leftPos+16,topPos+130,144,TEXT);
    }
    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        String kind = menu.kind();
        boolean crafting = kind.equals("autocrafter"),
                plant = kind.equals("plant_cultivator"),
                filter = menu.hasItemFilter(),
                supply = kind.equals("supply_crate"),
                batteryActive = menu.slots.get(IndustryMenu.BATTERY_MENU_SLOT).isActive();

        frame(g, font, x, y, imageWidth, imageHeight, "", TEAL);
        drawHelpBadge(g, x + 158, y + 4, mx, my);
        divider(g, x + 7, y + 160, 162);
        if(kind.equals("grid_monitor")||kind.endsWith("_tank")){dashboard(g);drawActiveSlots(g,x,y);return;}
        renderUpgrades(g);

        // Logistics & storage layouts
        if (supply) {
            text(g, "补给库存", 8, 36, MUTED);
            text(g, "过滤白名单", 8, 134, TEAL);
            drawActiveSlots(g, x, y);
            return;
        }
        if (filter) {
            card(g, x + 8, y + 32, 160, 56);
            if (kind.equals("item_router")) {
                g.drawCenteredString(font, "背面输入  →  左 / 前 / 右分流", x + 88, y + 46, TEXT);
                g.drawCenteredString(font, "按下方每格方向标签设置白名单", x + 88, y + 64, MUTED);
                int[] colColors = {TEAL, AMBER, SKY};
                String[] colNames = {"左", "前", "右"};
                for (int s = 0; s < 9; s++) {
                    int col = s % 3;
                    int sx = x + 8 + s * 18;
                    g.fill(sx, y + 141, sx + 16, y + 142, colColors[col]);
                    g.drawCenteredString(font, colNames[col], sx + 8, y + 131, colColors[col]);
                }
            } else {
                g.drawCenteredString(font, "背面抽取  →  正面输出", x + 88, y + 46, TEXT);
                g.drawCenteredString(font, "留空白名单则抽取全部物品", x + 88, y + 64, MUTED);
                text(g, "白名单筛选", 8, 132, TEAL);
            }
            drawActiveSlots(g, x, y);
            return;
        }

        // Pure energy/fluid utilities without input/output slots (generators, battery bank, pump, dew)
        boolean hasInputs = menu.visible(0);
        boolean hasOutputs = menu.visible(9);
        boolean hasFuel = menu.visible(13);
        boolean hasAttach = menu.visible(14);
        boolean pureUtility = !hasInputs && !hasOutputs && !hasFuel && !hasAttach;
        if (pureUtility) {
            card(g, x + 8, y + 28, 160, 72);
            double eRatio = (double) menu.energy() / Math.max(1, menu.energyCapacity());
            text(g, "储能", 14, 36, MUTED);
            String eTxt = compactXh(menu.energy()) + " / " + compactXh(menu.energyCapacity()) + " XH";
            text(g, eTxt, 162 - font.width(eTxt), 36, AMBER);
            bar(g, x + 14, y + 48, 148, 7, eRatio, AMBER);
            if (kind.equals("g05")) {
                int layers = menu.data.get(12);
                text(g, "生辉液 " + menu.data.get(9) + " mB", 14, 60, TEAL);
                text(g, "冷却水 " + menu.data.get(10) + " mB", 14, 72, WATER);
                String rating = layers == 0 ? "请在上方搭建 3×3 燃机层" : layers + " 层 · 额定 " + cn.starfall.blueprint.IndustryEnergy.bioRate(layers) + " XH/t";
                drawFit(g, font, rating, x + 14, y + 85, 148, AMBER);
            } else if (FLUID_MACHINES.contains(kind)) {
                double fRatio = (double) menu.data.get(9) / Math.max(1, menu.fluidCapacity());
                text(g, "储水", 14, 64, MUTED);
                String fTxt = menu.data.get(9) + " / " + menu.fluidCapacity() + " mB";
                text(g, fTxt, 162 - font.width(fTxt), 64, WATER);
                bar(g, x + 14, y + 76, 148, 7, fRatio, WATER);
            } else {
                String pct = (int) Math.round(eRatio * 100) + "%";
                text(g, "状态", 14, 68, MUTED);
                text(g, pct, 162 - font.width(pct), 68, TEAL);
            }
            drawTelemetryCard(g, x, y, kind, false, batteryActive);
            drawActiveSlots(g, x, y);
            return;
        }

        // Top control strip: only for recipe selection or special structure mode badges
        if (crafting) {
            boolean sample = !menu.container.getItem(IndustryBlockEntity.CRAFTING_SAMPLE).isEmpty();
            int bx = sample ? 48 : 8, bw = sample ? 98 : 138;
            card(g, x + bx, y + 22, bw, 16);
            drawFit(g, font, menu.templateLabel(minecraft.level), x + bx + 4, y + 26, bw - 8, sample ? TEAL : MUTED);
        } else if (kind.equals("auto_stonecutter")) {
            card(g, x + 48, y + 22, 98, 16);
            drawFit(g, font, menu.templateLabel(minecraft.level), x + 52, y + 26, 90, TEAL);
        } else if (menu.canSelectRecipe()) {
            card(g, x + 28, y + 22, 120, 16);
            String t = menu.templateLabel(minecraft.level);
            String shown = kind.equals("press") ? (t.startsWith("AP-") ? t + " 军需" : "自动辊压") : t;
            drawFit(g, font, shown, x + 32, y + 26, 112, TEAL);
        } else if (kind.equals("quarry") || kind.equals("phase_extractor")) {
            card(g, x + 8, y + 24, 160, 36);
            text(g, kind.equals("quarry") ? "地脉共振 · 4 基底" : "相核凝矿 · 2×2×2", 14, 30, TEAL);
            text(g, kind.equals("quarry") ? "需同种基底且前方留空" : "下方放置 4 块同种专用基底", 14, 44, MUTED);
        }

        // Visually grouped input zone
        if (hasInputs) {
            int inCount = 0;
            for (int i = 0; i < 9; i++) if (menu.visible(i)) inCount++;
            if (inCount > 0) {
                g.fill(x + 7, y + 45, x + 7 + inCount * 18 - 1, y + 46, EDGE);
                if (kind.equals("auto_brewer")) {
                    String[] roles = {"瓶", "瓶", "瓶", "料", "粉"};
                    for (int i = 0; i < roles.length; i++) g.drawCenteredString(font, roles[i], x + 16 + i * 18, y + 36, MUTED);
                } else if (kind.equals("auto_smith")) {
                    String[] roles = {"模", "装", "料"};
                    for (int i = 0; i < roles.length; i++) g.drawCenteredString(font, roles[i], x + 16 + i * 18, y + 36, MUTED);
                } else if (plant) {
                    String[] roles = {"环", "样", "水"};
                    for (int i = 0; i < roles.length; i++) g.drawCenteredString(font, roles[i], x + 16 + i * 18, y + 36, MUTED);
                } else {
                    text(g, "原料", 8, 36, MUTED);
                }
            }
        }

        // Color-coded middle row zones: Output (green) | Fuel (amber) | Attachment (teal)
        if (hasOutputs) {
            g.fill(x + 7, y + 81, x + 78, y + 82, GREEN);
            text(g, plant ? "产物" : "成品", 8, 71, 0xff8ce0b6);
        }
        if (hasFuel) {
            g.fill(x + 79, y + 81, x + 96, y + 82, AMBER);
            text(g, "燃料", 79, 71, AMBER);
        }
        if (hasAttach) {
            int endX = menu.visible(15) ? 132 : 114;
            g.fill(x + 97, y + 81, x + endX, y + 82, TEAL);
            text(g, "附件", 98, 71, TEAL);
        }

        // Progress bar (exact JEI clickable bounds: 8, 106, 160, 5)
        double progressRatio = (double) menu.data.get(2) / Math.max(1, menu.data.get(3));
        bar(g, x + 8, y + 106, 160, 5, progressRatio, TEAL);

        drawTelemetryCard(g, x, y, kind, crafting, batteryActive);
        drawActiveSlots(g, x, y);
    }

    private void drawTelemetryCard(GuiGraphics g, int x, int y, String kind, boolean crafting, boolean batteryActive) {
        int cardX = batteryActive ? x + 30 : x + 8;
        int cardW = batteryActive ? 138 : 160;
        if (crafting) {
            text(g, "库存 " + (menu.craftingPage() + 1) + " / 6", 62, 120, MUTED);
            double eRatio = (double) menu.energy() / Math.max(1, menu.energyCapacity());
            String eTxt = compactXh(menu.energy()) + " XH";
            text(g, eTxt, 32, 135, AMBER);
            int barStart = Math.max(90, 36 + font.width(eTxt));
            if (barStart < 164) bar(g, x + barStart, y + 137, 168 - barStart, 4, eRatio, AMBER);
            drawStateLine(g, x + 32, y + 148, menu.data.get(4));
            return;
        }
        card(g, cardX, y + 116, cardW, 40);
        int innerX = cardX + 5;
        int innerRight = cardX + cardW - 5;

        double eRatio = (double) menu.energy() / Math.max(1, menu.energyCapacity());
        String eTxt = compactXh(menu.energy()) + " XH";
        g.drawString(font, eTxt, innerX, y + 120, AMBER, false);
        int barX = innerX + Math.max(46, font.width(eTxt) + 6);
        if (barX < innerRight - 10) bar(g, barX, y + 122, innerRight - barX, 4, eRatio, AMBER);

        if (FLUID_MACHINES.contains(kind)) {
            int fVal = menu.data.get(9);
            double fRatio = (double) fVal / Math.max(1, menu.fluidCapacity());
            String fTxt = fVal + " mB";
            g.drawString(font, fTxt, innerX, y + 132, WATER, false);
            int fBarX = innerX + Math.max(46, font.width(fTxt) + 6);
            if (fBarX < innerRight - 10) bar(g, fBarX, y + 134, innerRight - fBarX, 4, fRatio, WATER);
        }
        drawStateLine(g, innerX, y + 144, menu.data.get(4));
    }

    private void drawStateLine(GuiGraphics g, int x, int y, int stateCode) {
        int dotColor = stateCode == 1 ? GREEN : stateCode == 0 ? DIM : AMBER;
        g.fill(x, y + 2, x + 4, y + 6, dotColor);
        g.drawString(font, Component.translatable("gui.starfall_blueprint.industry.state." + stateCode),
                x + 7, y, stateCode == 1 ? TEAL : MUTED, false);
    }

    private void drawActiveSlots(GuiGraphics g, int x, int y) {
        for (var slot : menu.slots) {
            if (!slot.isActive()) continue;
            int tint = menu.isUpgradeMenuSlot(slot.index) || (slot.index >= 63 && slot.index < 72) ? 0xff2d6d68
                    : slot.index == IndustryMenu.SAMPLE_MENU_SLOT ? 0xff8a6a32
                    : slot.index == IndustryMenu.BATTERY_MENU_SLOT && !menu.kind().equals("supply_crate") ? 0xff7a5c2c
                    : slot.index == 13 ? 0xff7a5c2c
                    : slot.index >= 14 && slot.index <= 15 ? 0xff2d6d68
                    : slot.index >= 9 && slot.index <= 12 ? 0xff2f6d55
                    : 0;
            well(g, x + slot.x, y + slot.y, tint);
        }
    }

    private List<Component> helpLines(String kind) {
        var lines = new ArrayList<Component>();
        switch (kind) {
            case "grid_monitor" -> {
                lines.add(Component.literal("背面线路 · "+menu.data.get(3)+" 段 · 最低线级限流"));
                lines.add(Component.literal("输送量包含充放电，不是发电机总产量"));
                lines.add(Component.literal("电源送出 − 负载接收 = 储能净流入"));
            }
            case "small_tank", "industrial_tank", "bulk_tank", "industrial_pump", "bio_reactor" -> lines.add(Component.translatable("grid.tip."+kind));
            case "autocrafter" -> {
                lines.add(Component.literal("自动合成台 · 库存配料"));
                lines.add(Component.literal("右上角放入成品样品，切换工作台配方"));
                lines.add(Component.literal("支持 6 页原料库存，红石信号停机"));
            }
            case "auto_stonecutter" -> {
                lines.add(Component.literal("精裁切石机 · 样品可选"));
                lines.add(Component.literal("未放样品时按来料自动选第一条配方"));
                lines.add(Component.literal("任意面进出料 · 红石停机"));
            }
            case "auto_brewer" -> {
                lines.add(Component.literal("回流酿造釜 · 自动酿造"));
                lines.add(Component.literal("药瓶每槽限 1 瓶（侧面投入），材料与烈焰粉顶部投入"));
                lines.add(Component.literal("成品底部输出 · 红石信号停机"));
            }
            case "auto_smith" -> {
                lines.add(Component.literal("铭纹锻造台 · 按槽投入"));
                lines.add(Component.literal("顶部模板 · 侧面装备 · 背面材料 · 底部成品"));
            }
            case "plant_cultivator" -> {
                lines.add(Component.literal("植物培养机 · 循环培养"));
                lines.add(Component.literal("环境方块与植物样本保留不消耗"));
                lines.add(Component.literal("可接入水管或放入水桶（返还空桶）"));
            }
            case "quarry" -> {
                lines.add(Component.literal("地脉共振仪 · 基底再生"));
                lines.add(Component.literal("下方放置 4 块同种共振基底且前方留空"));
                lines.add(Component.literal("基础支持石头 / 铜 / 铁；广谱升级开放全部 34 种"));
            }
            case "phase_extractor" -> {
                lines.add(Component.literal("相核凝矿阵 · 2×2×2 多方块"));
                lines.add(Component.literal("下层 4 格正下方放置 4 块同种专用基底"));
                lines.add(Component.literal("每批 20 秒 · 500mB 水 · 80,000 XH"));
            }
            case "supply_crate", "item_extractor", "item_router" -> {
                lines.add(Component.literal("物流筛选说明"));
                lines.add(Component.literal("白名单槽：持物点击设置，空手点击清除"));
            }
            default -> {
                lines.add(Component.literal("端口与控制说明"));
                lines.add(Component.literal("普通加工机：任意面进出料和接水电"));
                lines.add(Component.literal("输入红石信号可暂停运行"));
            }
        }
        return lines;
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        drawFit(g, font, title.getString(), 9, 6, 144, TEXT);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, MUTED, false);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        updateButtons();
        super.render(g, mx, my, delta);
        renderCraftingPreview(g);
        renderTooltip(g, mx, my);
        previewTooltip(g, mx, my);
        if (hoveredSlot == null) {
            int ry = my - topPos, rx = mx - leftPos;
            if (rx >= 158 && rx < 171 && ry >= 4 && ry < 16) {
                g.renderComponentTooltip(font, helpLines(menu.kind()), mx, my);
                return;
            }
            if (MachineUpgrades.supports(menu.kind()) && rx >= -68 && rx < -8 && ry >= 0 && ry < 18) {
                g.renderComponentTooltip(font, List.of(
                        Component.literal("升级模块槽 · 停工时可取放"),
                        Component.literal("放入后自动扩展空位，同类效果按数量叠加")), mx, my);
                return;
            }
            boolean inTelemetry = (rx >= 30 && rx < 170 && ry >= 116 && ry < 156)
                    || (!menu.visible(0) && !menu.visible(9) && !menu.hasItemFilter() && rx >= 8 && rx < 168 && ry >= 28 && ry < 100);
            if (inTelemetry && !menu.hasItemFilter()&&!menu.kind().equals("grid_monitor")&&!menu.kind().endsWith("_tank")) {
                var lines = new ArrayList<Component>();
                lines.add(Component.literal("储能：" + menu.energy() + " / " + menu.energyCapacity() + " XH"));
                if (menu.kind().equals("g01")) {
                    lines.add(Component.literal("燃料输出上限：" + menu.data.get(12) + " XH/t"));
                } else if (menu.kind().equals("g05")) {
                    lines.add(Component.literal("正上方连续搭 1～6 层，每层 3×3"));
                    lines.add(Component.literal("中心高炉，四角铁块，边中铜块（可涂蜡）"));
                    lines.add(Component.literal("每 2000 XH 消耗生辉液和冷却水各 1 mB"));
                    lines.add(Component.literal("单槽容量：" + menu.fluidCapacity() + " mB"));
                } else if (FLUID_MACHINES.contains(menu.kind())) {
                    int first = menu.data.get(9), second = menu.data.get(10);
                    lines.add(Component.literal(switch (menu.kind()) {
                        case "bio_processor", "bio_reactor" -> "水：" + first + " mB · 生辉液：" + second + " mB";
                        case "g05" -> "生辉液：" + first + " mB · 水：" + second + " mB";
                        default -> "水：" + first + " mB";
                    }));
                    lines.add(Component.literal("单槽容量：" + menu.fluidCapacity() + " mB"));
                }
                g.renderComponentTooltip(font, lines, mx, my);
            }
            return;
        }
        int i = hoveredSlot.index;
        String label = "";
        if (menu.isUpgradeMenuSlot(i)) {
            if (hoveredSlot.hasItem()) return;
            var lines = new ArrayList<Component>();
            lines.add(Component.literal("升级槽 · 停工可取放"));
            lines.add(Component.literal("通用：超频 / 节能 / 高效 / 扩容"));
            if (menu.kind().equals("quarry")) lines.add(Component.literal("专属：广谱共振 / 富矿 / 精准 / 炽热熔炼"));
            if (menu.kind().equals("auto_furnace")) lines.add(Component.literal("专属：并行冶炼"));
            g.renderComponentTooltip(font, lines, mx, my);
            return;
        } else if (i == IndustryMenu.SAMPLE_MENU_SLOT)
            label = menu.kind().equals("auto_stonecutter")
                    ? "成品样品（可选）：保留不消耗"
                    : "配方样品：放入目标成品（不消耗）";
        else if (i >= 63 && i < 72)
            label = menu.kind().equals("item_router")
                    ? "分流白名单（" + ((i - 63) % 3 == 0 ? "左" : (i - 63) % 3 == 1 ? "前" : "右") + "）：持物点击设置，空手清除"
                    : "物品白名单：持物点击设置，空手清除";
        else if (i == IndustryMenu.BATTERY_MENU_SLOT) label = menu.kind().equals("supply_crate") ? "补给箱库存" : "小型电池槽";
        else if (i > IndustryMenu.BATTERY_MENU_SLOT && i < IndustryMenu.PREPARATION_UPGRADE_MENU_SLOT) label = "补给箱库存";
        else if (!hoveredSlot.hasItem() && i < 27 && menu.kind().equals("auto_brewer"))
            label = i < 3 ? "药瓶槽 " + (i + 1) + "（侧面投入）" : i == 3 ? "酿造材料（顶部投入）" : i == 4 ? "烈焰粉（顶部投入）" : i >= 9 && i <= 12 ? "酿造成品（底部取出）" : "";
        else if (!hoveredSlot.hasItem() && i < 27 && menu.kind().equals("auto_smith"))
            label = i == 0 ? "锻造模板（顶部投入）" : i == 1 ? "待锻造装备（侧面投入）" : i == 2 ? "锻造材料（背面投入）" : i >= 9 && i <= 12 ? "锻造成品（底部取出）" : "";
        else if (!hoveredSlot.hasItem() && i == 0 && menu.kind().equals("auto_stonecutter"))
            label = "切石原料（顶部投入）";
        else if (!hoveredSlot.hasItem() && i < 27)
            label = menu.kind().equals("plant_cultivator")
                    ? (i == 0 ? "环境方块（保留）" : i == 1 ? "植物样本（保留）" : i == 2 ? "水桶（返还空桶）" : i < 13 ? "培养产物 / 空桶" : "小型电池槽")
                    : menu.kind().equals("supply_crate") ? "补给箱库存"
                    : i < 9 ? "原料（顶部投入）" : i < 13 ? "成品（底部取出）" : i == 13 ? "燃料" : i < 16 ? "工序附件" : "小型电池槽";
        if (!label.isEmpty()) g.renderTooltip(font, Component.literal(label), mx, my);
    }
}
