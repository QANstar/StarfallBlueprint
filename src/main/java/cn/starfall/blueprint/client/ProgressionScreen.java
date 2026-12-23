package cn.starfall.blueprint.client;

import net.minecraft.world.item.ItemStack;



import cn.starfall.blueprint.ProgressionMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;


/** Instruction articles and personal settings, with no learning or payment controls. */
public final class ProgressionScreen extends AbstractContainerScreen<ProgressionMenu> {
    private static final int NAVY = 0xff152c38, RAIL = 0xff203944, TEAL = 0xff88dfc8,
            WHITE = 0xffedf5ee, MUTED = 0xffaac3c2, PAPER = 0xfff5f1e7, INK = 0xff203842;
    private static final int ROW = 25, LIST_TOP = 99;
    private int railWidth, rows, bodyHeight;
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
        railWidth = Math.clamp(width / 3, 110, 236);
        rows = Math.max(1, (height - LIST_TOP - 5) / ROW);
        addControl(width - 120, 9, 62, 17, "settings", text("category.settings"), settings, () -> {
            settings = !settings;
            rebuildWidgets();
        });
        addControl(width - 55, 9, 50, 17, "back", text("back"), false, this::onClose);
        if (settings) {
            esperSetting = settingButton(cn.starfall.blueprint.PlayerManual.ESPER, 77);
            blackDogSetting = settingButton(cn.starfall.blueprint.PlayerManual.BLACK_DOG, 107);
            return;
        }
        modeButton(false, 7);
        modeButton(true, 76);
        search = addRenderableWidget(new EditBox(font, 167, 39, width - 178, 13, text("search")));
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
        int cell = Math.min(91, (width - 14) / groups.length);
        for (int i = 0; i < groups.length; i++) {
            String group = groups[i];
            addControl(7 + i * cell, 57, cell - 2, 17, group, text("category." + group), category.equals(group), () -> selectGroup(group));
        }
        previous = addControl(width - 106, 83, 48, 16, "back", text("previous"), false, () -> step(-1));
        next = addControl(width - 55, 83, 48, 16, "next", text("next"), false, () -> step(1));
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
        addControl(x, 34, 67, 18, faction ? "flag" : "all", text(faction ? "by_faction" : "by_type"),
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
                    + " " + text("category." + article.category()).getString() + " " + text("category." + article.type()).getString();
            if (searchable.toLowerCase(Locale.ROOT).contains(needle)) visibleNodes.add(i);
        }
        if (!visibleNodes.contains(selected)) {
            selected = visibleNodes.isEmpty() ? -1 : visibleNodes.getFirst();
            detailScroll = 0;
        }
        listScroll = Math.clamp(listScroll, 0, Math.max(0, visibleNodes.size() - rows));
        navigation();
    }

    @Override public void onClose() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.closeContainer();
            minecraft.setScreen(new InventoryScreen(minecraft.player));
        }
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
        fitted(g, text("reader_title").copy().withStyle(net.minecraft.ChatFormatting.BOLD), 35, 13, width - 159, WHITE);
        if (settings) {
            g.fill(0, 35, width, height, PAPER);
            g.drawString(font, text("category.settings"), 20, 47, INK, false);
            fitted(g, text("settings_hint"), 20, 61, width - 40, 0xff506964);
            esperSetting.setMessage(settingLabel(cn.starfall.blueprint.PlayerManual.ESPER));
            blackDogSetting.setMessage(settingLabel(cn.starfall.blueprint.PlayerManual.BLACK_DOG));
            return;
        }
        g.fill(147, 34, width - 7, 52, RAIL);
        glyph(g, "search", 153, 39, TEAL);
        if (search.isFocused()) g.fill(147, 51, width - 7, 52, TEAL);
        g.fill(0, 79, railWidth, height, RAIL);
        g.fill(railWidth, 79, width, height, PAPER);
        fitted(g, text("article_count", visibleNodes.size()), 9, 85, railWidth - 20, MUTED);
        for (int row = 0; row < rows && listScroll + row < visibleNodes.size(); row++) {
            int index = visibleNodes.get(listScroll + row), y = LIST_TOP + ROW * row;
            var article = articles.get(index);
            if (index == selected || mx < railWidth && my >= y && my < y + ROW) {
                g.fill(4, y, railWidth - 4, y + ROW - 1, index == selected ? 0xff325953 : 0xff294750);
                if (index == selected) g.fill(4, y, 6, y + ROW - 1, TEAL);
            }
            g.renderItem(article.icon(), 9, y + 4);
            fitted(g, article.title(), 29, y + 3, railWidth - 36, WHITE);
            fitted(g, text("category." + (byFaction ? article.type() : article.category())), 29, y + 14, railWidth - 36, MUTED);
        }
        scrollbar(g, railWidth - 3, LIST_TOP, rows * ROW, listScroll, visibleNodes.size(), rows, TEAL);
        if (selected < 0) fitted(g, text("no_results"), railWidth + 12, 107, width - railWidth - 24, INK);
        else renderArticle(g, mx, my);
    }

    private void renderArticle(GuiGraphics g, int mx, int my) {
        var article = articles.get(selected);
        int margin = Math.clamp((width - railWidth) / 14, 12, 32);
        int x = railWidth + margin, end = width - margin, top = 106, bottom = height - 9;
        fitted(g, text("category." + article.category()).copy().append("  /  ").append(text("category." + article.type())), x, 87,
                (tutorial(selected) ? width - 110 : end) - x, 0xff39766a);
        g.enableScissor(railWidth, top, width, bottom);
        int y = top - detailScroll;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(1.45f, 1.45f, 1);
        for (var line : font.split(article.title().copy().withStyle(net.minecraft.ChatFormatting.BOLD), (int)((end - x) / 1.45f))) {
            g.drawString(font, line, 0, 0, INK, false);
            g.pose().translate(0, 12, 0);
            y += 18;
        }
        g.pose().popPose();
        y += 5;
        g.fill(x, y, end, y + 1, 0xffc6d2c8);
        g.fill(x, y, x + 26, y + 2, 0xff438c77);
        y += 7;
        ItemStack hovered = ItemStack.EMPTY;
        if (article.id().equals("camp:0") || article.id().equals("camp:5")) {
            int gap = 14, w = (end - x - gap * 2) / 3;
            String[] roles = {"发电", "输电", "自动合成"};
            for (int i = 0; i < 3; i++) {
                var stack = articles.get(i + 2).icon().copyWithCount(1);
                int left = x + i * (w + gap);
                if (i > 0) arrow(g, left - gap, left, y + 24);
                if (node(g, stack, roles[i], left, y, w, mx, my)) hovered = stack;
            }
            y += 58;
        }
        boolean best = article.category().equals("best");
        int stage = ManualArticles.ROUTE.indexOf(article.id());
        if (stage >= 0) {
            int cell = (end - x) / ManualArticles.ROUTE.size();
            for (int i = 0; i < ManualArticles.ROUTE.size(); i++) {
                var step = articles.get(selected - stage + i);
                int left = x + i * cell, center = left + cell / 2;
                if (i > 0) arrow(g, left - 6, left + 6, y + 11);
                g.fill(center - 12, y, center + 12, y + 22, i == stage ? 0xff90c8ae : 0xffdce6de);
                g.renderItem(step.icon(), center - 8, y + 3);
                if (mx >= center - 12 && mx < center + 12 && my >= y && my < y + 22) hovered = step.icon();
            }
            y += 26;
        }
        if (best) {
            y = paragraphs(g, article, x, end, y) + 3;
            int columns = Math.clamp((end - x) / (stage >= 0 ? 86 : 116), 1, 3);
            int cell = (end - x + 3) / columns;
            for (int i = 0; i < article.materials().size(); i++) {
                var stack = article.materials().get(i);
                int left = x + i % columns * cell, right = left + cell - 3, row = y + i / columns * 20;
                boolean over = mx >= left && mx < right && my >= row && my < row + 18;
                g.fill(left, row, right, row + 18, over ? 0xffb7e3d2 : 0xffdce6de);
                g.renderItem(stack, left + 1, row + 1);
                String count = "×" + stack.getCount();
                int at = right - font.width(count) - 2;
                fitted(g, stack.getHoverName(), left + 19, row + 5, at - left - 21, INK);
                g.drawString(font, count, at, row + 5, LINK, false);
                if (over) hovered = stack;
            }
            y += Math.ceilDiv(article.materials().size(), columns) * 20;
        } else if (!article.materials().isEmpty()) {
            int split = x + (end - x) * 55 / 100, spine = split + 9, result = split + 24;
            int count = article.materials().size(), mid = y + (count * 22 - 2) / 2;
            g.fill(spine, y + 10, spine + 1, y + 11 + (count - 1) * 22, LINK);
            for (int i = 0; i < count; i++) {
                var stack = article.materials().get(i);
                int row = y + i * 22;
                boolean over = mx >= x && mx < split && my >= row && my < row + 20;
                g.fill(x, row, split, row + 20, over ? 0xffb7e3d2 : 0xffdce6de);
                g.fill(split, row + 10, spine + 1, row + 11, LINK);
                g.fill(spine - 1, row + 9, spine + 2, row + 12, LINK);
                g.renderItem(stack, x + 2, row + 2);
                fitted(g, stack.getHoverName(), x + 21, row + 6, split - x - 42, INK);
                String amount = "×" + stack.getCount();
                g.drawString(font, amount, split - font.width(amount) - 2, row + 6, LINK, false);
                if (over) hovered = stack;
            }
            arrow(g, spine, result, mid);
            if (node(g, article.icon(), "产出 ×" + article.icon().getCount(), result, mid - 24, end - result, mx, my)) hovered = article.icon();
            y += count * 22 + 6;
            g.drawString(font, article.shaped() ? "工作台 · 按下图摆放" : "工作台 · 无序合成", x, y, LINK, false);
            y += 17;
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
            g.drawString(font, "→", left + 67, y + 25, INK, false);
            y += 68;
        }
        if (!best) y = paragraphs(g, article, x, end, y);
        if (!article.related().isEmpty()) {
            y += 10;
            g.drawString(font, text("related"), x, y, 0xff39766a, false);
            y += 14;
            for (String id : article.related()) for (var other : articles) if (other.id().equals(id)) {
                fitted(g, other.title(), x, y, end - x, INK);
                y += 12;
            }
        }
        g.disableScissor();
        bodyHeight = y - top + detailScroll;
        scrollbar(g, width - 4, top, bottom - top, detailScroll, bodyHeight, bottom - top, 0xff579781);
        if (!hovered.isEmpty() && my >= top && my < bottom) g.renderTooltip(font, hovered, mx, my);
    }

    private int paragraphs(GuiGraphics g, ManualArticles.Article article, int x, int end, int y) {
        for (String paragraph : article.description().getString().split("\n")) {
            if (paragraph.isBlank()) { y += 4; continue; }
            for (FormattedCharSequence line : font.split(Component.literal(paragraph), end - x)) {
                g.drawString(font, line, x, y, INK, false);
                y += 12;
            }
        }
        return y;
    }

    private static final int LINK = 0xff35796a;

    private void arrow(GuiGraphics g, int from, int to, int y) {
        g.fill(from, y, to - 2, y + 1, LINK);
        for (int i = 0; i < 4; i++) g.fill(to - 3 - i, y - i, to - 2 - i, y + i + 1, LINK);
    }

    private boolean node(GuiGraphics g, ItemStack stack, String label, int x, int y, int w, int mx, int my) {
        boolean over = mx >= x && mx < x + w && my >= y && my < y + 48;
        g.fill(x, y, x + w, y + 48, over ? 0xff34635d : RAIL);
        g.fill(x, y, x + w, y + 1, TEAL);
        g.renderItem(stack, x + w / 2 - 8, y + 4);
        Component name = stack.getHoverName();
        fitted(g, name, x + Math.max(2, (w - font.width(name)) / 2), y + 23, w - 4, WHITE);
        fitted(g, Component.literal(label), x + Math.max(2, (w - font.width(label)) / 2), y + 36, w - 4, TEAL);
        return over;
    }

    private void scrollbar(GuiGraphics g, int x, int y, int length, int offset, int total, int shown, int color) {
        if (total <= shown || length <= 0) return;
        int thumb = Math.max(7, length * shown / total);
        int start = y + (length - thumb) * offset / (total - shown);
        g.fill(x, start, x + 2, start + thumb, color);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!settings && button == 0 && x < railWidth && y >= LIST_TOP && y < LIST_TOP + rows * ROW) {
            int row = listScroll + (int)(y - LIST_TOP) / ROW;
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
        if (settings || y < 79) return super.mouseScrolled(x, y, horizontal, vertical);
        if (x < railWidth) listScroll = Math.clamp(listScroll - (int)Math.signum(vertical), 0, Math.max(0, visibleNodes.size() - rows));
        else detailScroll = Math.clamp(detailScroll - (int)(vertical * 18), 0, Math.max(0, bodyHeight - (height - 115)));
        return true;
    }
}
