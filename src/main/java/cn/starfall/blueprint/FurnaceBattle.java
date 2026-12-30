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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Server-authoritative attack clock. Locked aim and leap origin survive a world save. */
public final class FurnaceBattle {
    public enum Move { READY, DROP, SWEEP, CANNON, REPAIR, LEAP, RING, EXPOSED, LAND, BARRAGE, HOVER, DESCEND }
    // Full netherite (20 armor, 12 toughness) on Normal takes 22.51 and 17.57 HP respectively.
    static final float MELEE_DAMAGE = 42, RANGED_DAMAGE = 36;
    static final int DROP_TICKS = 46;
    private static final Vec3 SKY_OFFSET = new Vec3(-26, 112, 18);
    final FurnaceWarden boss;
    final ServerBossEvent bar;
    BlockPos site;
    Move move = Move.READY;
    int remaining, cooldown = 16, phase = 1, calls;
    boolean turretsDeployed;
    final Map<UUID, BlockPos> turrets = new HashMap<>();
    private int hoverTicks, attacks, loadedHoverTicks, breachClock;
    private long breachReset;
    private int breached;
    private final java.util.Set<Long> refused=new java.util.HashSet<>();
    private Vec3 sky = SKY_OFFSET;
    Vec3 aim = Vec3.ZERO, origin = Vec3.ZERO, lastReadyPos = Vec3.ZERO;
    final Set<UUID> struck = new HashSet<>();
    private final List<UUID> locks = new ArrayList<>(3);
    private int rotation, extraPlayers, rosterDelay;

    FurnaceBattle(FurnaceWarden boss) {
        this.boss = boss;
        bar = new ServerBossEvent(boss.getName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
    }
    void begin(BlockPos center) {
        site = center.immutable(); boss.setPersistenceRequired();
        dropAt(Vec3.atBottomCenterOf(site));
    }
    void dropAt(Vec3 point) {
        origin = point;
        boss.setPersistenceRequired();
        sky = site == null ? new Vec3(0, Math.clamp(boss.level().getMaxBuildHeight()-point.y-10, 0, 80), 0) : SKY_OFFSET;
        boss.setPos(origin.add(sky));
        enter(Move.DROP, DROP_TICKS);
    }
    void interruptWeapon(boolean pulse) {
        // Never cancel flight, compulsory turret deployment or a projectile already released.
        if (move!=Move.CANNON && !(pulse && move==Move.REPAIR && turretsDeployed)) return;
        enter(Move.READY,0);
        cooldown=20;
    }
    void enter(Move next, int ticks) {
        locks.clear();
        move = next; remaining = ticks;
        boss.syncPose(next, ticks);
        boss.setNoAi(next != Move.READY);
        boss.setNoGravity(next == Move.DROP || next == Move.LEAP || next == Move.BARRAGE || next == Move.HOVER || next == Move.DESCEND);
        boss.getNavigation().stop(); boss.setDeltaMovement(Vec3.ZERO);
    }
    private int scanDelay;
    private LivingEntity acquire(ServerLevel level, int range) {
        var current=boss.getTarget();
        if (current!=null && (!CombatTargets.allowed(boss,current) || boss.distanceToSqr(current)>range*range)) {
            boss.setTarget(null);
            current=null;
            scanDelay=0;
        }
        if (scanDelay--<=0) {
            scanDelay=9;
            var next=CombatTargets.nearest(level,boss,boss,range,false);
            if (next!=current) boss.setTarget(next);
        }
        return boss.getTarget();
    }

    private net.minecraft.world.damagesource.DamageSource shockwave(Vec3 center) {
        var attack=boss.damageSources().mobAttack(boss);
        return new net.minecraft.world.damagesource.DamageSource(attack.typeHolder(),boss) {
            @Override public Vec3 getSourcePosition() { return center; }
        };
    }
    private List<LivingEntity> victims(ServerLevel level,AABB area) {
        return level.getEntitiesOfClass(LivingEntity.class,area,e -> CombatTargets.allowed(boss,e));
    }

    void refreshRoster(List<? extends Player> players) {
        extraPlayers=0;
        if (!FurnaceBreachConfig.SCALING.get()) return;
        int count=0;
        for (Player p : players) {
            if (p instanceof net.neoforged.neoforge.common.util.FakePlayer || !CombatTargets.allowed(boss,p)
                    || boss.distanceToSqr(p)>48*48) continue;
            if (++count==4) break;
        }
        extraPlayers=Math.max(0,count-1);
    }
    float incomingMultiplier() { return 1f-.08f*extraPlayers; }

    void tick(ServerLevel level) {
        if (rosterDelay--<=0) { refreshRoster(level.players()); rosterDelay=9; }
        phase = Math.max(phase, boss.getHealth() <= boss.getMaxHealth()*.30 ? 3 : boss.getHealth() <= boss.getMaxHealth()*.65 ? 2 : 1);
        bar.setProgress(boss.getHealth()/boss.getMaxHealth());
        bar.setColor(phase == 1 ? BossEvent.BossBarColor.BLUE : phase == 2 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED);
        bar.setName(boss.getDisplayName());
        if (site != null && move == Move.READY && boss.distanceToSqr(Vec3.atBottomCenterOf(site)) > 38*38) {
            boss.teleportTo(site.getX()+.5, site.getY(), site.getZ()+.5); boss.setTarget(null);
        }
        if (move == Move.READY) {
            LivingEntity target = acquire(level,48);
            if (target != null) {
                if (++breachClock >= 8) {
                    breachClock = 0;
                    boolean stuck = boss.horizontalCollision || (lastReadyPos != Vec3.ZERO && boss.position().subtract(lastReadyPos).horizontalDistanceSqr() < 0.35);
                    if (stuck && boss.distanceToSqr(target) > 16) breachForwardWall(level, target);
                    lastReadyPos = boss.position();
                }
            }
            if (--cooldown > 0) return;
            if (target == null) return;
            aim = target.position(); origin = boss.position();
            boolean elevated = target.getY() > origin.y + 3.5;
            if (phase >= 2 && !turretsDeployed) {
                enter(Move.REPAIR,30);
            } else if ((phase == 3 && calls++ % 3 == 0) || (elevated && calls++ % 2 == 0)) {
                Vec3 step = aim.subtract(origin); double length = step.horizontalDistance();
                double targetY = elevated ? (site != null ? Math.clamp(target.getY(), site.getY(), site.getY() + 20) : target.getY())
                        : (site != null ? site.getY() : aim.y);
                aim = new Vec3(origin.x + step.x * Math.min(1, 16/Math.max(.1,length)), targetY,
                        origin.z + step.z * Math.min(1, 16/Math.max(.1,length)));
                enter(Move.LEAP, 36);
            } else if (++attacks % 3 == 2) {
                enter(Move.BARRAGE, 32);
            } else if (phase == 2 && calls++ % 4 == 3) {
                enter(Move.REPAIR, 30);
            } else if (boss.distanceToSqr(target) < 36 && !elevated) {
                enter(Move.SWEEP, 16);
            } else {
                aim = target.getBoundingBox().getCenter(); enter(Move.CANNON, 12);
            }
            sound(level, SoundEvents.BEACON_ACTIVATE, 1.5f); return;
        }
        switch (move) {
            case DROP -> {
                // The first second marks the pad. The last second is an accelerating dive.
                double progress = Math.clamp((25.0 - remaining) / 24.0, 0, 1);
                Vec3 previous = boss.position();
                boss.setPos(origin.add(sky.scale(1 - progress * progress)));
                boss.fallDistance = 0;
                if (remaining % 6 == 4) {
                    ring(level, origin, 6, ParticleTypes.FLAME);
                    ring(level, origin, Math.max(1, remaining * .4), ParticleTypes.END_ROD);
                    level.playSound(null, BlockPos.containing(origin), SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 3, 1.6f - remaining * .018f);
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
                    for (var victim : victims(level,new AABB(origin,origin).inflate(24))) applyLanding(victim);
                    enter(Move.LAND, 22);
                    return;
                }
            }
            case LAND -> {
                if (remaining == 18) sound(level,SoundEvents.ANVIL_LAND,.65f);
            }
            case SWEEP -> {
                if (remaining % 5 == 0) ring(level, origin, 7, ParticleTypes.CRIT);
                if (remaining == 4) boss.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                if (remaining == 1) {
                    sound(level, SoundEvents.IRON_GOLEM_ATTACK, .65f);
                    breachSweepArc(level);
                    for (int i=0; i<22; i++) {
                        double angle=i*Math.PI/11;
                        level.sendParticles(ParticleTypes.SWEEP_ATTACK,origin.x+6*Math.cos(angle),origin.y+2+Math.sin(angle),origin.z+6*Math.sin(angle),1,0,0,0,0);
                    }
                    for (var p : victims(level,new AABB(origin,origin).inflate(7))) {
                        if (p.distanceToSqr(origin) > 49 || Math.abs(p.getY() - origin.y) > 4.5) continue;
                        float dmg = boss.hasLineOfSight(p) ? MELEE_DAMAGE : MELEE_DAMAGE * 0.8f;
                        if (!p.hurt(shockwave(origin), dmg) && (p instanceof BestMechEntity || p.getVehicle() instanceof BestMechEntity)) continue;
                        Vec3 push = p.position().subtract(origin);
                        double len = Math.max(0.1, push.horizontalDistance());
                        p.push(push.x / len * 1.1, 0.35, push.z / len * 1.1);
                        p.hurtMarked = true;
                    }
                }
            }
            case CANNON -> {
                if (remaining > 5 && validTarget()) aim = boss.getTarget().getBoundingBox().getCenter();
                cannon(level,remaining);
            }
            case BARRAGE -> {
                double t = (33-remaining)/32.0;
                Vec3 side = aim.subtract(origin).cross(new Vec3(0,1,0)).normalize().scale(4*Math.sin(Math.PI*t));
                fly(origin.add(side).add(0,9*Math.sin(Math.PI*t),0));
                if (remaining == 29) lockVolley(level,48);
                if (remaining == 17) volley(level);
                if (remaining == 1) impact(level);
            }
            case HOVER -> {
                if (!hasTurrets(level)) {
                    aim = boss.position();
                    enter(Move.DESCEND,14);
                    return;
                }
                int beat = hoverTicks++ % 56;
                double rise = Math.sin(Math.min(1,hoverTicks/14.0)*Math.PI/2);
                fly(origin.add(3*Math.sin(hoverTicks*.045)*rise, (11+.55*Math.sin(hoverTicks*.15))*rise,0));
                acquire(level,64);
                if (validTarget()) {
                    if (beat < 19 || beat > 24) aim = boss.getTarget().getBoundingBox().getCenter();
                    if (beat >= 13 && beat <= 24) cannon(level,25-beat);
                }
                if (beat == 30) lockVolley(level,64);
                if (beat == 42) volley(level);
                return;
            }
            case DESCEND -> {
                double t = (15-remaining)/14.0;
                fly(aim.lerp(origin,t*t));
                if (remaining == 1) { impact(level); enter(Move.LAND,22); return; }
            }
            case REPAIR -> {
                if (!turretsDeployed) {
                    for (int i = 0; i < FurnaceTurret.COUNT; i++) {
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
                if (remaining == 1 && !turrets.isEmpty()) {
                    hoverTicks = 0;
                    enter(Move.HOVER,0);
                    return;
                }
            }
            case LEAP -> {
                if (remaining % 4 == 0) ring(level, aim, 2.8, ParticleTypes.FLAME);
                if (remaining <= 20) {
                    double t = (21-remaining)/20.0;
                    double arcBoost = Math.max(8.0, Math.abs(aim.y - origin.y) * 0.4 + 6.0);
                    boss.setPos(origin.lerp(aim,t).add(0, arcBoost * Math.sin(Math.PI*t), 0)); boss.fallDistance = 0;
                }
                if (remaining == 1) {
                    int minY = site != null ? site.getY() : (int) Math.floor(Math.min(origin.y, aim.y));
                    breachSphere(level, BlockPos.containing(aim).above(), 3, 20, minY);
                    impact(level); struck.clear(); enter(Move.RING, 24); return;
                }
            }
            case RING -> {
                double radius = (25-remaining)*.65;
                if (remaining % 2 == 0 || remaining == 1) ring(level,aim,radius,ParticleTypes.ELECTRIC_SPARK);
                for (var p : victims(level,new AABB(aim,aim).inflate(radius+1,2,radius+1))) {
                    double distance = Math.hypot(p.getX()-aim.x,p.getZ()-aim.z);
                    if (Math.abs(distance-radius)<.95 && p.getY()>=aim.y-1.5 && p.getY()<aim.y+1.35 && struck.add(p.getUUID())) p.hurt(shockwave(aim),RANGED_DAMAGE);
                }
                if (remaining == 1) { enter(Move.EXPOSED,60); return; }
            }
            case EXPOSED -> {
                if (remaining%5 == 0) level.sendParticles(ParticleTypes.ELECTRIC_SPARK,boss.getX(),boss.getY()+5,boss.getZ(),12,1,.65,1,.1);
            }
        }
        if (--remaining == 0) { enter(Move.READY,0); cooldown = (phase == 3 ? 9 : 14)-extraPlayers; }
    }
    private boolean validTarget() {
        var target = boss.getTarget();
        return CombatTargets.allowed(boss,target) && boss.distanceToSqr(target)<=64*64;
    }
    private void fly(Vec3 point) {
        boss.setDeltaMovement(Vec3.ZERO);
        boss.setPos(point);
        boss.fallDistance = 0;
        if (boss.tickCount%2 == 0 && boss.level() instanceof ServerLevel level)
            level.sendParticles(ParticleTypes.FLAME,point.x,point.y+1,point.z,8,1,.2,1,.12);
    }
    private boolean hasTurrets(ServerLevel level) {
        loadedHoverTicks++;
        turrets.entrySet().removeIf(entry -> {
            var entity = level.getEntity(entry.getKey());
            if (entity == null) return loadedHoverTicks > 40 && level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(entry.getValue()).toLong());
            return !(entity instanceof FurnaceTurret t) || !t.isAlive() || !boss.getUUID().equals(t.owner);
        });
        return !turrets.isEmpty();
    }
    void clearTurrets(ServerLevel level) {
        for (var id : turrets.keySet()) if (level.getEntity(id) instanceof FurnaceTurret t && boss.getUUID().equals(t.owner)) t.discard();
        turrets.clear();
    }
    private void lockVolley(ServerLevel level,int range) {
        locks.clear();
        var candidates=victims(level,boss.getBoundingBox().inflate(range));
        candidates.removeIf(e -> boss.distanceToSqr(e)>range*range);
        if (candidates.isEmpty()) return;
        // Stable order across movement. Rotate each group so summons cannot monopolize locks.
        candidates.sort(Comparator.comparing(LivingEntity::getUUID));
        for (boolean players : new boolean[]{true,false}) {
            var group=candidates.stream().filter(e -> (e instanceof Player)==players).toList();
            for (int i=0;i<group.size() && locks.size()<3;i++) {
                var victim=group.get(Math.floorMod(rotation+i,group.size()));
                locks.add(victim.getUUID());
                var center=victim.getBoundingBox().getCenter();
                level.sendParticles(ParticleTypes.FLAME,center.x,center.y,center.z,18,.55,.65,.55,.01);
                beam(level,boss.position().add(0,6.7,0),center,ParticleTypes.ELECTRIC_SPARK);
                level.playSound(null,victim.blockPosition(),SoundEvents.NOTE_BLOCK_PLING.value(),SoundSource.HOSTILE,1,1.6f);
            }
        }
        rotation++;
    }

    private void volley(ServerLevel level) {
        if (locks.isEmpty()) return;
        Vec3 side = Vec3.directionFromRotation(0,boss.yBodyRot-90);
        Vec3 forward = Vec3.directionFromRotation(0,boss.yBodyRot);
        for (int i=0;i<6;i++) {
            // Never redirect a lost lock to a player who did not receive the warning.
            if (!(level.getEntity(locks.get(i%locks.size())) instanceof LivingEntity targetEntity)
                    || !CombatTargets.allowed(boss,targetEntity) || boss.distanceToSqr(targetEntity)>64*64) continue;
            Vec3 target = targetEntity.getBoundingBox().getCenter();
            boolean obstructed = !boss.hasLineOfSight(targetEntity) || targetEntity.getY() > boss.getY() + 3.0;
            var missile = BlackDogWeapons.MISSILE.get().create(level);
            if (missile == null) continue;
            double lane = i-2.5;
            Vec3 start = boss.position().add(0,6.7,0).add(side.scale(Math.signum(lane)*1.8+lane*.28));
            missile.setOwner(boss);
            missile.setPos(start);
            // Fuse high-arcing top-attack missiles into normal volleys (4 outer missiles always loft; all 6 loft against cover/pillars).
            boolean topAttack = obstructed || i <= 1 || i >= 4;
            if (topAttack) {
                Vec3 loftDir = forward.scale(0.45).add(side.scale(lane * 0.26)).add(0, 1.15, 0).normalize();
                missile.setDeltaMovement(loftDir.scale(1.25));
                missile.launchTopAttack(targetEntity, 9 + (i % 3) * 2);
            } else {
                Vec3 point = target.add(side.scale(lane*1.1)).add(forward.scale((i%3-1)*1.4));
                missile.setDeltaMovement(point.subtract(start).normalize().scale(1.55));
                missile.track(targetEntity);
            }
            level.addFreshEntity(missile);
        }
        locks.clear();
        sound(level,SoundEvents.FIREWORK_ROCKET_LAUNCH,.7f);
    }

    /** Safe block-breach filter: respects mobGriefing, arena floor, block entities, fusion parts, and ultra-hard blocks. */
    boolean canBreachBlock(ServerLevel level, BlockPos pos) {
        if (!FurnaceBreachConfig.ENABLED.get()) return false;
        if (!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) return false;
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        if (site != null && pos.getY() <= site.getY() - 1) return false;
        if (!Outpost.allows(level, pos)) return false;
        var state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0f || hardness >= 20f) return false;
        for (var b : FusionPlant.blocks.values()) if (state.is(b.get())) return false;
        return state.canEntityDestroy(level,pos,boss);
    }

    private boolean tryBreach(ServerLevel level,BlockPos pos) {
        if (level.getGameTime()>=breachReset) {
            breachReset=level.getGameTime()+20;
            breached=0;
            refused.clear();
        }
        if (breached>=FurnaceBreachConfig.LIMIT.get() || refused.contains(pos.asLong()) || !canBreachBlock(level,pos)) return false;
        var state=level.getBlockState(pos);
        if(!net.neoforged.neoforge.event.EventHooks.canEntityGrief(level,boss)
                || !net.neoforged.neoforge.event.EventHooks.onEntityDestroyBlock(boss,pos,state)
                || level.getBlockState(pos)!=state || !level.destroyBlock(pos,FurnaceBreachConfig.DROPS.get(),boss)) {
            refused.add(pos.asLong());
            return false;
        }
        breached++;
        return true;
    }

    int breachSphere(ServerLevel level, BlockPos center, int radius, int maxBreaks, int minY) {
        int broken = 0;
        for (int dy = -radius; dy <= radius && broken < maxBreaks; dy++) {
            for (int dx = -radius; dx <= radius && broken < maxBreaks; dx++) {
                for (int dz = -radius; dz <= radius && broken < maxBreaks; dz++) {
                    if (dx * dx + dy * dy + dz * dz > radius * radius + 1) continue;
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (pos.getY() < minY) continue;
                    if (tryBreach(level,pos)) broken++;
                }
            }
        }
        return broken;
    }

    private void breachForwardWall(ServerLevel level, LivingEntity target) {
        Vec3 diff = target.position().subtract(boss.position());
        double hLen = diff.horizontalDistance();
        if (hLen < 0.2) return;
        Vec3 fwd = new Vec3(diff.x / hLen, 0, diff.z / hLen);
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        int broken = 0;
        int baseY = Math.max(boss.getBlockY(), site != null ? site.getY() : boss.getBlockY());
        for (int dist = 2; dist <= 4 && broken < 14; dist++) {
            for (int lat = -2; lat <= 2 && broken < 14; lat++) {
                for (int dy = 0; dy <= 5 && broken < 14; dy++) {
                    BlockPos pos = BlockPos.containing(
                            boss.getX() + fwd.x * dist + right.x * lat,
                            baseY + dy,
                            boss.getZ() + fwd.z * dist + right.z * lat);
                    if (tryBreach(level,pos)) broken++;
                }
            }
        }
        if (broken > 0) {
            boss.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            sound(level, SoundEvents.IRON_GOLEM_ATTACK, 0.72f);
            Vec3 front = boss.position().add(fwd.scale(3.0)).add(0, 3.0, 0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, front.x, front.y, front.z, 18, 1.4, 1.5, 1.4, 0.22);
            level.sendParticles(ParticleTypes.CLOUD, front.x, front.y, front.z, 10, 1.2, 1.0, 1.2, 0.08);
        }
    }

    private void breachSweepArc(ServerLevel level) {
        int baseY = Math.max(boss.getBlockY(), site != null ? site.getY() : boss.getBlockY());
        int broken = 0;
        for (int dx = -5; dx <= 5 && broken < 20; dx++) {
            for (int dz = -5; dz <= 5 && broken < 20; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 < 4 || r2 > 28) continue;
                for (int dy = 0; dy <= 3 && broken < 20; dy++) {
                    BlockPos pos = BlockPos.containing(origin.x + dx, baseY + dy, origin.z + dz);
                    if (tryBreach(level,pos)) broken++;
                }
            }
        }
    }

    /** Traces a piercing shoulder-cannon beam through up to 4 solid blocks, blasting breachable cover on fire. */
    private Vec3 tracePiercingCannon(ServerLevel level, Vec3 from, Vec3 aimPoint, boolean breakBlocks, Vec3 stop) {
        Vec3 diff = aimPoint.subtract(from);
        double dist = diff.length();
        if (dist < 0.01) return aimPoint;
        Vec3 dir = diff.scale(1.0 / dist);
        double maxDist = Math.min(48.0, Math.max(dist + 3.0, 20.0));
        if (stop!=null) maxDist=Math.min(maxDist,from.distanceTo(stop));
        int pierced = 0;
        BlockPos lastPos = null;
        Vec3 end = from.add(dir.scale(maxDist));
        for (double d = 0.5; d <= maxDist; d += 0.35) {
            Vec3 pt = from.add(dir.scale(d));
            BlockPos pos = BlockPos.containing(pt);
            if (pos.equals(lastPos)) continue;
            lastPos = pos;
            if (!level.hasChunkAt(pos)) { end = pt; break; }
            var state = level.getBlockState(pos);
            if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) continue;
            pierced++;
            if (breakBlocks && pierced <= 4) {
                int minY = site != null ? site.getY() : boss.getBlockY();
                if (pos.getY() >= minY && tryBreach(level,pos)) {
                    level.sendParticles(ParticleTypes.EXPLOSION, pt.x, pt.y, pt.z, 1, .2, .2, .2, 0);
                }
            }
            if (pierced > 4) {
                end = pt;
                break;
            }
        }
        return end;
    }

    private void cannon(ServerLevel level, int ticks) {
        Vec3 muzzle = boss.position().add(0,6.5,0);
        Vec3 end = tracePiercingCannon(level,muzzle,aim,false,null);
        Vec3 stop=ticks==1?BestDefense.intercept(boss,muzzle,end,BestDefense.HEAVY,RANGED_DAMAGE):null;
        if (ticks==1) end=tracePiercingCannon(level,muzzle,aim,true,stop);
        if (ticks%4 == 0 || ticks == 1) beam(level,muzzle,end,ticks == 1 ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK);
        if (ticks == 1) {
            sound(level,SoundEvents.GENERIC_EXPLODE.value(),1.25f);
            beam(level,muzzle,end,ParticleTypes.FLAME);
            level.sendParticles(ParticleTypes.FLASH,muzzle.x,muzzle.y,muzzle.z,1,0,0,0,0);
            level.sendParticles(ParticleTypes.FIREWORK,end.x,end.y,end.z,48,.7,.7,.7,.25);
            level.sendParticles(ParticleTypes.EXPLOSION,end.x,end.y,end.z,3,.5,.5,.5,0);
            // Intersect the same piercing segment that players saw during the tell.
            for (var p : victims(level,new AABB(muzzle,end).inflate(.55))) {
                if ((stop==null || !p.getBoundingBox().inflate(.56).contains(stop)) && p.getBoundingBox().inflate(.55).clip(muzzle,end).isPresent())
                    p.hurt(boss.damageSources().mobAttack(boss),RANGED_DAMAGE);
            }
        }
    }
    void applyLanding(LivingEntity player) {
        if (!CombatTargets.allowed(boss,player)) return;
        Vec3 offset = player.position().subtract(origin);
        double distance = offset.length();
        if (distance >= 24) return;
        if (distance < 16) {
            double falloff = 1 - distance / 16;
            if (!player.hurt(shockwave(origin), (float)(90 * falloff * falloff)) && (player instanceof BestMechEntity || player.getVehicle() instanceof BestMechEntity)) return;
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
        tag.putInt("HoverTicks",hoverTicks); tag.putInt("Attacks",attacks);
        tag.putInt("VolleyRotation",rotation);
        tag.putInt("VolleyLocks",locks.size());
        for(int i=0;i<locks.size();i++) tag.putUUID("VolleyTarget"+i,locks.get(i));
        putPosition(tag,"Sky",sky);
        CompoundTag guns = new CompoundTag();
        turrets.forEach((id,pos) -> guns.putLong(id.toString(),pos.asLong()));
        tag.put("Guns",guns);
        tag.putString("Move",move.name()); tag.putInt("Ticks",remaining); tag.putInt("Cooldown",cooldown); tag.putInt("Phase",phase); tag.putInt("Calls",calls);
        putPosition(tag,"Aim",aim); putPosition(tag,"Origin",origin);
        for (UUID id : struck) tag.putBoolean("Hit_"+id,true);
    }
    void load(CompoundTag tag) {
        if (!tag.contains("Move")) return;
        if (tag.contains("Site")) site=BlockPos.of(tag.getLong("Site"));
        turretsDeployed = tag.getBoolean("TurretsDeployed");
        loadedHoverTicks=0;
        hoverTicks=tag.getInt("HoverTicks"); attacks=tag.getInt("Attacks");
        if (tag.contains("SkyY")) sky=position(tag,"Sky");
        var guns=tag.getCompound("Guns");
        turrets.clear();
        for (String key : guns.getAllKeys()) turrets.put(UUID.fromString(key),BlockPos.of(guns.getLong(key)));
        enter(Move.valueOf(tag.getString("Move")),tag.getInt("Ticks"));
        rotation=tag.getInt("VolleyRotation");
        for(int i=0;i<Math.min(3,tag.getInt("VolleyLocks"));i++)
            if(tag.hasUUID("VolleyTarget"+i)) locks.add(tag.getUUID("VolleyTarget"+i));
        rosterDelay=extraPlayers=0;
        cooldown=tag.getInt("Cooldown"); phase=tag.getInt("Phase"); calls=tag.getInt("Calls");
        aim=position(tag,"Aim"); origin=position(tag,"Origin");
        for (String key : tag.getAllKeys()) if (key.startsWith("Hit_")) struck.add(UUID.fromString(key.substring(4)));
    }
    private static void putPosition(CompoundTag tag,String key,Vec3 p) { tag.putDouble(key+"X",p.x); tag.putDouble(key+"Y",p.y); tag.putDouble(key+"Z",p.z); }
    private static Vec3 position(CompoundTag tag,String key) { return new Vec3(tag.getDouble(key+"X"),tag.getDouble(key+"Y"),tag.getDouble(key+"Z")); }
}
