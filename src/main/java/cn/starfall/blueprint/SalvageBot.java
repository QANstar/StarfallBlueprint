package cn.starfall.blueprint;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.*;

public final class SalvageBot extends Monster implements RangedAttackMob {
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> STUNNED=net.minecraft.network.syncher.SynchedEntityData.defineId(SalvageBot.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);builder.define(STUNNED,false);
    }
    public boolean staggered() { return entityData.get(STUNNED); }
    @Override public void aiStep() {
        if (!level().isClientSide && !sentry()) entityData.set(STUNNED,BestSquad.stunned(this));
        super.aiStep();
    }
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE,StarfallBlueprint.ID);
    public static final DeferredHolder<EntityType<?>,EntityType<SalvageBot>> SAPPER = type("best_sapper",1.6F);
    public static final DeferredHolder<EntityType<?>,EntityType<SalvageBot>> SENTRY = type("haijia_sentry",1.1F);
    static final DeferredItem<DeferredSpawnEggItem> SAPPER_EGG = StarfallBlueprint.ITEMS.register("best_sapper_spawn_egg",
            () -> new DeferredSpawnEggItem(SAPPER,0x41474a,0xf1a431,new Item.Properties()));
    static final DeferredItem<DeferredSpawnEggItem> SENTRY_EGG = StarfallBlueprint.ITEMS.register("haijia_sentry_spawn_egg",
            () -> new DeferredSpawnEggItem(SENTRY,0xdbedf7,0x2a5378,new Item.Properties()));

    private static DeferredHolder<EntityType<?>,EntityType<SalvageBot>> type(String id,float height) {
        return TYPES.register(id, () -> EntityType.Builder.of(SalvageBot::new,MobCategory.MONSTER)
                .sized(1.05F,height).clientTrackingRange(8).build(StarfallBlueprint.id(id).toString()));
    }
    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(SAPPER.get(),createMonsterAttributes().add(Attributes.MAX_HEALTH,32).add(Attributes.ARMOR,7)
                    .add(Attributes.MOVEMENT_SPEED,0.25).add(Attributes.ATTACK_DAMAGE,6).build());
            e.put(SENTRY.get(),createMonsterAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.ARMOR,2)
                    .add(Attributes.MOVEMENT_SPEED,0.31).add(Attributes.FOLLOW_RANGE,24).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e) -> {
            for (var type : java.util.List.of(SAPPER,SENTRY))
                e.register(type.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        Monster::checkMonsterSpawnRules,RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
    }
    private SalvageBot(EntityType<SalvageBot> type, Level level) { super(type,level); xpReward = 6; }
    public boolean sentry() { return getType() == SENTRY.get(); }
    @Override public boolean isAlliedTo(Entity entity) {
        return !sentry() && BestSquad.friendly(entity) || super.isAlliedTo(entity);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        if (!sentry()) {
            goalSelector.addGoal(1,new BestSquadGoal(this,BestSquadGoal.Role.SAPPER));
            return;
        }
        goalSelector.addGoal(1,new RangedAttackGoal(this,1,35,16));
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,0.85));
        goalSelector.addGoal(3,new LookAtPlayerGoal(this,Player.class,12));
        targetSelector.addGoal(1,new HurtByTargetGoal(this,SalvageBot.class));
        targetSelector.addGoal(2,new NearestAttackableTargetGoal<>(this,LivingEntity.class,true,
                target -> CombatTargets.allowed(this,target)));
    }
    @Override protected boolean isImmobile() {
        return super.isImmobile() || level().getGameTime()<getPersistentData().getLong("BestStaggerUntil");
    }
    @Override public void performRangedAttack(LivingEntity target,float distanceFactor) {
        if (level().isClientSide || !hasLineOfSight(target)) return;
        Arrow shot = new Arrow(level(),this,new ItemStack(Items.ARROW),null);
        var v = target.getBoundingBox().getCenter().subtract(shot.position());
        shot.shoot(v.x,v.y+v.horizontalDistance()*0.12,v.z,1.85F,3);
        shot.setBaseDamage(2);
        level().addFreshEntity(shot);
        playSound(SoundEvents.CROSSBOW_SHOOT,0.8F,1.55F);
    }
}
