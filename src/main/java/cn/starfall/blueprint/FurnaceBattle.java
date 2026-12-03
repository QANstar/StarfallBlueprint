package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Server-authoritative attack clock. Locked aim and leap origin survive a world save. */
public final class FurnaceBattle {
    public enum Move { READY, DROP, SWEEP, CANNON, REPAIR, LEAP, RING, EXPOSED }
    static final int DROP_TICKS = 46;
    private static final Vec3 SKY_OFFSET = new Vec3(-26, 112, 18);
    final FurnaceWarden boss;
    final ServerBossEvent bar;
    BlockPos site;
    Move move = Move.READY;
    int remaining, cooldown = 45, phase = 1, calls;
    boolean turretsDeployed;
    Vec3 aim = Vec3.ZERO, origin = Vec3.ZERO;
    final Set<UUID> struck = new HashSet<>();

    FurnaceBattle(FurnaceWarden boss) {
        this.boss = boss;
        bar = new ServerBossEvent(boss.getName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
    }
    void begin(BlockPos center) {
        site = center.immutable(); boss.setPersistenceRequired();
        origin = Vec3.atBottomCenterOf(site); boss.setPos(origin.add(SKY_OFFSET));
        enter(Move.DROP, DROP_TICKS);
    }
    void enter(Move next, int ticks) {
        move = next; remaining = ticks;
        boss.syncPose(next, ticks);
        boss.setNoAi(next != Move.READY);
        boss.setNoGravity(next == Move.DROP || next == Move.LEAP);
        boss.getNavigation().stop(); boss.setDeltaMovement(Vec3.ZERO);
    }
    void tick(ServerLevel level) {
        phase = Math.max(phase, boss.getHealth() <= boss.getMaxHealth()*.30 ? 3 : boss.getHealth() <= boss.getMaxHealth()*.65 ? 2 : 1);
        bar.setProgress(boss.getHealth()/boss.getMaxHealth());
        bar.setColor(phase == 1 ? BossEvent.BossBarColor.BLUE : phase == 2 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED);
        bar.setName(boss.getDisplayName());
        if (site != null && move == Move.READY && boss.distanceToSqr(Vec3.atBottomCenterOf(site)) > 38*38) {
            boss.teleportTo(site.getX()+.5, site.getY(), site.getZ()+.5); boss.setTarget(null);
        }
        if (move == Move.READY) {
            if (--cooldown > 0) return;
            LivingEntity target = boss.getTarget();
            if (target == null || !target.isAlive() || boss.distanceToSqr(target)>48*48) return;
            aim = target.position(); origin = boss.position();
            if (phase == 3 && !turretsDeployed) { enter(Move.REPAIR,30); } else if (phase == 3 && calls++ % 2 == 0) {
                Vec3 step = aim.subtract(origin); double length = step.horizontalDistance();
                aim = origin.add(step.x * Math.min(1, 16/Math.max(.1,length)), 0, step.z * Math.min(1,16/Math.max(.1,length)));
                if (site != null) aim = new Vec3(aim.x, site.getY(), aim.z);
                enter(Move.LEAP, 36);
            } else if (phase == 2 && calls++ % 2 == 0) {
                enter(Move.REPAIR, 30);
            } else if (boss.distanceToSqr(target) < 36) {
                enter(Move.SWEEP, 26);
            } else {
                aim = target.getBoundingBox().getCenter(); enter(Move.CANNON, 32);
            }
            sound(level, SoundEvents.BEACON_ACTIVATE, 1.5f); return;
        }
        switch (move) {
            case DROP -> {
                // The first second marks the pad. The last second is an accelerating dive.
                double progress = Math.clamp((25.0 - remaining) / 24.0, 0, 1);
                Vec3 previous = boss.position();
                boss.setPos(origin.add(SKY_OFFSET.scale(1 - progress * progress)));
                boss.fallDistance = 0;
                if (remaining % 6 == 4) {
                    ring(level, origin, 6, ParticleTypes.FLAME);
                    ring(level, origin, Math.max(1, remaining * .4), ParticleTypes.END_ROD);
                    level.playSound(null, site, SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 3, 1.6f - remaining * .018f);
                }
                if (progress > 0) {
                    beam(level, previous.add(0,4,0), boss.position().add(0,4,0), ParticleTypes.FLAME);
                    level.sendParticles(ParticleTypes.LAVA, boss.getX(), boss.getY()+5, boss.getZ(), 10, 1, 1, 1, .1);
                }
                if (remaining == 1) {
                    impact(level);
                    eruption(level,origin,12);
                    level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, origin.x, origin.y+1, origin.z, 3, 2, .4, 2, 0);
                    for (int radius : new int[]{5, 12, 20}) ring(level,origin,radius,ParticleTypes.CLOUD);
                    for (var player : level.players()) applyLanding(player);
                }
            }
            case SWEEP -> {
                if (remaining % 5 == 0) ring(level, origin, 7, ParticleTypes.CRIT);
                if (remaining == 4) boss.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                if (remaining == 1) {
                    sound(level, SoundEvents.IRON_GOLEM_ATTACK, .65f);
                    for (int i=0; i<22; i++) {
                        double angle=i*Math.PI/11;
                        level.sendParticles(ParticleTypes.SWEEP_ATTACK,origin.x+6*Math.cos(angle),origin.y+2+Math.sin(angle),origin.z+6*Math.sin(angle),1,0,0,0,0);
                    }
                    for (var p : level.players()) if (eligible(p) && p.distanceToSqr(origin) <= 49 && boss.hasLineOfSight(p)) p.hurt(boss.damageSources().mobAttack(boss), 16);
                }
            }
            case CANNON -> {
                Vec3 muzzle = boss.position().add(0,6.5,0);
                Vec3 end = level.clip(new ClipContext(muzzle, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss)).getLocation();
                if (remaining%4 == 0 || remaining == 1) beam(level,muzzle,end,remaining == 1 ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK);
                if (remaining == 1) {
                    sound(level,SoundEvents.GENERIC_EXPLODE.value(),1.25f);
                    beam(level,muzzle,end,ParticleTypes.FLAME);
                    level.sendParticles(ParticleTypes.FLASH,muzzle.x,muzzle.y,muzzle.z,1,0,0,0,0);
                    level.sendParticles(ParticleTypes.FIREWORK,end.x,end.y,end.z,48,.7,.7,.7,.25);
                    level.sendParticles(ParticleTypes.EXPLOSION,end.x,end.y,end.z,3,.5,.5,.5,0);
                    // Intersect the same clipped segment that players saw during the tell.
                    for (var p : level.players()) if (eligible(p) && p.getBoundingBox().inflate(.45).clip(muzzle,end).isPresent()) p.hurt(boss.damageSources().mobAttack(boss),16);
                }
            }
            case REPAIR -> {
                if (!turretsDeployed) {
                    for (int i = 0; i < 4; i++) {
                        Vec3 anchor = FurnaceTurret.anchor(this, i);
                        if (remaining % 8 == 0) {
                            ring(level,anchor,1.2 + remaining*.04,ParticleTypes.ELECTRIC_SPARK);
                            beam(level,boss.position().add(0,5,0),anchor.add(0,1,0),ParticleTypes.ENCHANT);
                        }
                        if (remaining == 1) FurnaceTurret.deploy(level,this,i);
                    }
                    if (remaining == 1) turretsDeployed = true;
                }
                if (remaining == 1 && phase == 2) {
                    var existing = level.getEntitiesOfClass(FurnaceRepairDrone.class,boss.getBoundingBox().inflate(14),d -> boss.getUUID().equals(d.owner));
                    for (int i = existing.size(); i < 2; i++) FurnaceRepairDrone.deploy(level,boss,i);
                }
            }
            case LEAP -> {
                if (remaining % 4 == 0) ring(level, aim, 2.8, ParticleTypes.FLAME);
                if (remaining <= 20) {
                    double t = (21-remaining)/20.0;
                    boss.setPos(origin.lerp(aim,t).add(0,8*Math.sin(Math.PI*t),0)); boss.fallDistance = 0;
                }
                if (remaining == 1) { impact(level); struck.clear(); enter(Move.RING, 24); return; }
            }
            case RING -> {
                double radius = (25-remaining)*.65;
                if (remaining % 2 == 0 || remaining == 1) ring(level,aim,radius,ParticleTypes.ELECTRIC_SPARK);
                for (var p : level.players()) {
                    double distance = Math.hypot(p.getX()-aim.x,p.getZ()-aim.z);
                    if (eligible(p) && Math.abs(distance-radius)<.85 && p.getY()>=aim.y-1 && p.getY()<aim.y+.9 && struck.add(p.getUUID())) p.hurt(boss.damageSources().mobAttack(boss),14);
                }
                if (remaining == 1) { enter(Move.EXPOSED,60); return; }
            }
            case EXPOSED -> {
                if (remaining%5 == 0) level.sendParticles(ParticleTypes.ELECTRIC_SPARK,boss.getX(),boss.getY()+5,boss.getZ(),12,1,.65,1,.1);
            }
        }
        if (--remaining == 0) { enter(Move.READY,0); cooldown = phase == 3 ? 20 : 32; }
    }
    void applyLanding(net.minecraft.world.entity.player.Player player) {
        if (!eligible(player)) return;
        Vec3 offset = player.position().subtract(origin);
        double distance = offset.length();
        if (distance >= 24) return;
        if (distance < 16) {
            double falloff = 1 - distance / 16;
            player.hurt(boss.damageSources().mobAttack(boss), (float)(90 * falloff * falloff));
        }
        double impulse = .95 * (1 - distance / 24);
        Vec3 outward = new Vec3(offset.x, 0, offset.z).normalize();
        player.push(outward.x * impulse, .14 + .25 * impulse, outward.z * impulse);
        player.hurtMarked = true;
    }
    static boolean eligible(net.minecraft.world.entity.player.Player player) { return player.isAlive() && !player.isSpectator() && !player.isCreative(); }
    static void eruption(ServerLevel level, Vec3 base, double radius) {
        level.sendParticles(ParticleTypes.FLASH,base.x,base.y+2,base.z,1,0,0,0,0);
        for (int i=0; i<10; i++) {
            double angle = i*Math.PI/5;
            Vec3 tip = base.add(Math.cos(angle)*radius, 3+(i%3)*2, Math.sin(angle)*radius);
            beam(level,base.add(0,1,0),tip,ParticleTypes.FLAME);
            level.sendParticles(ParticleTypes.FIREWORK,tip.x,tip.y,tip.z,12,.6,.5,.6,.22);
        }
        ring(level,base,radius,ParticleTypes.LARGE_SMOKE);
    }
    private void impact(ServerLevel level) {
        sound(level, SoundEvents.GENERIC_EXPLODE.value(), .75f);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,boss.getX(),boss.getY()+.3,boss.getZ(),50,2,.4,2,.09);
    }
    private void sound(ServerLevel level, SoundEvent sound, float pitch) {
        level.playSound(null,boss.blockPosition(),sound,SoundSource.HOSTILE,2,pitch);
    }
    static void beam(ServerLevel level, Vec3 from, Vec3 to, SimpleParticleType particle) {
        int count = Math.max(1,(int)Math.ceil(from.distanceTo(to)/1.3));
        for (int i=0;i<=count;i++) { Vec3 p=from.lerp(to,(double)i/count); level.sendParticles(particle,p.x,p.y,p.z,1,0,0,0,0); }
    }
    static void ring(ServerLevel level, Vec3 center, double radius, SimpleParticleType particle) {
        for (int i=0;i<32;i++) { double a=i*Math.PI/16; level.sendParticles(particle,center.x+radius*Math.cos(a),center.y+.2,center.z+radius*Math.sin(a),1,0,0,0,0); }
    }
    void save(CompoundTag tag) {
        if (site != null) tag.putLong("Site",site.asLong());
        tag.putBoolean("TurretsDeployed", turretsDeployed);
        tag.putString("Move",move.name()); tag.putInt("Ticks",remaining); tag.putInt("Cooldown",cooldown); tag.putInt("Phase",phase); tag.putInt("Calls",calls);
        putPosition(tag,"Aim",aim); putPosition(tag,"Origin",origin);
        for (UUID id : struck) tag.putBoolean("Hit_"+id,true);
    }
    void load(CompoundTag tag) {
        if (!tag.contains("Move")) return;
        if (tag.contains("Site")) site=BlockPos.of(tag.getLong("Site"));
        turretsDeployed = tag.getBoolean("TurretsDeployed");
        enter(Move.valueOf(tag.getString("Move")),tag.getInt("Ticks"));
        cooldown=tag.getInt("Cooldown"); phase=tag.getInt("Phase"); calls=tag.getInt("Calls");
        aim=position(tag,"Aim"); origin=position(tag,"Origin");
        for (String key : tag.getAllKeys()) if (key.startsWith("Hit_")) struck.add(UUID.fromString(key.substring(4)));
    }
    private static void putPosition(CompoundTag tag,String key,Vec3 p) { tag.putDouble(key+"X",p.x); tag.putDouble(key+"Y",p.y); tag.putDouble(key+"Z",p.z); }
    private static Vec3 position(CompoundTag tag,String key) { return new Vec3(tag.getDouble(key+"X"),tag.getDouble(key+"Y"),tag.getDouble(key+"Z")); }
}
