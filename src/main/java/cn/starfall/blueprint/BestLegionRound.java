package cn.starfall.blueprint;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

/** Server-authoritative rounds. Timed ground patches share the short-lived, non-saving carrier. */
public final class BestLegionRound extends Projectile implements ItemSupplier {
    enum Ammo {
        GUN(2,4,0), FLAK(2,8,2.6), GUIDED(5,16,3), HE(8,26,5), CLUSTER(8,14,0), SMOKE(8,0,0), FRAGMENT(2,10,2.6), SLAG(0,3,2), RAIL(8,32,3.5);
        boolean arc() { return this==HE || this==CLUSTER || this==SMOKE; }
        final int tier; final float damage; final double radius;
        Ammo(int tier,float damage,double radius) { this.tier=tier;this.damage=damage;this.radius=radius; }
    }
    private Ammo ammo;
    private Vec3 destination;
    private LivingEntity lock;
    private int left;
    private static final double GRAVITY=.068;
    BestLegionRound(EntityType<? extends BestLegionRound> type,Level level) { super(type,level);setNoGravity(true); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override public ItemStack getItem() { return new ItemStack(Items.FIRE_CHARGE); }
    @Override public boolean isPickable() { return !isRemoved() && !isInvisible(); }
    @Override public boolean canBeHitByProjectile() { return isPickable(); }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!(level() instanceof ServerLevel world) || !isPickable() || amount<=0 || BestSquad.friendly(source.getEntity())) return false;
        world.sendParticles(ParticleTypes.ELECTRIC_SPARK,getX(),getY(),getZ(),12,.2,.2,.2,.12);
        discard();return true;
    }
    static void launch(BestLegion gun,Ammo ammo,Vec3 start,Vec3 end,int ticks,LivingEntity lock) {
        // Guided end encodes initial speed and maximum lifetime, not an actual waypoint.
        // Only require its first step here; the flight loop checks every subsequent segment.
        Vec3 required=ammo==Ammo.GUIDED?start.lerp(end,1d/ticks):end;
        if (!BestMechMissile.chunksLoaded(gun.level(),start,required)) return;
        var round=BestLegion.ROUND.get().create(gun.level());if (round==null) return;
        round.setOwner(gun);round.ammo=ammo;round.destination=end;round.left=ticks;round.lock=lock;
        BestAssault.projectile(gun,round);
        round.setPos(start);
        Vec3 velocity=end.subtract(start).scale(1d/ticks);
        if (ammo.arc()) velocity=velocity.add(0,GRAVITY*(ticks-1)/2,0);
        if (ammo==Ammo.SLAG) round.setInvisible(true);
        round.setDeltaMovement(velocity);gun.level().addFreshEntity(round);
    }
    static Entity hull(LivingEntity e) { return e.getVehicle() instanceof PeregrineEntity jet?jet:e; }
    static void burst(BestLegion gun,Vec3 at,double radius,float damage,boolean slag) {
        var world=(ServerLevel)gun.level();
        if (!slag) {
            world.sendParticles(ParticleTypes.EXPLOSION,at.x,at.y,at.z,2,.45,.3,.45,0);
            world.playSound(null,at.x,at.y,at.z,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.HOSTILE,1,.9f);
        }
        var source=new DamageSource(gun.damageSources().mobAttack(gun).typeHolder(),gun) {
            @Override public Vec3 getSourcePosition() { return at; }
        };
        for (var e:world.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(radius+4),
                t->BestSquad.body(t)==t && BestSquad.valid(gun,t))) {
            Entity body=hull(e);
            if (body!=e && body.getControllingPassenger()!=e) continue;
            var box=body.getBoundingBox();
            if (box.distanceToSqr(at)>radius*radius || slag && Math.abs(body.getY()-at.y)>1 || !BestSquad.clear(gun,at,box.getCenter())) continue;
            if (!body.hurt(source,damage)) continue;
            if (slag && body==e) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,24,0));
            if (!slag && gun.kind()==BestLegion.Kind.THUNDER_MINE) {
                Vec3 push=body.position().subtract(at).multiply(1,0,1).normalize().scale(.85);
                body.push(push.x,.25,push.z);body.hurtMarked=true;
            }
        }
    }
    private void warning(ServerLevel world) {
        Vec3 p=destination;
        if (left%5==0) for (int i=0;i<24;i++) {
            double a=i*Math.PI/12,r=1+left*.11;
            world.sendParticles(ParticleTypes.FLAME,p.x+r*Math.cos(a),p.y+.2,p.z+r*Math.sin(a),1,0,0,0,0);
        }
        if (left%10==0) world.playSound(null,p.x,p.y,p.z,SoundEvents.NOTE_BLOCK_PLING.value(),SoundSource.HOSTILE,2,2-left*.03f);
    }
    private void finish(BestLegion gun,Vec3 at,Entity hit) {
        var world=(ServerLevel)level();
        switch(ammo) {
            case GUN -> { if (hit!=null) hit.hurt(damageSources().thrown(this,gun),ammo.damage); }
            case SMOKE -> world.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,at.x,at.y+.7,at.z,110,2,.6,2,.014);
            case CLUSTER -> {
                for(int i=0;i<5;i++) {
                    double a=i*Math.PI*.4;
                    launch(gun,Ammo.FRAGMENT,at,destination.add(3*Math.cos(a),.15,3*Math.sin(a)),6,null);
                }
            }
            default -> burst(gun,at,ammo.radius,ammo.damage,false);
        }
        discard();
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) { setPos(position().add(getDeltaMovement()));return; }
        if (ammo==null || !(getOwner() instanceof BestLegion gun) || gun.level()!=world || left<=0) { discard();return; }
        Vec3 start=position(),v=getDeltaMovement();
        if (ammo==Ammo.SLAG) {
            if (left%4==0) world.sendParticles(ParticleTypes.SMALL_FLAME,getX(),getY(),getZ(),16,.9,.04,.9,.01);
            if (left%20==0) burst(gun,start,ammo.radius,ammo.damage,true);
            if (--left==0) discard();return;
        }
        if (ammo.arc()) warning(world);
        if (ammo==Ammo.GUIDED && lock!=null) {
            Vec3 aim=hull(lock).getBoundingBox().getCenter(),dir=aim.subtract(start).normalize();
            if (!BestSquad.valid(gun,lock) || lock.isInvisible() || dir.dot(v.normalize())<.55 || !BestSquad.clear(this,start,aim)) lock=null;
            else v=v.normalize().lerp(dir,.09).normalize().scale(v.length());
        }
        Vec3 end=start.add(v);
        if (!BestMechMissile.chunksLoaded(world,start,end) || !world.getWorldBorder().isWithinBounds(net.minecraft.core.BlockPos.containing(end))) { discard();return; }
        var block=world.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        boolean wall=block.getType()!=HitResult.Type.MISS;
        end=block.getLocation();Entity hit=null;
        double pad=ammo==Ammo.FLAK?1.35:.2;
        for (var e:world.getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(4),t->BestSquad.body(t)==t && BestSquad.valid(gun,t))) {
            Entity body=hull(e);var box=body.getBoundingBox().inflate(pad);
            Vec3 contact=box.contains(start)?start:box.clip(start,end).orElse(null);
            if (contact!=null && BestSquad.clear(this,contact,body.getBoundingBox().getCenter())) { hit=body;end=contact; }
        }
        boolean split=ammo==Ammo.CLUSTER && left==7;
        if (BestDefense.intercept(gun,start,end,ammo.tier,ammo.damage,!wall && hit==null && !split && left>1)!=null) { discard();return; }
        setPos(end);setDeltaMovement(ammo.arc()?v.add(0,-GRAVITY,0):v);hasImpulse=true;
        world.sendParticles(ParticleTypes.SMOKE,end.x,end.y,end.z,2,.08,.08,.08,.01);
        if (wall || hit!=null || split || --left==0) {
            if (wall && hit==null && ammo==Ammo.CLUSTER) { discard();return; }
            finish(gun,wall && hit==null?end.subtract(v.normalize().scale(.04)):end,hit);
        }
    }
}
