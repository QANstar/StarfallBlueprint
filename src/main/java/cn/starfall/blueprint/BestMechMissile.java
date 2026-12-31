package cn.starfall.blueprint;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Each projectile keeps its own launch-time settings, even when the pilot switches gear. */
public final class BestMechMissile extends Entity {
    static final double GRAVITY = 0.045;
    static final double CRUISE_GRAVITY = 0.030;
    private static final EntityDataAccessor<Integer> ROUND_SYNC = SynchedEntityData.defineId(BestMechMissile.class, EntityDataSerializers.INT);
    private BestMissileMode mode=BestMissileMode.decode(0);
    void setMode(BestMissileMode mode, LivingEntity lock) {
        this.mode=mode;
        focus=lock;
        entityData.set(ROUND_SYNC, mode.round().ordinal());
    }
    // Lifetime is bounded by the last projectile in the salvo, not by the launcher reload.
    static final class Volley {
        private final java.util.Map<UUID,Integer> hits=new java.util.HashMap<>();
        boolean hit(ServerPlayer pilot,LivingEntity victim,float damage,BestOrdnance.Profile profile,Vec3 from,Vec3 to) {
            UUID id=victim.getUUID();
            int n=hits.getOrDefault(id,0);
            if (!BestOrdnance.hit(pilot,victim,damage/(1+n*.55f),profile,from,to)) return false;
            hits.put(id,n+1);
            return true;
        }
    }
    Volley volley=new Volley();
    private boolean fragment;
    private LivingEntity focus;
    private UUID pilotId, mechId;
    private boolean tianpu, friendlyFire, terrainDamage, fireControl;
    private Vec3 course;
    private double flightSpeed;
    void setCourse(Vec3 point, Vec3 launch) { course = point; flightSpeed = launch.horizontalDistance(); }
    private double remaining;
    public BestMechMissile(EntityType<? extends BestMechMissile> type, Level level) { super(type, level); noPhysics=true; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(ROUND_SYNC, 0); }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    public void configure(ServerPlayer pilot, BestMechEntity mech, double range, boolean finalWeapon,
                          boolean friendly, boolean terrain, boolean marking) {
        pilotId=pilot.getUUID(); mechId=mech.getUUID(); remaining=range;
        tianpu=finalWeapon; friendlyFire=friendly; terrainDamage=terrain; fireControl=marking;
    }
    @Override public void tick() {
        super.tick();
        Vec3 velocity=getDeltaMovement();
        if (level().isClientSide) {
            int roundIdx = entityData.get(ROUND_SYNC);
            for (int i=0;i<3;i++) {
                Vec3 p=position().subtract(velocity.scale(i*.22));
                if (roundIdx == 1) {
                    level().addParticle(ParticleTypes.FIREWORK, p.x, p.y, p.z, 0, 0, 0);
                    if (i == 0) level().addParticle(ParticleTypes.CRIT, p.x, p.y, p.z, 0, .02, 0);
                } else if (roundIdx == 2) {
                    level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 0, 0, 0);
                    if (i == 0) level().addParticle(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 0, 0, 0);
                } else {
                    level().addParticle(ParticleTypes.FLAME, p.x, p.y, p.z, 0, 0, 0);
                }
            }
            if (roundIdx == 0) level().addParticle(ParticleTypes.LARGE_SMOKE, getX(), getY(), getZ(), 0, .02, 0);
            else if (roundIdx == 1) level().addParticle(ParticleTypes.END_ROD, getX(), getY(), getZ(), 0, 0, 0);
            else level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 0, .01, 0);
            return;
        }
        var world=(ServerLevel)level();
        var pilotEntity=pilotId==null?null:world.getPlayerByUUID(pilotId);
        var entity=mechId==null?null:world.getEntity(mechId);
        if (!(entity instanceof BestMechEntity mech) || !(pilotEntity instanceof ServerPlayer pilot) || !pilot.isAlive() || pilot.isSpectator()
                || !mech.isAlive() || !mech.qualifiedFor(pilot) || tickCount>140 || remaining<=0
                || !world.hasChunkAt(blockPosition()) || !world.getWorldBorder().isWithinBounds(blockPosition())
                || !world.mayInteract(pilot,blockPosition())) { discard(); return; }
        if (mode.cruise()) {
            velocity = velocity.add(0, -CRUISE_GRAVITY, 0);
            // Losing guidance leaves a ballistic round, not permission to acquire a new target.
            if (focus!=null && (!allowed(world,pilot,mech,focus) || focus.isInvisibleTo(pilot)
                    || tickCount>4 && !trackable(world,pilot,mech,focus))) focus=null;
            if (focus!=null && tickCount > 1) {
                Vec3 center = aimPoint(focus);
                Vec3 lead = focus.getDeltaMovement().scale(Math.min(8, center.distanceTo(position()) / 1.8));
                if (lead.lengthSqr() > 16) lead = lead.normalize().scale(4);
                Vec3 toTarget = center.add(lead).subtract(position());
                if (toTarget.horizontalDistance() > 13) {
                    double climb = tickCount <= 4 ? .62 : Math.clamp((center.y + 6 - getY()) * .13, -.18, .24);
                    toTarget = new Vec3(toTarget.x, toTarget.horizontalDistance() * climb, toTarget.z);
                }
                double dist = toTarget.length();
                if (dist > 1e-4) {
                    double speed = Math.max(1.55, velocity.length());
                    double turn = dist < 10.0 ? 0.88 : dist < 20.0 ? 0.36 : 0.22;
                    Vec3 desired = toTarget.scale(1.0 / dist);
                    velocity = velocity.normalize().lerp(desired, turn).normalize().scale(speed);
                }
            }
            setDeltaMovement(velocity);
        } else {
            velocity = velocity.add(0, -GRAVITY, 0);

            if (course != null && tickCount == 2 && flightSpeed > .1) {
                Vec3 delta = course.subtract(position());
                double ticks = Math.max(1, delta.horizontalDistance() / flightSpeed);
                velocity = delta.scale(1 / ticks).add(0, GRAVITY * (ticks - 1) * .5, 0);
            }
            setDeltaMovement(velocity);
        }
        if (tickCount%2==0 && (mode.cruise() || mode.round()!=BestMissileMode.Round.BLAST))
            world.sendParticles(switch(mode.round()) {
                case CLUSTER,FIREWORK -> ParticleTypes.FIREWORK;
                case PULSE -> ParticleTypes.ELECTRIC_SPARK;
                case BLAST, AP -> ParticleTypes.END_ROD;
            },getX(),getY(),getZ(),3,.09,.09,.09,.01);
        double length=Math.min(remaining, velocity.length());
        if (!Double.isFinite(length) || length<1e-6) { discard(); return; }
        Vec3 from=position(), step=velocity.normalize().scale(length), to=from.add(step);
        if (!chunksLoaded(world,from,to)) { discard(); return; }
        // Check the complete segment before clip() can inspect any not-yet-loaded chunk.
        int samples=Math.max(1,(int)Math.ceil(length/.25));
        for (int i=1;i<=samples;i++) {
            BlockPos pos=BlockPos.containing(from.add(step.scale((double)i/samples)));
            if (!world.hasChunkAt(pos) || !world.getWorldBorder().isWithinBounds(pos) || !world.mayInteract(pilot,pos)) { discard(); return; }
        }
        var block=world.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        Vec3 collision=block.getType()==HitResult.Type.MISS?null:block.getLocation();
        double nearest=collision==null?Double.MAX_VALUE:from.distanceToSqr(collision);
        Entity hit=null;
        for (Entity candidate:world.getEntities(this,getBoundingBox().expandTowards(step).inflate(.3),
                e->e!=mech && e!=pilot && !e.isPassengerOfSameVehicle(mech) && e.isAlive() && e.isPickable())) {
            if (ShieldFire.passes(candidate,pilot,from,to)) continue;
            var bounds=candidate.getBoundingBox().inflate(.1);
            var crossing=bounds.contains(from)?java.util.Optional.of(from):bounds.clip(from,to);
            if (crossing.isPresent() && from.distanceToSqr(crossing.get())<nearest) { collision=crossing.get(); nearest=from.distanceToSqr(collision); hit=candidate; }
        }
        if (collision!=null) {
            setPos(collision);
            impact(world,pilot,mech,hit,collision.subtract(step.normalize().scale(.04)));
            discard(); return;
        }
        setPos(to); remaining-=length;
        setYRot((float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)));
        setXRot((float)-Math.toDegrees(Math.atan2(velocity.y,velocity.horizontalDistance())));
        Vec3 destination=focus!=null ? focus.getBoundingBox().getCenter() : course;
        if (!fragment && destination!=null && mode.round()==BestMissileMode.Round.CLUSTER && velocity.y<0
                && to.y>=destination.y && to.distanceToSqr(destination)<25) {
            split(world,pilot,mech,to,destination);
            discard(); return;
        }
        if (remaining<=0) { impact(world,pilot,mech,null,to); discard(); }
    }
    private void split(ServerLevel world, ServerPlayer pilot, BestMechEntity mech, Vec3 origin, Vec3 aim) {
        var nearby=world.getEntitiesOfClass(LivingEntity.class,new AABB(origin,origin).inflate(8),
                e->allowed(world,pilot,mech,e) && clear(world,origin,e.getBoundingBox().getCenter(),pilot,mech,e,null));
        nearby.sort(java.util.Comparator.comparingDouble(e->e.distanceToSqr(aim)));
        for (int i=0;i<5;i++) {
            var child=BestMechMissiles.TYPE.get().create(world);
            if (child==null) continue;
            double angle=2*Math.PI*i/5;
            Vec3 dest=i<nearby.size()?nearby.get(i).getBoundingBox().getCenter():aim.add(4*Math.cos(angle),0,4*Math.sin(angle));
            child.configure(pilot,mech,Math.min(10,origin.distanceTo(dest)+.5),tianpu,friendlyFire,false,false);
            child.setMode(new BestMissileMode(BestMissileMode.Round.CLUSTER,false),null);
            child.fragment=true;
            child.volley=volley;
            child.setPos(origin);
            child.setDeltaMovement(dest.subtract(origin).normalize().scale(1.7));
            world.addFreshEntity(child);
        }
        world.sendParticles(ParticleTypes.FIREWORK,origin.x,origin.y,origin.z,18,.4,.2,.4,.15);
    }
    private Vec3 aimPoint(LivingEntity mob) {
        return BestLegionArmor.aimPoint(mob,position(),mode.round()==BestMissileMode.Round.AP);
    }
    private boolean trackable(ServerLevel world, ServerPlayer pilot, BestMechEntity mech, LivingEntity mob) {
        Vec3 delta=aimPoint(mob).subtract(position());
        return mob.level()==world && delta.lengthSqr()<=remaining*remaining && delta.normalize().dot(getDeltaMovement().normalize())>.45
                && !mob.isInvisibleTo(pilot) && allowed(world,pilot,mech,mob)
                && clear(world,position(),aimPoint(mob),pilot,mech,mob,null);
    }
    private boolean allowed(ServerLevel world, ServerPlayer pilot, BestMechEntity mech, LivingEntity target) {
        return mech.combatSystems().damageAllowed(pilot,target,friendlyFire);
    }
    static boolean chunksLoaded(net.minecraft.world.level.Level world, Vec3 from, Vec3 to) {
        BlockPos a=BlockPos.containing(from), b=BlockPos.containing(to);
        for (int x=Math.min(a.getX()>>4,b.getX()>>4);x<=Math.max(a.getX()>>4,b.getX()>>4);x++)
            for (int z=Math.min(a.getZ()>>4,b.getZ()>>4);z<=Math.max(a.getZ()>>4,b.getZ()>>4);z++)
                if (!world.hasChunkAt(new BlockPos(x<<4,a.getY(),z<<4))) return false;
        return true;
    }
    private boolean clear(ServerLevel world, Vec3 from, Vec3 to, ServerPlayer pilot, BestMechEntity mech, LivingEntity target, Entity direct) {
        if (!chunksLoaded(world,from,to)) return false;
        if (world.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS) return false;
        for (LivingEntity body:world.getEntitiesOfClass(LivingEntity.class,new AABB(from,to).inflate(.3),
                e->e!=pilot && e!=mech && e!=target && e!=direct && e.isAlive()))
            if (!ShieldFire.passes(body,pilot,from,to) && body.getBoundingBox().inflate(.1).clip(from,to).isPresent()) return false;
        return true;
    }
    private void impact(ServerLevel world, ServerPlayer pilot, BestMechEntity mech, Entity hit, Vec3 origin) {
        BlockPos impactPos=BlockPos.containing(origin);
        if (!world.hasChunkAt(impactPos) || !world.getWorldBorder().isWithinBounds(impactPos) || !world.mayInteract(pilot,impactPos)) return;
        LivingEntity direct=hit instanceof LivingEntity living?living:null;
        if (direct!=null && allowed(world,pilot,mech,direct)) {
            applyRound(pilot,direct,true,origin);
            if (fireControl) for (LivingEntity marked:world.getEntitiesOfClass(LivingEntity.class,direct.getBoundingBox().inflate(6),e->allowed(world,pilot,mech,e) && mech.combatSystems().hostile(pilot,e)))
                if (clear(world,mech.getEyePosition(),marked.getEyePosition(),pilot,mech,marked,null)) marked.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING,100,0));
        }
        int radius=switch(mode.round()) {
            case BLAST -> 4;
            case FIREWORK -> 0;
            case AP -> 2;
            case CLUSTER -> fragment?2:5;
            case PULSE -> 5;
        };
        var nearby=world.getEntitiesOfClass(LivingEntity.class,new AABB(origin,origin).inflate(radius),
                e -> e!=direct && e.getBoundingBox().distanceToSqr(origin)<=radius*radius && allowed(world,pilot,mech,e));
        for (LivingEntity target:nearby) {
            Vec3 center=target.getBoundingBox().getCenter();
            if (!clear(world,origin,center,pilot,mech,target,direct)) continue;
            applyRound(pilot,target,false,origin);
        }
        if (mode.round()==BestMissileMode.Round.BLAST && terrainDamage && mech.combatSystems().terrainDamage()) breakTerrain(world,pilot,origin);
        if (fragment) world.sendParticles(ParticleTypes.EXPLOSION,origin.x,origin.y,origin.z,1,.15,.15,.15,0);
        else spawnExplosionEffects(world, impactPos, origin, mode.round());
    }
    private static void spawnExplosionEffects(ServerLevel world, BlockPos impactPos, Vec3 origin, BestMissileMode.Round round) {
        int beamStyle = switch (round) {
            case AP -> 0;
            case BLAST -> 6;
            case CLUSTER -> 7;
            case PULSE -> 8;
            case FIREWORK -> throw new IllegalStateException("Decorative rounds are not missiles");
        };
        if (beamStyle!=0) BlackDogWeapons.beam(world, origin, origin.add(0, 0.1, 0), beamStyle);
        switch (round) {
            case AP -> {
                world.sendParticles(ParticleTypes.CRIT,origin.x,origin.y,origin.z,30,.35,.35,.35,.35);
                world.playSound(null,impactPos,SoundEvents.IRON_GOLEM_DAMAGE,SoundSource.PLAYERS,1.6f,.8f);
            }
            case BLAST -> {
                world.sendParticles(ParticleTypes.EXPLOSION_EMITTER, origin.x, origin.y, origin.z, 2, .8, .5, .8, 0);
                world.sendParticles(ParticleTypes.EXPLOSION, origin.x, origin.y, origin.z, 10, 1.8, 1.2, 1.8, 0);
                world.sendParticles(ParticleTypes.FLASH, origin.x, origin.y, origin.z, 2, .2, .2, .2, 0);
                world.sendParticles(ParticleTypes.FLAME, origin.x, origin.y + .2, origin.z, 48, 1.4, 1.0, 1.4, .28);
                world.sendParticles(ParticleTypes.LAVA, origin.x, origin.y + .3, origin.z, 24, 1.1, .8, 1.1, .18);
                world.sendParticles(ParticleTypes.LARGE_SMOKE, origin.x, origin.y + .6, origin.z, 28, 1.5, 1.2, 1.5, .08);
                world.playSound(null, impactPos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.2f, .72f);
                world.playSound(null, impactPos, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.PLAYERS, 1.2f, .85f);
            }
            case CLUSTER -> {
                world.sendParticles(ParticleTypes.FLASH, origin.x, origin.y, origin.z, 2, .3, .3, .3, 0);
                world.sendParticles(ParticleTypes.EXPLOSION, origin.x, origin.y, origin.z, 4, .8, .5, .8, 0);
                for (int i = 0; i < 8; i++) {
                    double ang = i * (Math.PI / 4) + 0.32;
                    double r = 2.6 + (i % 3) * 1.3;
                    double sx = origin.x + Math.cos(ang) * r;
                    double sy = origin.y + ((i % 3) - 1) * 0.7;
                    double sz = origin.z + Math.sin(ang) * r;
                    world.sendParticles(ParticleTypes.EXPLOSION, sx, sy, sz, 2, .35, .35, .35, 0);
                    world.sendParticles(ParticleTypes.FLAME, sx, sy, sz, 6, .4, .4, .4, .12);
                }
                world.sendParticles(ParticleTypes.FIREWORK, origin.x, origin.y, origin.z, 75, 2.2, 1.4, 2.2, .38);
                world.sendParticles(ParticleTypes.CRIT, origin.x, origin.y, origin.z, 40, 2.4, 1.4, 2.4, .35);
                world.sendParticles(ParticleTypes.SMOKE, origin.x, origin.y + .4, origin.z, 20, 2.2, 1.0, 2.2, .06);
                world.playSound(null, impactPos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.7f, 1.12f);
                world.playSound(null, impactPos, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.3f, .88f);
                world.playSound(null, impactPos, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 1.1f, 1.45f);
                world.playSound(null, impactPos, SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.PLAYERS, .9f, 1.35f);
            }
            case PULSE -> {
                world.sendParticles(ParticleTypes.SONIC_BOOM, origin.x, origin.y, origin.z, 1, 0, 0, 0, 0);
                world.sendParticles(ParticleTypes.FLASH, origin.x, origin.y, origin.z, 2, .15, .15, .15, 0);
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, 110, 2.6, 1.8, 2.6, .35);
                world.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, origin.x, origin.y, origin.z, 42, 2.0, 1.4, 2.0, .24);
                world.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 36, 2.2, 1.4, 2.2, .22);
                world.playSound(null, impactPos, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.25f, 1.38f);
                world.playSound(null, impactPos, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.8f, .65f);
                world.playSound(null, impactPos, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.9f, 1.45f);
            }
        }
    }
    private void applyRound(ServerPlayer pilot, LivingEntity mob, boolean direct, Vec3 origin) {
        int points=switch(mode.round()) {
            case BLAST -> direct ? 24 : 18;
            case FIREWORK -> 0;
            case AP -> direct ? (BestOrdnance.armored(mob)?52:38) : 4;
            case CLUSTER -> direct ? 13 : 8;
            case PULSE -> direct ? 10 : 5;
        };
        var profile=direct && mode.round()==BestMissileMode.Round.AP ? BestOrdnance.Profile.MISSILE : BestOrdnance.Profile.BLAST;
        Vec3 direction=getDeltaMovement().normalize();
        Vec3 from=direct?origin.subtract(direction.scale(2)):origin;
        Vec3 to=direct?origin.add(direction.scale(mob.getBbWidth()+mob.getBbHeight())):mob.getBoundingBox().getCenter();
        if (!volley.hit(pilot,mob,points+(tianpu ? direct ? 5 : 3 : 0),profile,from,to)) return;
        if (mode.round()==BestMissileMode.Round.PULSE && mob.isAlive()) {
            BestSquad.impact(mob,65);
            if (mob instanceof FurnaceTurret turret) turret.interrupt(true);
            if (mob instanceof FurnaceWarden boss) boss.battle.interruptWeapon(true);
            if (mob instanceof FurnaceRepairDrone drone) drone.interruptRepair();
            mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,70,1));
            mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING,120,0));
        }
    }
    private void breakTerrain(ServerLevel world, ServerPlayer pilot, Vec3 origin) {
        BlockPos center=BlockPos.containing(position());
        var breakable=new java.util.ArrayList<BlockPos>();
        for (int x=-2;x<=2;x++) for (int y=-2;y<=2;y++) for (int z=-2;z<=2;z++) {
            if (x*x+y*y+z*z>4) continue;
            BlockPos pos=center.offset(x,y,z);
            if (!world.hasChunkAt(pos) || !world.getWorldBorder().isWithinBounds(pos) || !world.mayInteract(pilot,pos)) continue;
            var state=world.getBlockState(pos);
            if (state.isAir() || state.getDestroySpeed(world,pos)<0) continue;
            Vec3 destination=Vec3.atCenterOf(pos);
            if (!chunksLoaded(world,origin,destination)) continue;
            var obstruction=world.clip(new ClipContext(origin,destination,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
            if (obstruction.getType()!=HitResult.Type.MISS && !obstruction.getBlockPos().equals(pos)) continue;
            breakable.add(pos);
        }
        for (BlockPos pos:breakable) if (Outpost.allows(world,pos)) pilot.gameMode.destroyBlock(pos);
    }
}
