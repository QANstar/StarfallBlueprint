package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

final class KatanaSkills {
    static DamageSource source(LivingEntity p) {
        return new DamageSource(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(NightKatana.DAMAGE),p);
    }

    static boolean target(LivingEntity p,LivingEntity t) {
        if (p instanceof Mob mob) return CombatTargets.allowed(mob,t) && p.hasLineOfSight(t);
        return t!=p && t.isAlive() && t.isAttackable() && !t.isSpectator() && !p.isAlliedTo(t)
                && (!(t instanceof Player other) || !other.isCreative() && ((Player)p).canHarmPlayer(other)) && p.hasLineOfSight(t);
    }
    private static BlockHitResult clip(LivingEntity p,Vec3 from,Vec3 to) {
        return p.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
    }

    // Use the same clipped eye ray for the damage path and the client ribbon.
    static Vec3 line(LivingEntity p) {
        Vec3 eye=p.getEyePosition();
        return clip(p,eye,eye.add(p.getLookAngle().scale(20))).getLocation().subtract(eye);
    }

    static Vec3 path(LivingEntity p,boolean thunder) {
        Vec3 eye=p.getEyePosition();
        Vec3 end=clip(p,eye,eye.add(p.getLookAngle().scale(thunder ? 12 : 16))).getLocation();
        if (thunder) {
            for (var t:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(eye,end).inflate(1))) {
                if (!target(p,t)) continue;
                var hit=t.getBoundingBox().inflate(.3).clip(eye,end);
                if (hit.isPresent()) end=hit.get();
            }
        }
        return end.subtract(eye);
    }

    static void thunder(LivingEntity p,Vec3 path,NightKatana.Build build) {
        Vec3 center=p.getEyePosition().add(path);
        p.level().playSound(null,center.x,center.y,center.z,SoundEvents.TRIDENT_THUNDER.value(),SoundSource.PLAYERS,.85F,1.3F);
        double radius=build.reach() ? 3.8:2.8;
        for (var t:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(radius))) {
            if (target(p,t) && t.getBoundingBox().distanceToSqr(center)<=radius*radius)
                Lingdie.hit(p,t,15+build.slashBonus(p.getMainHandItem())+4*BladeTempering.rank(p.getMainHandItem(),4));
        }
    }

    static final class Wave {
        private final Vec3 eye,vector;
        private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        private final NightKatana.Build build;
        private final int damage;
        private final Set<Integer> hit=new HashSet<>();
        private int age;
        Wave(LivingEntity p,Vec3 vector,NightKatana.Build build) {
            this.eye=p.getEyePosition();
            this.vector=vector;
            this.dimension=p.level().dimension();
            this.build=build;
            damage=12+build.slashBonus(p.getMainHandItem())+4*BladeTempering.rank(p.getMainHandItem(),5);
        }
        boolean tick(LivingEntity p) {
            if (!p.isAlive() || p.isSpectator() || p.level().dimension()!=dimension || vector.lengthSqr()<.01) return true;
            if (++age<3) return false;
            Vec3 from=eye.add(vector.scale((age-3)/8.0));
            var block=clip(p,from,eye.add(vector.scale((age-2)/8.0)));
            Vec3 end=block.getLocation();
            double width=build.reach() ? 1.4:.95;
            for (var t:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(from,end).inflate(width))) {
                if (!target(p,t) || hit.contains(t.getId())) continue;
                var bounds=t.getBoundingBox().inflate(width,.45,width);
                if (!bounds.contains(from) && bounds.clip(from,end).isEmpty()) continue;
                hit.add(t.getId());
                Lingdie.hit(p,t,damage);
            }
            return age>=10 || block.getType()!=HitResult.Type.MISS;
        }
    }

    static LivingEntity aimed(Player p) {
        Vec3 eye=p.getEyePosition(), end=clip(p,eye,eye.add(p.getLookAngle().scale(18))).getLocation();
        LivingEntity nearest=null;
        double distance=eye.distanceToSqr(end);
        for (var t:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(eye,end).inflate(1),t->target(p,t))) {
            var box=t.getBoundingBox().inflate(.3);
            if(box.contains(eye))return t;
            var hit=box.clip(eye,end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get())<distance) {
                distance=eye.distanceToSqr(hit.get());
                nearest=t;
            }
        }
        return nearest;
    }

    static final class Flurry {
        private final UUID victim;
        private final Vec3 direction;
        private final ServerLevel level;
        private final int damage;
        private double remaining=18;
        private int age,travel;

        private Flurry(LivingEntity p,LivingEntity t) {
            level=(ServerLevel)p.level();
            victim=t==null ? null:t.getUUID();
            direction=p.getLookAngle().normalize();
            var sword=p.getMainHandItem();
            damage=p instanceof Player ? 7+NightKatana.Build.read(sword).slashBonus(sword)+BladeTempering.rank(sword,5):4;
        }
        static Flurry begin(LivingEntity p,LivingEntity t) {
            if (p.isPassenger() || !p.isAlive() || p.isSpectator()) return null;
            if (t!=null && (p.distanceToSqr(t)>19*19 || !target(p,t))) return null;
            p.level().playSound(null,p.blockPosition(),SoundEvents.TRIDENT_RIPTIDE_1.value(),p.getSoundSource(),.9f,1.5f);
            return new Flurry(p,t);
        }
        private void move(LivingEntity p,Vec3 velocity) {
            p.setDeltaMovement(velocity);
            p.hurtMarked=true;
            p.fallDistance=0;
        }
        void cancel(LivingEntity p){
            if(p.level()==level && p.isAlive() && !p.isPassenger())move(p,Vec3.ZERO);
        }
        private boolean advance(LivingEntity p,LivingEntity t) {
            Vec3 delta=t==null ? direction.scale(remaining):t.position().subtract(p.position());
            double distance=Math.min(remaining,delta.length()-(t==null?0:1.1+t.getBbWidth()/2));
            if(distance<.08)return false;
            Vec3 step=delta.normalize().scale(Math.min(2.25,distance));
            if(p.onGround() && step.y<0)step=new Vec3(step.x,0,step.z);
            // Sweep the entire body before sending a velocity, including diagonal ascents.
            Vec3 safe=Vec3.ZERO;
            for(int i=1;i<=12;i++){
                var offset=step.scale(i/12.0);
                var box=p.getBoundingBox().move(offset);
                if(!level.hasChunkAt(net.minecraft.core.BlockPos.containing(box.getCenter()))
                        || !level.getWorldBorder().isWithinBounds(box) || !level.noCollision(p,box))break;
                safe=offset;
            }
            if(safe.lengthSqr()<.005)return false;
            remaining-=safe.length();
            move(p,safe);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                    p.getX(),p.getY()+.8,p.getZ(),10,.23,.4,.23,.04);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,
                    p.getX(),p.getY()+.65,p.getZ(),7,.18,.3,.18,.08);
            return true;
        }
        boolean tick(LivingEntity p) {
            if(p.level()!=level || !p.isAlive() || p.isSpectator() || p.isPassenger())return true;
            LivingEntity t=victim!=null && level.getEntity(victim) instanceof LivingEntity e && target(p,e) ? e:null;
            if(age==0 && travel++<8 && remaining>0 && (victim==null || t!=null) && advance(p,t))return false;
            move(p,Vec3.ZERO);
            if(age==0 && p instanceof Player){
                var sword=p.getMainHandItem();
                var data=CatalogueEquipment.getData(sword);
                data.putInt("Cut",NightKatana.Move.FLURRY.ordinal());
                data.putLong("CutTime",level.getGameTime());
                CatalogueEquipment.setData(sword,data);
            }
            if (age++%3==0) {
                Vec3 center=t!=null && p.distanceToSqr(t)<=16 ? t.getBoundingBox().getCenter():
                        p.getBoundingBox().getCenter().add(direction.scale(1.7));
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,center.x,center.y,center.z,1,.3,.4,.3,0);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,center.x,center.y,center.z,12,.35,.5,.35,.08);
                level.playSound(null,p.blockPosition(),SoundEvents.PLAYER_ATTACK_SWEEP,p.getSoundSource(),.85f,1+age*.04f);
                p.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
                for(var enemy:level.getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(2))){
                    if(p.distanceToSqr(enemy)>16 || !target(p,enemy) || !Lingdie.hit(p,enemy,damage))continue;
                    enemy.igniteForSeconds(4);
                    enemy.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER,80,1),p);
                }
            }
            return age>=13;
        }
    }
}
