package cn.starfall.blueprint.client;

import cn.starfall.blueprint.Progression;
import cn.starfall.blueprint.StarfallBlueprint;
import java.util.ArrayList;
import java.util.List;
import cn.starfall.blueprint.FieldManualItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Reading content, independent of the former research costs and player knowledge. */
final class ManualArticles {
    record Article(String id, String category, String type, Component title, Component description, ItemStack icon, List<String> related, List<ItemStack> grid) {}

    static List<Article> entries() {
        var articles = new ArrayList<Article>();
        var level = Minecraft.getInstance().level;
        int page = 0;
        for (var chapter : FieldManualItem.CHAPTERS) {
            var icon = new ItemStack(StarfallBlueprint.GUIDE.get());
            var grid = new ArrayList<ItemStack>();
            if (level != null && !chapter.recipe().isEmpty()) {
                var holder = level.getRecipeManager().byKey(StarfallBlueprint.id(chapter.recipe()));
                if (holder.isPresent() && holder.get().value() instanceof ShapedRecipe recipe
                        && recipe.getWidth() == 3 && recipe.getHeight() == 3) {
                    icon = recipe.getResultItem(level.registryAccess());
                    for (var ingredient : recipe.getIngredients()) {
                        var options = ingredient.getItems();
                        grid.add(options.length == 0 ? ItemStack.EMPTY : options[0]);
                    }
                }
            }
            articles.add(new Article("camp:" + page++, "camp", chapter.type(), Component.literal(chapter.title()),
                    Component.literal(chapter.body()), icon, List.of(), List.copyOf(grid)));
        }
        for (var node : Progression.NODES) articles.add(new Article(node.id(), node.category(), nodeType(node.id(), node.category()), node.title(),
                node.description(), node.icon(), node.prerequisites(), List.of()));
        return List.copyOf(articles);
    }
    private static String nodeType(String id, String faction) {
        return switch (id) {
            case "best:basic" -> "guide";
            case "best:drilling", "best:servicing", "best:diagnostics", "best:mobility" -> "gear";
            case "haijia:power" -> "utilities";
            default -> faction.equals("lingchuan") ? "gear" : "vehicles";
        };
    }
    private ManualArticles() {}
}
