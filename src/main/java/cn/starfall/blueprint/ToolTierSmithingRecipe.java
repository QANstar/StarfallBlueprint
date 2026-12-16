package cn.starfall.blueprint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.Level;

/** Smithing table upgrade recipe for mod tools, light frames and mech engineering arms (Diamond & Netherite). */
public final class ToolTierSmithingRecipe implements SmithingRecipe {
    private final int targetTier;

    public ToolTierSmithingRecipe(int targetTier) {
        this.targetTier = Math.clamp(targetTier, ToolTierUpgrades.DIAMOND, ToolTierUpgrades.NETHERITE);
    }

    public int targetTier() { return targetTier; }

    @Override
    public boolean isTemplateIngredient(ItemStack stack) {
        return targetTier == ToolTierUpgrades.DIAMOND
                ? stack.is(CatalogueContent.item("head"))
                : stack.is(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
    }

    @Override
    public boolean isBaseIngredient(ItemStack stack) {
        return ToolTierUpgrades.canUpgradeTo(stack, targetTier);
    }

    @Override
    public boolean isAdditionIngredient(ItemStack stack) {
        return targetTier == ToolTierUpgrades.DIAMOND
                ? stack.is(Items.DIAMOND)
                : stack.is(Items.NETHERITE_INGOT);
    }

    @Override
    public boolean matches(SmithingRecipeInput input, Level level) {
        return isTemplateIngredient(input.template())
                && isBaseIngredient(input.base())
                && isAdditionIngredient(input.addition());
    }

    @Override
    public ItemStack assemble(SmithingRecipeInput input, HolderLookup.Provider provider) {
        return ToolTierUpgrades.upgrade(input.base(), targetTier);
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider provider) {
        ItemStack sample = CatalogueContent.stack("best_cutter", 1);
        ToolTierUpgrades.applyTier(sample, targetTier);
        return sample;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return StarfallBlueprint.TOOL_TIER_SMITHING_RECIPE.get();
    }

    public static final class Serializer implements RecipeSerializer<ToolTierSmithingRecipe> {
        private static final MapCodec<ToolTierSmithingRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                Codec.INT.fieldOf("target_tier").forGetter(ToolTierSmithingRecipe::targetTier)
        ).apply(inst, ToolTierSmithingRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, ToolTierSmithingRecipe> STREAM_CODEC =
                ByteBufCodecs.VAR_INT.map(ToolTierSmithingRecipe::new, ToolTierSmithingRecipe::targetTier).cast();

        @Override public MapCodec<ToolTierSmithingRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, ToolTierSmithingRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
