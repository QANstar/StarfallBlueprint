package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

/** Ordinary shaped crafting, with only the predecessor's tuning carried to the new chassis. */
final class BlackDogUpgradeRecipe extends ShapedRecipe {
    private BlackDogUpgradeRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(),recipe.category(),recipe.pattern,recipe.getResultItem(RegistryAccess.EMPTY),recipe.showNotification());
    }
    @Override public RecipeSerializer<?> getSerializer() { return Lingchuan.UPGRADE.get(); }
    @Override public ItemStack assemble(CraftingInput input,HolderLookup.Provider registries) {
        var result=super.assemble(input,registries);
        var part=Lingchuan.module(result);
        if (part==null || !part.ability().isEmpty() || part.tier()<2 || part.tier()>4) return ItemStack.EMPTY;
        var previous=input.getItem(1,1);
        if (!previous.is(CatalogueContent.item(Lingchuan.baseKey(part.slot(),part.tier()-1)))) return ItemStack.EMPTY;
        BlackDogTuning.inherit(previous,result);
        return result;
    }

    @Override public net.minecraft.core.NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remaining=super.getRemainingItems(input);
        // Only the lower socket is a reusable calibration core. The centre is always consumed.
        var part=Lingchuan.module(getResultItem(RegistryAccess.EMPTY));
        if (part!=null && part.tier()==4 && part.slot()!=2) {
            remaining.set(7,input.getItem(1,2).copyWithCount(1));
        }
        return remaining;
    }

    static final class Serializer implements RecipeSerializer<BlackDogUpgradeRecipe> {
        @Override public MapCodec<BlackDogUpgradeRecipe> codec() {
            return SHAPED_RECIPE.codec().xmap(BlackDogUpgradeRecipe::new,r->r);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf,BlackDogUpgradeRecipe> streamCodec() {
            return SHAPED_RECIPE.streamCodec().map(BlackDogUpgradeRecipe::new,r->r);
        }
    }
}
