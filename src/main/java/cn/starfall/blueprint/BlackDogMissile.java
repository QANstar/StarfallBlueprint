package cn.starfall.blueprint;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

/** Fast physical missile with its own model, exhaust and impact. */
public final class BlackDogMissile extends Projectile {
    private LivingEntity target;
    public void track(LivingEntity target){this.target=target;}
    public BlackDogMissile(EntityType<? extends BlackDogMissile> type,Level level){super(type,level);setNoGravity(true);}
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b){}
    @Override protected boolean canHitEntity(Entity entity) {
        if (getOwner() instanceof FurnaceWarden && (entity instanceof FurnaceWarden || entity instanceof FurnaceTurret
                || entity instanceof FurnaceRepairDrone || entity instanceof BlackDogMissile)) return false;
        return super.canHitEntity(entity);
    }
    @Override public void tick(){
        super.tick();
        if(!level().isClientSide&&target!=null){
            if(!target.isAlive()||target.level()!=level()){discard();return;}
            Vec3 aim=target.getBoundingBox().getCenter().add(target.getDeltaMovement().scale(2)).subtract(position()).normalize();
            Vec3 steered=getDeltaMovement().normalize().lerp(aim,tickCount<6?.12:.28).normalize();
            setDeltaMovement(steered.scale(Math.min(1.65,.8+tickCount*.08)));
        }
        Vec3 motion=getDeltaMovement();
        var hit=ProjectileUtil.getHitResultOnMoveVector(this,this::canHitEntity);
        if(!level().isClientSide&&hit.getType()!=HitResult.Type.MISS){
            setPos(hit.getLocation());
            if (getOwner() instanceof FurnaceWarden boss && level() instanceof net.minecraft.server.level.ServerLevel server) {
                if (hit instanceof EntityHitResult direct && direct.getEntity() instanceof BestMechEntity mech)
                    mech.hurt(damageSources().thrown(this,boss),FurnaceBattle.RANGED_DAMAGE);
                Vec3 burst = position().subtract(motion.normalize().scale(.08));
                for (var player : server.players()) {
                    if (!FurnaceBattle.eligible(player)) continue;
                    if (hit instanceof EntityHitResult direct && direct.getEntity()==player) {
                        player.hurt(damageSources().thrown(this,boss), FurnaceBattle.RANGED_DAMAGE);
                        continue;
                    }
                    if (player.distanceToSqr(burst)>12.25) continue;
                    Vec3 center = player.getBoundingBox().getCenter();
                    if (server.clip(new net.minecraft.world.level.ClipContext(burst,center,
                            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS)
                        player.hurt(damageSources().thrown(this,boss), (float)(FurnaceBattle.RANGED_DAMAGE - 7*center.distanceTo(burst)));
                }
                server.sendParticles(ParticleTypes.EXPLOSION,getX(),getY(),getZ(),2,.3,.3,.3,0);
                playSound(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),1,1.4f);
                discard(); return;
            }
            if(hit instanceof EntityHitResult entityHit)entityHit.getEntity().hurt(damageSources().thrown(this,getOwner()),18);
            Outpost.explode(level(),this,getX(),getY(),getZ(),2f,getOwner() instanceof net.minecraft.world.entity.player.Player player && PlayerManual.allows(player,PlayerManual.BLACK_DOG) ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
            BlackDogWeapons.beam((net.minecraft.server.level.ServerLevel)level(),position(),position(),4);discard();return;
        }
        setPos(position().add(motion));
        setYRot((float)Math.toDegrees(Math.atan2(-motion.x,motion.z)));setXRot((float)-Math.toDegrees(Math.atan2(motion.y,motion.horizontalDistance())));
        if(level().isClientSide){
            for(int i=0;i<4;i++){Vec3 trail=position().subtract(motion.scale(i*.18));level().addParticle(ParticleTypes.FLAME,trail.x,trail.y,trail.z,-motion.x*.03,-motion.y*.03,-motion.z*.03);}
            level().addParticle(ParticleTypes.SMOKE,getX(),getY(),getZ(),0,.01,0);
        }else if(tickCount>100||!level().hasChunkAt(blockPosition()))discard();
    }
}
