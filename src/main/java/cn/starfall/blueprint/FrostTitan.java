package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class FrostTitan extends PathfinderMob {
    private UUID summoner;
    private int rank, recovery;
    private long expires;

    FrostTitan(EntityType<FrostTitan> type, Level level) {
        super(type,level);
        setPersistenceRequired();
    }
    static AttributeSupplier.Builder attributes(){
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,64).add(Attributes.ARMOR,8)
                .add(Attributes.MOVEMENT_SPEED,.31).add(Attributes.KNOCKBACK_RESISTANCE,.92)
                .add(Attributes.STEP_HEIGHT,1.1);
    }
    static boolean summon(LivingEntity caster,int rank) {
        var level=(ServerLevel)caster.level();
        var titan=PhaseGear.TITAN.get().create(level);
        for(int i=0;i<12;i++) {
            var side=new Vec3(0,0,3.25).yRot((float)(i*2.4-Math.toRadians(caster.getYRot())));
            var base=BlockPos.containing(caster.position().add(side));
            for(int y=1;y>=-2;y--){
                var at=Vec3.atBottomCenterOf(base.above(y));
                if(!EsperEffects.safe(level,titan,at,true) || level.clip(new net.minecraft.world.level.ClipContext(
                        caster.getEyePosition(),at.add(0,1.5,0),net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE,caster)).getType()!=net.minecraft.world.phys.HitResult.Type.MISS)continue;
                titan.summoner=caster.getUUID();
                titan.rank=rank;
                titan.expires=level.getGameTime()+240+40*rank;
                titan.moveTo(at.x,at.y,at.z,caster.getYRot(),0);
                if(!level.addFreshEntity(titan))return false;
                for(var old:level.getEntitiesOfClass(FrostTitan.class,caster.getBoundingBox().inflate(64),
                        t->t!=titan && caster.getUUID().equals(t.summoner)))old.dismiss(level);
                titan.impact(level);
                return true;
            }
        }
        return false;
    }
    private void impact(ServerLevel level){
        EsperNetworking.fracture(level,EsperNetworking.Pattern.ICE,position(),new Vec3(0,1,0),3,14);
        EsperEffects.sound(level,position(),SoundEvents.IRON_GOLEM_ATTACK,.65f);
    }
    private void dismiss(ServerLevel level){
        level.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+1.6,getZ(),38,.6,1,.6,.12);
        discard();
    }
    @Override public boolean isAlliedTo(Entity other){
        if(other.getUUID().equals(summoner))return true;
        if(summoner!=null && level() instanceof ServerLevel level && level.getEntity(summoner) instanceof LivingEntity owner
                && other!=this && owner.isAlliedTo(other))return true;
        return super.isAlliedTo(other);
    }
    @Override public boolean canBeLeashed(){return false;}
    @Override protected boolean shouldDropLoot(){return false;}
    @Override public void tick(){
        super.tick();
        if(!(level() instanceof ServerLevel level) || !isAlive())return;
        if(summoner==null || level.getGameTime()>=expires || !(level.getEntity(summoner) instanceof LivingEntity owner)
                || !owner.isAlive() || owner.isSpectator() || owner.distanceToSqr(this)>48*48
                || owner instanceof ServerPlayer p && Esper.school(Esper.data(p))!=Esper.School.THERMAL){
            dismiss(level);
            return;
        }
        if(recovery>0)recovery--;
        if(tickCount%6!=1)return;
        var enemy=level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(15),
                t->t!=this && t!=owner && (owner instanceof RunawayEsper || t instanceof Enemy || t==owner.getLastHurtByMob())
                    && ThermalSkills.hostile(owner,t) && hasLineOfSight(t) && owner.distanceToSqr(t)<20*20)
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if(enemy==null) {
            if(distanceToSqr(owner)>25)getNavigation().moveTo(owner,1.15);
            else getNavigation().stop();
            return;
        }
        getLookControl().setLookAt(enemy,60,45);
        if(distanceToSqr(enemy)>11) {
            getNavigation().moveTo(enemy,1.22);
            return;
        }
        getNavigation().stop();
        if(recovery>0)return;
        recovery=30;
        swing(InteractionHand.MAIN_HAND);
        impact(level);
        for(var t:level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(4),
                t->t!=this && t.distanceToSqr(this)<16 && (t==enemy || t instanceof Enemy || owner instanceof RunawayEsper)
                        && ThermalSkills.hostile(owner,t) && hasLineOfSight(t))) {
            ThermalSkills.damage(owner,t,false,5+rank);
            t.knockback(.45,getX()-t.getX(),getZ()-t.getZ());
        }
    }
}
