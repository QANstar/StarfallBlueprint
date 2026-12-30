package cn.starfall.blueprint;

import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Stationary arena gun. Each emplacement belongs to one specific encounter. */
public final class FurnaceTurret extends PathfinderMob {
    static final int COUNT = 7;
    UUID owner;
    private int missingOwner;
    private int clock;
    public FurnaceTurret(EntityType<? extends FurnaceTurret> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }
    @Override public boolean isPushable() { return false; }
    static Vec3 anchor(FurnaceBattle battle, int slot) {
        Vec3 center = battle.site == null ? battle.origin : Vec3.atBottomCenterOf(battle.site);
        double angle = slot * 2 * Math.PI / COUNT;
        return center.add(Math.round(Math.cos(angle)*14), 0, Math.round(Math.sin(angle)*14));
    }
    static void deploy(ServerLevel level, FurnaceBattle battle, int slot) {
        var turret = FurnaceWarden.TURRET.get().create(level);
        if (turret == null) return;
        Vec3 point = anchor(battle, slot);
        turret.setPos(point);
        turret.owner = battle.boss.getUUID();
        turret.clock = slot * 8;
        if (!level.addFreshEntity(turret)) return;
        battle.turrets.put(turret.getUUID(), turret.blockPosition());
        FurnaceBattle.beam(level, point.add(0,8,0), point, ParticleTypes.END_ROD);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,point.x,point.y+1,point.z,48,.65,1,.65,.12);
        turret.playSound(SoundEvents.BEACON_ACTIVATE, 2, 1.3f);
    }
    private int scanDelay;
    private int disrupted;
    void interrupt(boolean pulse) {
        if (!pulse && clock%56<48) return;
        clock=0;
        scanDelay=0;
        setTarget(null);
        if (pulse) disrupted=40;
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server) || !isAlive()) return;
        if (owner == null || !(server.getEntity(owner) instanceof FurnaceWarden boss) || !boss.isAlive()) {
            if (++missingOwner > 100) discard();
            return;
        }
        missingOwner = 0;
        if (disrupted>0) { disrupted--; return; }
        if (scanDelay--<=0) {
            scanDelay=9;
            setTarget(CombatTargets.nearest(server,boss,this,32,true));
        }
        var victim=getTarget();
        if (!CombatTargets.allowed(boss,victim) || distanceToSqr(victim)>32*32 || !hasLineOfSight(victim)) return;
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, victim.getEyePosition());
        int beat = ++clock % 56;
        Vec3 muzzle = getEyePosition();
        if (beat == 48) FurnaceBattle.beam(server,muzzle,victim.getEyePosition(),ParticleTypes.ELECTRIC_SPARK);
        if (beat == 0) {
            Vec3 stop=BestDefense.intercept(this,muzzle,victim.getEyePosition(),BestDefense.LIGHT,12);
            FurnaceBattle.beam(server,muzzle,stop==null?victim.getEyePosition():stop,ParticleTypes.END_ROD);
            if (stop==null) victim.hurt(damageSources().mobAttack(this), 12);
            playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 1, 1.6f);
        }
    }
    @Override public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.EXPLOSION,getX(),getY()+.7,getZ(),4,.45,.4,.45,0);
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK,getX(),getY()+.7,getZ(),46,.45,.45,.45,.32);
            playSound(SoundEvents.GENERIC_EXPLODE.value(),2,1.35f);
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("Warden",owner);
        tag.putInt("Clock",clock);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Warden")) owner = tag.getUUID("Warden");
        clock = tag.getInt("Clock");
    }
}
