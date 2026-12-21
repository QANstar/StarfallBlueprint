package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(StarfallBlueprint.ID)
@PrefixGameTestTemplate(false)
public final class RecipeSyncGameTests {
    @GameTest(template = "empty")
    public static void loginRecipePacketRoundTrip(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager().getRecipes();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            ClientboundUpdateRecipesPacket.STREAM_CODEC.encode(buffer, new ClientboundUpdateRecipesPacket(recipes));
            var decoded = ClientboundUpdateRecipesPacket.STREAM_CODEC.decode(buffer);
            h.assertTrue(decoded.getRecipes().size() == recipes.size(), "All login recipes must survive network sync");
            h.assertTrue(!buffer.isReadable(), "Recipe packet must be fully consumed");
            var smithing = decoded.getRecipes().stream()
                    .filter(recipe -> recipe.id().equals(ResourceLocation.withDefaultNamespace("netherite_pickaxe_smithing")))
                    .findFirst().orElseThrow().value();
            h.assertTrue(smithing instanceof ReinforcedSmithingRecipe, "Client must receive the reinforced smithing recipe");
            ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
            pickaxe.set(StarfallBlueprint.REINFORCED.get(), true);
            pickaxe.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 1873);
            pickaxe.setDamageValue(120);
            var input = new SmithingRecipeInput(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE),
                    pickaxe, new ItemStack(Items.NETHERITE_INGOT));
            var result = ((ReinforcedSmithingRecipe) smithing).assemble(input, h.getLevel().registryAccess());
            h.assertTrue(result.is(Items.NETHERITE_PICKAXE) && result.getMaxDamage() == 2437
                    && result.getDamageValue() == 157, "Synced recipe must preserve reinforced smithing behavior");
            h.succeed();
        } finally {
            buffer.release();
        }
    }

    private static ItemStack sampleFor(Ingredient ingredient) {
        if (ingredient.isEmpty()) return ItemStack.EMPTY;
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0) return ItemStack.EMPTY;
        ItemStack stack = items[0].copyWithCount(1);
        if (stack.is(StarfallBlueprint.CRYSTAL.get())) {
            stack.set(StarfallBlueprint.BATCH.get(), MaterialBatch.crystal(100));
            stack.set(CatalogueContent.QUALITY.get(), new MaterialQuality(90, 100, 0, 0, true, "common"));
        } else if (CatalogueContent.matches("anima_basic", stack)) {
            stack.set(CatalogueContent.QUALITY.get(), new MaterialQuality(90, 100, 0, 0, true, "anima"));
        }
        return stack;
    }

    private static boolean ingredientsOverlap(Ingredient a, Ingredient b) {
        if (a.isEmpty() || b.isEmpty()) return false;
        for (ItemStack s : a.getItems()) if (b.test(s)) return true;
        for (ItemStack s : b.getItems()) if (a.test(s)) return true;
        return false;
    }

    @GameTest(template = "empty")
    public static void noRecipeConflictsWithVanillaOrSelf(GameTestHelper h) {
        var level = h.getLevel();
        var manager = level.getRecipeManager();
        List<String> conflicts = new ArrayList<>();

        // 1. Vanilla clay_ball smelting must still produce vanilla brick (regression guard for ceramic).
        var clayMatches = manager.getRecipesFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(Items.CLAY_BALL)), level);
        h.assertTrue(clayMatches.size() == 1 && clayMatches.getFirst().value().getResultItem(level.registryAccess()).is(Items.BRICK),
                "Smelting clay_ball must resolve uniquely to minecraft:brick; got " + clayMatches.stream().map(r -> r.id().toString()).toList());

        // 2. Cooking recipes (smelting, blasting, smoking, campfire) must never collide with vanilla or another mod recipe.
        for (RecipeType<? extends AbstractCookingRecipe> type : List.of(
                RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING, RecipeType.CAMPFIRE_COOKING)) {
            var all = manager.getAllRecipesFor(type);
            for (var modHolder : all) {
                if (!modHolder.id().getNamespace().equals(StarfallBlueprint.ID)) continue;
                var ingredients = modHolder.value().getIngredients();
                if (ingredients.isEmpty()) continue;
                Ingredient modIng = ingredients.getFirst();
                for (var other : all) {
                    if (other.id().equals(modHolder.id())) continue;
                    if (other.value().getIngredients().isEmpty()) continue;
                    if (ingredientsOverlap(modIng, other.value().getIngredients().getFirst())) {
                        conflicts.add(type + ": " + modHolder.id() + " <-> " + other.id());
                    }
                }
            }
        }

        // 3. Alloy furnace recipes must not overlap each other.
        var alloys = manager.getAllRecipesFor(StarfallBlueprint.ALLOY_TYPE.get());
        for (int i = 0; i < alloys.size(); i++) {
            var a = alloys.get(i);
            for (int j = i + 1; j < alloys.size(); j++) {
                var b = alloys.get(j);
                if (ingredientsOverlap(a.value().base(), b.value().base())
                        && ingredientsOverlap(a.value().additive(), b.value().additive())) {
                    conflicts.add("alloy: " + a.id() + " <-> " + b.id());
                }
            }
        }

        // 4. Every StarfallBlueprint crafting recipe must resolve uniquely in Minecraft's real RecipeManager.
        int checkedCrafting = 0;
        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!holder.id().getNamespace().equals(StarfallBlueprint.ID)) continue;
            CraftingRecipe recipe = holder.value();
            CraftingInput sample = null;
            if (recipe instanceof ShapedRecipe shaped) {
                List<ItemStack> grid = shaped.getIngredients().stream().map(RecipeSyncGameTests::sampleFor).toList();
                sample = CraftingInput.of(shaped.getWidth(), shaped.getHeight(), grid);
            } else if (recipe instanceof ShapelessRecipe shapeless) {
                List<ItemStack> items = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
                var ings = shapeless.getIngredients();
                for (int i = 0; i < ings.size() && i < 9; i++) items.set(i, sampleFor(ings.get(i)));
                sample = CraftingInput.of(3, 3, items);
            } else if (recipe instanceof CatalogueCraftingRecipe catRecipe) {
                var def = CatalogueContent.recipe(catRecipe.id);
                if (!CatalogueContent.isRecipeEnabled(def)) continue;
                var layout = catRecipe.automaticCraftingLayout();
                List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
                var ings = layout.ingredients();
                for (int i = 0; i < ings.size() && i < 9; i++) grid.set(i, sampleFor(ings.get(i)));
                sample = CraftingInput.of(3, 3, grid);
            }
            if (sample == null) continue;
            checkedCrafting++;
            var matches = manager.getRecipesFor(RecipeType.CRAFTING, sample, level);
            if (matches.size() != 1 || !matches.getFirst().id().equals(holder.id())) {
                conflicts.add("crafting: " + holder.id() + " matched " + matches.stream().map(r -> r.id().toString()).toList());
            }
        }

        h.assertTrue(checkedCrafting > 150, "Expected to verify >150 mod crafting recipes, checked " + checkedCrafting);
        h.assertTrue(conflicts.isEmpty(), "Detected recipe conflicts (" + conflicts.size() + "): " + conflicts);
        h.succeed();
    }
}
