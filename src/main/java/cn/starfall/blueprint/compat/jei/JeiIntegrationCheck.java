package cn.starfall.blueprint.compat.jei;

import java.nio.file.*;
import java.util.*;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import cn.starfall.blueprint.*;

/** Opt-in real-client regression fixture, run only in an isolated copied save. */
final class JeiIntegrationCheck {
    private static IJeiRuntime runtime;
    private static Map<String, RecipeType<ProcessDisplay>> types;
    private static int ticks, page, layouts;
    private static int bootstrapTicks;
    static void bootstrap(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null && mc.screen != null && ++bootstrapTicks == 200) {
            com.mojang.logging.LogUtils.getLogger().info("JEI check waiting at screen: {}", mc.screen.getClass().getName());
            Screenshot.grab(mc.gameDirectory, "jei-startup.png", mc.getMainRenderTarget(), message -> {});
        }
    }
    private static final List<String> PAGES = List.of("special_crafting", "alloy_furnace", "prep", "plant_cultivator", "phase_extractor", "best_workbench", "lc_parts_fabricator", "hj_assembly", "autocrafter");
    static void start(IJeiRuntime jei, Map<String, RecipeType<ProcessDisplay>> registeredTypes) {
        runtime = jei; types = registeredTypes;
        NeoForge.EVENT_BUS.addListener(JeiIntegrationCheck::tick);
    }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (runtime == null || mc.level == null || mc.getOverlay() != null || ++ticks < 40) return;
        Path dir = mc.gameDirectory.toPath();
        try {
            require(dir.toAbsolutePath().normalize().endsWith("jei-review"), "Use an isolated jei-review game directory");
            if (layouts == 0) {
                var manager = runtime.getRecipeManager();
                var focuses = runtime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup();
                Set<net.minecraft.resources.ResourceLocation> ids = new HashSet<>();
                Map<String,Integer> counts = new LinkedHashMap<>();
                for (var entry : types.entrySet()) {
                    var category = manager.getRecipeCategory(entry.getValue());
                    require(category != null, "Missing category: " + entry.getKey());
                    var recipes = manager.createRecipeLookup(entry.getValue()).get().toList();
                    require(!recipes.isEmpty() || entry.getKey().equals("autocrafter"), "No visible recipes: " + entry.getKey());
                    counts.put(entry.getKey(), recipes.size());
                    for (var recipe : recipes) {
                        require(ids.add(recipe.id()), "Duplicate display id: " + recipe.id());
                        require(!recipe.outputs().isEmpty(), "Missing output: " + recipe.id());
                        require(recipe.inputs().size() <= 54, "Input layout overflow: " + recipe.id());
                        for (var slot : recipe.outputs()) require(!slot.fluid().isEmpty() || !slot.items().isEmpty() && slot.items().stream().noneMatch(net.minecraft.world.item.ItemStack::isEmpty), "Empty output: " + recipe.id());
                        require(manager.createRecipeLayoutDrawable(category,recipe,focuses).isPresent(), "JEI layout failed: " + recipe.id());
                        layouts++;
                    }
                }
                require(counts.get("phase_extractor") == 3, "All three condensation routes must be indexed");
                require(counts.get("plant_cultivator") == PlantCultivation.samples().size(), "Missing cultivation profiles");
                require(counts.get("lc_parts_fabricator") == Lingchuan.MODULES.size()+1, "Missing Black Dog enhancement previews");
                var bulk = manager.createRecipeLookup(types.get("autocrafter")).get().toList();
                require(bulk.stream().anyMatch(recipe -> recipe.inputs().size() == 54), "Install the 54-slot test datapack fixture");
                require(bulk.stream().flatMap(recipe -> recipe.inputs().stream()).flatMap(slot -> slot.items().stream()).anyMatch(stack -> stack.getCount() == 128), "Counted ingredients must retain amounts above 64");
                var craftingCategory = manager.getRecipeCategory(RecipeTypes.CRAFTING);
                int catalogue = 0;
                for (var holder : manager.createRecipeLookup(RecipeTypes.CRAFTING).get().toList()) {
                    if (holder.value() instanceof CatalogueCraftingRecipe) {
                        require(manager.createRecipeLayoutDrawable(craftingCategory,holder,focuses).isPresent(), "Crafting extension failed: "+holder.id());
                        catalogue++;
                    }
                }
                require(catalogue > 80, "Catalogue crafting recipes were not registered: "+catalogue);
                Files.writeString(dir.resolve("jei-layout-check.txt"), "PASS\nCustom layouts: "+layouts+"\nCatalogue crafting layouts: "+catalogue+"\n"+counts);
                mc.options.pauseOnLostFocus = false;
                mc.options.guiScale().set(2);
                mc.resizeDisplay();
            }
            int phaseTick = (ticks - 40) % 30;
            if (phaseTick == 0 && page < PAGES.size()) {
                runtime.getRecipesGui().showTypes(List.of(types.get(PAGES.get(page))));
            } else if (phaseTick == 20 && page < PAGES.size()) {
                Screenshot.grab(mc.gameDirectory, "jei-"+PAGES.get(page)+".png",mc.getMainRenderTarget(),message -> {});
                page++;
                if (page == PAGES.size()) { Files.writeString(dir.resolve("jei-check-complete.txt"),"PASS: "+layouts+" custom layouts and "+PAGES.size()+" rendered categories"); mc.stop(); }
            }
        } catch (Throwable failure) {
            try { Files.writeString(dir.resolve("jei-check-failed.txt"),failure.toString()); } catch (Exception ignored) {}
            com.mojang.logging.LogUtils.getLogger().error("JEI integration check failed",failure);
            runtime = null;
            mc.stop();
        }
    }
}
