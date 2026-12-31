package cn.starfall.gala;

import cn.starfall.blueprint.StarfallBlueprint;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

@Mod(GalaMod.ID)
public final class GalaMod {
    public static final String ID="starfall_gala";
    // Keep the original save keys, but own the registers and their lifecycle here.
    static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(StarfallBlueprint.ID);
    static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(StarfallBlueprint.ID);
    static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,StarfallBlueprint.ID);
    public static final DeferredBlock<StageStrip> STRIP = BLOCKS.register("stage_strip", () -> new StageStrip(
            BlockBehaviour.Properties.of().strength(.35f).noCollission().noOcclusion().sound(SoundType.LANTERN)
                    .lightLevel(state -> state.getValue(StageStrip.LIT) ? 13 : 0)));
    public static final DeferredItem<BlockItem> STRIP_ITEM = ITEMS.registerSimpleBlockItem(STRIP);
    public static final DeferredBlock<StageClock> STAGE_CLOCK=BLOCKS.register("stage_clock",()->new StageClock(BlockBehaviour.Properties.of().strength(1.5f),false));
    public static final DeferredBlock<StageClock> STAGE_TIMER=BLOCKS.register("stage_timer",()->new StageClock(BlockBehaviour.Properties.of().strength(1.5f),true));
    public static final DeferredItem<BlockItem> CLOCK_ITEM=ITEMS.registerSimpleBlockItem(STAGE_CLOCK);
    public static final DeferredItem<BlockItem> TIMER_ITEM=ITEMS.registerSimpleBlockItem(STAGE_TIMER);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<StageClock.Panel>> CLOCK_ENTITY=
            ENTITIES.register("stage_clock",()->BlockEntityType.Builder.of(StageClock.Panel::new,STAGE_CLOCK.get(),STAGE_TIMER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<StageStrip.Node>> STRIP_ENTITY =
            ENTITIES.register("stage_strip", () -> BlockEntityType.Builder.of(StageStrip.Node::new, STRIP.get()).build(null));

    public GalaMod(IEventBus bus) {
        GalaShow.TYPES.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(GalaMod::capabilities);
        bus.addListener(GalaMod::tab);
        NeoForge.EVENT_BUS.addListener(StageStrip::endTick);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, STRIP_ENTITY.get(), (node,side) -> node);
    }
    private static void tab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab()!=StarfallBlueprint.TAB.get()) return;
        event.accept(GalaShow.REEL.get());
        event.accept(STRIP_ITEM.get());
        event.accept(CLOCK_ITEM.get());
        event.accept(TIMER_ITEM.get());
    }
}
