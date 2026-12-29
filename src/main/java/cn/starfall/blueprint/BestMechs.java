package cn.starfall.blueprint;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entity types are deliberately separate from the block entity registry. */
public final class BestMechs {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, StarfallBlueprint.ID);
    public static final DeferredHolder<EntityType<?>, EntityType<IndustrialMech>> INDUSTRIAL = TYPES.register("best_industrial_mech",
            () -> EntityType.Builder.of(IndustrialMech::new, MobCategory.MISC).sized(1.62f, 2.75f).passengerAttachments(0.68f)
                    .clientTrackingRange(8).updateInterval(1).build(StarfallBlueprint.id("best_industrial_mech").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<BestMechEntity>> TYPE = TYPES.register("best_engineering_mech",
            () -> EntityType.Builder.of(BestMechEntity::new, MobCategory.MISC).sized(BestMechSize.ENGINEERING.width(), BestMechSize.ENGINEERING.height()).passengerAttachments(BestMechSize.ENGINEERING.seatHeight())
                    .clientTrackingRange(10).updateInterval(1).build(StarfallBlueprint.id("best_engineering_mech").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<BestMechEntity>> COMBAT_TYPE = TYPES.register("best_combat_mech",
            () -> EntityType.Builder.of(BestMechEntity::new, MobCategory.MISC).sized(BestMechSize.COMBAT.width(), BestMechSize.COMBAT.height()).passengerAttachments(BestMechSize.COMBAT.seatHeight()).clientTrackingRange(12).updateInterval(1).build(StarfallBlueprint.id("best_combat_mech").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<BestMechEntity>> UNIVERSAL_TYPE = TYPES.register("best_universal_mech",
            () -> EntityType.Builder.of(BestMechEntity::new, MobCategory.MISC).sized(BestMechSize.UNIVERSAL.width(), BestMechSize.UNIVERSAL.height()).passengerAttachments(BestMechSize.UNIVERSAL.seatHeight()).clientTrackingRange(12).updateInterval(1).build(StarfallBlueprint.id("best_universal_mech").toString()));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<BestMechCargoMenu>> CARGO_MENU = StarfallBlueprint.MENUS.register("best_mech_cargo",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(BestMechCargoMenu::new));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<BestMechLoadoutMenu>> LOADOUT_MENU = StarfallBlueprint.MENUS.register("best_mech_loadout",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(BestMechLoadoutMenu::new));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<HarvestMenu>> HARVEST = StarfallBlueprint.MENUS.register("harvest",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(HarvestMenu::new));
    private static final String LOGOUT_SLOW_FALL = "BestMechLogoutSlowFall";
    public static void initialize() {}
    public static void register(IEventBus bus) {
        TYPES.register(bus);
        BestMechDrones.register(bus);
        BestMechMissiles.register(bus);
        bus.addListener(BestMechs::attributes);
        bus.addListener(BestMechNetworking::register);
        NeoForge.EVENT_BUS.addListener(BestMechs::playerLogout);
        NeoForge.EVENT_BUS.addListener(BestMechs::playerLogin);
    }
    public static void playerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if(!(event.getEntity() instanceof ServerPlayer player) || !(player.getVehicle() instanceof BestMechEntity)) return;
        var position = player.position(); var level = player.level(); var pose = player.getPose();
        float yaw = player.getYRot(), pitch = player.getXRot();
        player.stopRiding();
        if(player.getVehicle() != null || player.level() != level) return;
        player.moveTo(position.x, position.y, position.z);
        player.setYRot(yaw); player.setXRot(pitch); player.setPose(pose);
        player.getPersistentData().putBoolean(LOGOUT_SLOW_FALL, true);
    }
    public static void playerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if(!(event.getEntity() instanceof ServerPlayer player) || !player.getPersistentData().getBoolean(LOGOUT_SLOW_FALL)) return;
        player.getPersistentData().remove(LOGOUT_SLOW_FALL);
        if(!player.hasEffect(MobEffects.SLOW_FALLING))
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0));
    }
    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(INDUSTRIAL.get(), net.minecraft.world.entity.Mob.createMobAttributes()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, BestMechProgression.RILL_HP)
                .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 0)
                .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 0.75)
                .add(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT, 1.6).build());
        event.put(COMBAT_TYPE.get(), BestMechEntity.attributes().add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH,BestMechProgression.COMBAT_HP).build());
        event.put(UNIVERSAL_TYPE.get(), BestMechEntity.attributes().add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH,BestMechProgression.UNIVERSAL_HP).add(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT,2.6).add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE,1).build());
        event.put(TYPE.get(), BestMechEntity.attributes().build());
    }
    private BestMechs() {}
}
