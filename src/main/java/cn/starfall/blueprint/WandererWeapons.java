package cn.starfall.blueprint;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WandererWeapons {
    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StarfallBlueprint.ID);

    public static final DeferredItem<FroststringBow> BOW = StarfallBlueprint.ITEMS.register("froststring_bow",
            () -> new FroststringBow(new Item.Properties().durability(768).rarity(Rarity.EPIC)));
    public static final DeferredItem<ExcaliburPro> SWORD = StarfallBlueprint.ITEMS.register("excalibur_pro",
            () -> new ExcaliburPro(new Item.Properties().rarity(Rarity.EPIC)
                    .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 5, -2.4F))));
    public static final DeferredItem<FlashfangDagger> DAGGER = StarfallBlueprint.ITEMS.register("flashfang_dagger",
            () -> new FlashfangDagger(new Item.Properties().rarity(Rarity.EPIC).durability(720)
                    .attributes(SwordItem.createAttributes(Tiers.DIAMOND, 2, -1.8F))));
    public static final DeferredItem<WhiteDevilTrial> TRIAL = StarfallBlueprint.ITEMS.register("white_devil_trial",
            () -> new WhiteDevilTrial(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));
    public static final DeferredBlock<SwordPedestal> SWORD_PEDESTAL = StarfallBlueprint.BLOCKS.register(
            "tidal_sword_pedestal", () -> new SwordPedestal(BlockBehaviour.Properties.of()
                    .strength(-1, 3600000).noLootTable().noOcclusion()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(SwordPedestal.OCCUPIED) ? 13 : 5)));
    public static final DeferredHolder<EntityType<?>, EntityType<WhiteDevil>> WHITE_DEVIL = TYPES.register(
            "white_devil", () -> EntityType.Builder.of(WhiteDevil::new, MobCategory.MONSTER)
                    .sized(0.7F, 2.15F).clientTrackingRange(10).updateInterval(1)
                    .build(StarfallBlueprint.id("white_devil").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<FroststringArrow>> ARROW = TYPES.register(
            "froststring_arrow", () -> EntityType.Builder.<FroststringArrow>of(FroststringArrow::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(12).updateInterval(2).noSave()
                    .build(StarfallBlueprint.id("froststring_arrow").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<WandererBurst>> BURST = TYPES.register(
            "wanderer_burst", () -> EntityType.Builder.<WandererBurst>of(WandererBurst::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F).clientTrackingRange(10).updateInterval(20).noSave()
                    .build(StarfallBlueprint.id("wanderer_burst").toString()));

    static void register(IEventBus bus) {
        TYPES.register(bus);
        TidalSwordRuin.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(WHITE_DEVIL.get(), WhiteDevil.attributes().build()));
        StarfallBlueprint.TABS.register("wanderers", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.starfall_blueprint.wanderers"))
                .icon(() -> BOW.get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    output.accept(BOW.get());
                    output.accept(SWORD.get());
                    output.accept(DAGGER.get());
                    output.accept(TRIAL.get());
                }).build());
    }

    private WandererWeapons() {}
}
