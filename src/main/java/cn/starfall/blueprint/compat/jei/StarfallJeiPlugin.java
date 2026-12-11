package cn.starfall.blueprint.compat.jei;

import cn.starfall.blueprint.*;
import com.google.gson.*;
import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.fluids.FluidStack;
import static mezz.jei.api.recipe.RecipeIngredientRole.*;
import static cn.starfall.blueprint.compat.jei.ProcessDisplay.Slot;

/** JEI discovers this client-only optional entry point; common code never references JEI classes. */
@JeiPlugin
public final class StarfallJeiPlugin implements IModPlugin {
    public StarfallJeiPlugin() {
        if (Boolean.getBoolean("starfall.jeiCheck")) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(JeiIntegrationCheck::bootstrap);
    }
    private static final List<String> STATIONS = List.of("special_crafting", "autocrafter", "alloy_furnace", "prep",
            "press", "crusher", "quarry", "refiner", "recycler", "bio_processor", "plant_cultivator", "phase_extractor",
            "lc_alloy_forge", "lc_parts_fabricator", "lc_armor_assembler", "best_workbench", "hj_assembly",
            "pump", "dew", "rain_collector");
    private static final Map<String, RecipeType<ProcessDisplay>> TYPES = new LinkedHashMap<>();
    static { for (String station : STATIONS) TYPES.put(station, RecipeType.create(StarfallBlueprint.ID, station, ProcessDisplay.class)); }
    public ResourceLocation getPluginUid() { return id("jei"); }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(StarfallBlueprint.ID, path.toLowerCase(Locale.ROOT)); }
    private static ItemStack station(String key) {
        return key.equals("special_crafting") ? new ItemStack(Items.CRAFTING_TABLE)
                : key.equals("hj_assembly") ? Haijia.stack("hj_assembler", 1) : CatalogueContent.stack(key, 1);
    }
    public void registerCategories(IRecipeCategoryRegistration registration) {
        TYPES.forEach((key, type) -> registration.addRecipeCategories(new ProcessCategory(type, station(key), registration.getJeiHelpers().getGuiHelper())));
    }
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        TYPES.forEach((key, type) -> registration.addRecipeCatalyst(station(key), type));
        registration.addRecipeCatalyst(CatalogueContent.item("autocrafter"), RecipeTypes.CRAFTING);
        registration.addRecipeCatalyst(CatalogueContent.item("auto_furnace"), RecipeTypes.SMELTING);
        registration.addRecipeCatalyst(CatalogueContent.item("auto_blast_furnace"), RecipeTypes.BLASTING);
        registration.addRecipeCatalyst(CatalogueContent.item("auto_smoker"), RecipeTypes.SMOKING);
        registration.addRecipeCatalyst(CatalogueContent.item("auto_stonecutter"), RecipeTypes.STONECUTTING);
        registration.addRecipeCatalyst(CatalogueContent.item("auto_smith"), RecipeTypes.SMITHING);
        registration.addRecipeCatalyst(CatalogueContent.item("auto_brewer"), RecipeTypes.BREWING);
        registration.addRecipeCatalyst(CatalogueContent.item("g01"), RecipeTypes.FUELING);
    }
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(cn.starfall.blueprint.client.IndustryScreen.class, new mezz.jei.api.gui.handlers.IGuiContainerHandler<cn.starfall.blueprint.client.IndustryScreen>() {
            public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(cn.starfall.blueprint.client.IndustryScreen screen) {
                var areas = new ArrayList<net.minecraft.client.renderer.Rect2i>();
                if (MachineUpgrades.supports(screen.getMenu().kind())) areas.add(new net.minecraft.client.renderer.Rect2i(screen.getGuiLeft()-68, screen.getGuiTop(), 68, 160));
                if (screen.getMenu().kind().equals("autocrafter")) areas.add(new net.minecraft.client.renderer.Rect2i(screen.getGuiLeft()+184, screen.getGuiTop(), 140, 142));
                return areas;
            }
            public Collection<mezz.jei.api.gui.handlers.IGuiClickableArea> getGuiClickableAreas(cn.starfall.blueprint.client.IndustryScreen screen, double x, double y) {
                String kind = screen.getMenu().kind();
                var type = switch (kind) {
                    case "auto_furnace" -> RecipeTypes.SMELTING;
                    case "auto_blast_furnace" -> RecipeTypes.BLASTING;
                    case "auto_smoker" -> RecipeTypes.SMOKING;
                    case "auto_brewer" -> RecipeTypes.BREWING;
                    case "auto_smith" -> RecipeTypes.SMITHING;
                    case "auto_stonecutter" -> RecipeTypes.STONECUTTING;
                    default -> TYPES.get(kind);
                };
                if (type == null) return List.of();
                return List.of(mezz.jei.api.gui.handlers.IGuiClickableArea.createBasic(8,106,160,5,
                        kind.equals("autocrafter") ? new RecipeType<?>[]{type, RecipeTypes.CRAFTING} : new RecipeType<?>[]{type}));
            }
        });
        registration.addRecipeClickArea(cn.starfall.blueprint.client.BestWorkbenchScreen.class, 10, 7, 160, 10, TYPES.get("best_workbench"));
    }
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        registration.getCraftingCategory().addExtension(CatalogueCraftingRecipe.class, new CatalogueExtension());
    }
    public void registerRecipes(IRecipeRegistration registration) {
        var level = Objects.requireNonNull(Minecraft.getInstance().level, "JEI recipes require a client world");
        Map<String, List<ProcessDisplay>> displays = new LinkedHashMap<>();
        STATIONS.forEach(key -> displays.put(key, new ArrayList<>()));
        for (var holder : level.getRecipeManager().getRecipes()) {
            var recipe = holder.value();
            if (recipe instanceof AlloyRecipe alloy) {
                add(displays, "alloy_furnace", holder.id().getPath(), List.of(counted(alloy.base(), alloy.baseCount()), counted(alloy.additive(), alloy.additiveCount())),
                        List.of(Slot.item(alloy.result(), OUTPUT)), 0, alloy.duration() / 20.0, "使用完整材料（质量100%）；燃料放入独立燃料槽。");
            } else if (recipe instanceof BulkCraftingRecipe bulk) {
                add(displays, "autocrafter", holder.id().getPath(), bulk.inputs().stream().map(in -> counted(in.ingredient(), in.count())).toList(),
                        List.of(Slot.item(bulk.result(), OUTPUT)), 4000, 2, "按库存总量扣料，不受九宫格限制；放入产物样品并选择配方。数量可大于单堆叠上限。");
            } else if (recipe instanceof BasicCrystalRecipe || recipe instanceof RainCollectorRecipe || recipe instanceof WholeSubstrateRecipe) {
                crafting(displays, holder);
            } else if (recipe instanceof ReinforcedRepairRecipe repair) {
                for (Item item : BuiltInRegistries.ITEM) {
                    var first = new ItemStack(item);
                    if (!first.isDamageableItem()) continue;
                    first.setDamageValue(Math.max(1, first.getMaxDamage() * 3 / 4));
                    if (item instanceof PickaxeItem || item == Items.SHIELD)
                        Reinforcement.resize(first, first.copy(), 20, Reinforcement.baseDurability(first));
                    var second = first.copy();
                    var input = CraftingInput.of(2,1,List.of(first,second));
                    if (!repair.matches(input,level)) continue;
                    add(displays,"special_crafting","repair/"+BuiltInRegistries.ITEM.getKey(item).toString().replace(':','/'),
                            List.of(Slot.item(first,INPUT),Slot.item(second,INPUT)),List.of(Slot.item(repair.assemble(input,level.registryAccess()),OUTPUT)),0,0,
                            "两个同种可损耗物品在工作台无序修复：合并剩余耐久并加5%基础耐久；保留较强的强化等级，原版规则移除非诅咒附魔。图示耐久为示例，实际结果随输入变化。");
                }
            }
        }
        for (var definition : CatalogueContent.RECIPES.values()) {
            String key = string(definition, "station"), recipeId = string(definition, "id");
            if (!CatalogueContent.isRecipeEnabled(definition) || !displays.containsKey(key)
                    || Set.of("alloy_furnace", "autocrafter", "phase_extractor").contains(key) || recipeId.equals("PC-R01")) continue;
            // Ore processing uses component-aware actual yields below, not the historical catalogue example.
            if (recipeId.equals("PC-R02")) continue;
            List<Slot> inputs = jsonSlots(definition.getAsJsonArray("inputs"), false);
            for (var tool : definition.getAsJsonArray("tools")) inputs.add(Slot.item(CatalogueContent.stack(tool.getAsString(), 1), CATALYST));
            if (definition.has("resonance_base")) inputs.add(Slot.item(CatalogueContent.stack(string(definition, "resonance_base"), 4), CATALYST));
            String notes = string(definition, "name") + "\n" + string(definition, "quality") + "\n" + string(definition, "note");
            if (key.equals("quarry")) notes += "\n四块同种基底保留；进阶矿物需安装广谱共振组件。时运／精准采集组件会改变产出。";
            List<Slot> outputs = jsonSlots(definition.getAsJsonArray("outputs"), true);
            if (recipeId.equals("BIO-R01")) {
                outputs = new ArrayList<>(List.of(fluid("bio", 1000, true), fluid("returnwater", 1000, true)));
                notes += "\n原木也可替换为4小麦、4胡萝卜或4马铃薯；回流水可抵扣本批用水。";
            }
            add(displays, key, recipeId, inputs, outputs, definition.get("energy").getAsLong(), definition.get("seconds").getAsDouble(), notes);
        }
        cultivation(displays);
        condensation(displays);
        assemblies(displays);
        displays.forEach((key, recipes) -> registration.addRecipes(TYPES.get(key), recipes));
        registration.addItemStackInfo(CatalogueContent.stack("autocrafter", 1), net.minecraft.network.chat.Component.literal("兼容工作台配方及批量合成。放入产物样品，选择对应配方；每批基础消耗4000 XH、40刻。JEI仅展示配方，机器仍按服务端规则检查材料与品质。"));
        registration.addItemStackInfo(CatalogueContent.stack("g01", 1), net.minecraft.network.chat.Component.literal("使用原版／NeoForge燃烧API认可的燃料；每燃烧刻产生200 XH，以500 XH/t输出。煤／木炭每件320000 XH；岩浆桶4000000 XH并返还空桶。"));
        registration.addItemStackInfo(CatalogueContent.stack("g05", 1), net.minecraft.network.chat.Component.literal("每1 mB生辉燃料发电1000 XH，最多消耗2 mB/t，输出2000 XH/t。"));
    }
    public void onRuntimeAvailable(mezz.jei.api.runtime.IJeiRuntime runtime) {
        if (Boolean.getBoolean("starfall.jeiCheck")) JeiIntegrationCheck.start(runtime, TYPES);
    }
    private static String string(JsonObject json, String key) { return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : ""; }
    static Ingredient ingredient(String key) {
        return switch (key) {
            case "plank" -> Ingredient.of(ItemTags.PLANKS);
            case "log" -> Ingredient.of(ItemTags.LOGS);
            case "wool" -> Ingredient.of(ItemTags.WOOL);
            case "coal" -> Ingredient.of(Items.COAL, Items.CHARCOAL);
            default -> Ingredient.of(CatalogueContent.item(key));
        };
    }
    private static Slot counted(Ingredient ingredient, int count) {
        return Slot.items(Arrays.stream(ingredient.getItems()).map(s -> s.copyWithCount(count)).toList(), INPUT);
    }
    private static Slot fluid(String key, int amount, boolean output) {
        return Slot.fluid(new FluidStack(CatalogueFluids.fluid(key), amount), output ? OUTPUT : INPUT);
    }
    private static List<Slot> jsonSlots(JsonArray array, boolean output) {
        List<Slot> result = new ArrayList<>();
        for (var entry : array) {
            String key = CatalogueContent.key(entry); int count = CatalogueContent.qty(entry);
            if (key.equals("power")) continue;
            if (key.equals("water") || CatalogueContent.FLUID_KEYS.contains(key)) result.add(fluid(key, count, output));
            else if (key.equals("water_source")) result.add(Slot.item(new ItemStack(Items.WATER_BUCKET), CATALYST));
            else if (output) result.add(Slot.item(CatalogueContent.stack(key, count), OUTPUT));
            else result.add(counted(ingredient(key), count));
        }
        return result;
    }
    private static List<Slot> costs(Map<String, Integer> costs) {
        return costs.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(e -> counted(ingredient(e.getKey()), e.getValue())).toList();
    }
    private static void add(Map<String, List<ProcessDisplay>> displays, String station, String path, List<Slot> inputs, List<Slot> outputs, long energy, double seconds, String notes) {
        displays.get(station).add(new ProcessDisplay(id("/jei/" + station + "/" + path), List.copyOf(inputs), List.copyOf(outputs), energy, seconds, notes, 0));
    }
    private static void cultivation(Map<String, List<ProcessDisplay>> displays) {
        for (Item sample : PlantCultivation.samples()) {
            var profile = PlantCultivation.profile(new ItemStack(sample)).orElseThrow();
            add(displays, "plant_cultivator", BuiltInRegistries.ITEM.getKey(sample).getPath(), List.of(
                    Slot.items(profile.environments().stream().map(ItemStack::new).toList(), CATALYST),
                    Slot.item(new ItemStack(sample), CATALYST), fluid("water", 250, false)),
                    profile.outputs().stream().map(s -> Slot.item(s, OUTPUT)).toList(), 8000, 20, "环境方块与植物样本永久保留，仅消耗水和电。环境放第一槽，样本放第二槽。");
        }
    }
    private static void condensation(Map<String, List<ProcessDisplay>> displays) {
        for (var route : Map.of("phase_matrix_meteor", "ore", "phase_matrix_rutile", "rutile", "phase_matrix_borate", "borate").entrySet()) {
            var output = CatalogueContent.stack(route.getValue(), 1);
            if (route.getValue().equals("ore")) output.set(StarfallBlueprint.BATCH.get(), MaterialBatch.ore(12, 58));
            add(displays, "phase_extractor", route.getKey(), List.of(Slot.item(CatalogueContent.stack(route.getKey(), 4), CATALYST), fluid("water", 500, false)),
                    List.of(Slot.item(output, OUTPUT)), 80000, 20, "完整2×2×2相核凝矿阵；下层四格正下方各放一块同种专用基底，永久保留。不消耗世界矿源或工具。");
        }
        for (int grade : List.of(6, 12, 24)) {
            var ore = new ItemStack(StarfallBlueprint.RAW.get()); ore.set(StarfallBlueprint.BATCH.get(), MaterialBatch.ore(grade, 58));
            var crystal = new ItemStack(StarfallBlueprint.CRYSTAL.get(), MaterialBatch.ore(grade, 58).crystalCount());
            crystal.set(StarfallBlueprint.BATCH.get(), MaterialBatch.crystal(56));
            var tail = new ItemStack(StarfallBlueprint.TAILINGS.get()); tail.set(StarfallBlueprint.BATCH.get(), MaterialBatch.tailings(grade));
            add(displays, "prep", "ore_" + grade, List.of(Slot.item(ore, INPUT), fluid("water", 250, false)),
                    List.of(Slot.item(crystal, OUTPUT), Slot.item(tail, OUTPUT)), 40000, 10, "原矿品位" + grade + "%；完整度≥22、无污染。晶料完整度=原矿完整度−2；产量按真实品位计算。可使用煤／木炭供能。");
        }
    }
    private static void crafting(Map<String, List<ProcessDisplay>> displays, RecipeHolder<?> holder) {
        var recipe = (CraftingRecipe) holder.value();
        var layout = ((AutomaticCraftingLayout) recipe).automaticCraftingLayout();
        // Each concrete tool is a separate display, so every reinforced result is searchable.
        List<ItemStack> tools = recipe instanceof BasicCrystalRecipe && holder.id().getPath().contains("reinforce")
                ? Arrays.asList(layout.ingredients().getFirst().getItems()) : List.of(ItemStack.EMPTY);
        for (var tool : tools) {
            List<ItemStack> representative = new ArrayList<>(); List<Slot> inputs = new ArrayList<>();
            for (int i = 0; i < layout.ingredients().size(); i++) {
                var ingredient = layout.ingredients().get(i);
                List<ItemStack> alternatives = new ArrayList<>(Arrays.asList(ingredient.getItems()));
                if (i == 0 && !tool.isEmpty()) alternatives = new ArrayList<>(List.of(tool.copy()));
                for (var stack : alternatives) {
                    if (stack.is(StarfallBlueprint.CRYSTAL.get())) stack.set(StarfallBlueprint.BATCH.get(), MaterialBatch.crystal(58));
                    if (i == 0 && holder.id().getPath().contains("reinforce_composite")) Reinforcement.resize(stack, stack.copy(), 20, Reinforcement.baseDurability(stack));
                }
                inputs.add(Slot.items(alternatives, INPUT));
                representative.add(alternatives.isEmpty() ? ItemStack.EMPTY : alternatives.getFirst());
            }
            var output = recipe.assemble(CraftingInput.of(layout.width(), layout.height(), representative), Minecraft.getInstance().level.registryAccess());
            if (output.isEmpty()) continue;
            String suffix = tool.isEmpty() ? "" : "/" + BuiltInRegistries.ITEM.getKey(tool.getItem()).toString().replace(':', '/');
            displays.get("special_crafting").add(new ProcessDisplay(id("/jei/crafting/" + holder.id().getPath() + suffix), inputs,
                    List.of(Slot.item(output, OUTPUT)), 0, 0, "按图在工作台合成；晶料须为Q0。强化保留原工具数据；复合强化须使用已完成20%加固的镐。集雨器继承储水罐中的水；基板使用完整铜板。", layout.width()));
        }
    }
    private static void assemblies(Map<String, List<ProcessDisplay>> displays) {
        for (var r : BestMechAssembly.RECIPES) {
            var inputs = new ArrayList<>(costs(r.cost()));
            if (r.output().equals("best_universal_mech")) {
                inputs.add(Slot.item(CatalogueContent.stack("best_mech", 1), INPUT));
                inputs.add(Slot.item(CatalogueContent.stack("best_combat_mech", 1), INPUT));
            }
            add(displays, "best_workbench", r.output(), inputs, List.of(Slot.item(CatalogueContent.stack(r.output(), 1), OUTPUT)), 0, 0,
                    "装配台从玩家背包扣料；工具须完好且未储能。融合需要隔离、存活、货舱已清空的两台基础机；继承规则以工位预览为准。");
        }
        Map<Integer,String> basic = Map.ofEntries(Map.entry(2,"best_frame"), Map.entry(3,"best_cutter"), Map.entry(6,"best_service_kit"), Map.entry(9,"best_stride_module"),
                Map.entry(14,"best_diagnostic_tool"), Map.entry(18,"best_mech"), Map.entry(19,"best_mech_radiator"), Map.entry(20,"best_mech_drive"),
                Map.entry(21,"best_mech_drill_arm"), Map.entry(22,"best_mech_excavator_arm"), Map.entry(23,"best_mech_reinforced_body"),
                Map.entry(24,"best_mech_generator_core"), Map.entry(25,"best_mech_cruise_wheels"), Map.entry(27,"best_mech_heavy_drill_arm"), Map.entry(28,"best_mech_heavy_excavator_arm"));
        basic.forEach((action, output) -> add(displays, "best_workbench", output, costs(BestEngineering.cost(action)), List.of(Slot.item(CatalogueContent.stack(output, 1), OUTPUT)), 0, 0, "在工务装配台确认操作，材料从玩家背包扣除。"));
        for (int index = 0; index < BestMechAssembly.MODULES.size(); index++) {
            String module = BestMechAssembly.MODULES.get(index);
            String mech = index < 3 ? "best_mech" : index < 6 ? "best_combat_mech" : "best_universal_mech";
            var plain = CatalogueContent.stack(mech,1);
            var upgraded = plain.copy(); var state = BestMechItem.state(upgraded); state.putInt("UpgradeMask",1<<index); BestMechItem.setState(upgraded,state);
            add(displays,"best_workbench","install/"+module,List.of(Slot.item(plain,INPUT),Slot.item(CatalogueContent.stack(module,1),INPUT)),
                    List.of(Slot.item(upgraded,OUTPUT)),0,0,"主手持隔离、存活的收纳机甲，在工务装配台安装对应组件；组件须完好且未储能。保留其他已装组件。可在工位拆回；先清空超出拆卸后容量的货舱，并降低超额储能。");
            add(displays,"best_workbench","remove/"+module,List.of(Slot.item(upgraded,INPUT)),List.of(Slot.item(plain,OUTPUT),Slot.item(CatalogueContent.stack(module,1),OUTPUT)),0,0,
                    "主手持已安装该组件的隔离机甲，在工务装配台拆回。保留其他组件；超出容量的货舱与储能须先处理。机体生命按实际规则调整。");
        }
        for (var r : OrbitalMenu.RECIPES) add(displays, "hj_assembly", r.output(), costs(r.inputs()), List.of(Slot.item(Haijia.stack(r.output(), 1), OUTPUT)), r.energy(), 0, "完整织星装配台；材料从玩家背包扣除，电力由装配台提供。");
        for (var m : Lingchuan.MODULES) add(displays, "lc_parts_fabricator", m.key(), costs(Map.of("laminar_alloy", m.alloy(), "laminar_crystal", m.tier(), "board", m.tier())),
                List.of(Slot.item(CatalogueContent.stack(m.key(), 1), OUTPUT)), m.power(), 0, "完整部件制造机；材料从玩家背包扣除。");
        add(displays, "lc_parts_fabricator", "blackdog_fire_control", costs(Map.of("laminar_alloy",2,"board",2,"minecraft:redstone",4)), List.of(Slot.item(CatalogueContent.stack("blackdog_fire_control",1), OUTPUT)),10000,0,"在部件制造机制造。");
        add(displays, "lc_alloy_forge", "laminar_crystal", costs(Map.of("common",4,"minecraft:quartz",4,"minecraft:amethyst_shard",2)), List.of(Slot.item(CatalogueContent.stack("laminar_crystal",2), OUTPUT)),10000,0,"完整层相合金炉；材料从玩家背包扣除。");
        add(displays, "lc_alloy_forge", "laminar_alloy", costs(Map.of("laminar_crystal",2,"minecraft:netherite_ingot",1,"steel",4)), List.of(Slot.item(CatalogueContent.stack("laminar_alloy",4), OUTPUT)),40000,0,"完整层相合金炉；材料从玩家背包扣除。");
        List<Slot> bases = new ArrayList<>();
        for (int part = 0; part < 8; part++) {
            final int slot = part;
            bases.add(Slot.items(Lingchuan.MODULES.stream().filter(m -> m.slot() == slot && m.ability().isEmpty()).map(m -> CatalogueContent.stack(m.key(),1)).toList(), INPUT));
        }
        add(displays, "lc_armor_assembler", "blackdog_watch", bases, List.of(Slot.item(CatalogueContent.stack("blackdog_watch",1), OUTPUT)),10000,0,"八部位基底各一件放对应槽位，机体与核心须兼容；可额外放入功能组件（最多12件），满足接口容量及冲突规则。输出腕表保存装配内容；更换部件5000 XH，拆回组件1000 XH。");
    }
}
