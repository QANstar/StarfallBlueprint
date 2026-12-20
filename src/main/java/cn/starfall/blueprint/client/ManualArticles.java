package cn.starfall.blueprint.client;

import cn.starfall.blueprint.CatalogueContent;
import cn.starfall.blueprint.PlayerManual;
import cn.starfall.blueprint.Progression;
import cn.starfall.blueprint.StarfallBlueprint;
import java.util.ArrayList;
import java.util.List;
import cn.starfall.blueprint.FieldManualItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Reading content, independent of the former research costs and player knowledge. */
final class ManualArticles {
    record Article(String id, String category, String type, Component title, Component description, ItemStack icon,
                   List<String> related, List<ItemStack> grid, List<ItemStack> materials, boolean shaped) {}

    static List<Article> entries() {
        var articles = new ArrayList<Article>();
        var level = Minecraft.getInstance().level;
        int page = 0;
        for (var chapter : FieldManualItem.CHAPTERS) {
            var icon = new ItemStack(switch (page) {
                case 0 -> Items.CRAFTING_TABLE;
                case 5 -> CatalogueContent.stack("cable", 1).getItem();
                case 6 -> Items.IRON_PICKAXE;
                case 10 -> StarfallBlueprint.CRYSTAL.get();
                default -> PlayerManual.ITEM.get();
            });
            var grid = new ArrayList<ItemStack>();
            var materials = new ArrayList<ItemStack>();
            boolean shaped = false;
            if (level != null && !chapter.recipe().isEmpty()) {
                var holder = level.getRecipeManager().byKey(StarfallBlueprint.id(chapter.recipe()));
                if (holder.isPresent() && holder.get().value() instanceof CraftingRecipe recipe
                        && !recipe.getIngredients().isEmpty() && recipe.getIngredients().size() <= 9) {
                    icon = recipe.getResultItem(level.registryAccess());
                    shaped = recipe instanceof net.minecraft.world.item.crafting.ShapedRecipe
                            || recipe instanceof cn.starfall.blueprint.CatalogueCraftingRecipe custom
                            && CatalogueContent.recipe(custom.id).getAsJsonObject("craft").get("mode").getAsString().startsWith("定形");
                    int columns = recipe instanceof net.minecraft.world.item.crafting.ShapedRecipe pattern ? pattern.getWidth() : 3;
                    int cell = 0;
                    for (var ingredient : recipe.getIngredients()) {
                        var options = ingredient.getItems();
                        grid.add(options.length == 0 ? ItemStack.EMPTY : options[0]);
                        if (++cell % columns == 0) for (int i = columns; i < 3; i++) grid.add(ItemStack.EMPTY);
                        if (options.length == 0) continue;
                        var existing = materials.stream().filter(s -> ItemStack.isSameItemSameComponents(s, options[0])).findFirst();
                        if (existing.isPresent()) existing.get().grow(1);
                        else materials.add(options[0].copyWithCount(1));
                    }
                    while (grid.size() < 9) grid.add(ItemStack.EMPTY);
                }
            }
            articles.add(new Article("camp:" + page++, "camp", chapter.type(), Component.literal(chapter.title()),
                    Component.literal(chapter.body()), icon, List.of(), List.copyOf(grid), List.copyOf(materials), shaped));
        }
        for (var node : Progression.NODES) articles.add(new Article(node.id(), node.category(), nodeType(node.id(), node.category()), node.title(),
                node.description(), node.icon(), node.prerequisites(), List.of(), List.of(), false));
        return List.copyOf(articles);
    }
    private static String nodeType(String id, String faction) {
        return switch (id) {
            case "best:basic" -> "gear";
            case "best:drilling", "best:servicing", "best:diagnostics", "best:mobility" -> "gear";
            case "haijia:power" -> "utilities";
            default -> faction.equals("lingchuan") ? "gear" : "vehicles";
        };
    }
    private ManualArticles() {}
}
