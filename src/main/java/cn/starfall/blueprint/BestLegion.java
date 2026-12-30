package cn.starfall.blueprint;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Manual-spawn legion chassis. First-squad roles replace the generic combat goals.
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
        // Vanilla Attributes.MAX_HEALTH caps at 1024; external plates have separate structural HP.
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
    public static final DeferredHolder<EntityType<?>,EntityType<BestLegionRound>> ROUND=TYPES.register("legion_round",()->
            EntityType.Builder.<BestLegionRound>of(BestLegionRound::new,MobCategory.MISC).sized(.48f,.48f)
                    .noSave().clientTrackingRange(10).updateInterval(1).build(StarfallBlueprint.id("legion_round").toString()));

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
        bus.addListener(BestGarrison::placements);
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
    BestSquadGoal squad;
    BestSpecialGoal special;
    BestDelugeGoal commander;
    private static final EntityDataAccessor<Integer> WEAPON=SynchedEntityData.defineId(BestLegion.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE=SynchedEntityData.defineId(BestLegion.class,EntityDataSerializers.INT);
    void weapon(int w) { entityData.set(WEAPON,w); }
    public int weapon() { return entityData.get(WEAPON); }
    float hullScale() { return commander==null?1f:1024f/(1200f*BestAssault.scale(this)); }
    public int delugePhase() {
        if (kind()!=Kind.DELUGE) return 0;
        if (level().isClientSide) return Math.max(1,entityData.get(PHASE));
        int current=getHealth()<getMaxHealth()*.25f?3:getHealth()<=getMaxHealth()*.6f?2:1;
        return Math.max(current,entityData.get(PHASE));
    }
    void advancePhase() { if (commander!=null && !level().isClientSide) entityData.set(PHASE,delugePhase()); }
    private static final EntityDataAccessor<Integer> POSE=SynchedEntityData.defineId(BestLegion.class,EntityDataSerializers.INT);
    void squadPose(int pose) { entityData.set(POSE,pose); }
    public boolean preparing() { return entityData.get(POSE)==BestSquadGoal.PREPARE; }
    public boolean acting() { return entityData.get(POSE)==BestSquadGoal.ACTIVE; }
    public boolean recovering() { return entityData.get(POSE)==BestSquadGoal.RECOVER; }
    public boolean searching() { return entityData.get(POSE)==BestSquadGoal.SEARCH; }
    private static final EntityDataAccessor<Integer> BROKEN=SynchedEntityData.defineId(BestLegion.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STAGGER=SynchedEntityData.defineId(BestLegion.class,EntityDataSerializers.INT);
    public boolean staggered() { return entityData.get(STAGGER)>0; }
    void stagger(int ticks) {
        if (squad!=null) squad.stop();
        if (special!=null) special.stop();
        if (commander!=null) commander.stop();
        entityData.set(STAGGER,Math.max(entityData.get(STAGGER),ticks));
        getNavigation().stop();
    }
    @Override protected boolean isImmobile() { return staggered() || super.isImmobile(); }
    final BestLegionArmor plates;
    net.minecraft.world.phys.Vec3 incomingBlast;
    long blastTick;
    BestLegionArmor.Result pendingPlate;
    @Override public boolean hurt(DamageSource source,float amount) {
        if (special==null && commander==null || level().isClientSide || !isAlive()) return super.hurt(source,amount);
        boolean armed=special!=null && special.volatileMine();
        var previous=pendingPlate;pendingPlate=null;
        try {
            if (!super.hurt(source,amount)) return false;
            advancePhase();
            if (pendingPlate!=null) plates.commit(pendingPlate);
            if (kind()==Kind.THUNDER_MINE) {
                if (BestOrdnance.coreHit(this,source)) {
                    if (isAlive() && preparing()) BestSquad.breakdown(this);
                } else if (armed && !isAlive()) BestLegionRound.burst(this,getBoundingBox().getCenter(),2.3,7,false);
            }
            return true;
        } finally { pendingPlate=previous; }
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BROKEN,0);
        builder.define(STAGGER,0);
        builder.define(POSE,0);
        builder.define(PHASE,0);builder.define(WEAPON,0);
    }
    void brokenPlates(int mask) { entityData.set(BROKEN,mask); }
    public boolean plateBroken(int index) { return (entityData.get(BROKEN)&(1<<index))!=0; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        plates.save(tag);
        if (special!=null) special.save(tag);
        if (commander!=null) { commander.save(tag);tag.putInt("DelugePhase",delugePhase()); }
        tag.putInt("ShieldStagger",entityData.get(STAGGER));
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        plates.load(tag);
        if (special!=null) special.load(tag);
        if (commander!=null) { commander.load(tag);entityData.set(PHASE,Math.clamp(tag.getInt("DelugePhase"),1,3)); }
        entityData.set(STAGGER,Math.clamp(tag.getInt("ShieldStagger"),0,80));
    }

    private BestLegion(EntityType<? extends BestLegion> type, Level level, Kind kind) {
        super(type, level);
        this.kind = kind;
        this.plates = new BestLegionArmor(this,kind);
        this.xpReward = kind == Kind.DELUGE ? 80 : kind.maxHealth >= 200 ? 20 : 8;
        if (kind.flying) {
            this.moveControl = new FlyingMoveControl(this, 10, true);
            this.setNoGravity(true);
        }
    }

    public net.minecraft.world.phys.Vec3 armorAim(net.minecraft.world.phys.Vec3 from) {
        return BestLegionArmor.aimPoint(this,from,true);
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
        switch (kind()) {
            case DELUGE -> {
                commander=new BestDelugeGoal(this);goalSelector.addGoal(0,new FloatGoal(this));goalSelector.addGoal(1,commander);return;
            }
            case THUNDER_MINE, SLAG_THROWER, SKYLANCER, BASTION, BORER, SIEGE_CARRIER -> {
                special=new BestSpecialGoal(this);
                goalSelector.addGoal(0,new FloatGoal(this));
                goalSelector.addGoal(1,special);
                return;
            }
            default -> {}
        }
        BestSquadGoal.Role role=switch(kind()) {
            case SAW_SPIDER -> BestSquadGoal.Role.SAW;
            case RIVET_GUARD -> BestSquadGoal.Role.RIVET;
            case RECON_WING -> BestSquadGoal.Role.SCOUT;
            default -> null;
        };
        if (role!=null) {
            squad=new BestSquadGoal(this,role);
            if (!kind().flying) goalSelector.addGoal(0,new FloatGoal(this));
            goalSelector.addGoal(1,squad);
            return;
        }
        if (kind().flying) {
            goalSelector.addGoal(1, new FlyingChaseAttackGoal(this, 1.15));
            goalSelector.addGoal(2, new WaterAvoidingRandomFlyingGoal(this, 1.0));
        } else {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15, true));
            goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.72));
        }
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 16.0f));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, BestLegion.class, FurnaceWarden.class)
                .setAlertOthers(BestLegion.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                target -> CombatTargets.allowed(this, target)));
    }

    @Override
    public boolean isAlliedTo(Entity entity) {
        return BestSquad.friendly(entity) || super.isAlliedTo(entity);
    }

    @Override
    protected AABB getAttackBoundingBox() {
        AABB base = super.getAttackBoundingBox();
        double extra = switch (kind()) {
            case DELUGE -> 0.85;
            case BASTION, BORER, SIEGE_CARRIER -> 0.40;
            default -> 0.15;
        };
        return base.inflate(extra, 0.25, extra);
    }

    /** Direct aerial pursuit & strike goal so flying legion units engage players cleanly without stalling in midair. */
    private static final class FlyingChaseAttackGoal extends Goal {
        private final BestLegion mob;
        private final double speed;
        private int attackCooldown;

        FlyingChaseAttackGoal(BestLegion mob, double speed) {
            this.mob = mob;
            this.speed = speed;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return target != null && target.isAlive() && CombatTargets.allowed(mob, target);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            attackCooldown = 0;
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30.0f, 30.0f);
            double tx = target.getX();
            double ty = target.getY() + target.getBbHeight() * 0.65;
            double tz = target.getZ();
            mob.getMoveControl().setWantedPosition(tx, ty, tz, speed);
            if (attackCooldown > 0) {
                attackCooldown--;
            }
            if (attackCooldown <= 0 && mob.getAttackBoundingBox().inflate(0.55).intersects(target.getBoundingBox())) {
                attackCooldown = 20;
                mob.swing(InteractionHand.MAIN_HAND);
                mob.doHurtTarget(target);
            }
        }
    }

    @Override
    public void aiStep() {
        advancePhase();
        super.aiStep();
        if (!level().isClientSide && staggered()) entityData.set(STAGGER,entityData.get(STAGGER)-1);
        if (level().isClientSide && isAlive() && deathTime == 0) {
            Kind k = kind();
            if (k == Kind.SLAG_THROWER && tickCount % 14 == 0) {
                level().addParticle(ParticleTypes.SMOKE,
                        getX() + (random.nextDouble() - 0.5) * 0.5, getY() + 1.55, getZ() + (random.nextDouble() - 0.5) * 0.5,
                        0, 0.03, 0);
            } else if (k == Kind.THUNDER_MINE && tickCount % 16 == 0) {
                level().addParticle(ParticleTypes.ELECTRIC_SPARK,
                        getX() + (random.nextDouble() - 0.5) * 0.45, getY() + 0.55, getZ() + (random.nextDouble() - 0.5) * 0.45,
                        0, 0.02, 0);
            } else if ((k == Kind.BORER || k == Kind.DELUGE) && tickCount % 12 == 0) {
                double h = k == Kind.DELUGE ? 4.3 : 1.75;
                level().addParticle(ParticleTypes.SMOKE,
                        getX() + (random.nextDouble() - 0.5) * 0.8, getY() + h, getZ() + (random.nextDouble() - 0.5) * 0.8,
                        0, 0.035, 0);
            }
        }
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return !kind().flying && super.causeFallDamage(fallDistance, multiplier, source);
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        if (!kind().flying) {
            super.checkFallDamage(y, onGround, state, pos);
        }
    }
}
