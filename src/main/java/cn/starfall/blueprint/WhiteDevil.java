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
    public static final int CHARGE_TICKS = 18;
    public static final int RELEASE_TICKS = 8;
    private static final EntityDataAccessor<Integer> CAST_TIME =
            SynchedEntityData.defineId(WhiteDevil.class, EntityDataSerializers.INT);
    private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.WHITE,
            BossEvent.BossBarOverlay.PROGRESS);
    private int arrowCooldown = 35;

    WhiteDevil(EntityType<WhiteDevil> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 40;
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 120).add(Attributes.ARMOR, 6)
                .add(Attributes.ATTACK_DAMAGE, 8).add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.55).add(Attributes.FOLLOW_RANGE, 38);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CAST_TIME, 0);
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
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        bar.setName(getDisplayName());
        bar.setProgress(getHealth() / getMaxHealth());
        if (arrowCooldown > 0) arrowCooldown--;
        int windup = castTime();
        if (windup < 0) {
            entityData.set(CAST_TIME, windup + 1);
            return;
        }
        var target = getTarget();
        if (target == null || !target.isAlive() || distanceToSqr(target) > 32 * 32 || !hasLineOfSight(target)) {
            entityData.set(CAST_TIME, 0);
            return;
        }
        if (windup == 0) {
            if (arrowCooldown == 0 && distanceToSqr(target) >= 5 * 5) {
                entityData.set(CAST_TIME, CHARGE_TICKS);
                level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1, 1.35F);
            }
            return;
        }
        getNavigation().stop();
        getLookControl().setLookAt(target, 35, 30);
        entityData.set(CAST_TIME, --windup);
        if (windup > 0) {
            if (windup % 3 == 0) level.sendParticles(ParticleTypes.END_ROD, getX(), getEyeY(), getZ(), 6, 0.32, 0.38, 0.32, 0.02);
            return;
        }
        performRangedAttack(target, 1);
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
        arrowCooldown = enraged ? 25 : 46;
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
