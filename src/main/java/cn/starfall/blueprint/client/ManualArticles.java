package cn.starfall.blueprint.client;

import cn.starfall.blueprint.Fabrication;
import cn.starfall.blueprint.BestMechAssembly;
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
                   List<ItemStack> grid, List<ItemStack> materials, boolean shaped) {}

    static List<Article> entries() {
        var articles = new ArrayList<Article>();
        int page = 0;
        for (var chapter : FieldManualItem.CHAPTERS) {
            var icon = new ItemStack(switch (page) {
                case 0 -> Items.CRAFTING_TABLE;
                case 5 -> CatalogueContent.stack("cable", 1).getItem();
                case 6 -> Items.IRON_PICKAXE;
                case 10 -> StarfallBlueprint.CRYSTAL.get();
                default -> PlayerManual.ITEM.get();
            });
            articles.add(crafting("camp:" + page++, "camp", chapter.type(), Component.literal(chapter.title()),
                    Component.literal(chapter.body()), icon, chapter.recipe()));
        }
        articles.add(crafting(ROUTE.getFirst(), "best", "route", title("0"), description("0"),
                CatalogueContent.stack("best_workbench", 1), "catalogue_best-m01"));
        articles.add(assembly(ROUTE.get(1), "8", "route", "best_industrial_mech", 2));
        articles.add(assembly(ROUTE.get(2), "collector", "route", "best_mech_drill_arm", 21));
        articles.add(assembly(ROUTE.get(3), "17", "route", "best_mech", 18));
        articles.add(assembly("best:drilling", "1", "gear", "best_cutter", 3));
        articles.add(assembly("best:servicing", "5", "gear", "best_service_kit", 6));
        articles.add(assembly("best:diagnostics", "13", "gear", "best_diagnostic_tool", 14));
        // One article per manufactured item, not one per former research prerequisite.
        int action=40;
        for (var recipe : BestMechAssembly.RECIPES) {
            String key = recipe.output();
            int module = BestMechAssembly.MODULES.indexOf(key);
            String id = module >= 0 || key.endsWith("_mech") ? recipe.knowledge() : key.substring("best_".length());
            var icon = CatalogueContent.stack(key, 1);
            var body = description(id).copy().append(spec(Fabrication.ALL.get(action++)));
            if (module >= 6) body.append("\n\n").append(Component.translatable("manual.starfall_blueprint.best.install_final"));
            else if (module >= 0) body.append("\n\n").append(Component.translatable("manual.starfall_blueprint.best.install",
                    CatalogueContent.stack(module < 3 ? "best_mech" : "best_combat_mech", 1).getHoverName()));
            articles.add(new Article("best:" + id, "best", key.endsWith("_mech") ? "vehicles" : "gear",
                    icon.getHoverName(), body, icon, List.of(), materials(recipe.cost()), false));
        }
        for (var node : Progression.NODES) {
            if (node.category().equals("best")) continue;
            String type = node.id().equals("haijia:power") ? "utilities" : node.category().equals("lingchuan") ? "gear" : "vehicles";
            articles.add(new Article(node.id(), node.category(), type, node.title(), node.description(), node.icon(),
                    List.of(), List.of(), false));
        }
        return List.copyOf(articles);
    }

    private static Article crafting(String id, String category, String type, Component title, Component body,
                                    ItemStack icon, String recipeId) {
        var level = Minecraft.getInstance().level;
        var grid = new ArrayList<ItemStack>();
        var materials = new ArrayList<ItemStack>();
        boolean shaped = false;
        if (level != null && !recipeId.isEmpty()) {
            var holder = level.getRecipeManager().byKey(StarfallBlueprint.id(recipeId));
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
        return new Article(id, category, type, title, body, icon, List.copyOf(grid), List.copyOf(materials), shaped);
    }

    static final List<String> ROUTE = List.of("best:basic", "best:mobility", "best:collector", "best:mech_operation");
    private static Component title(String key) { return Component.translatable("manual.starfall_blueprint.best.title." + key); }
    private static Component description(String key) { return Component.translatable("manual.starfall_blueprint.best.description." + key); }
    private static Article assembly(String id, String key, String type, String output, int action) {
        return new Article(id, "best", type, title(key), description(key).copy().append(spec(Fabrication.ALL.get(action))), CatalogueContent.stack(output, 1),
                List.of(), materials(Fabrication.ALL.get(action).cost()), false);
    }
    private static String spec(Fabrication r){return "\n\nT"+r.grade()+" · "+r.seconds()+" s · "+r.watts()+" XH/t · "+r.total()+" XH";}
    private static List<ItemStack> materials(java.util.Map<String, Integer> cost) {
        return cost.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> CatalogueContent.stack(entry.getKey(), entry.getValue())).toList();
    }
    private ManualArticles() {}
}
