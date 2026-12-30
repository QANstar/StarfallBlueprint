package cn.starfall.blueprint;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.*;

/** One controller per unit. Only a live scout owns intelligence; followers never cache its target. */
final class BestSquadGoal extends Goal {
    enum Role { SAW, RIVET, SCOUT, SAPPER, HAMMER }
    static final int IDLE=0, PREPARE=1, ACTIVE=2, RECOVER=3, SEARCH=4;
    private final Mob mob;
    private final Role role;
    private int state,remaining,cooldown,side;
    private Vec3 lock,report;
    private long expires;
    private BestLegion relay;
    private BestLegion leader;
    void command(BestLegion unit) { leader=unit; }
    boolean coordinated(LivingEntity target) {
        return leader!=null && leader.level()==mob.level() && mob.distanceToSqr(leader)<=1024 && BestSquad.sameGroup(mob,leader)
                && leader.commander!=null && leader.commander.commanding(target) && visible(target);
    }
    private boolean investigating,blockedLane;

    BestSquadGoal(Mob mob,Role role) {
        this.mob=mob;
        this.role=role;
        side=(mob.getId()&1)==0?1:-1;
        cooldown=8+Math.floorMod(mob.getId(),12);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.TARGET));
    }
    @Override public boolean canUse() { return mob.isAlive(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void stop() {
        mob.getNavigation().stop(); mob.setTarget(null);
        relay=null; report=null; lock=null; investigating=false;blockedLane=false;
        leader=null;
        if (state==PREPARE || state==ACTIVE) cooldown=Math.max(20,cooldown);
        phase(IDLE,0);
    }
    private void phase(int next,int duration) {
        state=next; remaining=duration;
        if (mob instanceof BestLegion unit) unit.squadPose(next);
    }
    private boolean frame(int period) { return Math.floorMod(mob.tickCount+mob.getId(),period)==0; }
    private boolean ready() { return mob.isAlive() && !mob.isRemoved() && !mob.isNoAi() && !BestSquad.stunned(mob); }
    private boolean linked(BestLegion wing) {
        return wing!=null && wing.level()==mob.level() && wing.squad!=null && wing.squad.role==Role.SCOUT
                && wing.squad.ready() && mob.distanceToSqr(wing)<=32*32 && BestSquad.sameGroup(mob,wing)
                && wing.squad.report!=null && wing.squad.expires>mob.level().getGameTime();
    }
    Vec3 scoutReport() {
        return role==Role.SCOUT && ready() && expires>mob.level().getGameTime()?report:null;
    }
    void signal(Vec3 point,int ticks) {
        if (role!=Role.SCOUT || !ready() || !mob.level().hasChunkAt(BlockPos.containing(point))) return;
        boolean fresh=report==null || expires<=mob.level().getGameTime();
        report=point; expires=mob.level().getGameTime()+ticks;
        if (fresh) mob.playSound(SoundEvents.NOTE_BLOCK_PLING.value(),.8f,1.6f);
    }
    private Vec3 intel() {
        if (role==Role.SCOUT) return expires>mob.level().getGameTime()?report:null;
        if (!linked(relay)) relay=null;
        if (relay==null && frame(10)) {
            for (var wing:mob.level().getEntitiesOfClass(BestLegion.class,mob.getBoundingBox().inflate(32),this::linked))
                if (relay==null || wing.squad.expires>relay.squad.expires) relay=wing;
        }
        return relay==null?null:relay.squad.report;
    }
    private boolean visible(LivingEntity target) {
        if (!BestSquad.valid(mob,target) || target.isInvisible() || mob.distanceToSqr(target)>32*32) return false;
        return BestSquad.clear(mob,mob.getEyePosition(),target.getEyePosition());
    }
    private LivingEntity acquire() {
        LivingEntity best=null; double score=Double.MAX_VALUE;
        Vec3 mark=role==Role.SCOUT?null:intel();
        for (var entity:mob.level().getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(32))) {
            if (role==Role.SCOUT && entity instanceof Player p && !p.isSpectator() && !p.isCreative() && p.isInvisible()
                    && !mob.isAlliedTo(p) && p.getDeltaMovement().lengthSqr()>.65 && mob.distanceToSqr(p)<144
                    && BestSquad.clear(mob,mob.getEyePosition(),p.getEyePosition())) signal(p.position(),24);
            LivingEntity candidate=BestSquad.body(entity);
            double distance=mob.distanceToSqr(candidate);
            if (coordinated(candidate)) distance*=.35;
            if (mark!=null && candidate.distanceToSqr(mark)<9) distance*=.55;
            if (candidate==mob.getLastHurtByMob()) distance*=.65;
            if (distance<score && visible(candidate)) { best=candidate; score=distance; }
        }
        return best;
    }
    private void move(Vec3 pos,double speed) {
        if (mob.distanceToSqr(pos)>64*64 || !mob.level().getWorldBorder().isWithinBounds(BlockPos.containing(pos))
                || !BestMechMissile.chunksLoaded(mob.level(),mob.position(),pos)) {
            mob.getNavigation().stop(); return;
        }
        mob.getNavigation().moveTo(pos.x,pos.y,pos.z,speed);
    }
    private void investigate() {
        Vec3 last=intel();
        if (last==null) {
            if (investigating) mob.getNavigation().stop();
            investigating=false; phase(IDLE,0);
            if (frame(80) && mob.getNavigation().isDone()) {
                Vec3 anchor=BestSquad.anchor(mob);
                if (anchor!=null) { if (mob.distanceToSqr(anchor)>1) move(anchor,.85); }
                else move(mob.position().add(mob.getRandom().nextInt(9)-4,0,mob.getRandom().nextInt(9)-4),.65);
            }
            return;
        }
        phase(SEARCH,0);
        if (!investigating || frame(10)) {
            double offset=role==Role.RIVET?5:role==Role.SAW?2:1;
            Vec3 point=last.add(side*offset,role==Role.SCOUT?4:0,role==Role.RIVET?4:0);
            move(point,1); mob.getLookControl().setLookAt(last.x,last.y+1,last.z);
        }
        investigating=true;
    }
    @Override public void tick() {
        if (!ready()) { stop(); return; }
        if (leader!=null && (leader.isRemoved() || !leader.isAlive() || leader.level()!=mob.level() || mob.distanceToSqr(leader)>1024)) leader=null;
        if (cooldown>0) cooldown--;
        if (state!=PREPARE && state!=ACTIVE && state!=RECOVER && BestAssault.advance(mob)) return;
        LivingEntity target=mob.getTarget();
        if (target!=null && !visible(target)) {
            mob.setTarget(null); target=null; mob.getNavigation().stop();
            if (state==PREPARE || state==ACTIVE) cooldown=Math.max(cooldown,role==Role.RIVET?44:18);
            lock=null;phase(IDLE,0);
        }
        if (target==null && frame(role==Role.SCOUT?5:10)) {
            target=acquire();
            if (target!=null) {
                mob.setTarget(target); target=mob.getTarget(); mob.getNavigation().stop();
                if (!visible(target)) { mob.setTarget(null);target=null; }
            }
        }
        if (target==null) { investigate();return; }
        investigating=false;
        if (state==SEARCH) phase(IDLE,0);
        mob.getLookControl().setLookAt(target,35,35);
        Vec3 toward=target.position().subtract(mob.position()).multiply(1,0,1).normalize();
        Vec3 lateral=new Vec3(-toward.z,0,toward.x).scale(side);
        if (coordinated(target)) {
            lateral=lateral.scale(1.4+(mob.getId()%3)*.45);
            if (cooldown>0 && frame(4)) cooldown--;
        }
        double range=mob.distanceTo(target);
        switch(role) {
            case SCOUT -> {
                if (frame(5)) signal(target.position(),50);
                if (frame(10)) move(target.position().subtract(toward.scale(8)).add(lateral.scale(4)).add(0,5,0),1.05);
                phase(ACTIVE,0);
                if (frame(20)) {
                    Vec3 mark=target.position();
                    ((ServerLevel)mob.level()).sendParticles(ParticleTypes.ELECTRIC_SPARK,mark.x,mark.y+.2,mark.z,8,.5,.05,.5,.02);
                }
            }
            case RIVET -> rivet(target,range,toward,lateral);
            case SAW -> saw(target,range,toward,lateral);
            case SAPPER,HAMMER -> {
                if (mob instanceof VaultGuard hammer && hammer.braced()) { mob.getNavigation().stop();return; }
                double reach=role==Role.HAMMER?3.2:1.25+target.getBbWidth()*.5;
                if (range>reach) {
                    if (frame(6)) move(target.position().add(lateral.scale(range>5?1.6:0)),1.12);
                } else {
                    mob.getNavigation().stop();
                    if (role==Role.SAPPER && cooldown==0) { strike(target);cooldown=24; }
                }
            }
        }
    }
    private void strike(LivingEntity target) {
        if (!visible(target)) return;
        mob.swing(InteractionHand.MAIN_HAND);mob.doHurtTarget(target);
    }
    private void saw(LivingEntity target,double range,Vec3 dir,Vec3 lateral) {
        if (state==RECOVER) {
            if (--remaining<=0) phase(IDLE,0);
            return;
        }
        if (state==ACTIVE) {
            if (target.getBoundingBox().inflate(.65).intersects(mob.getBoundingBox())) { strike(target);remaining=1; }
            if (--remaining<=0 || mob.horizontalCollision) {
                side=-side;phase(RECOVER,14);cooldown=26;
                move(mob.position().subtract(dir.scale(3)).add(lateral.scale(2)),1.2);
            }
            return;
        }
        if (state==PREPARE) {
            if (--remaining==0) {
                Vec3 leap=lock.subtract(mob.position()).multiply(1,0,1);
                mob.setDeltaMovement(leap.normalize().scale(Math.min(.86,leap.length()*.27)).add(0,.26,0));
                mob.hasImpulse=true; phase(ACTIVE,8);
            }
            return;
        }
        // Offset approaches within a pack so that blocking the first leap leaves a counter window.
        if (range<=4.3 && mob.onGround() && cooldown==0 && Math.floorMod(mob.tickCount+mob.getId()*5,16)<4) {
            mob.getNavigation().stop();lock=target.position();phase(PREPARE,10);
            mob.playSound(SoundEvents.GRINDSTONE_USE,.9f,1.45f);
        } else if (frame(6)) move(target.position().add(lateral.scale(range>5?2.5:.5)),1.25);
    }
    private void rivet(LivingEntity target,double range,Vec3 dir,Vec3 lateral) {
        if (range>28) {
            if (state==ACTIVE || state==PREPARE) { cooldown=44;phase(RECOVER,44); }
            if (frame(8)) move(target.position().subtract(dir.scale(18)).add(lateral.scale(3)),1);
            return;
        }
        if (cooldown>0) {
            if (frame(10) && range<10) move(mob.position().subtract(dir.scale(4)).add(lateral.scale(2)),1);
            return;
        }
        mob.getNavigation().stop();
        if (state!=PREPARE && state!=ACTIVE) {
            blockedLane=false;phase(PREPARE,14);mob.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,1,.75f);return;
        }
        if (state==PREPARE) {
            if (--remaining>0) return;
            phase(ACTIVE,13);
        }
        if ((remaining-1)%3==0 && !fire(target)) blockedLane=true;
        if (--remaining==0) {
            if (blockedLane) move(mob.position().add(lateral.scale(4)),1);
            cooldown=44;phase(RECOVER,44);side=-side;mob.playSound(SoundEvents.IRON_TRAPDOOR_OPEN,.8f,.8f);
        }
    }
    private boolean fire(LivingEntity target) {
        Vec3 start=mob.getEyePosition(),end=target.getBoundingBox().getCenter();
        if (start.distanceToSqr(end)<1e-6 || !BestSquad.clear(mob,start,end)) return false;
        for (var body:mob.level().getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(.4))) {
            if (body!=mob && body!=target && body.getRootVehicle()!=target.getRootVehicle()
                    && body.getBoundingBox().inflate(.32).clip(start,end).isPresent()) return false;
        }
        var arrow=new Arrow(mob.level(),mob,new ItemStack(Items.ARROW),null);
        arrow.setPos(start);arrow.setNoGravity(true);arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
        arrow.getPersistentData().putBoolean(BestSquad.RIVET,true);
        BestAssault.projectile(mob,arrow);
        Vec3 v=end.subtract(start).normalize().scale(2.5);
        arrow.setDeltaMovement(v);arrow.setBaseDamage(2);
        if (mob.level().addFreshEntity(arrow)) {
            mob.swing(InteractionHand.MAIN_HAND);mob.playSound(SoundEvents.CROSSBOW_SHOOT,.85f,1.35f);
            return true;
        }
        return false;
    }
}
