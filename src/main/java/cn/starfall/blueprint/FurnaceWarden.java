package cn.starfall.blueprint;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;

public final class FurnaceWarden extends Monster {
    public static final DeferredHolder<EntityType<?>, EntityType<FurnaceWarden>> TYPE = BestMechs.TYPES.register("furnace_warden",
            () -> EntityType.Builder.of(FurnaceWarden::new, MobCategory.MONSTER).sized(4.5f, 9f)
                    .clientTrackingRange(12).fireImmune().build(StarfallBlueprint.id("furnace_warden").toString()));
    public static final DeferredItem<DeferredSpawnEggItem> EGG = StarfallBlueprint.ITEMS.registerItem("furnace_warden_spawn_egg",
            properties -> new DeferredSpawnEggItem(TYPE, 0x36434a, 0xff9d38, properties));
    static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = StarfallBlueprint.TABS.register("hostiles",
            () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.starfall_blueprint.hostiles"))
                    .icon(EGG::toStack).displayItems((parameters, output) -> output.accept(EGG.get())).build());

    public FurnaceWarden(EntityType<? extends FurnaceWarden> type, Level level) {
        super(type, level);
    }

    private int lastFootfall;

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide || !isAlive() || level().getNearestPlayer(this, 48) == null) return;
        double yaw = Math.toRadians(yBodyRot);
        double rightX = Math.cos(yaw), rightZ = Math.sin(yaw);
        int footfall = (int) Math.floor(walkAnimation.position() * 0.55 / Math.PI);
        if (footfall != lastFootfall && onGround() && walkAnimation.speed() > 0.12f) {
            double side = (footfall % 2 == 0 ? 1 : -1) * 0.95;
            for (int i = 0; i < 4; i++) level().addParticle(net.minecraft.core.particles.ParticleTypes.POOF,
                    getX() + rightX * side, getY() + 0.12, getZ() + rightZ * side,
                    (random.nextDouble() - 0.5) * 0.24, 0.05, (random.nextDouble() - 0.5) * 0.24);
        }
        lastFootfall = footfall;
        // Alternate the exhausts and increase the vent frequency as the hull heats up.
        int interval = getHealth() < getMaxHealth() * 0.5f ? 5 : 10;
        if ((tickCount + getId()) % interval == 0) {
            double side = ((tickCount + getId()) / interval % 2 == 0 ? 1 : -1) * 0.95;
            level().addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD,
                    getX() + rightX * side + rightZ * 1.35, getY() + 4.9, getZ() + rightZ * side - rightX * 1.35,
                    rightZ * 0.06, -0.04, -rightX * 0.06);
        }
        if (swinging && swingTime == 2) {
            for (int i = 0; i < 7; i++) level().addParticle(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                    getX() + rightX * 1.5 - rightZ * 2, getY() + 4.2, getZ() + rightZ * 1.5 + rightX * 2,
                    (random.nextDouble() - 0.5) * 0.65, random.nextDouble() * 0.25, (random.nextDouble() - 0.5) * 0.65);
        }
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 32f));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public static void register(IEventBus bus) {
        FusionTestSite.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(TYPE.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 240).add(Attributes.MOVEMENT_SPEED, 0.23)
                .add(Attributes.ATTACK_DAMAGE, 9).add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 2).add(Attributes.KNOCKBACK_RESISTANCE, 1).build()));
    }
}
