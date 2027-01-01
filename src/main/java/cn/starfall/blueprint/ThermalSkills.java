package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import static cn.starfall.blueprint.EsperNetworking.Pattern.*;
import static cn.starfall.blueprint.Esper.Skill.*;

/** Delayed attacks commit to the telegraphed location, even when their caster turns. */
final class ThermalSkills {
    private static final Map<ServerLevel,List<Cast>> ACTIVE=new WeakHashMap<>();
    private static final Vec3 UP=new Vec3(0,1,0);
    private record Cast(UUID owner,Esper.Skill skill,Vec3 center,int rank,float radius,long start) {}

    static void schedule(LivingEntity owner,Esper.Skill skill,Vec3 at,int rank) {
        var level=(ServerLevel)owner.level();
        float r=skill==HAIL?4+rank*.4f:3+rank*.25f;
        ACTIVE.computeIfAbsent(level,k->new ArrayList<>()).add(new Cast(owner.getUUID(),skill,at,rank,r,level.getGameTime()));
        if(skill==FLAMETHROWER)return;
        if(skill==HAIL) {
            var roof=level.clip(new ClipContext(at.add(0,.2,0),at.add(0,10,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner));
            EsperNetworking.fracture(level,ICE_RAIN,at,roof.getLocation().subtract(at),r,80);
            EsperEffects.sound(level,at,SoundEvents.POWDER_SNOW_BREAK,.6f);
        } else {
            var forward=at.subtract(owner.position()).multiply(1,0,1).normalize();
            EsperNetworking.fracture(level,FROST_SWORD,at,forward.lengthSqr()<.1?new Vec3(0,0,1):forward,r,20);
            EsperEffects.sound(level,at,SoundEvents.TRIDENT_THROW.value(),.63f);
        }
    }
    static boolean hostile(LivingEntity owner,LivingEntity t) {
        if(owner instanceof ServerPlayer p)return PhaseCombat.valid(p,t);
        return t instanceof ServerPlayer && owner.canAttack(t);
    }
    static void damage(LivingEntity owner,LivingEntity t,boolean fire,float base) {
        if(owner instanceof ServerPlayer p) PhaseCombat.thermal(p,t,fire,base,false);
        else {
            if(fire)t.igniteForSeconds(3);
            else t.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,35,1));
            t.hurt(owner.damageSources().mobAttack(owner),base*.52f);
        }
    }
    static void jet(LivingEntity owner,Vec3 end,int rank,boolean burn){
        var level=(ServerLevel)owner.level();
        var from=owner.getEyePosition();
        Vec3 axis=end.subtract(from).normalize();
        double range=from.distanceTo(end);
        if(range<.45)return;
        EsperNetworking.fracture(level,FIRE_JET,from.add(axis.scale(.4)),axis,(float)range-.4f,5);
        level.sendParticles(ParticleTypes.SMALL_FLAME,end.x,end.y,end.z,5,.26,.25,.26,.045);
        if(!burn)return;
        EsperEffects.sound(level,from,SoundEvents.FIRECHARGE_USE,1.3f);
        for(var t:level.getEntitiesOfClass(LivingEntity.class,new AABB(from,end).inflate(1.5),
                e->hostile(owner,e) && owner.hasLineOfSight(e))) {
            double width=.24+Math.min(1,from.distanceTo(t.position())*.088);
            var box=t.getBoundingBox().inflate(width);
            if(box.contains(from) || box.clip(from,end).isPresent()) damage(owner,t,true,3+rank);
        }
    }
    static void tick(ServerLevel level) {
        var casts=ACTIVE.get(level);
        if(casts==null)return;
        casts.removeIf(c->{
            if(!(level.getEntity(c.owner) instanceof LivingEntity owner) || !owner.isAlive() || owner.isSpectator()
                    || owner instanceof ServerPlayer p && Esper.school(Esper.data(p))!=Esper.School.THERMAL
                    || !level.hasChunkAt(BlockPos.containing(c.center)))return true;
            int age=(int)(level.getGameTime()-c.start);
            if(c.skill==FLAMETHROWER) {
                if(age%5==0) {
                    Vec3 from=owner.getEyePosition();
                    Vec3 stop=from.add(c.center.add(0,1,0).subtract(from).normalize().scale(14));
                    jet(owner,level.clip(new ClipContext(from,stop,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner)).getLocation(),
                            c.rank,age%10==0);
                }
                return age>=20;
            }
            boolean sword=c.skill==ICEBLADE;
            if(sword?age<12:age<8 || (age-8)%12!=0)return !sword && age>=80;
            if(sword){
                EsperNetworking.fracture(level,ICE,c.center,UP,c.radius,15);
                EsperEffects.sound(level,c.center,SoundEvents.TRIDENT_HIT_GROUND, .65f);
            } else level.sendParticles(ParticleTypes.SNOWFLAKE,c.center.x,c.center.y+.2,c.center.z,14,c.radius*.45,.25,c.radius*.45,.04);
            for(var t:level.getEntitiesOfClass(LivingEntity.class,new AABB(c.center,c.center).inflate(c.radius),
                    e->hostile(owner,e) && e.distanceToSqr(c.center)<=c.radius*c.radius && owner.hasLineOfSight(e))) {
                if(sword && owner instanceof ServerPlayer p && PhaseCombat.mark(t,level.getGameTime())<0){
                    t.getPersistentData().remove("BaiwanMarkUntil");
                    t.getPersistentData().remove("BaiwanMark");
                    PhaseCombat.hit(p,t,(12+3*c.rank)*1.8f);
                    EsperEffects.bind(p,t,30);
                    level.sendParticles(ParticleTypes.SNOWFLAKE,t.getX(),t.getY()+1,t.getZ(),18,.3,.6,.3,.13);
                } else damage(owner,t,false,sword?12+3*c.rank:2+c.rank*.65f);
            }
            return sword || age>=80;
        });
        if(casts.isEmpty())ACTIVE.remove(level);
    }
}
