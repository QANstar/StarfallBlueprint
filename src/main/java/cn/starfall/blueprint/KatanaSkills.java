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
                t.hurt(source(p),build.reach() ? 15:18);
        }
    }

    static final class Wave {
        private final Vec3 eye,vector;
        private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        private final NightKatana.Build build;
        private final Set<Integer> hit=new HashSet<>();
        private int age;
        Wave(LivingEntity p,Vec3 vector,NightKatana.Build build) {
            this.eye=p.getEyePosition();
            this.vector=vector;
            this.dimension=p.level().dimension();
            this.build=build;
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
                t.hurt(source(p),build.reach() ? 12:15);
            }
            return age>=10 || block.getType()!=HitResult.Type.MISS;
        }
    }

    static LivingEntity aimed(Player p) {
        Vec3 eye=p.getEyePosition(), end=clip(p,eye,eye.add(p.getLookAngle().scale(18))).getLocation();
        LivingEntity nearest=null;
        double distance=eye.distanceToSqr(end);
        for (var t:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(eye,end).inflate(1),t->target(p,t))) {
            var hit=t.getBoundingBox().inflate(.3).clip(eye,end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get())<distance) {
                distance=eye.distanceToSqr(hit.get());
                nearest=t;
            }
        }
        return nearest;
    }

    static final class Flurry {
        private final UUID victim;
        private int age;
        private Flurry(LivingEntity t) { victim=t.getUUID(); }

        static Flurry begin(LivingEntity p,LivingEntity t) {
            if (t==null || p.isPassenger() || p.distanceToSqr(t)>18*18 || !target(p,t)) return null;
            var level=(ServerLevel)p.level();
            Vec3 forward=Vec3.directionFromRotation(0,t.getYRot());
            for (double offset:new double[]{0,.65,-.65}) {
                Vec3 at=t.position().add(forward.yRot((float)offset).scale(1.1+t.getBbWidth()/2));
                var box=p.getBoundingBox().move(at.subtract(p.position()));
                if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(at)) || !level.getWorldBorder().isWithinBounds(box)
                        || !level.noCollision(p,box) || level.containsAnyLiquid(box)
                        || clip(p,t.getEyePosition(),at.add(0,p.getEyeHeight(),0)).getType()!=HitResult.Type.MISS) continue;
                FurnaceBattle.beam(level,p.getEyePosition(),at.add(0,1,0),net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME);
                float yaw=(float)Math.toDegrees(Math.atan2(at.x-t.getX(),t.getZ()-at.z));
                if (p instanceof net.minecraft.server.level.ServerPlayer player) player.connection.teleport(at.x,at.y,at.z,yaw,0);
                else { p.teleportTo(at.x,at.y,at.z); p.setYRot(yaw); }
                p.fallDistance=0;
                p.setDeltaMovement(Vec3.ZERO);
                level.playSound(null,p.blockPosition(),SoundEvents.ENDERMAN_TELEPORT,p.getSoundSource(),1,1.5f);
                return new Flurry(t);
            }
            return null;
        }

        boolean tick(LivingEntity p) {
            var level=(ServerLevel)p.level();
            if (!(level.getEntity(victim) instanceof LivingEntity t) || !target(p,t) || p.distanceToSqr(t)>16) return true;
            if (age++%3==0) {
                var center=t.getBoundingBox().getCenter();
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,center.x,center.y,center.z,1,.3,.4,.3,0);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,center.x,center.y,center.z,12,.35,.5,.35,.08);
                level.playSound(null,t.blockPosition(),SoundEvents.PLAYER_ATTACK_SWEEP,p.getSoundSource(),.85f,1+age*.04f);
                p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                if (t.hurt(source(p),p instanceof Player ? 7:4)) {
                    t.igniteForSeconds(4);
                    t.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER,80,1),p);
                }
            }
            return age>=13;
        }
    }
}
