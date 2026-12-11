package cn.starfall.blueprint.compat.jei;

import java.util.List;
import mezz.jei.api.gui.builder.*;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class ProcessCategory implements IRecipeCategory<ProcessDisplay> {
    private final RecipeType<ProcessDisplay> type;
    private final Component title;
    private final IDrawable icon;
    public ProcessCategory(RecipeType<ProcessDisplay> type, ItemStack station, IGuiHelper gui) {
        this.type = type;
        title = type.getUid().getPath().equals("special_crafting")
                ? Component.translatable("jei.starfall_blueprint.special_crafting") : station.getHoverName();
        icon = gui.createDrawableIngredient(VanillaTypes.ITEM_STACK, station);
    }
    public RecipeType<ProcessDisplay> getRecipeType() { return type; }
    public Component getTitle() { return title; }
    public IDrawable getIcon() { return icon; }
    public int getWidth() { return 180; }
    private int outputY() {
        int rows = switch (type.getUid().getPath()) { case "autocrafter" -> 6; case "special_crafting" -> 3; default -> 2; };
        return 26 + rows * 18;
    }
    public int getHeight() { return outputY() + 50; }
    public ResourceLocation getRegistryName(ProcessDisplay recipe) { return recipe.id(); }
    public void setRecipe(IRecipeLayoutBuilder builder, ProcessDisplay recipe, IFocusGroup focuses) {
        int columns = recipe.gridWidth() > 0 ? recipe.gridWidth() : 9;
        for (int i = 0; i < recipe.inputs().size(); i++)
            slot(builder, recipe.inputs().get(i), 4 + (i % columns) * 19, 12 + (i / columns) * 18);
        for (int i = 0; i < recipe.outputs().size(); i++)
            slot(builder, recipe.outputs().get(i), 4 + (i % 9) * 19, outputY() + (i / 9) * 19);
    }
    private void slot(IRecipeLayoutBuilder builder, ProcessDisplay.Slot data, int x, int y) {
        var slot = builder.addSlot(data.role(), x, y).setStandardSlotBackground();
        if (!data.fluid().isEmpty()) slot.addFluidStack(data.fluid().getFluid(), data.fluid().getAmount())
                .setFluidRenderer(Math.max(1000, data.fluid().getAmount()), false, 16, 16);
        else slot.addItemStacks(data.items());
        if (data.role() == RecipeIngredientRole.CATALYST)
            slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.starfall_blueprint.retained")));
    }
    public void draw(ProcessDisplay recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable("jei.starfall_blueprint.inputs"), 3, 1, 0x404040, false);
        graphics.drawString(font, Component.translatable("jei.starfall_blueprint.outputs"), 3, outputY()-11, 0x404040, false);
        graphics.drawString(font, Component.translatable("jei.starfall_blueprint.cost", recipe.energy(), recipe.seconds()), 3, outputY()+23, 0x404040, false);
        graphics.drawString(font, Component.translatable("jei.starfall_blueprint.conditions"), 3, outputY()+37, 0x305580, false);
    }
    public void getTooltip(ITooltipBuilder tooltip, ProcessDisplay recipe, IRecipeSlotsView slots, double x, double y) {
        if (y >= outputY()+33) {
            tooltip.addAll(Minecraft.getInstance().font.getSplitter().splitLines(Component.literal(recipe.notes()), 280,
                    net.minecraft.network.chat.Style.EMPTY));
        }
    }
}
