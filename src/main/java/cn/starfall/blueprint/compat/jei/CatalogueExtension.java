package cn.starfall.blueprint.compat.jei;

import cn.starfall.blueprint.*;
import java.util.*;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.*;

/** Uses actual shaped cells; flattened getIngredients() loses the pattern and empty cells. */
final class CatalogueExtension implements ICraftingCategoryExtension<CatalogueCraftingRecipe> {
    public boolean isHandled(RecipeHolder<CatalogueCraftingRecipe> holder) { return CatalogueContent.isRecipeEnabled(CatalogueContent.recipe(holder.value().id)); }
    private boolean shaped(RecipeHolder<CatalogueCraftingRecipe> holder) {
        return CatalogueContent.recipe(holder.value().id).getAsJsonObject("craft").get("mode").getAsString().startsWith("定形");
    }
    public int getWidth(RecipeHolder<CatalogueCraftingRecipe> holder) { return shaped(holder) ? 3 : 0; }
    public int getHeight(RecipeHolder<CatalogueCraftingRecipe> holder) { return shaped(holder) ? 3 : 0; }
    public void setRecipe(RecipeHolder<CatalogueCraftingRecipe> holder, IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
        var definition = CatalogueContent.recipe(holder.value().id);
        List<Ingredient> ingredients = new ArrayList<>();
        if (shaped(holder)) for (var cell : definition.getAsJsonObject("craft").getAsJsonArray("cells"))
            ingredients.add(cell.isJsonNull() ? Ingredient.EMPTY : StarfallJeiPlugin.ingredient(CatalogueContent.key(cell)));
        else for (var in : definition.getAsJsonArray("inputs")) for (int i = 0; i < CatalogueContent.qty(in); i++) ingredients.add(StarfallJeiPlugin.ingredient(CatalogueContent.key(in)));
        var inputs = ingredients.stream().map(ingredient -> Arrays.stream(ingredient.getItems()).map(stack -> {
            var copy = stack.copy();
            if (copy.is(StarfallBlueprint.CRYSTAL.get())) copy.set(StarfallBlueprint.BATCH.get(), MaterialBatch.crystal(58));
            return copy;
        }).toList()).toList();
        grid.createAndSetInputs(builder, inputs, getWidth(holder), getHeight(holder));
        grid.createAndSetOutputs(builder, List.of(holder.value().getResultItem(Minecraft.getInstance().level.registryAccess())))
                .addRichTooltipCallback((slot, tooltip) -> {
                    for (String key : List.of("quality", "note")) if (definition.has(key) && !definition.get(key).getAsString().isBlank())
                        tooltip.add(Component.literal(definition.get(key).getAsString()));
                });
    }
}
