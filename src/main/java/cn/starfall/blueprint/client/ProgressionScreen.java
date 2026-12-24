package cn.starfall.blueprint.client;

import cn.starfall.blueprint.ProgressionMenu;
import net.minecraft.world.item.ItemStack;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;


/** Instruction articles and personal settings, with no learning or payment controls. */
public final class ProgressionScreen extends AbstractContainerScreen<ProgressionMenu> {
    private static final int NAVY = 0xff152c38, RAIL = 0xff203944, TEAL = 0xff88dfc8,
            WHITE = 0xffedf5ee, MUTED = 0xffaac3c2, PAPER = 0xfff5f1e7, INK = 0xff203842;
    private static final int ROW = 21;
    private int railWidth, rows, bodyHeight, panelTop, searchStart, searchEnd, searchY;
    private int listTop() { return panelTop + 23; }
    private int bodyTop() { return panelTop + 27; }
    private boolean settings;
    private final List<Integer> visibleNodes = new ArrayList<>();
    private final List<ManualArticles.Article> articles = ManualArticles.entries();
    private boolean byFaction;
    private String query = "";
    private EditBox search;
    private String category = "guide";
    private int selected = -1, listScroll, detailScroll;

    private Button esperSetting, blackDogSetting, previous, next;

    public ProgressionScreen(ProgressionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private static Component text(String key, Object... args) {
        return ProgressionInventoryTab.text(key, args);
    }

    @Override protected void init() {
        imageWidth = width;
        imageHeight = height;
        super.init();
        boolean compact = width < 450;
        panelTop = compact ? 80 : 57;
        railWidth = Math.clamp(width / 3, 111, 192);
        rows = Math.max(1, (height - listTop() - 3) / ROW);
        addControl(width - 131, 9, 62, 17, "settings", text("category.settings"), settings, () -> {
            settings = !settings;
            rebuildWidgets();
        });
        addControl(width - 66, 9, 59, 17, "back", text("back"), false, this::onClose);
        if (settings) {
            esperSetting = settingButton(cn.starfall.blueprint.PlayerManual.ESPER, 77);
            blackDogSetting = settingButton(cn.starfall.blueprint.PlayerManual.BLACK_DOG, 107);
            return;
        }
        modeButton(false, 7);
        modeButton(true, 71);
        searchStart = compact ? 139 : Math.max(172, width / 3);
        searchEnd = compact ? width - 7 : width - 138;
        searchY = compact ? 34 : 8;
        search = addRenderableWidget(new EditBox(font, searchStart + 17, searchY + 5, searchEnd - searchStart - 34, 13, text("search")));
        search.setBordered(false);
        search.setTextColor(WHITE);
        search.setHint(text("search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            listScroll = detailScroll = 0;
            filter();
        });
        String[] groups = byFaction ? new String[]{"all", "camp", "best", "lingchuan", "haijia"}
                : new String[]{"all", "guide", "industry", "utilities", "gear"};
        int start = compact ? 7 : 143;
        int cell = Math.min(91, (width - start - 5) / groups.length);
        for (int i = 0; i < groups.length; i++) {
            String group = groups[i];
            addControl(start + i * cell, panelTop - 23, cell - 2, 18, group, text("category." + group), category.equals(group), () -> selectGroup(group));
        }
        previous = addControl(width - 106, panelTop + 4, 48, 16, "back", text("previous"), false, () -> step(-1));
        next = addControl(width - 55, panelTop + 4, 48, 16, "next", text("next"), false, () -> step(1));
        filter();
    }

    private boolean tutorial(int index) {
        if (selected < 0 || index < 0 || index >= articles.size()) return false;
        var current = articles.get(selected);
        var target = articles.get(index);
        return (current.type().equals("guide") || current.type().equals("route"))
                && current.type().equals(target.type()) && current.category().equals(target.category());
    }
    private void navigation() {
        previous.visible = tutorial(selected-1);
        next.visible = tutorial(selected+1);
    }
    private void step(int offset) {
        int target = selected + offset;
        if (!tutorial(target)) return;
        if (!visibleNodes.contains(target)) search.setValue("");
        selected = target;
        int row = visibleNodes.indexOf(selected);
        listScroll = Math.clamp(listScroll, Math.max(0, row - rows + 1), row);
        detailScroll = 0;
        navigation();
    }

    private void modeButton(boolean faction, int x) {
        addControl(x, 34, 62, 18, faction ? "flag" : "all", text(faction ? "by_faction" : "by_type"),
                faction == byFaction, () -> { byFaction = faction; selectGroup("all"); });
    }

    private Button addControl(int x, int y, int w, int h, String icon, Component label, boolean chosen, Runnable action) {
        return addRenderableWidget(new Button(x, y, w, h, label, b -> action.run(), message -> message.get()) {
            @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
                int bg = chosen ? 0xff32645f : isHoveredOrFocused() ? 0xff36525d : 0xff263f4a;
                g.fill(x + 1, y, x + w - 1, y + h, bg);
                g.fill(x, y + 1, x + w, y + h - 1, bg);
                if (chosen || isFocused()) g.fill(x + 4, y + h - 1, x + w - 4, y + h, TEAL);
                glyph(g, icon, x + 5, y + (h - 7) / 2, chosen ? TEAL : MUTED);
                fitted(g, getMessage(), x + 16, y + (h - 8) / 2, w - 20, chosen ? WHITE : 0xffd4e4df);
            }
        });
    }

    // Seven-pixel pictograms stay crisp at every Minecraft GUI scale.
    private static void glyph(GuiGraphics g, String key, int x, int y, int color) {
        int[] bits = switch (key) {
            case "brand" -> new int[]{2,5,10,20,40,80,32};
            case "clear" -> new int[]{0,34,20,8,20,34,0};
            case "search" -> new int[]{28,34,34,34,28,6,3};
            case "back" -> new int[]{0,8,16,63,16,8,0};
            case "next" -> new int[]{0,4,2,63,2,4,0};
            case "settings" -> new int[]{16,127,16,0,4,127,4};
            case "all" -> new int[]{119,119,119,0,119,119,119};
            case "guide" -> new int[]{0,119,73,73,73,119,8};
            case "industry" -> new int[]{2,2,74,110,126,82,126};
            case "utilities" -> new int[]{6,12,24,62,12,24,16};
            case "gear" -> new int[]{34,34,28,8,8,8,8};
            case "vehicles" -> new int[]{8,8,28,62,127,8,28};
            default -> new int[]{126,98,126,64,64,64,64};
        };
        for (int row = 0; row < 7; row++) for (int col = 0; col < 7; col++)
            if ((bits[row] & (64 >> col)) != 0) g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
    }

    private void selectGroup(String group) {
        category = group;
        listScroll = detailScroll = 0;
        rebuildWidgets();
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (!settings && search.isFocused() && key != 256 && key != 258) {
            search.keyPressed(key, scan, mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private Button settingButton(int setting, int y) {
        return addControl(20, y, Math.min(310, width - 40), 22, "settings", settingLabel(setting), false, () -> {
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, setting);
        });
    }
    private Component settingLabel(int setting) {
        return text(setting == cn.starfall.blueprint.PlayerManual.ESPER ? "setting.esper" : "setting.black_dog").copy()
                .append(": ").append(text(menu.allows(setting) ? "setting.on" : "setting.off"));
    }

    int resultCount() { return visibleNodes.size(); }

    private void filter() {
        visibleNodes.clear();
        String needle = query.strip().toLowerCase(Locale.ROOT);
        for (int i = 0; i < articles.size(); i++) {
            var article = articles.get(i);
            if (!category.equals("all")) {
                if (byFaction ? !category.equals(article.category())
                        : !article.category().equals("camp") || !category.equals(article.type())) continue;
            }
            String searchable = article.title().getString() + " " + article.description().getString() + " " + article.id()
                    + " " + article.icon().getHoverName().getString()
                    + " " + text("category." + article.category()).getString() + " " + text("category." + article.type()).getString();
            if (searchable.toLowerCase(Locale.ROOT).contains(needle)) visibleNodes.add(i);
        }
        if (!visibleNodes.contains(selected)) {
            selected = visibleNodes.isEmpty() ? -1 : visibleNodes.getFirst();
            detailScroll = 0;
        }
        listScroll = Math.clamp(listScroll, 0, Math.max(0, visibleNodes.size() - rows));
        int row = visibleNodes.indexOf(selected);
        if (row >= 0) listScroll = Math.clamp(listScroll, Math.max(0, row - rows + 1), row);
        navigation();
    }

    @Override public void onClose() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.closeContainer();
            minecraft.setScreen(new InventoryScreen(minecraft.player));
        }
    }

    private boolean material(GuiGraphics g, ItemStack stack, int x, int y, int w, int mx, int my, boolean output) {
        boolean over = mx >= x && mx < x + w && my >= y && my < y + 20;
        g.fill(x, y, x + w, y + 20, output ? (over ? 0xff34635d : RAIL) : (over ? 0xffb7e3d2 : 0xffdce6de));
        if (output) glyph(g, "next", x + 4, y + 6, TEAL);
        int icon = x + (output ? 15 : 2);
        g.renderItem(stack, icon, y + 2);
        String count = "×" + stack.getCount();
        int at = x + w - font.width(count) - 4;
        fitted(g, stack.getHoverName(), icon + 19, y + 6, at - icon - 21, output ? WHITE : INK);
        g.drawString(font, count, at, y + 6, output ? TEAL : LINK, false);
        return over;
    }

    private void fitted(GuiGraphics g, Component value, int x, int y, int maxWidth, int color) {
        float scale = Math.min(1f, maxWidth / (float) Math.max(1, font.width(value)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, value, 0, 0, color, false);
        g.pose().popPose();
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        renderBg(g, partial, mx, my);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {}

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        g.fill(0, 0, width, height, NAVY);
        g.fill(8, 7, 29, 28, TEAL);
        g.pose().pushPose();
        g.pose().translate(11, 10, 0);
        g.pose().scale(2, 2, 1);
        glyph(g, "brand", 0, 0, NAVY);
        g.pose().popPose();
        fitted(g, text("reader_title").copy().withStyle(net.minecraft.ChatFormatting.BOLD), 35, 13,
                !settings && searchY == 8 ? searchStart - 40 : width - 168, WHITE);
        if (settings) {
            g.fill(0, 35, width, height, PAPER);
            g.drawString(font, text("category.settings"), 20, 47, INK, false);
            fitted(g, text("settings_hint"), 20, 61, width - 40, 0xff506964);
            esperSetting.setMessage(settingLabel(cn.starfall.blueprint.PlayerManual.ESPER));
            blackDogSetting.setMessage(settingLabel(cn.starfall.blueprint.PlayerManual.BLACK_DOG));
            return;
        }
        g.fill(searchStart, searchY, searchEnd, searchY + 18, RAIL);
        glyph(g, "search", searchStart + 5, searchY + 5, TEAL);
        if (search.isFocused()) g.fill(searchStart, searchY + 17, searchEnd, searchY + 18, TEAL);
        if (!query.isEmpty()) glyph(g, "clear", searchEnd - 11, searchY + 5, mx >= searchEnd - 16 && mx < searchEnd && my >= searchY && my < searchY + 18 ? WHITE : MUTED);
        g.fill(0, panelTop, railWidth, height, RAIL);
        g.fill(railWidth, panelTop, width, height, PAPER);
        fitted(g, text("article_count", visibleNodes.size()), 9, panelTop + 8, railWidth - 20, MUTED);
        for (int row = 0; row < rows && listScroll + row < visibleNodes.size(); row++) {
            int index = visibleNodes.get(listScroll + row), y = listTop() + ROW * row;
            var article = articles.get(index);
            if (index == selected || mx < railWidth && my >= y && my < y + ROW) {
                g.fill(4, y, railWidth - 4, y + ROW - 1, index == selected ? 0xff325953 : 0xff294750);
                if (index == selected) g.fill(4, y, 6, y + ROW - 1, TEAL);
            }
            g.renderItem(article.icon(), 8, y + 2);
            fitted(g, article.title(), 28, y + 6, railWidth - 35, index == selected ? WHITE : 0xffd4e4df);
        }
        scrollbar(g, railWidth - 3, listTop(), rows * ROW, listScroll, visibleNodes.size(), rows, TEAL);
        if (selected < 0) {
            int y = bodyTop();
            for (var line : font.split(text("no_results"), width - railWidth - 24)) {
                g.drawString(font, line, railWidth + 12, y, INK, false);
                y += 13;
            }
        }
        else renderArticle(g, mx, my);
    }

    private void renderArticle(GuiGraphics g, int mx, int my) {
        var article = articles.get(selected);
        int margin = Math.max(12, (width - railWidth - 360) / 2);
        int x = railWidth + margin, end = width - margin, top = bodyTop(), bottom = height - 8;
        Component section = text("category." + article.category()).copy().append("  /  ").append(text("category." + article.type()));
        if (tutorial(selected)) {
            int first = selected, last = selected;
            while (tutorial(first - 1)) first--;
            while (tutorial(last + 1)) last++;
            section = text("category." + article.type()).copy().append("   " + (selected - first + 1) + " / " + (last - first + 1));
        }
        fitted(g, section, x, panelTop + 8, (tutorial(selected) ? width - 112 : end) - x, LINK);
        g.enableScissor(railWidth, top, width, bottom);
        int y = top - detailScroll;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        float scale = end - x < 220 ? 1.15f : 1.35f;
        g.pose().scale(scale, scale, 1);
        for (var line : font.split(article.title().copy().withStyle(net.minecraft.ChatFormatting.BOLD), (int)((end - x) / scale))) {
            g.drawString(font, line, 0, 0, INK, false);
            g.pose().translate(0, 12, 0);
            y += (int)Math.ceil(12 * scale);
        }
        g.pose().popPose();
        y += 3;
        g.fill(x, y, end, y + 1, 0xffc6d2c8);
        g.fill(x, y, x + 26, y + 2, 0xff438c77);
        y += 9;
        ItemStack hovered = ItemStack.EMPTY;
        if (article.id().equals("camp:0")) {
            int gap = 14, w = (end - x - gap * 2) / 3;
            for (int i = 0; i < 3; i++) {
                var stack = articles.get(i + 2).icon().copyWithCount(1);
                int left = x + i * (w + gap);
                if (i > 0) arrow(g, left - gap, left, y + 18);
                node(g, stack, left, y, w);
            }
            y += 46;
        }
        y = paragraphs(g, article, x, end, y);
        if (!article.materials().isEmpty()) {
            y += 7;
            String label = article.shaped() ? "shaped" : article.grid().isEmpty() ? "materials" : "shapeless";
            g.drawString(font, text(label), x, y, LINK, false);
            y += 14;
        }
        if (!article.shaped() && !article.materials().isEmpty()) {
            int required = article.grid().isEmpty() ? 86 : Math.max(86, 44 + font.width(article.icon().getHoverName()) + font.width("×" + article.icon().getCount()));
            for (var stack : article.materials())
                required = Math.max(required, 30 + font.width(stack.getHoverName()) + font.width("×" + stack.getCount()));
            int columns = Math.clamp((end - x + 4) / required, 1, 3);
            int cell = (end - x + 4) / columns;
            int index = 0;
            for (var stack : article.materials()) {
                int left = x + index % columns * cell, row = y + index / columns * 22;
                if (material(g, stack, left, row, cell - 4, mx, my, false)) hovered = stack;
                index++;
            }
            if (!article.grid().isEmpty()) {
                int left = x + index % columns * cell, row = y + index / columns * 22;
                if (material(g, article.icon(), left, row, cell - 4, mx, my, true)) hovered = article.icon();
                index++;
            }
            y += Math.ceilDiv(index, columns) * 22;
        }
        if (article.shaped() && !article.grid().isEmpty()) {
            int left = (x + end - 104) / 2;
            for (int i = 0; i <= 9; i++) {
                boolean output = i == 9;
                var stack = output ? article.icon() : article.grid().get(i);
                int sx = left + (output ? 84 : i % 3 * 20);
                int sy = y + (output ? 20 : i / 3 * 20);
                g.fill(sx, sy, sx + 19, sy + 19, output ? 0xff90c8ae : 0xffccd9d1);
                g.renderItem(stack, sx + 2, sy + 2);
                g.renderItemDecorations(font, stack, sx + 2, sy + 2);
                if (mx >= sx && mx < sx + 19 && my >= sy && my < sy + 19 && my >= top && my < bottom)
                    hovered = stack;
            }
            arrow(g, left + 64, left + 80, y + 29);
            y += 68;
        }

        g.disableScissor();
        bodyHeight = y - top + detailScroll;
        scrollbar(g, width - 4, top, bottom - top, detailScroll, bodyHeight, bottom - top, 0xff579781);
        if (!hovered.isEmpty() && my >= top && my < bottom) g.renderTooltip(font, hovered, mx, my);
    }

    private int paragraphs(GuiGraphics g, ManualArticles.Article article, int x, int end, int y) {
        for (String paragraph : article.description().getString().split("\n")) {
            if (paragraph.isBlank()) { y += 4; continue; }
            // Keep punctuation attached to its word, including in unspaced Chinese text.
            var breaks = BreakIterator.getLineInstance(Locale.CHINESE);
            breaks.setText(paragraph);
            for (int start = 0; start < paragraph.length();) {
                int fit = start + font.plainSubstrByWidth(paragraph.substring(start), end - x).length();
                int stop = fit == paragraph.length() ? fit : breaks.preceding(fit + 1);
                if (stop <= start) stop = fit > start ? fit : paragraph.offsetByCodePoints(start, 1);
                g.drawString(font, paragraph.substring(start, stop).stripTrailing(), x, y, INK, false);
                y += 13;
                start = stop;
            }
        }
        return y;
    }

    private static final int LINK = 0xff35796a;

    private void arrow(GuiGraphics g, int from, int to, int y) {
        g.fill(from, y, to - 2, y + 1, LINK);
        for (int i = 0; i < 4; i++) g.fill(to - 3 - i, y - i, to - 2 - i, y + i + 1, LINK);
    }

    private void node(GuiGraphics g, ItemStack stack, int x, int y, int w) {
        g.fill(x, y, x + w, y + 36, RAIL);
        g.fill(x, y, x + w, y + 1, TEAL);
        g.renderItem(stack, x + w / 2 - 8, y + 3);
        Component name = stack.getHoverName();
        fitted(g, name, x + Math.max(2, (w - font.width(name)) / 2), y + 23, w - 4, WHITE);
    }

    private void scrollbar(GuiGraphics g, int x, int y, int length, int offset, int total, int shown, int color) {
        if (total <= shown || length <= 0) return;
        int thumb = Math.max(7, length * shown / total);
        int start = y + (length - thumb) * offset / (total - shown);
        g.fill(x, start, x + 2, start + thumb, color);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!settings && button == 0 && !query.isEmpty() && x >= searchEnd - 16 && x < searchEnd && y >= searchY && y < searchY + 18) {
            search.setValue("");
            setFocused(search);
            return true;
        }
        if (!settings && button == 0 && x < railWidth && y >= listTop() && y < listTop() + rows * ROW) {
            int row = listScroll + (int)(y - listTop()) / ROW;
            if (row < visibleNodes.size()) {
                selected = visibleNodes.get(row);
                navigation();
                detailScroll = 0;
                setFocused(null);
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (settings || y < panelTop) return super.mouseScrolled(x, y, horizontal, vertical);
        if (x < railWidth) listScroll = Math.clamp(listScroll - (int)Math.signum(vertical), 0, Math.max(0, visibleNodes.size() - rows));
        else detailScroll = Math.clamp(detailScroll - (int)(vertical * 26), 0, Math.max(0, bodyHeight - (height - bodyTop() - 8)));
        return true;
    }
}
