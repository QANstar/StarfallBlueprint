package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;

/** Server-owned channels. Heartbeats stop stuck keys, disconnects and stale loadouts. */
final class EsperChannel {
    private static final Map<ServerPlayer, Channel> CHANNELS = new WeakHashMap<>();
    static final int GROW_TICKS = 80;
    private static final class Channel {
        final ServerLevel world;
        final int slot, level;
        final Esper.Skill skill;
        final long start;
        final Vec3 focus;
        final LivingEntity selected;
        final Object bindingToken = new Object();
        long heartbeat;
        int elapsed;
        long lastTick = Long.MIN_VALUE;
        Channel(ServerPlayer p, int slot, Esper.Skill skill, int level, long now) {
            world = p.serverLevel(); this.slot = slot; this.skill = skill; this.level = level;
            start = heartbeat = now;
            Vec3 aimed = skill == Esper.Skill.COLLAPSE ? EsperEffects.trace(p, 12 + level * 2) : EsperProjection.eye(p);
            selected = skill == Esper.Skill.COLLAPSE && EsperEffects.target(p, aimed,
                    e -> EsperEffects.canAffect(p, e) && !e.isInvisibleTo(p)) instanceof LivingEntity living ? living : null;
            focus = selected == null ? aimed.subtract(EsperProjection.look(p).scale(.5)) : selected.getBoundingBox().getCenter();
        }
    }
    static boolean active(ServerPlayer p) { return CHANNELS.containsKey(p); }
    static boolean begin(ServerPlayer p, int slot, Esper.Skill skill, int level, long now) {
        if (active(p) || EsperVolley.active(p)) return false;
        Channel c = new Channel(p, slot, skill, level, now);
        if(skill==Esper.Skill.FLAMETHROWER) {
            ThermalSkills.jet(p,EsperEffects.trace(p,10+level),level,true);
            CHANNELS.put(p,c);
            return true;
        }
        if (skill==Esper.Skill.ECHO || skill==Esper.Skill.SOLAR) {
            if (skill==Esper.Skill.ECHO && !PhaseCombat.cast(p,Esper.data(p),skill,level)) return false;
            if (skill==Esper.Skill.SOLAR) PhaseWeather.sun(p,0);
            CHANNELS.put(p,c);
            return true;
        }
        if (skill == Esper.Skill.COLLAPSE && c.selected == null && c.focus.distanceToSqr(EsperProjection.eye(p)) < 4) return false;
        CHANNELS.put(p, c);
        if (skill == Esper.Skill.SURGE) EsperElectric.chargeOrb(p);
        else if (skill == Esper.Skill.SLASH) EsperEffects.slash(p, level);
        else {
            if (c.selected != null) EsperEffects.bind(p, c.selected, 8, c.bindingToken);
            showSphere(p, c, radius(level, 0));
        }
        return true;
    }
    static void hold(ServerPlayer p, int slot, long now) {
        Channel c = CHANNELS.get(p);
        if (c != null && c.slot == slot) c.heartbeat = now;
    }
    static void cancel(ServerPlayer p) {
        Channel c = CHANNELS.remove(p);
        if (c != null && c.skill == Esper.Skill.SURGE) EsperNetworking.aura(p, EsperNetworking.Aura.CHARGING, 0, 0);
        if (c != null && c.selected != null) EsperEffects.unbind(c.selected, c.bindingToken);
    }
    static boolean release(ServerPlayer p, int slot, long now) {
        Channel c = CHANNELS.get(p);
        if (c == null || c.slot != slot) return false;
        if (c.skill==Esper.Skill.SOLAR && valid(p,Esper.data(p),c,now))
            PhaseWeather.launch(p,c.level,Math.clamp((now-c.start)/60f,0,1));
        if (valid(p, Esper.data(p), c, now) && c.skill == Esper.Skill.COLLAPSE) explode(p, c);
        if (c.skill == Esper.Skill.SURGE && valid(p, Esper.data(p), c, now))
            EsperElectric.launchOrb(p, c.level, Math.clamp((now - c.start) / 30F, 0, 1));
        cancel(p);
        return true;
    }
    private static boolean valid(ServerPlayer p, CompoundTag d, Channel c, long now) {
        return Esper.canCast(p) && d.getBoolean("Mode") && p.serverLevel() == c.world
                && Esper.school(d) == c.skill.school && Esper.slot(d, c.slot) == c.skill.ordinal()
                && Esper.level(d, c.skill) == c.level && now - c.heartbeat <= 12;
    }
    static double radius(int level, int elapsed) {
        return 1 + (3 + level * .65) * Math.clamp(elapsed / (double) GROW_TICKS, 0, 1);
    }
    static void tick(ServerPlayer p, CompoundTag d, long now) {
        Channel c = CHANNELS.get(p);
        if (c == null) return;
        if (!valid(p, d, c, now)) { cancel(p); return; }
        if (c.lastTick == now) return;
        c.lastTick = now;
        c.elapsed = (int) (now - c.start);
        if(c.skill==Esper.Skill.FLAMETHROWER) {
            if(c.elapsed>=100){cancel(p);return;}
            if(c.elapsed>0 && c.elapsed%5==0) {
                int cost=PhaseGear.cost(d,3);
                if(d.getInt("Power")<cost){cancel(p);return;}
                d.putInt("Power",d.getInt("Power")-cost);
                ThermalSkills.jet(p,EsperEffects.trace(p,10+c.level),c.level,c.elapsed%10==0);
            }
            return;
        }
        if (c.skill==Esper.Skill.ECHO) {
            if (c.elapsed>0 && c.elapsed%5==0) {
                int price=PhaseGear.cost(d,5);
                if (d.getInt("Power")<price || PhaseCombat.echoes(p).size()>=PhaseCombat.limit(d)) { cancel(p); return; }
                if (PhaseCombat.randomEcho(p,c.level)) d.putInt("Power",d.getInt("Power")-price);
            }
            return;
        }
        if (c.skill==Esper.Skill.SOLAR) {
            if (c.elapsed>=60) release(p,c.slot,now);
            else if (c.elapsed%3==0) PhaseWeather.sun(p,c.elapsed/60f);
            return;
        }
        if (c.skill == Esper.Skill.SURGE) {
            if (c.elapsed >= 30) release(p, c.slot, now);
            return;
        }
        int interval = c.skill == Esper.Skill.SLASH ? 10 : 5;
        if (c.elapsed <= 0 || c.elapsed % interval != 0) return;
        int discount = Esper.level(d, Esper.Skill.RESONANCE) / 2;
        int cost = c.skill == Esper.Skill.SLASH ? Math.max(1, 3 - discount) : 5 - discount;
        cost = PhaseGear.cost(d,cost);
        if (d.getInt("Power") < cost) { release(p, c.slot, now); return; }
        d.putInt("Power", d.getInt("Power") - cost);
        if (c.skill == Esper.Skill.SLASH) { EsperEffects.slash(p, c.level); return; }
        double radius = radius(c.level, c.elapsed);
        showSphere(p, c, radius);
        if (c.selected != null && c.selected.level() == c.world && c.selected.isAlive())
            EsperEffects.bind(p, c.selected, 8, c.bindingToken);
        for (LivingEntity target : victims(p, c, radius)) {
            if (target != c.selected) EsperEffects.bind(p, target, 8);
            if (c.elapsed % 10 == 0) target.hurt(p.damageSources().playerAttack(p), PhaseGear.damage(p,2 + c.level));
        }
        if (c.elapsed >= GROW_TICKS) { explode(p, c); cancel(p); }
    }
    private static void showSphere(ServerPlayer p, Channel c, double radius) {
        EsperNetworking.fracture(c.world, EsperNetworking.Pattern.SINGULARITY, c.focus,
                EsperProjection.look(p), (float) radius, 7);
    }
    private static List<LivingEntity> victims(ServerPlayer p, Channel c, double r) {
        return c.world.getEntitiesOfClass(LivingEntity.class, new AABB(c.focus, c.focus).inflate(r),
                e -> EsperEffects.canAffect(p, e) && e.getBoundingBox().getCenter().distanceToSqr(c.focus) <= r * r
                    && c.world.clip(new net.minecraft.world.level.ClipContext(c.focus, e.getBoundingBox().getCenter(),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p))
                        .getType() == HitResult.Type.MISS);
    }
    private static void explode(ServerPlayer p, Channel c) {
        double r = radius(c.level, c.elapsed);
        float strength = Math.clamp(c.elapsed / (float) GROW_TICKS, .12F, 1);
        for (LivingEntity target : victims(p, c, r + .7)) {
            target.invulnerableTime = 0;
            target.hurt(p.damageSources().playerAttack(p), PhaseGear.damage(p,(16 + c.level * 7) * strength));
        }
        EsperNetworking.fracture(c.world, EsperNetworking.Pattern.DETONATION, c.focus, EsperProjection.look(p), (float) r, 26);
        EsperCollapse.enqueue(p, c.focus, r, c.level);
        EsperEffects.sound(c.world, c.focus, net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), .55F);
    }
    private EsperChannel() {}
}
