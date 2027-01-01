package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

final class EsperElectric {
    private static final Map<ServerLevel, List<Field>> FIELDS = new WeakHashMap<>();

    private static final class Field {
        final UUID owner;
        final Esper.Skill skill;
        final Vec3 anchor;
        final int level;
        final Set<UUID> hit = new HashSet<>();
        UUID target;
        Vec3 point, velocity;
        float strength;
        int orbitTicks;
        Vec3 hover;
        long next;
        int wave;

        Field(ServerPlayer player, Esper.Skill skill, Vec3 point, int level, UUID target) {
            owner = player.getUUID(); this.skill = skill; anchor = point; this.level = level; this.target = target;
            next = player.serverLevel().getGameTime();
        }
    }

    static boolean cast(ServerPlayer p, CompoundTag data, Esper.Skill skill, int level, long time) {
        ServerLevel world = p.serverLevel();
        Vec3 at = p.position();
        switch (skill) {
            case INDUCTION -> {
                int charge = data.getInt("Charge"), capacity = capacity(data);
                if (charge >= capacity) return false;
                boolean circuit = BlockPos.withinManhattanStream(p.blockPosition(), 3, 2, 3)
                        .filter(world::hasChunkAt).anyMatch(world::hasNeighborSignal);
                var redstone = p.getInventory().items.stream().filter(s -> s.is(Items.REDSTONE)).findFirst();
                int gain;
                if (circuit) gain = 40 + 6 * level;
                else if (redstone.isPresent() && capacity - charge >= 26) {
                    redstone.get().consume(1, p);
                    gain = 32 + 5 * level;
                } else gain = 18 + 3 * level;
                data.putInt("Charge", Math.min(capacity, charge + gain));
                ring(world, at.add(0, .8, 0), 1.15);
                EsperEffects.sound(world, at, SoundEvents.BEACON_POWER_SELECT, 1.6F);
            }
            case SPARK, PARALYZE, IONIZE -> {
                LivingEntity victim = aimed(p, 9 + level * 2);
                if (victim == null) {
                    discharge(p, EsperEffects.trace(p, 9 + level * 2));
                    return true;
                }
                bolt(world, p.getEyePosition(), victim.getBoundingBox().getCenter());
                damage(p, victim, skill == Esper.Skill.SPARK ? 5 + 2.2F * level : 3 + level);
                if (skill == Esper.Skill.PARALYZE) {
                    BestSquad.impact(victim,60);
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30 + level * 13, 3), p);
                    victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 35 + level * 15, 1), p);
                }
                if (skill == Esper.Skill.IONIZE) {
                    victim.getPersistentData().putUUID("EsperIonOwner", p.getUUID());
                    victim.getPersistentData().putLong("EsperIonUntil", world.getGameTime() + 80 + level * 30);
                    Field field = new Field(p, skill, victim.position(), level, victim.getUUID());
                    field.next += 21;
                    add(p, field);
                }
            }
            case ARC -> { return EsperEffects.arc(p, level); }
            case BOOST -> {
                Vec3 look = p.getLookAngle();
                Vec3 forward = new Vec3(look.x, 0, look.z).normalize().scale(.8 + .18 * level);
                EsperEffects.push(p, forward.add(0, .16, 0));
                long conductors = world.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(4),
                        e -> EsperEffects.canAffect(p,e) && e.getPersistentData().getLong("EsperIonUntil") > world.getGameTime()).size();
                if (conductors > 0) gain(data, (int)Math.min(12, conductors * 4));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 26 + 12 * level, 0), p);
                flash(world, at);
                EsperEffects.sound(world, at, SoundEvents.BREEZE_JUMP, 1.6F);
            }
            case FEED -> {
                var satellites = new Field(p, skill, at, level, null);
                add(p, satellites);
                EsperEffects.sound(world, at, SoundEvents.BEACON_ACTIVATE, 1.8F);
            }
            case SCAN -> { return rail(p, level); }
            case INSULATE -> {
                data.putLong("Insulation", time + 70 + level * 26);
                data.putInt("InsulationHits", 2 + level);
                ring(world, at.add(0, 1, 0), 1.2);
            }
            case OVERDRIVE -> {
                data.putLong("Overdrive", time + 110 + 30 * level);
                data.putInt("OverdriveBonus", 3 + level * 2);
                ring(world, at.add(0, 1, 0), 1);
                EsperEffects.sound(world, at, SoundEvents.BEACON_ACTIVATE, 1.65F);
            }
            case PULSE -> {
                add(p, new Field(p, skill, at, level, null));
                EsperEffects.sound(world, at, SoundEvents.WARDEN_SONIC_BOOM, 1.6F);
            }
            case STORM -> {
                int range = 17 + level * 3;
                LivingEntity victim = aimed(p, range);
                Vec3 focus = victim == null ? EsperEffects.trace(p, range) : victim.position();
                add(p, new Field(p, skill, focus, level, null));
                ring(world, focus.add(0, .16, 0), 4 + .6 * level);
                EsperEffects.sound(world, focus, SoundEvents.AMETHYST_BLOCK_CHIME, .57F);
            }
            case LANCE -> {
                Vec3 from = p.getEyePosition(), to = EsperEffects.trace(p, 12 + level * 4);
                AABB ray = new AABB(from, to).inflate(.7);
                var targets = world.getEntitiesOfClass(LivingEntity.class, ray, victim ->
                        EsperEffects.canAffect(p, victim) && victim.getBoundingBox().inflate(.34).clip(from, to).isPresent());
                targets.sort(Comparator.comparingDouble(p::distanceToSqr));
                for (int i = 0; i < Math.min(targets.size(), 2 + level); i++)
                    damage(p, targets.get(i), Math.max(3, 11 + 2.8F * level - 2.5F * i));
                bolt(world, from, to);
                EsperEffects.sound(world, from, SoundEvents.LIGHTNING_BOLT_IMPACT, .78F);
            }
            default -> { return false; }
        }
        return true;
    }

    static void tick(ServerPlayer p, CompoundTag data, long now) {
        if (Esper.school(data) != Esper.School.ELECTRIC) return;
        int passive = Esper.level(data, Esper.Skill.CAPACITOR);
        if (p.tickCount % 20 == 0 && passive > 0) {
            int cap = 12 + passive * 8;
            if (data.getInt("Charge") < cap) data.putInt("Charge", Math.min(cap, data.getInt("Charge") + 1 + passive));
        }
        if (now % 12 == 0 && (now < data.getLong("Overdrive")
                || now < data.getLong("Insulation") && data.getInt("InsulationHits") > 0))
            flash(p.serverLevel(), p.position().add(0, .8, 0));
        if (now < data.getLong("Overdrive") && p.tickCount % 20 == 0) {
            gain(data, data.getInt("OverdriveBonus"));
        }
    }

    static boolean protect(ServerPlayer p, CompoundTag data, long now, LivingIncomingDamageEvent event) {
        if (Esper.school(data) != Esper.School.ELECTRIC || now >= data.getLong("Insulation")
                || data.getInt("InsulationHits") <= 0 || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !(event.getSource().getDirectEntity() != null || event.getSource().is(DamageTypeTags.IS_LIGHTNING))) return false;
        data.putInt("InsulationHits", data.getInt("InsulationHits") - 1);
        event.setAmount(event.getAmount() * .4F);
        gain(data, 3 + Esper.level(data, Esper.Skill.RECYCLING));
        flash(p.serverLevel(), p.position().add(0, 1, 0));
        return true;
    }

    private static void add(ServerPlayer p, Field field) {
        var fields = FIELDS.computeIfAbsent(p.serverLevel(), world -> new ArrayList<>());
        if (fields.size() < 256) fields.add(field);
    }

    static void tickFields(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world)) return;
        var fields = FIELDS.get(world);
        if (fields == null) return;
        long now = world.getGameTime();
        fields.removeIf(field -> {
            if (!(world.getPlayerByUUID(field.owner) instanceof ServerPlayer owner)
                    || !owner.isAlive() || owner.isSpectator()
                    || Esper.school(owner.getPersistentData().getCompound(Esper.DATA)) != Esper.School.ELECTRIC) return true;
            if (now < field.next) return false;
            return switch (field.skill) {
                case FEED -> satellites(owner, field);
                case SURGE -> thunderCore(owner, field);
                case PULSE -> pulse(owner, field, now);
                case STORM -> storm(owner, field, now);
                case IONIZE -> ionize(owner, field, now);
                default -> true;
            };
        });
        if (fields.isEmpty()) FIELDS.remove(world);
    }

    private static boolean ionize(ServerPlayer p, Field f, long now) {
        if (!(p.serverLevel().getEntity(f.target) instanceof LivingEntity victim) || !EsperEffects.canAffect(p, victim))
            return true;
        flash(p.serverLevel(), victim.getBoundingBox().getCenter());
        damage(p, victim, 2 + f.level);
        f.next = now + 21;
        return ++f.wave >= 2 + f.level;
    }

    private static boolean pulse(ServerPlayer p, Field f, long now) {
        ServerLevel world = p.serverLevel();
        int waves = 4 + f.level;
        double radius = ++f.wave * 1.2;
        ring(world, f.anchor.add(0, .27, 0), radius);
        ring(world, f.anchor.add(0, .62, 0), radius);
        for (LivingEntity target : world.getEntitiesOfClass(LivingEntity.class, new AABB(f.anchor, f.anchor).inflate(radius, 2, radius),
                victim -> EsperEffects.canAffect(p, victim) && !f.hit.contains(victim.getUUID()))) {
            Vec3 offset = target.position().subtract(f.anchor);
            if (offset.horizontalDistanceSqr() > radius * radius
                    || !visible(p, f.anchor.add(0, .75, 0), target.getBoundingBox().getCenter())) continue;
            f.hit.add(target.getUUID());
            damage(p, target, 8 + f.level * 2.3F);
            EsperEffects.push(target, new Vec3(offset.x, 0, offset.z).normalize().scale(.9).add(0, .3, 0));
            flash(world, target.position());
        }
        f.next = now + 3;
        return f.wave >= waves;
    }

    private static boolean storm(ServerPlayer p, Field f, long now) {
        ServerLevel world = p.serverLevel();
        if (!world.hasChunkAt(BlockPos.containing(f.anchor))) return true;
        double radius = 4 + f.level * .6;
        var targets = world.getEntitiesOfClass(LivingEntity.class, new AABB(f.anchor, f.anchor).inflate(radius, 4, radius),
                victim -> EsperEffects.canAffect(p, victim) && victim.position().distanceToSqr(f.anchor) <= radius * radius
                        && visible(p, f.anchor.add(0, .8, 0), victim.getBoundingBox().getCenter()));
        targets.sort(Comparator.comparingDouble(victim -> victim.distanceToSqr(f.anchor)));
        int strikes = 4 + f.level;
        for (int i = 0; i < strikes; i++) {
            double angle = world.random.nextDouble() * Math.PI * 2;
            double distance = Math.sqrt(world.random.nextDouble()) * radius;
            Vec3 spot = i < targets.size() ? targets.get(i).position()
                    : f.anchor.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
            if (!world.hasChunkAt(BlockPos.containing(spot))) continue;
            var terrain = world.clip(new ClipContext(spot.add(0, 4, 0), spot.subtract(0, 3, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            Vec3 impact = i < targets.size() ? spot.add(0, .2, 0) : terrain.getType() == HitResult.Type.BLOCK ? terrain.getLocation() : spot;
            Vec3 ceiling = upward(p, impact.add(0, .25, 0), 14);
            bolt(world, ceiling, impact);
            flash(world, impact);
            if (i < targets.size()) damage(p, targets.get(i), 4 + 1.2F * f.level);
        }
        EsperEffects.sound(world, f.anchor, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.25F);
        f.next = now + 11;
        return ++f.wave >= 4 + f.level;
    }

    private static Vec3 upward(ServerPlayer p, Vec3 at, int height) {
        return p.serverLevel().clip(new ClipContext(at, at.add(0, height, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p)).getLocation();
    }
    static int capacity(CompoundTag d) { return 80 + 10 * Esper.level(d, Esper.Skill.INDUCTION) + 8 * Esper.level(d, Esper.Skill.CAPACITOR); }
    static void gain(CompoundTag d, int amount) { d.putInt("Charge", Math.min(capacity(d), d.getInt("Charge") + amount)); }
    static void ring(ServerLevel world, Vec3 at, double radius) {
        EsperNetworking.fracture(world, EsperNetworking.Pattern.ELECTRIC_RING, at, new Vec3(0,1,0), (float) radius, 14);
    }
    static void flash(ServerLevel world, Vec3 at) {
        EsperNetworking.fracture(world, EsperNetworking.Pattern.ELECTRIC_HIT, at, new Vec3(0,1,0), .65F, 10);
    }
    static void bolt(ServerLevel world, Vec3 start, Vec3 end) {
        EsperNetworking.fracture(world, EsperNetworking.Pattern.LIGHTNING, start, end.subtract(start).normalize(),
                (float) start.distanceTo(end), 9);
    }
    static void onHit(ServerPlayer p, LivingEntity target) {
        CompoundTag d = Esper.data(p), mark = target.getPersistentData();
        long now = p.serverLevel().getGameTime();
        if (mark.hasUUID("EsperIonOwner") && mark.getUUID("EsperIonOwner").equals(p.getUUID())
                && now < mark.getLong("EsperIonUntil") && now >= mark.getLong("EsperIonRefund")) {
            gain(d, 2 + Esper.level(d, Esper.Skill.RECYCLING));
            mark.putLong("EsperIonRefund", now + 10);
        }
    }
    private static boolean visible(ServerPlayer p, Vec3 start, Vec3 end) {
        return p.serverLevel().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }
    private static LivingEntity aimed(ServerPlayer p, double range) {
        return EsperEffects.target(p, EsperEffects.trace(p, range), victim -> EsperEffects.canAffect(p, victim))
                instanceof LivingEntity victim ? victim : null;
    }
    static void discharge(ServerPlayer p, Vec3 end) {
        bolt(p.serverLevel(), p.getEyePosition(), end);
        flash(p.serverLevel(), end);
        EsperEffects.sound(p.serverLevel(), end, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.55F);
    }
    private static boolean rail(ServerPlayer p, int level) {
        var ammo = p.getMainHandItem();
        if (!(ammo.is(Items.IRON_INGOT) || ammo.is(Items.IRON_NUGGET) || ammo.is(Items.RAW_IRON)
                || ammo.is(Items.IRON_BLOCK) || CatalogueContent.matches("iron_plate", ammo))) return false;
        var world = p.serverLevel();
        Vec3 from = p.getEyePosition(), axis = p.getLookAngle().normalize();
        Vec3 right = axis.cross(new Vec3(0,1,0)).normalize();
        if (right.lengthSqr() < .01) right = new Vec3(1,0,0);
        Vec3 up = right.cross(axis).normalize();
        var cells = new LinkedHashSet<BlockPos>();
        double range = 80 + 16 * level;
        Vec3 end = railTrace(p,from,axis,range,cells);
        double length = from.distanceTo(end);
        var targets = world.getEntitiesOfClass(LivingEntity.class, new AABB(from,end).inflate(4),
                e -> EsperEffects.canAffect(p,e));
        // Each lane stops at its own obstruction. Remove hits so wide entities take damage once.
        for (int x=-2; x<=2; x++) for (int y=-2; y<=2; y++) {
            Vec3 start = from.add(right.scale(x)).add(up.scale(y));
            Vec3 stop = x==0 && y==0 ? end : railTrace(p,start,axis,length,cells);
            targets.removeIf(entity -> {
                if (entity.getBoundingBox().inflate(.51).clip(start,stop).isEmpty()) return false;
                damage(p,entity,24 + 6 * level);
                flash(world,entity.getBoundingBox().getCenter());
                return true;
            });
        }
        ammo.consume(1,p);
        var ordered = new ArrayList<>(cells);
        ordered.sort(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).subtract(from).dot(axis)));
        EsperCollapse.enqueueSlice(p, ordered, level, false);
        EsperNetworking.fracture(world, EsperNetworking.Pattern.RAIL, from, axis, (float)from.distanceTo(end), 16);
        EsperEffects.sound(world, from, Esper.RAIL_LAUNCH.get(), 1F);
        return true;
    }

    private static Vec3 railTrace(ServerPlayer p, Vec3 from, Vec3 axis, double range, Set<BlockPos> cells) {
        var world = p.serverLevel();
        Vec3 limit = from.add(axis.scale(range));
        if (range <= 1) return limit;
        Vec3 start = from.add(axis);
        return net.minecraft.world.level.BlockGetter.traverseBlocks(start,limit,cells,(path,pos) -> {
            if (!world.isInWorldBounds(pos) || !world.hasChunkAt(pos) || !world.getWorldBorder().isWithinBounds(pos))
                return new AABB(pos).clip(start,limit).orElse(start);
            var state = world.getBlockState(pos);
            if (state.hasBlockEntity() || state.getDestroySpeed(world,pos)<0
                    || !world.mayInteract(p,pos) || !EsperDomain.allows(world,p,Vec3.atCenterOf(pos)))
                return new AABB(pos).clip(start,limit).orElse(start);
            if (!state.isAir()) path.add(pos.immutable());
            return null;
        },path -> limit);
    }

    private static void orb(ServerLevel world, Vec3 at, float size) {
        EsperNetworking.fracture(world, EsperNetworking.Pattern.ORB, at, new Vec3(0,1,0), size, 4);
    }

    static void chargeOrb(ServerPlayer p) {
        EsperNetworking.aura(p, EsperNetworking.Aura.CHARGING, 1, 32);
        EsperEffects.sound(p.serverLevel(),p.position(),SoundEvents.BEACON_POWER_SELECT,.8F);
    }

    static void launchOrb(ServerPlayer p, int level, float strength) {
        Field f = new Field(p, Esper.Skill.SURGE, p.getEyePosition(), level, null);
        f.point = f.anchor;
        f.velocity = p.getLookAngle().scale(.20 + strength * .05);
        f.strength = strength;
        add(p, f);
        EsperEffects.sound(p.serverLevel(), f.point, SoundEvents.BREEZE_JUMP, .65F);
    }

    private static List<LivingEntity> nearby(ServerPlayer p, Vec3 center, double radius) {
        var targets = p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                e -> EsperEffects.canAffect(p,e) && e.getBoundingBox().getCenter().distanceToSqr(center) <= radius * radius
                        && visible(p,center,e.getBoundingBox().getCenter()));
        targets.sort(Comparator.comparingDouble(e -> e.distanceToSqr(center)));
        return targets;
    }

    private static boolean satellites(ServerPlayer p, Field f) {
        Vec3 center = p.getBoundingBox().getCenter();
        int count = 3 + f.level / 2;
        boolean fire = f.wave % 14 == 0;
        var targets = fire ? nearby(p,center,4 + .5 * f.level).stream().filter(e ->
                e instanceof net.minecraft.world.entity.monster.Enemy
                || e instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == p
                || e == p.getLastHurtByMob() && p.tickCount - p.getLastHurtByMobTimestamp() < 100
        ).toList() : List.<LivingEntity>of();
        if (f.wave % 2 == 0) for (int i = 0; i < count; i++) {
            double angle = Math.TAU * i / count + f.wave * .085;
            Vec3 pos = center.add(1.42 * Math.cos(angle), .26 + .34 * Math.sin(angle * 2), 1.42 * Math.sin(angle));
            orb(p.serverLevel(), pos, .21F);
            if (i < targets.size()) {
                var enemy = targets.get(i);
                bolt(p.serverLevel(), pos, enemy.getBoundingBox().getCenter());
                damage(p, enemy, 2 + f.level);
            }
        }
        return ++f.wave >= 90 + 14 * f.level;
    }

    private static boolean thunderCore(ServerPlayer p, Field f) {
        var world = p.serverLevel();
        boolean burst = false;
        if (f.hover == null) {
            double remaining = 26.6 + 14 * f.strength - f.anchor.distanceTo(f.point);
            boolean atLimit = remaining <= f.velocity.length();
            Vec3 next = f.point.add(atLimit ? f.velocity.normalize().scale(remaining) : f.velocity);
            if (!world.hasChunkAt(BlockPos.containing(next)) || !world.isInWorldBounds(BlockPos.containing(next))) {
                next = f.point;
                atLimit = true;
            }
            var wall = world.clip(new ClipContext(f.point,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p,f.point,wall.getLocation(),
                    new AABB(f.point,next).inflate(1), e -> EsperEffects.canAffect(p,e), 2);
            if (hit != null) {
                f.target = hit.getEntity().getUUID();
                f.point = hit.getLocation();
                f.hover = f.point;
            } else {
                f.point = wall.getLocation();
                if (wall.getType() != HitResult.Type.MISS) {
                    f.point = f.point.add(Vec3.atLowerCornerOf(wall.getDirection().getNormal()).scale(.32));
                    f.hover = f.point;
                } else if (atLimit) f.hover = f.point;
            }
        } else {
            double a = ++f.orbitTicks * .105;
            if (f.target != null && world.getEntity(f.target) instanceof LivingEntity enemy && EsperEffects.canAffect(p,enemy)
                    && enemy.distanceToSqr(f.point) < 64) {
                Vec3 center = enemy.getBoundingBox().getCenter();
                Vec3 orbit = center.add(1.2 * Math.cos(a), .54 * Math.sin(a * 2), 1.2 * Math.sin(a));
                f.point = visible(p,center,orbit) ? orbit : center;
                f.hover = f.point;
            } else {
                f.target = null;
                Vec3 drift = f.hover.add(.5*Math.sin(a), .31*Math.sin(a*1.53), .44*Math.sin(a*.71));
                var obstacle = world.clip(new ClipContext(f.hover,drift,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
                f.point = obstacle.getType()==HitResult.Type.MISS ? drift : f.hover.lerp(obstacle.getLocation(),.8);
            }
            burst = f.orbitTicks >= 40 + (f.level-1)*5 + Math.round(40*f.strength);
        }
        orb(world, f.point, .46F + .36F * f.strength);
        double range = 3 + .4 * f.level + f.strength;
        if (burst) {
            detonate(p,f.point,range+1,8 + 2 * f.level + 9 * f.strength);
        } else if (f.wave % 10 == 0) {
            var targets = nearby(p, f.point, range);
            for (int i=0;i<Math.min(4,targets.size());i++) {
                var victim=targets.get(i);
                bolt(world,f.point,victim.getBoundingBox().getCenter());
                damage(p,victim,2 + f.level + f.strength * 2);
            }
        }
        f.wave++;
        return burst;
    }

    static void detonate(ServerPlayer p, Vec3 center, double radius, float amount) {
        var world = p.serverLevel();
        var bounds = new AABB(center,center).inflate(radius);
        for (var victim : world.getEntitiesOfClass(LivingEntity.class,bounds,
                e -> (e==p || EsperEffects.canAffect(p,e)) && e.getBoundingBox().distanceToSqr(center)<=radius*radius)) {
            if (victim==p) p.hurt(p.damageSources().magic(),amount);
            else damage(p,victim,amount);
        }
        EsperNetworking.fracture(world,EsperNetworking.Pattern.NOVA,center,new Vec3(0,1,0),(float)radius,23);
        EsperEffects.sound(world,center,SoundEvents.LIGHTNING_BOLT_THUNDER,1.5F);
    }

    static void damage(ServerPlayer source, LivingEntity target, float damage) {
        target.hurt(source.damageSources().playerAttack(source), PhaseGear.damage(source,damage));
        onHit(source, target);
        var d = Esper.data(source);
        if (!target.isAlive() && Esper.level(d, Esper.Skill.RECYCLING) > 0
                && !target.getPersistentData().getBoolean("EsperChargeReclaimed")) {
            target.getPersistentData().putBoolean("EsperChargeReclaimed", true);
            gain(d, 4 + Esper.level(d, Esper.Skill.RECYCLING) * 2);
        }
    }
    private EsperElectric() {}
}
