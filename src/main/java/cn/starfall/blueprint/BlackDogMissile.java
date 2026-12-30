package cn.starfall.blueprint;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

/** Fast physical missile with its own model, exhaust and impact. */
public final class BlackDogMissile extends Projectile {
    private LivingEntity target;
    LivingEntity trackedTarget() { return target; }
    private int loftTicks;
    Vec3 barrageTarget;
    Vec3 burstCenter;
    private Vec3 origin,loft,drift;
    private double phase;
    private int travel;
    private final Vec3[] wake;
    public Vec3 wake(int stepsBack){
        return wake==null || stepsBack>=tickCount ? null:wake[(tickCount-stepsBack)%wake.length];
    }

    void launchBarrage(Vec3 aim){
        barrageTarget=aim;
        origin=position();
        Vec3 axis=aim.subtract(origin);
        double distance=axis.length();
        travel=Math.max(2,(int)Math.ceil(distance/1.8));
        Vec3 side=axis.cross(new Vec3(0,1,0)).normalize();
        if(side.lengthSqr()<.01)side=new Vec3(1,0,0);
        var up=side.cross(axis).normalize();
        double spread=Math.min(1,distance/36);
        loft=up.scale((3+random.nextDouble()*5)*spread);
        drift=side.scale((random.nextBoolean()?1:-1)*(2+random.nextDouble()*4)*spread);
        phase=random.nextDouble()*Math.PI*2;
        steerBarrage(1);
    }
    private void steerBarrage(int step){
        // A smooth envelope guarantees zero lateral error at both endpoints.
        double t=Math.min(1,step/(double)travel);
        double arc=Math.sin(Math.PI*t);
        var next=origin.lerp(barrageTarget,t)
                .add(loft.scale(arc*(1+.16*Math.sin(phase+t*10))))
                .add(drift.scale(arc*(.7+.5*Math.sin(phase+t*8))));
        setDeltaMovement(next.subtract(position()));
    }
    int directDamage=18;
    public void track(LivingEntity target){this.target=target;}
    public void launchTopAttack(LivingEntity target, int loft){this.target=target;this.loftTicks=Math.max(0,loft);}
    public BlackDogMissile(EntityType<? extends BlackDogMissile> type,Level level){
        super(type,level);
        wake=level.isClientSide?new Vec3[10]:null;
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b){}
    @Override public boolean shouldRenderAtSqrDistance(double distance){return distance<256d*256;}
    @Override protected boolean canHitEntity(Entity entity) {
        if((barrageTarget!=null || getOwner() instanceof BlackFinger) && (entity instanceof BlackDogMissile || entity instanceof BlackDogDrone))return false;
        if(getOwner() instanceof BlackFinger && entity instanceof BlackDogSoldier)return false;
        if (getOwner() instanceof FurnaceWarden && (entity instanceof FurnaceWarden || entity instanceof FurnaceTurret
                || entity instanceof FurnaceRepairDrone || entity instanceof BlackDogMissile)) return false;
        return super.canHitEntity(entity);
    }
    @Override public void tick(){
        super.tick();
        if(wake!=null)wake[tickCount%wake.length]=position();
        if(!level().isClientSide && getOwner() instanceof BlackFinger boss && !boss.isAlive()){discard();return;}
        if(!level().isClientSide&&target!=null){
            if(!target.isAlive()||target.level()!=level() || getOwner() instanceof FurnaceWarden boss && !CombatTargets.allowed(boss,target)){discard();return;}
            if (loftTicks > 0) {
                loftTicks--;
                // Climb into a high top-attack arc above cover before diving onto the target.
                Vec3 toTarget = target.getBoundingBox().getCenter().add(0, 11.0, 0).subtract(position());
                if (toTarget.lengthSqr() > 1e-4) {
                    Vec3 climb = getDeltaMovement().normalize().lerp(toTarget.normalize(), 0.22).normalize();
                    setDeltaMovement(climb.scale(Math.min(1.45, 0.95 + tickCount * 0.05)));
                }
            } else {
                Vec3 aim=target.getBoundingBox().getCenter().add(target.getDeltaMovement().scale(2)).subtract(position()).normalize();
                Vec3 steered=getDeltaMovement().normalize().lerp(aim,tickCount<6?.14:.34).normalize();
                setDeltaMovement(steered.scale(Math.min(1.75,.95+tickCount*.08)));
            }
        }
        if(!level().isClientSide && origin!=null)steerBarrage(tickCount);
        Vec3 motion=getDeltaMovement();
        var hit=ProjectileUtil.getHitResultOnMoveVector(this,this::canHitEntity);
        if (!level().isClientSide && getOwner() instanceof LivingEntity enemy && !(enemy instanceof net.minecraft.world.entity.player.Player)
                && BestDefense.intercept(enemy,position(),hit.getType()==HitResult.Type.MISS?position().add(motion):hit.getLocation(),
                barrageTarget==null?BestDefense.MISSILE:BestDefense.HEAVY,FurnaceBattle.RANGED_DAMAGE,
                hit.getType()==HitResult.Type.MISS && barrageTarget==null)!=null) {
            discard(); return;
        }
        // Detonate at the selected point even if earlier impacts have already removed the ground.
        if (!level().isClientSide && barrageTarget!=null && hit.getType()==HitResult.Type.MISS
                && (origin!=null ? tickCount>=travel:distanceToSqr(barrageTarget)<=motion.lengthSqr())) {
            setPos(barrageTarget);
            detonate();
            return;
        }
        if(!level().isClientSide&&hit.getType()!=HitResult.Type.MISS){
            setPos(hit.getLocation());
            if (getOwner() instanceof FurnaceWarden boss && level() instanceof net.minecraft.server.level.ServerLevel server) {
                if (hit instanceof BlockHitResult blockHit) {
                    int minY = boss.battle.site != null ? boss.battle.site.getY() : boss.getBlockY();
                    boss.battle.breachSphere(server, blockHit.getBlockPos(), 1, 5, minY);
                }
                Entity direct = hit instanceof EntityHitResult impact ? impact.getEntity() : null;
                if (direct instanceof net.minecraft.world.entity.LivingEntity victim && (CombatTargets.allowed(boss,victim)
                        || victim instanceof BestMechEntity && !boss.isAlliedTo(victim)))
                    victim.hurt(damageSources().thrown(this,boss),FurnaceBattle.RANGED_DAMAGE);
                Vec3 burst = position().subtract(motion.normalize().scale(.08));
                burstCenter=burst;
                for (var victim : server.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        new net.minecraft.world.phys.AABB(burst,burst).inflate(4), e -> e!=direct && CombatTargets.allowed(boss,e))) {
                    if (victim.distanceToSqr(burst)>16.0) continue;
                    Vec3 center = victim.getBoundingBox().getCenter();
                    double dist = center.distanceTo(burst);
                    boolean clear = server.clip(new net.minecraft.world.level.ClipContext(burst,center,
                            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
                    float dmg = (float)(FurnaceBattle.RANGED_DAMAGE - 6.5 * dist);
                    if (!clear) dmg *= 0.65f; // Shockwave bleeds through thin remaining cover
                    if (dmg > 2f) victim.hurt(damageSources().thrown(this,boss), dmg);
                }
                server.sendParticles(ParticleTypes.EXPLOSION,getX(),getY(),getZ(),2,.3,.3,.3,0);
                playSound(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),1,1.4f);
                discard(); return;
            }
            if(barrageTarget!=null || getOwner() instanceof BlackFinger){detonate();return;}
            if(hit instanceof EntityHitResult entityHit)entityHit.getEntity().hurt(damageSources().thrown(this,getOwner()),directDamage);
            Outpost.explode(level(),this,getX(),getY(),getZ(),2f,getOwner() instanceof net.minecraft.world.entity.player.Player player && PlayerManual.allows(player,PlayerManual.BLACK_DOG) ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
            BlackDogWeapons.beam((net.minecraft.server.level.ServerLevel)level(),position(),position(),4);discard();return;
        }
        setPos(position().add(motion));
        setYRot((float)Math.toDegrees(Math.atan2(-motion.x,motion.z)));setXRot((float)-Math.toDegrees(Math.atan2(motion.y,motion.horizontalDistance())));
        if(!level().isClientSide && (tickCount>100||!level().hasChunkAt(blockPosition())))discard();
    }
    private void detonate() {
        if(barrageTarget!=null) BlackDogWeapons.beam((net.minecraft.server.level.ServerLevel)level(),
                position(),position(),BlackDogBeam.BARRAGE_IMPACT);
        boolean terrain=getOwner() instanceof BlackFinger boss
                ? net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(),boss)
                : getOwner() instanceof net.minecraft.world.entity.player.Player player && PlayerManual.allows(player,PlayerManual.BLACK_DOG);
        Outpost.explode(level(),this,getX(),getY(),getZ(),barrageTarget!=null ? 4.5f:2.5f,
                terrain ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
        discard();
    }
}
