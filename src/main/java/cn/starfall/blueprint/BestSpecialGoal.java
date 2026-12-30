package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import static cn.starfall.blueprint.BestLegion.Kind.*;
import static cn.starfall.blueprint.BestLegionRound.*;
import static cn.starfall.blueprint.BestSquadGoal.*;

/** Attack commitments are transient: unloading never resumes a partially telegraphed attack. */
final class BestSpecialGoal extends Goal {
    private final BestLegion unit;
    private final Set<Integer> struck=new HashSet<>();
    private int left,cooldown,airTicks,salvo;
    private Vec3 direction,report,previous=Vec3.ZERO;
    private long expiry;
    private double travel;
    private boolean aerial;
    BestSpecialGoal(BestLegion unit) {
        this.unit=unit;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.TARGET));
    }
    @Override public boolean canUse() { return unit.isAlive() && !unit.staggered(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    private ServerLevel world() { return (ServerLevel)unit.level(); }
    private boolean frame(int n) { return (unit.tickCount+unit.getId())%n==0; }
    private void phase(int pose,int ticks) { unit.squadPose(pose);left=ticks; }
    private void recover(int ticks) { phase(RECOVER,Math.min(14,ticks));cooldown=ticks; }
    @Override public void stop() {
        if (unit.preparing() || unit.acting()) cooldown=Math.max(cooldown,20);
        unit.getNavigation().stop();unit.setTarget(null);airTicks=0;report=null;phase(IDLE,0);
    }
    void save(CompoundTag tag) { tag.putInt("SpecialDelay",cooldown);tag.putInt("ShellCycle",salvo); }
    void load(CompoundTag tag) { cooldown=Math.clamp(tag.getInt("SpecialDelay"),0,100);salvo=Math.floorMod(tag.getInt("ShellCycle"),3); }
    boolean volatileMine() { return unit.kind()==THUNDER_MINE && unit.preparing() && left<=10; }
    private boolean visible(LivingEntity e) {
        return BestSquad.valid(unit,e) && e==BestSquad.body(e) && !e.isInvisible() && unit.distanceToSqr(e)<=(unit.kind()==SKYLANCER?2304:1024)
                && BestSquad.clear(unit,unit.getEyePosition(),hull(e).getBoundingBox().getCenter());
    }
    private boolean airborne(Entity e) {
        return !e.onGround() && !e.isInWater() && BestSquad.clear(e,e.position(),e.position().add(0,-2.5,0));
    }
    private LivingEntity find() {
        boolean sky=unit.kind()==SKYLANCER;
        LivingEntity pick=null;double best=Double.MAX_VALUE;
        for (var e:world().getEntitiesOfClass(LivingEntity.class,unit.getBoundingBox().inflate(sky?48:32),this::visible)) {
            double score=unit.distanceToSqr(e);
            if (sky && airborne(hull(e))) score-=2500+(e==unit.getTarget()?airTicks*10:0);
            if (score<best) { pick=e;best=score; }
        }
        return pick;
    }
    private void face(Vec3 dir,float rate) {
        float yaw=Mth.approachDegrees(unit.yBodyRot,(float)Math.toDegrees(Math.atan2(-dir.x,dir.z)),rate);
        unit.setYRot(yaw);unit.yBodyRot=yaw;unit.setYHeadRot(yaw);
    }
    private void move(Vec3 p,double speed) {
        if (frame(6) && world().getWorldBorder().isWithinBounds(BlockPos.containing(p)) && BestMechMissile.chunksLoaded(world(),unit.position(),p))
            unit.getNavigation().moveTo(p.x,p.y,p.z,speed);
    }
    private void warn(int ticks) {
        unit.getNavigation().stop();phase(PREPARE,ticks);unit.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,1.4f,.65f);
    }
    @Override public void tick() {
        if (!canUse()) return;
        if (cooldown>0) cooldown--;
        if (unit.recovering() && --left<=0) phase(IDLE,0);
        var kind=unit.kind();
        if (kind==SIEGE_CARRIER) { artillery();return; }
        if (kind==THUNDER_MINE && unit.preparing()) { fuse();return; }
        if (kind==BORER && (unit.preparing() || unit.acting())) { drill();return; }
        if (kind==SLAG_THROWER && unit.acting()) { spray();return; }
        if (!unit.preparing() && !unit.acting() && BestAssault.advance(unit)) return;
        var target=unit.getTarget();
        if (!visible(target)) {
            if (target!=null || unit.preparing()) stop();
            target=null;
        }
        if (frame(8) && (target==null || kind==SKYLANCER && !unit.preparing())) {
            var next=find();if (next!=target) airTicks=0;
            unit.setTarget(next);target=unit.getTarget();
            if (!visible(target)) { unit.setTarget(null);return; }
        }
        if (target==null) return;
        Vec3 delta=hull(target).getBoundingBox().getCenter().subtract(unit.getEyePosition());
        double distance=unit.distanceTo(target);
        face(unit.preparing() && kind!=SKYLANCER?direction:delta,kind==BASTION?5:18);
        if (kind==SKYLANCER) { antiAir(target,distance);return; }
        if (unit.preparing()) {
            if (--left>0) return;
            if (kind==SLAG_THROWER) { phase(ACTIVE,50);unit.playSound(SoundEvents.BLAZE_SHOOT,1.4f,.6f); }
            else {
                unit.swing(InteractionHand.MAIN_HAND);
                if (distance<=3.7 && direction.dot(delta.normalize())>.55 && hull(target).hurt(unit.damageSources().mobAttack(unit),13))
                    target.knockback(1,unit.getX()-target.getX(),unit.getZ()-target.getZ());
                recover(42);
            }
            return;
        }
        double reach=switch(kind) { case THUNDER_MINE -> 3.6;case SLAG_THROWER -> 12;case BORER -> 20;default -> 3.3; };
        if (distance>reach) { move(target.position(),kind==THUNDER_MINE?1.65:1);return; }
        unit.getNavigation().stop();
        if (cooldown>0) return;
        direction=kind==SLAG_THROWER?delta.normalize():delta.multiply(1,0,1).normalize();
        if (direction.lengthSqr()<.1) direction=Vec3.directionFromRotation(0,unit.yBodyRot);
        if (kind==BASTION && direction.dot(Vec3.directionFromRotation(0,unit.yBodyRot))<.85) return;
        warn(switch(kind) { case BORER -> 32;case THUNDER_MINE -> 30;default -> 16; });
    }
    private void fuse() {
        unit.setDeltaMovement(0,unit.getDeltaMovement().y,0);
        if (left%(left>16?6:left>8?3:2)==0) {
            unit.playSound(SoundEvents.NOTE_BLOCK_PLING.value(),1.5f,2-left*.045f);
            world().sendParticles(ParticleTypes.DUST_PLUME,unit.getX(),unit.getY()+.8,unit.getZ(),4,.16,.05,.16,.02);
            world().sendParticles(net.minecraft.core.particles.DustParticleOptions.REDSTONE,unit.getX(),unit.getY()+.9,unit.getZ(),8,.15,.08,.15,0);
        }
        if (--left==0) { phase(IDLE,0);burst(unit,unit.getBoundingBox().getCenter(),5,18,false);BestAssault.removed(unit);unit.discard(); }
    }
    private void spray() {
        Vec3 start=unit.getEyePosition(),end=start.add(direction.scale(12));
        if (!BestMechMissile.chunksLoaded(world(),start,end)) { stop();return; }
        end=world().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,unit)).getLocation();
        if (left%2==0) FurnaceBattle.beam(world(),start,end,ParticleTypes.FLAME);
        if (left%10==0) {
            for(var e:world().getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(1),this::visible))
                if (hull(e).getBoundingBox().inflate(.65).clip(start,end).isPresent()) hull(e).hurt(unit.damageSources().mobAttack(unit),5);
            Vec3 p=start.lerp(end,.95);
            var floor=world().clip(new ClipContext(p,p.add(0,-4,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,unit));
            if (floor.getType()==HitResult.Type.BLOCK) {
                Vec3 at=floor.getLocation().add(0,.08,0);
                launch(unit,Ammo.SLAG,at,at,100,null);
            }
        }
        if (--left==0) recover(55);
    }
    private void drill() {
        face(direction,22);
        if (unit.preparing()) {
            if (left%4==0) for(int i=1;i<=20;i++) {
                Vec3 p=unit.position().add(direction.scale(i)).add(0,.13,0);
                if (!world().hasChunkAt(BlockPos.containing(p)) || !BestSquad.clear(unit,unit.position().add(0,.6,0),p.add(0,.5,0))) break;
                var floor=world().clip(new ClipContext(p.add(0,.8,0),p.add(0,-2,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,unit));
                if (floor.getType()==HitResult.Type.BLOCK) world().sendParticles(ParticleTypes.FLAME,p.x,floor.getLocation().y+.12,p.z,2,.09,.02,.09,0);
            }
            if (--left>0) return;
            phase(ACTIVE,20);struck.clear();travel=0;unit.playSound(SoundEvents.IRON_GOLEM_ATTACK,2,.5f);
        }
        var target=unit.getTarget();
        if (visible(target)) {
            Vec3 desired=target.position().subtract(unit.position()).multiply(1,0,1).normalize();
            if (direction.dot(desired)>.8) direction=direction.lerp(desired,.012).normalize();
        }
        Vec3 before=unit.position(),step=direction.scale(Math.min(1.25,20-travel));
        if (!BestMechMissile.chunksLoaded(world(),before,before.add(step.scale(2)))) { stop();return; }
        unit.setDeltaMovement(0,unit.getDeltaMovement().y,0);unit.move(MoverType.SELF,step);
        double moved=unit.position().subtract(before).horizontalDistance();travel+=moved;
        for(var e:world().getEntitiesOfClass(LivingEntity.class,unit.getBoundingBox().expandTowards(before.subtract(unit.position())).inflate(.25),
                t->BestSquad.body(t)==t && BestSquad.valid(unit,t))) {
            if (!BestSquad.clear(unit,unit.getEyePosition(),e.getEyePosition()) || !struck.add(e.getId())) continue;
            if (hull(e).hurt(unit.damageSources().mobAttack(unit),24)) { hull(e).push(direction.x*1.8,.46,direction.z*1.8);hull(e).hurtMarked=true; }
        }
        if (moved<step.length()-.08 || unit.horizontalCollision) {
            unit.playSound(SoundEvents.ANVIL_LAND,1,.55f);cooldown=60;BestSquad.breakdown(unit);
        } else if (travel>=19.99 || --left==0) recover(65);
    }
    private void antiAir(LivingEntity target,double distance) {
        Entity body=hull(target);Vec3 v=body.getDeltaMovement(),point=body.getBoundingBox().getCenter();
        airTicks=airborne(body)?Math.min(40,airTicks+1):0;
        boolean air=airTicks>=8;
        if (unit.preparing()) {
            if (air!=aerial || air && (v.length()>3 || previous.length()>.45 && previous.normalize().dot(v.normalize())<.45)) { recover(18);return; }
            previous=v;
            if (left%4==0) FurnaceBattle.beam(world(),unit.getEyePosition(),point,ParticleTypes.ELECTRIC_SPARK);
            if (--left>0) return;
            Ammo ammo=!air?Ammo.GUN:v.length()>.52?Ammo.GUIDED:Ammo.FLAK;
            Vec3 start=unit.getEyePosition();double speed=ammo==Ammo.GUIDED?1.55:2.1;
            Vec3 aim=point.add(v.scale(Math.min(12,distance/speed)));
            int ticks=Math.max(1,(int)Math.ceil(aim.distanceTo(start)/speed));
            if (ammo==Ammo.GUIDED) launch(unit,ammo,start,start.add(aim.subtract(start).normalize().scale(speed*38)),38,target);
            else {
                Vec3 side=aim.subtract(start).cross(new Vec3(0,1,0)).normalize().scale(.4);
                launch(unit,ammo,start,air?aim.add(side):aim,ticks,null);
                if (air) launch(unit,ammo,start,aim.subtract(side),ticks,null);
            }
            unit.swing(InteractionHand.MAIN_HAND);unit.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH,1,.8f);recover(air?32:64);return;
        }
        if (!air && distance>18) { move(target.position(),.9);return; }
        unit.getNavigation().stop();if (cooldown>0 || airTicks>0 && !air) return;
        previous=v;aerial=air;
        boolean support=air && !world().getEntitiesOfClass(BestLegion.class,unit.getBoundingBox().inflate(32),w->w.squad!=null
                && BestSquad.sameGroup(unit,w) && w.squad.scoutReport()!=null && w.squad.scoutReport().distanceToSqr(target.position())<9).isEmpty();
        warn(support?14:22);target.playSound(SoundEvents.NOTE_BLOCK_PLING.value(),1.4f,1.7f);
    }
    private void artillery() {
        long now=world().getGameTime();
        if (frame(10) && !unit.preparing()) {
            for(var ally:world().getEntitiesOfClass(Mob.class,unit.getBoundingBox().inflate(64),m->m!=unit && m.isAlive() && !m.isNoAi()
                    && BestSquad.participant(m) && !BestSquad.stunned(m) && BestSquad.sameGroup(m,unit) && unit.distanceToSqr(m)<=4096)) {
                Vec3 p=ally instanceof BestLegion wing && wing.squad!=null?wing.squad.scoutReport():null;
                var t=ally.getTarget();
                if (p==null && BestSquad.valid(ally,t) && !t.isInvisible() && ally.distanceToSqr(t)<=1024 && BestSquad.clear(ally,ally.getEyePosition(),t.getEyePosition())) p=t.position();
                if (p==null || unit.distanceToSqr(p)<784 || unit.distanceToSqr(p)>4096) continue;
                report=p;expiry=now+60;break;
            }
        }
        if (report==null || now>=expiry || unit.distanceToSqr(report)<784 || unit.distanceToSqr(report)>4096
                || !BestMechMissile.chunksLoaded(world(),unit.position(),report)) { if (!unit.recovering()) phase(IDLE,0);return; }
        face(report.subtract(unit.position()),8);
        if (!unit.preparing()) { if (cooldown<=20) warn(20);return; }
        if (--left>0) return;
        Ammo ammo=switch(salvo) { case 0 -> Ammo.HE;case 1 -> Ammo.CLUSTER;default -> Ammo.SMOKE; };
        salvo=(salvo+1)%3;launch(unit,ammo,unit.getEyePosition(),report.add(0,.12,0),40,null);
        unit.swing(InteractionHand.MAIN_HAND);unit.playSound(SoundEvents.GENERIC_EXPLODE.value(),2,.65f);recover(90);report=null;
    }
}
