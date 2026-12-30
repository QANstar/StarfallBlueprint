package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import static cn.starfall.blueprint.BestLegionRound.*;
import static cn.starfall.blueprint.BestSquadGoal.*;

/** One live fire-control channel; only the last phase can overlap it with a second weapon. */
final class BestDelugeGoal extends Goal {
    private final BestLegion u;
    private int cycle,delay,left,elapsed,weapon;
    private Vec3 aim;
    BestDelugeGoal(BestLegion unit) { u=unit;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.TARGET)); }
    @Override public boolean canUse() { return u.isAlive() && !u.staggered(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    void save(CompoundTag tag) { tag.putInt("DelugeCycle",cycle);tag.putInt("DelugeDelay",delay); }
    void load(CompoundTag tag) { cycle=Math.floorMod(tag.getInt("DelugeCycle"),3);delay=Math.clamp(tag.getInt("DelugeDelay"),0,120); }
    @Override public void stop() {
        u.getNavigation().stop();u.setTarget(null);u.squadPose(IDLE);u.weapon(0);aim=null;delay=Math.max(delay,14);
    }
    private boolean visible(LivingEntity e) {
        return BestSquad.valid(u,e) && BestSquad.body(e)==e && !e.isInvisible() && u.distanceToSqr(e)<=4096
                && BestSquad.clear(u,u.getEyePosition(),hull(e).getBoundingBox().getCenter());
    }
    boolean commanding(LivingEntity target) {
        return canUse() && !u.isNoAi() && !u.isRemoved() && !u.plateBroken(3) && u.delugePhase()<3 && u.getTarget()==target && visible(target);
    }
    private void orders(ServerLevel level,LivingEntity target) {
        if (!commanding(target)) return;
        for(var ally:level.getEntitiesOfClass(BestLegion.class,u.getBoundingBox().inflate(32),e->e.isAlive() && e.squad!=null
                && BestSquad.sameGroup(u,e) && u.distanceToSqr(e)<=1024)) ally.squad.command(u);
    }
    int shots(int w) { return w==1?(u.plateBroken(0)?3:7):w==2?(u.plateBroken(2)?1:3):1; }
    int reload(int w) { return w==3?(u.plateBroken(1)?90:46):32; }
    private void fire(LivingEntity target,int w) {
        Vec3 start=u.getEyePosition();Vec3 end=w==3?aim:hull(target).getBoundingBox().getCenter();
        double speed=w==3?3.2:w==2?1.55:2.3;
        int ticks=Math.max(1,(int)Math.ceil(start.distanceTo(end)/speed));
        if (w==2) launch(u,Ammo.GUIDED,start,start.add(end.subtract(start).normalize().scale(70)),46,target);
        else launch(u,w==3?Ammo.RAIL:Ammo.GUN,start,end,ticks,null);
        u.swing(InteractionHand.MAIN_HAND);u.playSound(w==3?SoundEvents.GENERIC_EXPLODE.value():w==2?SoundEvents.FIREWORK_ROCKET_LAUNCH:SoundEvents.CROSSBOW_SHOOT,1.6f,.68f);
    }
    @Override public void tick() {
        if (!canUse()) return;
        var world=(ServerLevel)u.level();int phase=u.delugePhase();
        if (delay>0 && --delay==0) u.squadPose(IDLE);
        var target=u.getTarget();
        if (!visible(target)) {
            if (target!=null || u.preparing() || u.acting()) stop();
            if ((u.tickCount+u.getId())%10!=0) return;
            u.setTarget(world.getEntitiesOfClass(LivingEntity.class,u.getBoundingBox().inflate(64),this::visible).stream()
                    .min(Comparator.comparingDouble(e->u.distanceToSqr(e))).orElse(null));
            target=u.getTarget();if (!visible(target)) return;
        }
        if ((u.tickCount+u.getId())%10==0) orders(world,target);
        u.getLookControl().setLookAt(target,18,18);
        double d=u.distanceTo(target);
        if (!u.preparing() && !u.acting()) {
            if (d>(phase==1?25:phase==2?11:5)) {
                if (u.tickCount%8==0) u.getNavigation().moveTo(target,phase==1?.82:phase==2?1.1:1.45);
            } else u.getNavigation().stop();
            if (delay>0) return;
            weapon=d<=(phase==1?4:6)?4:cycle+1;
            if (weapon!=4) cycle=(cycle+1)%3;
            u.weapon(weapon);u.squadPose(PREPARE);aim=hull(target).getBoundingBox().getCenter();
            left=switch(weapon) { case 3 -> phase==1?38:24;case 4 -> 18;default -> 16; };
            u.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE,2,.55f);
        }
        u.getNavigation().stop();
        if (u.preparing()) {
            if (left%4==0) {
                if (weapon==4) for(int i=0;i<28;i++) {
                    double a=i*Math.PI/14,r=phase==1?4:6;
                    world.sendParticles(ParticleTypes.FLAME,u.getX()+r*Math.cos(a),u.getY()+.18,u.getZ()+r*Math.sin(a),1,0,0,0,0);
                } else FurnaceBattle.beam(world,u.getEyePosition(),aim,ParticleTypes.ELECTRIC_SPARK);
            }
            if (--left>0) return;
            u.squadPose(ACTIVE);elapsed=0;
        }
        if (weapon==4) {
            u.swing(InteractionHand.MAIN_HAND);Vec3 center=u.position().add(0,.6,0);
            burst(u,center,phase==1?4:6,phase==1?12:18,false);
            for(var e:world.getEntitiesOfClass(LivingEntity.class,u.getBoundingBox().inflate(6),e->BestSquad.body(e)==e && BestSquad.valid(u,e)
                    && u.distanceToSqr(e)<=(phase==1?16:36) && BestSquad.clear(u,center,e.getEyePosition()))) e.knockback(1.3,u.getX()-e.getX(),u.getZ()-e.getZ());
        } else if (elapsed%4==0 && elapsed/4<shots(weapon)) fire(target,weapon);
        if (phase==3 && elapsed==0) fire(target,weapon==2?1:2);
        if (++elapsed>4*(shots(weapon)-1)) { delay=reload(weapon);u.squadPose(RECOVER);u.weapon(0); }
    }
}
