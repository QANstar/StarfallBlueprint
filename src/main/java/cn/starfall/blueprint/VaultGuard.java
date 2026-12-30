package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.*;

public final class VaultGuard extends Monster {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, StarfallBlueprint.ID);
    public static final DeferredHolder<EntityType<?>,EntityType<VaultGuard>> HAMMER = type("best_piledriver",1.25F,1.94F);
    public static final DeferredHolder<EntityType<?>,EntityType<VaultGuard>> RELAY = type("haijia_spotter",0.95F,1.45F);
    public static final DeferredHolder<EntityType<?>,EntityType<VaultGuard>> SHADE = type("lc_shadow",0.72F,1.82F);
    static final List<DeferredItem<DeferredSpawnEggItem>> EGGS = List.of(egg(HAMMER,0x393b41,0xffa735),
            egg(RELAY,0xe1f3ed,0x007399), egg(SHADE,0x181820,0xff3151));

    private static DeferredHolder<EntityType<?>,EntityType<VaultGuard>> type(String id,float width,float height) {
        return TYPES.register(id, () -> EntityType.Builder.of(VaultGuard::new,MobCategory.MONSTER)
                .sized(width,height).clientTrackingRange(8).build(StarfallBlueprint.id(id).toString()));
    }
    private static DeferredItem<DeferredSpawnEggItem> egg(DeferredHolder<EntityType<?>,EntityType<VaultGuard>> type,int base,int trim) {
        return StarfallBlueprint.ITEMS.register(type.getId().getPath()+"_spawn_egg",
                () -> new DeferredSpawnEggItem(type,base,trim,new Item.Properties()));
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(HAMMER.get(),stats(42,8,0.21,7));
            event.put(RELAY.get(),stats(20,3,0.26,3));
            event.put(SHADE.get(),stats(34,5,0.34,6));
        });
        bus.addListener((RegisterSpawnPlacementsEvent event) -> {
            for (var type : List.of(HAMMER,RELAY))
                event.register(type.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        Monster::checkMonsterSpawnRules,RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
    }
    private static net.minecraft.world.entity.ai.attributes.AttributeSupplier stats(int hp,int armor,double speed,int damage) {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH,hp).add(Attributes.ARMOR,armor)
                .add(Attributes.MOVEMENT_SPEED,speed).add(Attributes.ATTACK_DAMAGE,damage).add(Attributes.FOLLOW_RANGE,26).build();
    }

    private int cooldown = 25, windup;
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> BRACED=net.minecraft.network.syncher.SynchedEntityData.defineId(VaultGuard.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> STUNNED=net.minecraft.network.syncher.SynchedEntityData.defineId(VaultGuard.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);builder.define(BRACED,false);builder.define(STUNNED,false);
    }
    public boolean staggered() { return entityData.get(STUNNED); }
    @Override public void aiStep() {
        if (!level().isClientSide && BestSquad.hammer(this)) entityData.set(STUNNED,BestSquad.stunned(this));
        super.aiStep();
    }
    public boolean braced() { return entityData.get(BRACED); }
    void interruptHammer() {
        windup=0;lock=null;cooldown=Math.max(cooldown,25);entityData.set(BRACED,false);
        getNavigation().stop();setTarget(null);
    }
    @Override public boolean isAlliedTo(Entity entity) {
        return BestSquad.hammer(this) && BestSquad.friendly(entity) || super.isAlliedTo(entity);
    }
    @Override protected boolean isImmobile() {
        return super.isImmobile() || BestSquad.hammer(this) && BestSquad.stunned(this);
    }
    private Vec3 lock;
    private VaultGuard(EntityType<VaultGuard> type,Level level) { super(type,level); xpReward=8; }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        if (BestSquad.hammer(this)) {
            goalSelector.addGoal(1,new BestSquadGoal(this,BestSquadGoal.Role.HAMMER));
            return;
        }
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1,true) {
            @Override public boolean canUse() { return !holding() && super.canUse(); }
            @Override public boolean canContinueToUse() { return !holding() && super.canContinueToUse(); }
        });
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,0.8));
        targetSelector.addGoal(1,new HurtByTargetGoal(this,VaultGuard.class));
        targetSelector.addGoal(2,new NearestAttackableTargetGoal<>(this,LivingEntity.class,true,t -> CombatTargets.allowed(this,t)));
    }
    private boolean holding() {
        return windup>0 || (getType()==RELAY.get() && getTarget()!=null && distanceToSqr(getTarget())<100 && hasLineOfSight(getTarget()));
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel)level();
        LivingEntity target = getTarget();
        boolean hammer = getType()==HAMMER.get(), shadow = getType()==SHADE.get();
        if (hammer && windup>0 && (!BestSquad.valid(this,target) || target.isInvisible() || !hasLineOfSight(target))) {
            interruptHammer();return;
        }
        if (windup==0) {
            if (cooldown>0) { cooldown--; return; }
            if ((hammer ? !BestSquad.valid(this,target) || target.isInvisible() : !CombatTargets.allowed(this,target)) || !hasLineOfSight(target)
                    || distanceToSqr(target)>(hammer ? 16 : shadow ? 100 : 324)) return;
            windup = shadow ? 12 : 23;
            if (hammer) entityData.set(BRACED,true);
            lock = hammer ? position() : target.position();
            getNavigation().stop();
            playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE,1,hammer ? 0.65F : 1.6F);
            if (shadow) addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,12,0,false,false));
        }
        double radius = hammer ? 3.7 : 2.3;
        if (windup%3==0) for (int i=0;i<16;i++) {
            double a = i*Math.PI/8;
            level.sendParticles(shadow ? ParticleTypes.CRIT : hammer ? ParticleTypes.SMOKE : ParticleTypes.ELECTRIC_SPARK,
                    lock.x+radius*Math.cos(a),lock.y+0.2,lock.z+radius*Math.sin(a),1,0,0,0,0);
        }
        if (--windup>0) return;
        if (hammer) { entityData.set(BRACED,false);swing(InteractionHand.MAIN_HAND); }
        cooldown = shadow ? 70 : 90;
        if (shadow) {
            Vec3 v = lock.subtract(position()).multiply(1,0,1).normalize();
            setDeltaMovement(v.scale(1.18).add(0,0.22,0));
            return;
        }
        level.sendParticles(hammer ? ParticleTypes.POOF : ParticleTypes.END_ROD,lock.x,lock.y+0.6,lock.z,38,1,0.65,1,0.1);
        playSound(hammer ? SoundEvents.ANVIL_LAND : SoundEvents.TRIDENT_THUNDER.value(),0.7F,1.4F);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,new AABB(lock,lock).inflate(radius,2,radius),
                t -> (hammer ? BestSquad.body(t)==t && BestSquad.valid(this,t) : CombatTargets.allowed(this,t))
                        && t.position().distanceToSqr(lock)<=radius*radius && hasLineOfSight(t))) {
            if (!e.hurt(damageSources().mobAttack(this),hammer ? 9 : 6)) continue;
            if (hammer) e.knockback(1.3,getX()-e.getX(),getZ()-e.getZ());
            else e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,45,1));
        }
    }
}
