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
    UUID owner;
    private int clock;
    public FurnaceTurret(EntityType<? extends FurnaceTurret> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }
    @Override public boolean isPushable() { return false; }
    static Vec3 anchor(FurnaceBattle battle, int slot) {
        Vec3 center = battle.site == null ? battle.origin : Vec3.atBottomCenterOf(battle.site);
        return center.add((slot & 1) == 0 ? -12 : 12, 0, (slot & 2) == 0 ? -12 : 12);
    }
    static void deploy(ServerLevel level, FurnaceBattle battle, int slot) {
        var turret = FurnaceWarden.TURRET.get().create(level);
        if (turret == null) return;
        Vec3 point = anchor(battle, slot);
        turret.setPos(point);
        turret.owner = battle.boss.getUUID();
        turret.clock = slot * 8;
        level.addFreshEntity(turret);
        FurnaceBattle.beam(level, point.add(0,8,0), point, ParticleTypes.END_ROD);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,point.x,point.y+1,point.z,48,.65,1,.65,.12);
        turret.playSound(SoundEvents.BEACON_ACTIVATE, 2, 1.3f);
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server) || !isAlive()) return;
        if (owner == null || !(server.getEntity(owner) instanceof FurnaceWarden boss) || !boss.isAlive()) { discard(); return; }
        var player = server.getNearestPlayer(getX(), getY(), getZ(), 32, entity -> entity instanceof net.minecraft.world.entity.player.Player p && FurnaceBattle.eligible(p));
        if (player == null || !hasLineOfSight(player)) return;
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        int beat = ++clock % 64;
        Vec3 muzzle = getEyePosition();
        if (beat == 54) FurnaceBattle.beam(server,muzzle,player.getEyePosition(),ParticleTypes.ELECTRIC_SPARK);
        if (beat == 0) {
            FurnaceBattle.beam(server,muzzle,player.getEyePosition(),ParticleTypes.END_ROD);
            player.hurt(damageSources().mobAttack(this), 4);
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
