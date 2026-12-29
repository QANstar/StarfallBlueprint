package cn.starfall.blueprint;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Ten new Rogue Mechanical Legion units (models & summon eggs ready ahead of B05–B07 combat AI).
 * Entities currently run calm patrol/hover/look animations for visual inspection without natural world spawns.
 */
public final class BestLegion extends Monster {
    public enum Kind {
        SAW_SPIDER("best_saw_spider", 0.90f, 0.65f, 20, 3, 0.32, 4, 1.00f, 0.48f, 0.10, 1.0, false, 8),
        THUNDER_MINE("best_thunder_mine", 0.80f, 0.80f, 24, 4, 0.28, 4, 1.00f, 0.46f, 0.20, 0.8, false, 8),
        RECON_WING("best_recon_wing", 0.95f, 0.65f, 32, 4, 0.30, 3, 1.00f, 0.42f, 0.20, 0.6, true, 10),
        RIVET_GUARD("best_rivet_guard", 0.95f, 1.95f, 55, 8, 0.24, 5, 1.00f, 0.52f, 0.25, 0.8, false, 8),
        SLAG_THROWER("best_slag_thrower", 1.15f, 2.05f, 90, 10, 0.21, 6, 1.00f, 0.62f, 0.45, 0.8, false, 8),
        SKYLANCER("best_skylancer", 1.20f, 2.15f, 85, 10, 0.22, 6, 1.00f, 0.64f, 0.45, 1.0, false, 10),
        BASTION("best_bastion", 1.75f, 2.55f, 300, 16, 0.18, 10, 1.15f, 0.95f, 0.75, 1.1, false, 10),
        BORER("best_borer", 1.85f, 2.65f, 360, 14, 0.23, 12, 1.18f, 1.00f, 0.70, 1.1, false, 10),
        SIEGE_CARRIER("best_siege_carrier", 2.10f, 1.85f, 240, 12, 0.19, 8, 1.15f, 1.15f, 0.80, 1.1, false, 10),
        // Vanilla Attributes.MAX_HEALTH caps at 1024; B07 adds external destructible armor pools on top.
        DELUGE("best_deluge", 3.40f, 5.80f, 1024, 20, 0.21, 18, 1.75f, 1.85f, 0.95, 1.5, false, 12);

        public final String id;
        public final float width, height, scale, shadow;
        public final int maxHealth, armor, attackDamage, trackingRange;
        public final double speed, knockbackRes, stepHeight;
        public final boolean flying;

        Kind(String id, float width, float height, int maxHealth, int armor, double speed, int attackDamage,
             float scale, float shadow, double knockbackRes, double stepHeight, boolean flying, int trackingRange) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.maxHealth = maxHealth;
            this.armor = armor;
            this.speed = speed;
            this.attackDamage = attackDamage;
            this.scale = scale;
            this.shadow = shadow;
            this.knockbackRes = knockbackRes;
            this.stepHeight = stepHeight;
            this.flying = flying;
            this.trackingRange = trackingRange;
        }
    }

    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StarfallBlueprint.ID);
    public static final Map<Kind, DeferredHolder<EntityType<?>, EntityType<BestLegion>>> ENTITIES =
            new EnumMap<>(Kind.class);
    public static final Map<Kind, DeferredItem<DeferredSpawnEggItem>> EGG_MAP =
            new EnumMap<>(Kind.class);
    public static final List<DeferredItem<DeferredSpawnEggItem>> EGGS;

    static {
        for (Kind kind : Kind.values()) {
            var type = TYPES.register(kind.id, () -> EntityType.Builder
                    .<BestLegion>of((t, level) -> new BestLegion(t, level, kind), MobCategory.MONSTER)
                    .sized(kind.width, kind.height)
                    .clientTrackingRange(kind.trackingRange)
                    .build(StarfallBlueprint.id(kind.id).toString()));
            ENTITIES.put(kind, type);
            // Pure white 0xFFFFFF tint keeps custom pixel-art summon icons unmodified.
            EGG_MAP.put(kind, StarfallBlueprint.ITEMS.register(kind.id + "_spawn_egg",
                    () -> new DeferredSpawnEggItem(type, 0xFFFFFF, 0xFFFFFF, new Item.Properties())));
        }
        EGGS = Kind.values().length == 0 ? List.of() : java.util.Arrays.stream(Kind.values()).map(EGG_MAP::get).toList();
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            for (Kind kind : Kind.values()) {
                event.put(ENTITIES.get(kind).get(), attributes(kind));
            }
        });
    }

    private static AttributeSupplier attributes(Kind kind) {
        var builder = createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, kind.maxHealth)
                .add(Attributes.ARMOR, kind.armor)
                .add(Attributes.MOVEMENT_SPEED, kind.speed)
                .add(Attributes.ATTACK_DAMAGE, kind.attackDamage)
                .add(Attributes.FOLLOW_RANGE, kind == Kind.DELUGE ? 64 : 32)
                .add(Attributes.KNOCKBACK_RESISTANCE, kind.knockbackRes)
                .add(Attributes.STEP_HEIGHT, kind.stepHeight);
        if (kind.flying) {
            builder.add(Attributes.FLYING_SPEED, 0.42);
        }
        return builder.build();
    }

    private Kind kind;

    private BestLegion(EntityType<? extends BestLegion> type, Level level, Kind kind) {
        super(type, level);
        this.kind = kind;
        this.xpReward = kind == Kind.DELUGE ? 80 : kind.maxHealth >= 200 ? 20 : 8;
        if (kind.flying) {
            this.moveControl = new FlyingMoveControl(this, 10, true);
            this.setNoGravity(true);
        }
    }

    public Kind kind() {
        if (kind == null) {
            var selfType = getType();
            for (Kind k : Kind.values()) {
                if (ENTITIES.get(k).get() == selfType) {
                    kind = k;
                    break;
                }
            }
        }
        return kind;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        if (kind().flying) {
            var nav = new FlyingPathNavigation(this, level);
            nav.setCanOpenDoors(false);
            nav.setCanFloat(true);
            nav.setCanPassDoors(true);
            return nav;
        }
        return super.createNavigation(level);
    }

    @Override
    protected void registerGoals() {
        if (kind().flying) {
            goalSelector.addGoal(0, new WaterAvoidingRandomFlyingGoal(this, 1.0));
        } else {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(1, new WaterAvoidingRandomStrollGoal(this, 0.72));
        }
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 16.0f));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return !kind.flying && super.causeFallDamage(fallDistance, multiplier, source);
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        if (!kind.flying) {
            super.checkFallDamage(y, onGround, state, pos);
        }
    }
}
