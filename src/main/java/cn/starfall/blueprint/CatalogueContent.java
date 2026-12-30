package cn.starfall.blueprint;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.registries.*;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.*;

/** Canonical IDs bridge the game registry and the offline catalogue. */
public final class CatalogueContent {
    public static final JsonObject DATA;
    public static final Map<String,JsonObject> DEFINITIONS=new LinkedHashMap<>(), RECIPES=new LinkedHashMap<>();
    public static final Map<String,DeferredItem<Item>> ITEMS=new LinkedHashMap<>();
    public static final Map<String,DeferredBlock<IndustryBlock>> BLOCKS=new LinkedHashMap<>();
    public static final Map<String,DeferredBlock<Block>> ORES=new LinkedHashMap<>();
    public static final Map<String,DeferredBlock<Block>> RESONANCE_BASES=new LinkedHashMap<>();
    public static final Map<String,DeferredBlock<Block>> PHASE_MATRICES=new LinkedHashMap<>();
    public static final Set<String> MACHINE_KEYS=Set.of("lc_alloy_forge","lc_parts_fabricator","lc_armor_assembler","lc_armor_charger","lc_research_station","phase_extractor","press","quarry","crusher","plant_cultivator","refiner","recycler","g01","g02","g03","g04","g06","g07","pump","dew","cable","pipe","s02","bio_processor","g05","autocrafter","auto_furnace","auto_brewer","auto_smith","auto_stonecutter","auto_blast_furnace","auto_smoker","supply_crate","energy_junction","power_switch","item_duct","item_extractor","item_router","fluid_valve","terminal","busjoint","hv_line","super_bus","damper","industrial_pipe","pressure_pipe","phase_pipe","small_tank","industrial_tank","bulk_tank","industrial_pump","bio_reactor","grid_monitor");
    // Chenghai/Linhai content awaits a future official Minecraft dimension; keep registry IDs for saves only.
    public static final Set<String> RETIRED_BASES=Set.of("resonance_base_ore_meteor_phase","resonance_base_deepslate_ore_meteor_phase","resonance_base_rutile_ore","resonance_base_borate_ore");
    public static final Set<String> RESERVED_ITEMS=Set.of("moon","lunar","liner","lined_box","anima","anima_basic","staff_blank");
    public static final Set<String> FLUID_KEYS=Set.of("bio");
    public static final Set<String> TOOLS=Set.of("basic_jig","head","direction_jig","pressure_module","laminate_jig","clean_module","facet_jig");
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<MaterialQuality>> QUALITY=StarfallBlueprint.COMPONENTS.register("material_quality",()->DataComponentType.<MaterialQuality>builder().persistent(MaterialQuality.CODEC).networkSynchronized(MaterialQuality.STREAM).build());
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<IndustryBlockEntity>> ENTITY;
    public static final DeferredHolder<MenuType<?>,MenuType<IndustryMenu>> MENU;
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,CatalogueCraftingRecipe.Serializer> CRAFTING=StarfallBlueprint.RECIPES.register("catalogue_crafting",CatalogueCraftingRecipe.Serializer::new);
    static {
        try(var stream=CatalogueContent.class.getResourceAsStream("/assets/starfall_blueprint/catalogue.json")) {
            if(stream==null)throw new IllegalStateException("Missing canonical catalogue");
            DATA=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
        }catch(IOException e){throw new ExceptionInInitializerError(e);}
        try(var extra=CatalogueContent.class.getResourceAsStream("/assets/starfall_blueprint/lingchuan.json")) {
            if(extra==null)throw new IllegalStateException("Missing Lingchuan definitions");
            JsonParser.parseReader(new InputStreamReader(extra,StandardCharsets.UTF_8)).getAsJsonObject().entrySet()
                .forEach(e->DATA.getAsJsonObject("items").add(e.getKey(),e.getValue()));
        }catch(IOException e){throw new ExceptionInInitializerError(e);}
        try(var extra=CatalogueContent.class.getResourceAsStream("/assets/starfall_blueprint/best_progression.json")) {
            if(extra==null)throw new IllegalStateException("Missing Best progression definitions");
            JsonParser.parseReader(new InputStreamReader(extra,StandardCharsets.UTF_8)).getAsJsonObject().entrySet()
                .forEach(e->DATA.getAsJsonObject("items").add(e.getKey(),e.getValue()));
        }catch(IOException e){throw new ExceptionInInitializerError(e);}
        try(var extra=CatalogueContent.class.getResourceAsStream("/assets/starfall_blueprint/best_systems.json")) {
            if(extra==null) throw new IllegalStateException("Missing mech systems definitions");
            JsonParser.parseReader(new InputStreamReader(extra,StandardCharsets.UTF_8)).getAsJsonObject().entrySet()
                .forEach(e->DATA.getAsJsonObject("items").add(e.getKey(),e.getValue()));
        }catch(IOException e){throw new ExceptionInInitializerError(e);}
        for (String file : List.of("ammunition.json", "celebration.json"))
        try(var extra=CatalogueContent.class.getResourceAsStream("/assets/starfall_blueprint/" + file)) {
            if(extra==null)throw new IllegalStateException("Missing definitions: " + file);
            var data=JsonParser.parseReader(new InputStreamReader(extra,StandardCharsets.UTF_8)).getAsJsonObject();
            data.getAsJsonObject("items").entrySet().forEach(e->DATA.getAsJsonObject("items").add(e.getKey(),e.getValue()));
            data.getAsJsonArray("recipes").forEach(r->DATA.getAsJsonArray("recipes").add(r));
        }catch(IOException e){throw new ExceptionInInitializerError(e);}
        try(var extra=CatalogueContent.class.getResourceAsStream("/assets/starfall_blueprint/best_salvage.json")) {
            if(extra==null)throw new IllegalStateException("Missing legion salvage definitions");
            var data=JsonParser.parseReader(new InputStreamReader(extra,StandardCharsets.UTF_8)).getAsJsonObject();
            data.getAsJsonObject("items").entrySet().forEach(e->DATA.getAsJsonObject("items").add(e.getKey(),e.getValue()));
            data.getAsJsonArray("recipes").forEach(r->DATA.getAsJsonArray("recipes").add(r));
        }catch(IOException e){throw new ExceptionInInitializerError(e);}
        DATA.getAsJsonObject("items").entrySet().forEach(e->DEFINITIONS.put(e.getKey(),e.getValue().getAsJsonObject()));
        DATA.getAsJsonArray("recipes").forEach(r->RECIPES.put(r.getAsJsonObject().get("id").getAsString(),r.getAsJsonObject()));
        for(String key:List.of("rutile","borate","moon"))ORES.put(key,StarfallBlueprint.BLOCKS.register(key+"_ore",()->new LayeredOreBlock(BlockBehaviour.Properties.of().strength(3f,3f).requiresCorrectToolForDrops()){
            @Override
            public List<ItemStack> getDrops(net.minecraft.world.level.block.state.BlockState state,
                                           net.minecraft.world.level.storage.loot.LootParams.Builder params) {
                if (RESERVED_ITEMS.contains(key)) return List.of();
                var tool = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL);
                if (tool == null || !tool.isCorrectToolForDrops(state)) return List.of();
                var silk = params.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                        .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH);
                if (tool.getEnchantmentLevel(silk) > 0) return List.of(new ItemStack(asItem()));
                var fortune = params.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                        .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE);
                int level = Math.clamp(tool.getEnchantmentLevel(fortune), 0, 3);
                int count = 1;
                if (level > 0) {
                    var origin = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
                    if (origin == null) return List.of();
                    var pos = net.minecraft.core.BlockPos.containing(origin);
                    var random = net.minecraft.util.RandomSource.create(params.getLevel().getSeed() ^ pos.asLong());
                    count = Math.max(1, random.nextInt(level + 2));
                }
                var out = stack(key, count);
                var data = CatalogueEquipment.getData(out);
                data.putString("Origin", params.getLevel().dimension().location().toString());
                CatalogueEquipment.setData(out, data);
                return List.of(out);
            }
        }));
        for(String key:List.of("rutile","borate"))
            ITEMS.put(key+"_ore",StarfallBlueprint.ITEMS.registerItem(key+"_ore",p->new BlockItem(ORES.get(key).get(),p)));
        for(var e:DEFINITIONS.entrySet()) {
            String key=e.getKey();if(isExisting(key)||key.equals("power")||FLUID_KEYS.contains(key)||e.getValue().get("vanilla")!=null&&e.getValue().get("vanilla").getAsBoolean()||Set.of("water","water_source","trade_lunar").contains(key))continue;
            if(MACHINE_KEYS.contains(key)) {
                var block=StarfallBlueprint.BLOCKS.register(key,()->AggregateMachines.large(key)?new LargeMachineBlock(key,BlockBehaviour.Properties.of().strength(4f).requiresCorrectToolForDrops().noOcclusion()):ConduitBlock.isConduit(key)
                        ?conduit(key,BlockBehaviour.Properties.of().strength(1.5f).requiresCorrectToolForDrops().noOcclusion())
                        :new IndustryBlock(key,BlockBehaviour.Properties.of().strength(3f).requiresCorrectToolForDrops().noOcclusion()));
                BLOCKS.put(key,block);
                ITEMS.put(key,StarfallBlueprint.ITEMS.registerItem(key,p->ConduitBlock.POWER.contains(key)||FluidWorks.DEVICES.contains(key)?new GridItem(block.get(),p,key):new BlockItem(block.get(),p)));
            } else if(e.getValue().has("phase_matrix_output")) {
                var block=StarfallBlueprint.BLOCKS.register(key,()->new Block(BlockBehaviour.Properties.of().strength(5f).requiresCorrectToolForDrops()));
                PHASE_MATRICES.put(key,block);
                ITEMS.put(key,StarfallBlueprint.ITEMS.registerItem(key,p->new BlockItem(block.get(),p)));
            } else if(e.getValue().has("resonance_source")) {
                var block=StarfallBlueprint.BLOCKS.register(key,()->new Block(BlockBehaviour.Properties.of().strength(3.5f).requiresCorrectToolForDrops()));
                RESONANCE_BASES.put(key,block);
                ITEMS.put(key,StarfallBlueprint.ITEMS.registerItem(key,p->new BlockItem(block.get(),p)));
            } else if(key.equals("boroglass")) {
                var block=StarfallBlueprint.BLOCKS.register(key,()->new TransparentBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(1.5f)));
                ITEMS.put(key,StarfallBlueprint.ITEMS.registerItem(key,p->new BlockItem(block.get(),p)));
            } else ITEMS.put(key,StarfallBlueprint.ITEMS.registerItem(key,p->CatalogueEquipment.create(key,p)));
        }
        // Keep old placed foundations readable, without recipes or creative acquisition.
        for(String key:RETIRED_BASES)if(!RESONANCE_BASES.containsKey(key)){
            var block=StarfallBlueprint.BLOCKS.register(key,()->new Block(BlockBehaviour.Properties.of().strength(3.5f).requiresCorrectToolForDrops()));
            RESONANCE_BASES.put(key,block);
            ITEMS.put(key,StarfallBlueprint.ITEMS.registerItem(key,p->new BlockItem(block.get(),p)));
        }
        ENTITY=StarfallBlueprint.ENTITIES.register("industry",()->BlockEntityType.Builder.of(IndustryBlockEntity::new,BLOCKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
        MENU=StarfallBlueprint.MENUS.register("industry",()->new MenuType<>(IndustryMenu::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    }
    public static void initialize(){CatalogueFluids.initialize();}
    private static boolean isExisting(String key){return key.equals("best_workbench")||Set.of("ore","common","joint","brace","shield","finder","prep","tank","rain_collector","alloy_furnace","fix","steel_pre","steel","substrate","board","breaker","sheath","steel_fix","box").contains(key)||StarfallBlueprint.STRUCTURAL_ITEMS.containsKey(key);}
    public static Item item(String key) {
        if(key.equals("blackdog_core_siege"))return BlackFinger.CORE.get();
        if(key.startsWith("hj_")) return Haijia.item(key);
        Item old=existing(key);if(old!=null)return old;
        if(ITEMS.containsKey(key))return ITEMS.get(key).get();
        return switch(key){case "iron"->net.minecraft.world.item.Items.IRON_INGOT;case "copper"->net.minecraft.world.item.Items.COPPER_INGOT;
            case "stone"->net.minecraft.world.item.Items.COBBLESTONE;case "plank"->net.minecraft.world.item.Items.OAK_PLANKS;case "log"->net.minecraft.world.item.Items.OAK_LOG;
            case "wool"->net.minecraft.world.item.Items.WHITE_WOOL;case "clay"->net.minecraft.world.item.Items.CLAY_BALL;case "slime"->net.minecraft.world.item.Items.SLIME_BALL;
            case "iron_pickaxe"->net.minecraft.world.item.Items.IRON_PICKAXE;case "workbench"->net.minecraft.world.item.Items.CRAFTING_TABLE;
            default->BuiltInRegistries.ITEM.get(ResourceLocation.parse(key));};
    }
    private static Item existing(String key) {
        return switch(key){case "best_workbench"->BestEngineering.WORKBENCH_ITEM.get();case "ore"->StarfallBlueprint.RAW.get();case "common"->StarfallBlueprint.CRYSTAL.get();
            case "joint"->StarfallBlueprint.CONNECTOR.get();case "brace"->StarfallBlueprint.TOOL_BRACE.get();case "shield"->StarfallBlueprint.SHIELD_LINING.get();case "finder"->StarfallBlueprint.SCANNER.get();
            case "prep"->StarfallBlueprint.BENCH_ITEM.get();case "tank"->StarfallBlueprint.TANK_ITEM.get();case "rain_collector"->StarfallBlueprint.RAIN_ITEM.get();case "alloy_furnace"->StarfallBlueprint.ALLOY_ITEM.get();
            default->{String name=switch(key){case "fix"->"iron_fasteners";case "steel_pre"->"mixed_steel_billet";case "steel"->"ordinary_steel";case "substrate"->"isolation_substrate";case "board"->"control_board";case "breaker"->"circuit_breaker";case "sheath"->"ceramic_sheath";case "steel_fix"->"steel_fasteners";case "box"->"sealed_box";default->key;};
                yield StarfallBlueprint.STRUCTURAL_ITEMS.containsKey(name)?StarfallBlueprint.structural(name):null;}
        };
    }
    public static net.minecraft.world.item.crafting.Ingredient ingredient(String key) {
        return switch (key) {
            case "plank" -> net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.tags.ItemTags.PLANKS);
            case "log" -> net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.tags.ItemTags.LOGS);
            case "wool" -> net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.tags.ItemTags.WOOL);
            case "coal" -> net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.COAL, net.minecraft.world.item.Items.CHARCOAL);
            case "copper_plate" -> net.minecraft.world.item.crafting.Ingredient.of(StarfallBlueprint.COPPER_PLATES);
            case "iron_plate" -> net.minecraft.world.item.crafting.Ingredient.of(StarfallBlueprint.IRON_PLATES);
            default -> net.minecraft.world.item.crafting.Ingredient.of(item(key));
        };
    }
    private static ConduitBlock conduit(String key,BlockBehaviour.Properties p){
        return switch(key){
            case "pipe","industrial_pipe","pressure_pipe","phase_pipe","item_duct" -> new FlowPipe(key,p);
            case "item_router","fluid_valve" -> new FlowPipe.Junction(key,p);
            case "power_switch" -> new PowerSwitchBlock(p);
            default -> new ConduitBlock(key,p);
        };
    }
    public static boolean matches(String key,ItemStack stack) {
        return switch(key){case "coal"->stack.is(net.minecraft.world.item.Items.COAL)||stack.is(net.minecraft.world.item.Items.CHARCOAL);
            case "plank"->stack.is(net.minecraft.tags.ItemTags.PLANKS);case "log"->stack.is(net.minecraft.tags.ItemTags.LOGS);case "wool"->stack.is(net.minecraft.tags.ItemTags.WOOL);
            case "copper_plate"->(stack.is(item("copper_plate"))&&StructuralMaterialItem.mass(stack)==100)||(!stack.is(item("copper_plate"))&&stack.is(StarfallBlueprint.COPPER_PLATES));
            case "iron_plate"->(stack.is(item("iron_plate"))&&StructuralMaterialItem.mass(stack)==100)||(!stack.is(item("iron_plate"))&&stack.is(StarfallBlueprint.IRON_PLATES));
            default->stack.is(item(key));};
    }
    public static ItemStack stack(String key,int count){return new ItemStack(item(key),count);}
    public static String key(ItemStack stack){for(String k:DEFINITIONS.keySet())if(!FLUID_KEYS.contains(k)&&!Set.of("power","water","water_source","trade_lunar").contains(k)&&matches(k,stack))return k;return "";}
    public static boolean isRecipeEnabled(JsonObject recipe) {
        for (String side : List.of("inputs", "outputs"))
            for (var entry : recipe.getAsJsonArray(side))
                if (RESERVED_ITEMS.contains(key(entry))) return false;
        return true;
    }
    public static JsonObject recipe(String id){return Objects.requireNonNull(RECIPES.get(id),id);}
    public static int qty(JsonElement e){return e.getAsJsonObject().get("qty").getAsInt();}
    public static String key(JsonElement e){return e.getAsJsonObject().get("item").getAsString();}
}
