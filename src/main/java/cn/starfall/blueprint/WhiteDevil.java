package cn.starfall.blueprint;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class WhiteDevil extends Monster implements RangedAttackMob {
    public static final int CHARGE_TICKS = 10;
    public static final int RELEASE_TICKS = 8;
    private static final EntityDataAccessor<Integer> CAST_TIME =
            SynchedEntityData.defineId(WhiteDevil.class, EntityDataSerializers.INT);
    private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.WHITE,
            BossEvent.BossBarOverlay.PROGRESS);
    private static final EntityDataAccessor<Integer> DASH =
            SynchedEntityData.defineId(WhiteDevil.class, EntityDataSerializers.INT);
    private int cooldown = 12, chain;
    private Vec3 heading = Vec3.ZERO;
    private boolean struck;
    public int dashTime() { return entityData.get(DASH); }

    WhiteDevil(EntityType<WhiteDevil> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 40;
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 200).add(Attributes.ARMOR, 12)
                .add(Attributes.ATTACK_DAMAGE, 8).add(Attributes.MOVEMENT_SPEED, 0.43)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.55).add(Attributes.FOLLOW_RANGE, 38);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CAST_TIME, 0);
        builder.define(DASH, 0);
    }

    public int castTime() {
        return entityData.get(CAST_TIME);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.13, true));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, true,
                target -> CombatTargets.allowed(this,target)));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        bar.setName(getDisplayName());
        bar.setProgress(getHealth() / getMaxHealth());
        LivingEntity target = getTarget();
        if (cooldown > 0) cooldown--;
        if (target == null || !target.isAlive() || !canAttack(target) || distanceToSqr(target) > 1024 || !hasLineOfSight(target)) {
            entityData.set(CAST_TIME,0);
            entityData.set(DASH,0);
            chain = 0;
            return;
        }
        boolean furious = getHealth() <= getMaxHealth()/2;
        int dash = dashTime(), cast = castTime();
        if (cast < 0) {
            entityData.set(CAST_TIME,cast+1);
            return;
        }
        if (cooldown != 0) return;
        getNavigation().stop();
        getLookControl().setLookAt(target,70,50);
        Vec3 toward = target.position().subtract(position()).multiply(1,0,1).normalize();
        if (cast > 0) {
            Vec3 side = new Vec3(toward.z,0,-toward.x).scale(0.42);
            setDeltaMovement(side.x,getDeltaMovement().y,side.z);
            level.sendParticles(ParticleTypes.END_ROD,getX(),getEyeY(),getZ(),2,0.24,0.24,0.24,0.01);
            entityData.set(CAST_TIME,cast-1);
            if (cast == 1) performRangedAttack(target,1);
            return;
        }
        if (dash == 0) {
            if (chain >= (furious ? 3 : 2) || distanceToSqr(target)>15*15 || Math.abs(target.getY()-getY())>2) {
                chain = 0;
                entityData.set(CAST_TIME,CHARGE_TICKS);
                level.playSound(null,blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.HOSTILE,1,1.35F);
                return;
            }
            heading = toward.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0,getYRot()) : toward;
            struck = false;
            entityData.set(DASH,furious ? 5 : 8);
            level.playSound(null,blockPosition(),SoundEvents.TRIDENT_RETURN,SoundSource.HOSTILE,1,1.65F);
        } else if (dash > 0) {
            // Commit to a line before launch, leaving time to sidestep.
            for (int i=1;i<=6;i++) {
                Vec3 p = position().add(heading.scale(i*1.5));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,p.x,p.y+0.18,p.z,1,0.05,0.03,0.05,0);
            }
            entityData.set(DASH,dash == 1 ? -5 : dash-1);
        } else {
            Vec3 from = position();
            Vec3 step = heading.scale(furious ? 2.65 : 2.15);
            if (level.hasChunkAt(net.minecraft.core.BlockPos.containing(from.add(step)))
                    && level.getWorldBorder().isWithinBounds(getBoundingBox().move(step)))
                move(net.minecraft.world.entity.MoverType.SELF,step);
            Vec3 actual = position().subtract(from);
            Vec3 start = from.add(0,1,0);
            if (actual.lengthSqr()>0.01) {
                WandererBurst.show(level,WandererBurst.Kind.DAGGER_DASH,start,actual,0.8F);
                level.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+0.7,getZ(),5,0.35,0.45,0.35,0.04);
            }
            var hitbox = target.getBoundingBox().inflate(0.85);
            if (!struck && (hitbox.contains(start) || hitbox.clip(start,start.add(actual)).isPresent()) && hasLineOfSight(target)) {
                struck = true;
                swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                target.hurt(damageSources().mobAttack(this),furious ? 9 : 7);
                WandererBurst.show(level,WandererBurst.Kind.DAGGER_CUT,target.getBoundingBox().getCenter(),heading,1);
                level.playSound(null,blockPosition(),SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.HOSTILE,1,1.45F);
            }
            if (dash == -1 || horizontalCollision || actual.lengthSqr()<0.1) {
                entityData.set(DASH,0);
                cooldown = furious ? 3 : 6;
                chain++;
            } else entityData.set(DASH,dash+1);
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        if (!(level() instanceof ServerLevel level)) return;
        boolean enraged = getHealth() <= getMaxHealth() * 0.5F;
        FroststringArrow arrow = new FroststringArrow(level, this, enraged ? 0.75F : 0.55F);
        Vec3 direction = target.getBoundingBox().getCenter().subtract(arrow.position()).normalize();
        arrow.setBaseDamage(enraged ? 2.7 : 2.3);
        arrow.shoot(direction.x, direction.y, direction.z, enraged ? 4.0F : 3.6F, 0);
        level.addFreshEntity(arrow);
        WandererBurst.show(level, WandererBurst.Kind.BOW_RELEASE, arrow.position().add(direction.scale(0.5)), direction, 0.7F);
        level.playSound(null, blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.HOSTILE, 1, 1.45F);
        cooldown = enraged ? 10 : 17;
        entityData.set(CAST_TIME, -RELEASE_TICKS);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }
}
