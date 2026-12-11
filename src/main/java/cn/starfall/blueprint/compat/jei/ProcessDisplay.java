package cn.starfall.blueprint.compat.jei;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import mezz.jei.api.recipe.RecipeIngredientRole;

/** A display only: never executes transactions or substitutes for server recipes. */
public record ProcessDisplay(ResourceLocation id, List<Slot> inputs, List<Slot> outputs,
                             long energy, double seconds, String notes, int gridWidth) {
    public record Slot(List<ItemStack> items, FluidStack fluid, RecipeIngredientRole role) {
        public static Slot items(List<ItemStack> items, RecipeIngredientRole role) {
            return new Slot(items.stream().map(ItemStack::copy).toList(), FluidStack.EMPTY, role);
        }
        public static Slot item(ItemStack item, RecipeIngredientRole role) { return items(List.of(item), role); }
        public static Slot fluid(FluidStack fluid, RecipeIngredientRole role) { return new Slot(List.of(), fluid.copy(), role); }
    }
}
