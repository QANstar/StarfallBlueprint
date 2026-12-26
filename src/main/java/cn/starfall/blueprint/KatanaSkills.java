package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

final class KatanaSkills {
    static DamageSource source(ServerPlayer p) {
        return new DamageSource(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(NightKatana.DAMAGE),p);
    }

    static boolean target(ServerPlayer p,LivingEntity t) {
        return t!=p && t.isAlive() && t.isAttackable() && !t.isSpectator() && !p.isAlliedTo(t)
                && (!(t instanceof Player other) || p.canHarmPlayer(other)) && p.hasLineOfSight(t);
    }
    private static BlockHitResult clip(ServerPlayer p,Vec3 from,Vec3 to) {
        return p.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
    }

    // Use the same clipped eye ray for the damage path and the client ribbon.
    static Vec3 path(ServerPlayer p,boolean thunder) {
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

    static void thunder(ServerPlayer p,Vec3 path,NightKatana.Build build) {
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
        Wave(ServerPlayer p,Vec3 vector,NightKatana.Build build) {
            this.eye=p.getEyePosition();
            this.vector=vector;
            this.dimension=p.level().dimension();
            this.build=build;
        }
        boolean tick(ServerPlayer p) {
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
}
