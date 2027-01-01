package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import static cn.starfall.blueprint.Esper.Skill.*;
import static cn.starfall.blueprint.EsperNetworking.Pattern.*;

final class SpatialControl {
    private static final Map<ServerPlayer, Zone> zones = new WeakHashMap<>();
    private static final Map<ServerPlayer, Grip> grips = new WeakHashMap<>();
    private static final Vec3 UP = new Vec3(0,1,0);
    private record Zone(ServerLevel world, Vec3 center, int radius, int level, long end) {}
    private static class Grip {
        final ServerLevel world;
        final int level;
        final UUID victim;
        double distance;
        SpatialStrata.Selection selection;
        float pitch,yaw;
        int radius;
        int offset;
        Grip(ServerPlayer p, int level, LivingEntity target) {
            this.level = level;
            radius=level;
            world = p.serverLevel();
            victim = target == null ? null : target.getUUID();
            if (target != null) distance = target.getBoundingBox().getCenter().distanceTo(p.getEyePosition());
        }
    }

    static int mode(ServerPlayer p) {
        var g = grips.get(p);
        return g == null ? 0 : g.victim == null ? 1 : 2;
    }

    static boolean toggleOff(ServerPlayer p, Esper.Skill skill) {
        if ((skill == STRATA && mode(p)==1) || (skill == PULL && mode(p)==2)) {
            grips.remove(p);
            return true;
        }
        return false;
    }

    static boolean begin(ServerPlayer p, Esper.Skill skill, int level) {
        if (EsperProjection.active(p)) return false;
        if (skill == SANCTUM) {
            var w = p.serverLevel();
            EsperEffects.stopShift(p, Esper.data(p));
            var z = new Zone(w,p.getBoundingBox().getCenter(),14+level*2,level,w.getGameTime()+120+level*20);
            zones.put(p,z);
            flight(p,true);
            EsperEffects.sound(w,z.center,SoundEvents.RESPAWN_ANCHOR_CHARGE,.55F);
            EsperNetworking.fracture(w,DETONATION,z.center,UP,z.radius*.6F,17);
            return true;
        }
        if (skill == STRATA) {
            if (!PlayerManual.allows(p,PlayerManual.ESPER) || !p.mayBuild()) return false;
            grips.put(p,new Grip(p,level,null));
            return true;
        }
        var hit = EsperEffects.target(p,EsperEffects.trace(p,18+level*4),e->EsperEffects.canAffect(p,e));
        if (!(hit instanceof LivingEntity victim) || victim.isPassenger() || victim.isVehicle()) return false;
        grips.put(p,new Grip(p,level,victim));
        return true;
    }

    static boolean inside(ServerPlayer p) {
        var z = zones.get(p);
        return z != null && p.serverLevel()==z.world && z.world.getGameTime()<z.end
            && p.getBoundingBox().getCenter().distanceToSqr(z.center)<=z.radius*z.radius;
    }

    // Only revoke flight granted here, never creative or another pre-existing grant.
    static void flight(ServerPlayer p, boolean enable) {
        var data = Esper.data(p);
        if (enable && !p.getAbilities().mayfly) {
            data.putBoolean("SanctumFlight",true);
            p.getAbilities().mayfly=true;
        } else if (!enable && data.getBoolean("SanctumFlight")) {
            data.remove("SanctumFlight");
            if (p.isCreative() || p.isSpectator()) return;
            p.getAbilities().mayfly=false;
            p.getAbilities().flying=false;
            p.resetFallDistance();
        } else return;
        p.onUpdateAbilities();
    }

    static void clear(ServerPlayer p) {
        grips.remove(p);
        if (zones.remove(p)!=null) flight(p,false);
    }

    static void tick(ServerPlayer p, CompoundTag d) {
        var z = zones.get(p);
        var g = grips.get(p);
        if (z==null && g==null) return;
        if (!d.getBoolean("Mode") || Esper.school(d)!=Esper.School.SPACE || p.isSpectator()) { clear(p); return; }
        if (z!=null) {
            long remaining=z.end-z.world.getGameTime();
            if (z.world!=p.serverLevel() || remaining<=0) {
                zones.remove(p);
                flight(p,false);
            } else {
                flight(p,inside(p));
                if (remaining%10==0) pulse(p,z);
            }
        }
        if (g==null) return;
        if (!Esper.canCast(p) || g.world!=p.serverLevel() || EsperProjection.active(p)) { grips.remove(p); return; }
        if (g.victim==null) {
            if (!PlayerManual.allows(p,PlayerManual.ESPER) || !p.mayBuild()) { grips.remove(p); return; }
            if (g.selection==null) {
                if (p.tickCount%2==0) SpatialStrata.highlight(p,SpatialStrata.select(p,SpatialStrata.aim(p,g.level),g.level,g.radius));
            } else {
                int desired=SpatialStrata.drag(p,g.selection.normal(),g.pitch,g.yaw,g.level);
                int step=Integer.signum(desired-g.offset);
                if (step!=0 && SpatialStrata.move(p,g.selection,step)) {
                    g.offset+=step;
                    g.selection=g.selection.shift(step);
                }
                SpatialStrata.highlight(p,g.selection);
            }
            return;
        }
        LivingEntity target=target(p,g);
        if (target==null) { grips.remove(p); return; }
        move(p,target,g.distance);
        if (p.tickCount%5==0) EsperNetworking.fracture(g.world,BIND,target.getBoundingBox().getCenter(),p.getLookAngle(),1,8);
    }

    private static void pulse(ServerPlayer p, Zone z) {
        EsperNetworking.fracture(z.world,DOME,z.center,UP,z.radius,12);
        for (var e:z.world.getEntitiesOfClass(LivingEntity.class,new AABB(z.center,z.center).inflate(z.radius),
                e->EsperEffects.canAffect(p,e) && e.getBoundingBox().getCenter().distanceToSqr(z.center)<=z.radius*z.radius)) {
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,18,3),p);
            e.hurt(p.damageSources().playerAttack(p),PhaseGear.damage(p,3+z.level));
            EsperNetworking.fracture(z.world,TARGET_SLASH,e.getBoundingBox().getCenter(),p.getLookAngle(),1.45F,12);
        }
    }

    private static LivingEntity target(ServerPlayer p, Grip g) {
        return g.world.getEntity(g.victim) instanceof LivingEntity e && EsperEffects.canAffect(p,e)
                && !e.isPassenger() && !e.isVehicle() && p.distanceTo(e)<24+g.level*4
                && p.hasLineOfSight(e) ? e : null;
    }

    private static void move(ServerPlayer p, LivingEntity e, double distance) {
        Vec3 start=e.position(), end=EsperEffects.trace(p,distance).add(0,-e.getBbHeight()*.5,0);
        int steps=Math.max(1,(int)Math.ceil(start.distanceTo(end)*3));
        Vec3 safe=start;
        for(int i=1;i<=steps;i++) {
            Vec3 point=start.lerp(end,(double)i/steps);
            if (!EsperEffects.safe(p.serverLevel(),e,point,false) || !EsperDomain.allows(p.serverLevel(),p,point)
                    || e instanceof ServerPlayer other && !EsperDomain.allows(p.serverLevel(),other,point)) break;
            safe=point;
        }
        e.teleportTo(safe.x,safe.y,safe.z);
        EsperEffects.push(e,Vec3.ZERO);
        e.resetFallDistance();
    }

    static void input(ServerPlayer p,int action) {
        var g=grips.get(p);
        if (g==null || !Esper.canCast(p) || p.serverLevel()!=g.world || !Esper.data(p).getBoolean("Mode")) return;
        if (g.victim==null) {
            if (action==Esper.Cast.GRAB && g.selection==null) {
                g.selection=SpatialStrata.select(p,SpatialStrata.aim(p,g.level),g.level,g.radius);
                g.pitch=p.getXRot();
                g.yaw=p.getYRot();
                g.offset=0;
            } else if (action==Esper.Cast.DROP) g.selection=null;
            else if (g.selection==null && (action==Esper.Cast.NEAR || action==Esper.Cast.FAR)) {
                g.radius=Math.clamp(g.radius+(action==Esper.Cast.FAR?1:-1),0,g.level);
                int size=g.radius*2+1;
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(size+" × "+size),true);
            }
            return;
        }
        var e=target(p,g);
        if (e==null) { grips.remove(p); return; }
        switch(action) {
            case Esper.Cast.NEAR -> g.distance=Math.max(2,g.distance-1);
            case Esper.Cast.FAR -> g.distance=Math.min(18+4*g.level,g.distance+1);
            case Esper.Cast.THROW, Esper.Cast.GRAB -> {
                if (action==Esper.Cast.THROW) EsperEffects.push(e,p.getLookAngle().scale(1.6+.32*g.level));
                else move(p,e,2);
                grips.remove(p);
                EsperNetworking.fracture(g.world,RIFT,e.getBoundingBox().getCenter(),p.getLookAngle(),1.2F,14);
            }
        }
    }
}
