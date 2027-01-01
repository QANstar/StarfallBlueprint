package cn.starfall.blueprint.client;

import cn.starfall.blueprint.CatalogueContent;
import cn.starfall.blueprint.StarfallBlueprint;
import cn.starfall.blueprint.FroststringBow;
import cn.starfall.blueprint.WandererWeapons;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = StarfallBlueprint.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent public static void soulMeter(net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent event){
        event.register(cn.starfall.blueprint.NightKatana.SWORD.get(),KatanaMotion::soulMeter);
    }
    @SubscribeEvent public static void katanaModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        event.register(KatanaMotion.saya(false));
        event.register(KatanaMotion.saya(true));
        event.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(StarfallBlueprint.id("item/lingdie_saya")));
        for (var part:cn.starfall.blueprint.NightKatana.Fitting.values())
            if (part.slot!=0) event.register(KatanaMotion.mount(part));
    }
    @SubscribeEvent public static void logisticsScreens(RegisterMenuScreensEvent event) {
        event.register(cn.starfall.blueprint.WirelessPort.MENU.get(), WirelessScreen::new);
        event.register(cn.starfall.blueprint.BladeBench.MENU.get(), BladeScreen::new);
        event.register(cn.starfall.blueprint.BladeTempering.MENU.get(), BladeTemperingScreen::new);
    }
    @SubscribeEvent
    public static void wandererRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WandererWeapons.ARROW.get(), WandererEffects.ShotRenderer::new);
        event.registerEntityRenderer(WandererWeapons.BURST.get(), WandererEffects.BurstRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.BestMechMissiles.VOLLEY.get(), FestivalVolleyRenderer::new);
        if (net.neoforged.fml.ModList.get().isLoaded("create")) FieldScreens.Engine.renderers(event);
        event.registerEntityRenderer(cn.starfall.blueprint.SalvageBot.SAPPER.get(), c -> new SalvageRenderer(c,SalvageRenderer.SAPPER));
        VaultRenderer.renderers(event);
        event.registerBlockEntityRenderer(cn.starfall.blueprint.WirelessPort.ENTITY.get(),WirelessLabel::new);
        event.registerBlockEntityRenderer(cn.starfall.blueprint.BladeBench.RACK.get(),BladeRackRenderer::new);
        event.registerBlockEntityRenderer(cn.starfall.blueprint.BestEngineering.FABRICATOR.get(),FabricatorRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.SalvageBot.SENTRY.get(), c -> new SalvageRenderer(c,SalvageRenderer.SENTRY));
        event.registerEntityRenderer(WandererWeapons.WHITE_DEVIL.get(), WhiteDevilRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.ButterflyShrine.BOSS.get(), LingdieRenderer::new);
    }
    @SubscribeEvent
    public static void wandererLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SalvageRenderer.SAPPER,SalvageRenderer::sapper);
        VaultRenderer.layers(event);
        event.registerLayerDefinition(SalvageRenderer.SENTRY,SalvageRenderer::sentry);
        event.registerLayerDefinition(WhiteDevilRenderer.LAYER, WhiteDevilModel::layer);
    }
    @SubscribeEvent
    public static void wandererHands(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerItem(new WandererHands(), WandererWeapons.BOW.get());
        event.registerItem(ExcaliburHands.INSTANCE, WandererWeapons.SWORD.get());
    }
    @SubscribeEvent public static void furnaceRenderer(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(cn.starfall.blueprint.FurnaceWarden.TURRET.get(), context -> new BlackDogHardwareRenderer<>(context, false));
        event.registerEntityRenderer(cn.starfall.blueprint.FurnaceWarden.DRONE.get(), context -> new BlackDogHardwareRenderer<>(context, false));
        event.registerEntityRenderer(cn.starfall.blueprint.FurnaceWarden.TYPE.get(), FurnaceWardenRenderer::new);
        BestLegionRenderer.renderers(event);
        event.registerEntityRenderer(cn.starfall.blueprint.BlackDogSoldier.TYPE.get(), BlackDogTrooperRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.BlackFinger.TYPE.get(), BlackDogTrooperRenderer::new);
    }
    @SubscribeEvent public static void furnaceLayer(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(FurnaceWardenRenderer.LAYER, FurnaceWardenRenderer::layer);
        BestLegionRenderer.layers(event);
    }
    @SubscribeEvent public static void esperScreens(RegisterMenuScreensEvent event) {
        event.register(cn.starfall.blueprint.AirWeapons.MENU.get(),WeaponScreen::new);
        event.register(cn.starfall.blueprint.Outpost.MENU.get(),FieldScreens.Terminal::new);
        if (net.neoforged.fml.ModList.get().isLoaded("create")) FieldScreens.Engine.screens(event);
        event.register(cn.starfall.blueprint.Esper.MENU.get(), EsperScreen::new);
    }
    @SubscribeEvent public static void esperRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(cn.starfall.blueprint.Esper.SHOT.get(), EsperSwordRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.PhaseGear.ECHO.get(), PhaseRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.PhaseGear.BOSS.get(), PhaseRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.PhaseGear.TITAN.get(), FrostTitanRenderer::new);
        event.registerBlockEntityRenderer(cn.starfall.blueprint.ChargeStand.TYPE.get(),ChargeStandRenderer::new);
    }
    @SubscribeEvent public static void esperKeys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
        EsperClient.keys(event);
    }
    @SubscribeEvent public static void blackDogRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event){
        event.registerBlockEntityRenderer(cn.starfall.blueprint.Haijia.BE.get(),OrbitalStationRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.Haijia.FIGHTER.get(),PeregrineRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.Haijia.STRIKE.get(),OrbitalStrikeRenderer::new);
        event.registerBlockEntityRenderer(cn.starfall.blueprint.CatalogueContent.ENTITY.get(),BlackDogStationRenderer::new);
        event.registerEntityRenderer(cn.starfall.blueprint.BlackDogWeapons.DRONE.get(),c->new BlackDogHardwareRenderer<>(c,false));
        event.registerEntityRenderer(cn.starfall.blueprint.BlackDogWeapons.MISSILE.get(),c->new BlackDogHardwareRenderer<>(c,true));
        event.registerEntityRenderer(cn.starfall.blueprint.BlackDogWeapons.BEAM.get(),BlackDogBeamRenderer::new);
    }
    @SubscribeEvent public static void blackDogLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event){event.registerLayerDefinition(BlackDogHardwareRenderer.DRONE_LAYER,BlackDogHardwareRenderer::droneLayer);event.registerLayerDefinition(BlackDogHardwareRenderer.MISSILE_LAYER,BlackDogHardwareRenderer::missileLayer);}
    @SubscribeEvent public static void armorLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event){
        event.registerLayerDefinition(BlackDogArmorModel.LAYER,BlackDogArmorModel::layer);
        event.registerLayerDefinition(PhaseArmorModel.LAYER,PhaseArmorModel::layer);
    }
    @SubscribeEvent public static void jets(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event){
        for(var skin:event.getSkins()){
            if(event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer)
                renderer.addLayer(new JetEffects(renderer));
        }
    }
    @SubscribeEvent public static void armor(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event){
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions(){
            private PhaseArmorModel model;
            @Override @SuppressWarnings({"rawtypes","unchecked"})
            public net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(net.minecraft.world.entity.LivingEntity entity,
                    net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.EquipmentSlot slot,net.minecraft.client.model.HumanoidModel<?> original){
                if(model==null)model=new PhaseArmorModel(net.minecraft.client.Minecraft.getInstance().getEntityModels().bakeLayer(PhaseArmorModel.LAYER));
                ((net.minecraft.client.model.HumanoidModel)original).copyPropertiesTo(model);
                model.prepare(slot,entity==null?0:entity.tickCount);
                return model;
            }
        },cn.starfall.blueprint.PhaseGear.armorItems());
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions(){
            @Override public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(net.minecraft.world.entity.LivingEntity entity,net.minecraft.world.InteractionHand hand,net.minecraft.world.item.ItemStack stack){
                return entity instanceof net.minecraft.world.entity.player.Player player&&!cn.starfall.blueprint.BlackDogArmor.active(player).isEmpty()&&!player.isFallFlying()?net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD:net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
            }
        },cn.starfall.blueprint.CatalogueContent.item("blackdog_fire_control"));
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions(){
            private BlackDogArmorModel model;
            @Override @SuppressWarnings({"rawtypes","unchecked"}) public net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(net.minecraft.world.entity.LivingEntity entity,net.minecraft.world.item.ItemStack stack,net.minecraft.world.entity.EquipmentSlot slot,net.minecraft.client.model.HumanoidModel<?> original){
                if(model==null)model=new BlackDogArmorModel(net.minecraft.client.Minecraft.getInstance().getEntityModels().bakeLayer(BlackDogArmorModel.LAYER));
                ((net.minecraft.client.model.HumanoidModel)original).copyPropertiesTo(model);model.prepare(slot,cn.starfall.blueprint.CatalogueEquipment.getData(stack));return model;
            }
        },cn.starfall.blueprint.CatalogueContent.item("blackdog_armor_head"),cn.starfall.blueprint.CatalogueContent.item("blackdog_armor_chest"),cn.starfall.blueprint.CatalogueContent.item("blackdog_armor_legs"),cn.starfall.blueprint.CatalogueContent.item("blackdog_armor_feet"));
    }
    @SubscribeEvent public static void mechRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) { event.registerEntityRenderer(cn.starfall.blueprint.BestMechs.INDUSTRIAL.get(), IndustrialRenderer::new); event.registerEntityRenderer(cn.starfall.blueprint.BestMechs.TYPE.get(), BestMechRenderer::new); event.registerEntityRenderer(cn.starfall.blueprint.BestMechs.COMBAT_TYPE.get(), BestMechRenderer::new); event.registerEntityRenderer(cn.starfall.blueprint.BestMechs.UNIVERSAL_TYPE.get(), BestMechRenderer::new); }
    @SubscribeEvent public static void mechLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event) { event.registerLayerDefinition(BestMechModel.LAYER, BestMechModel::createLayer); event.registerLayerDefinition(IndustrialRenderer.LAYER, IndustrialRenderer::createLayer); }
    @SubscribeEvent public static void orbitalScreens(RegisterMenuScreensEvent event){event.register(cn.starfall.blueprint.Haijia.MENU.get(),OrbitalScreen::new);event.register(cn.starfall.blueprint.Haijia.AIRCRAFT_MENU.get(),PeregrineScreen::new);}
    @SubscribeEvent public static void mechKeys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) { BestMechClient.keys(event); BlackDogClient.keys(event); OrbitalClient.keys(event); }
    @SubscribeEvent public static void mechHud(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) { BestMechClient.layers(event); BlackDogClient.layers(event); OrbitalClient.hud(event); EsperClient.hud(event); }
    @SubscribeEvent public static void fluids(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event){
        cn.starfall.blueprint.CatalogueFluids.ENTRIES.forEach((key,entry)->event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions(){
            public net.minecraft.resources.ResourceLocation getStillTexture(){return net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/water_still");}
            public net.minecraft.resources.ResourceLocation getFlowingTexture(){return net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/water_flow");}
            public int getTintColor(){return 0xffa6bf59;}
        },entry.type().get()));
    }
    private static void registerMechItemModels() {
        for (String key : java.util.List.of("best_industrial_mech", "best_mech", "best_combat_mech", "best_universal_mech")) {
            ItemProperties.register(CatalogueContent.item(key), StarfallBlueprint.id("creative_loadout"),
                    (stack, level, entity, seed) -> {
                        var name = stack.get(DataComponents.ITEM_NAME);
                        return name != null && name.getContents() instanceof TranslatableContents translation
                                && translation.getKey().equals("item.starfall_blueprint.creative_mech") ? 1 : 0;
                    });
        }
    }
    @SubscribeEvent public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event){event.enqueueWork(()->{
        KatanaMotion.properties();
        if (Boolean.getBoolean("starfall.nightwatchPreview"))
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(NightwatchPreview::previewTick);
        if (Boolean.getBoolean("starfall.inventoryCheck"))
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(InventoryCheck::check);
        registerMechItemModels();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(WandererHands::chargeEffect);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ExcaliburHands.INSTANCE::tick);
        ItemProperties.register(WandererWeapons.BOW.get(), StarfallBlueprint.id("draw"),
                (stack, level, entity, seed) -> entity != null && entity.isUsingItem() && entity.getUseItem() == stack
                        ? FroststringBow.charge(entity.getTicksUsingItem()) : 0);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(BlackDogClient::render);
        if(Boolean.getBoolean("starfall.lingchuanVisualCheck"))net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(LingchuanVisualCheck::tick);
        BlueprintScreen.installExamples();
        if(Boolean.getBoolean("starfall.fieldPreview"))net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(FieldPreview::previewTick);
        if(Boolean.getBoolean("starfall.visualCheck"))net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(IndustryVisualCheck::tick);
        cn.starfall.blueprint.CatalogueFluids.ENTRIES.values().forEach(e->{net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(e.source().get(),net.minecraft.client.renderer.RenderType.translucent());net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(e.flowing().get(),net.minecraft.client.renderer.RenderType.translucent());});
        net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(((net.minecraft.world.item.BlockItem)cn.starfall.blueprint.CatalogueContent.item("boroglass")).getBlock(),net.minecraft.client.renderer.RenderType.translucent());
        net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(cn.starfall.blueprint.RopeSystem.ROPE.get(),net.minecraft.client.renderer.RenderType.cutout());
    });}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) { event.register(cn.starfall.blueprint.Progression.MENU.get(),ProgressionScreen::new); event.register(cn.starfall.blueprint.Blueprints.MENU.get(),BlueprintScreen::new);event.register(StarfallBlueprint.PREPARATION_MENU.get(), PreparationScreen::new); event.register(StarfallBlueprint.ALLOY_MENU.get(), AlloyFurnaceScreen::new); event.register(cn.starfall.blueprint.CatalogueContent.MENU.get(), IndustryScreen::new); event.register(cn.starfall.blueprint.BestEngineering.MENU.get(), BestWorkbenchScreen::new); event.register(cn.starfall.blueprint.BestMechs.CARGO_MENU.get(), BestMechCargoScreen::new); event.register(cn.starfall.blueprint.BestMechs.HARVEST.get(),HarvestScreen::new); event.register(cn.starfall.blueprint.BestMechs.LOADOUT_MENU.get(), BestMechLoadoutScreen::new); event.register(cn.starfall.blueprint.Lingchuan.MENU.get(),LingchuanScreen::new); }
}
