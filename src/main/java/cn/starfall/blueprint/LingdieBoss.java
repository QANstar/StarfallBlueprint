package cn.starfall.blueprint;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class LingdieBoss extends Monster {
    private final ServerBossEvent bar=new ServerBossEvent(getDisplayName(),BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.PROGRESS);
    private int timer=60;
    private Vec3 aim;

    LingdieBoss(EntityType<LingdieBoss> type,Level level) {
        super(type,level);
        setPersistenceRequired();
        xpReward=90;
    }
    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,320).add(Attributes.ARMOR,12)
                .add(Attributes.ATTACK_DAMAGE,10).add(Attributes.MOVEMENT_SPEED,.34)
                .add(Attributes.KNOCKBACK_RESISTANCE,.8).add(Attributes.FOLLOW_RANGE,36);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1.12,true));
        goalSelector.addGoal(2,new LookAtPlayerGoal(this,Player.class,20));
        targetSelector.addGoal(1,new NearestAttackableTargetGoal<>(this,Player.class,true));
    }
    @Override public void startSeenByPlayer(ServerPlayer p){super.startSeenByPlayer(p);bar.addPlayer(p);}
    @Override public void stopSeenByPlayer(ServerPlayer p){super.stopSeenByPlayer(p);bar.removePlayer(p);}
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        bar.setProgress(getHealth()/getMaxHealth());
        var t=getTarget();
        if(t==null || !t.isAlive() || !hasLineOfSight(t)){timer=45;aim=null;return;}
        var level=(ServerLevel)level();
        boolean phase=getHealth()<=getMaxHealth()/2;
        if(--timer>24)return;
        if(timer==24 || aim==null){
            aim=t.position();
            level.playSound(null,blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.HOSTILE,2,.8f);
        }
        getNavigation().stop();
        getLookControl().setLookAt(t,90,90);
        if(timer>12){
            for(int i=0;i<24;i++){
                double a=i*Math.PI/12+timer*.08;
                level.sendParticles(Lingdie.DUST,aim.x+Math.cos(a)*3,aim.y+.18,aim.z+Math.sin(a)*3,1,0,0,0,0);
            }
        }else if(timer%(phase?3:6)==0){
            swing(InteractionHand.MAIN_HAND);
            level.playSound(null,blockPosition(),SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.HOSTILE,1,1.6f);
            for(int i=-12;i<=12;i++){
                var v=aim.add(new Vec3(i*.25,1+i*.06,0).yRot(timer*.8f));
                level.sendParticles(Lingdie.DUST,v.x,v.y,v.z,1,0,0,0,0);
            }
            for(Player p:level.players()) {
                if(p.distanceToSqr(aim)>9 || !canAttack(p) || !hasLineOfSight(p))continue;
                if(p.hurt(KatanaSkills.source(this),6)){
                    p.addEffect(new MobEffectInstance(Lingdie.WOUND,60),this);
                    heal(2);
                }
            }
        }
        if(timer<=0)timer=phase?60:92;
    }
    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean recentlyHit) {
        super.dropCustomDeathLoot(level,source,recentlyHit);
        level.sendParticles(ParticleTypes.END_ROD,getX(),getY()+1,getZ(),60,.5,.9,.5,.1);
        level.sendParticles(Lingdie.DUST,getX(),getY()+1,getZ(),100,.7,.6,.7,.1);
        level.playSound(null,blockPosition(),SoundEvents.AMETHYST_CLUSTER_BREAK,SoundSource.HOSTILE,2,.7f);
        var drop=spawnAtLocation(NightKatana.SPIRIT.get());
        if(drop!=null){drop.setGlowingTag(true);drop.setExtendedLifetime();}
    }
}
