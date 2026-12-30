package cn.starfall.blueprint;

import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;

/** Destructible low-orbit repair unit. Each deployment has a finite service life. */
public final class FurnaceRepairDrone extends PathfinderMob {
    UUID owner;
    private int slot, life = 200;
    public FurnaceRepairDrone(EntityType<? extends FurnaceRepairDrone> type, Level level) {
        super(type,level); setNoGravity(true); setNoAi(true); setPersistenceRequired();
    }
    static void deploy(ServerLevel level, FurnaceWarden boss, int slot) {
        var drone = FurnaceWarden.DRONE.get().create(level);
        if (drone == null) return;
        drone.owner=boss.getUUID(); drone.slot=slot;
        drone.orbit(boss); level.addFreshEntity(drone);
    }
    private void orbit(FurnaceWarden boss) {
        double angle = boss.tickCount*.045 + slot*Math.PI;
        setPos(boss.getX()+3.5*Math.cos(angle),boss.getY()+2.2+.35*Math.sin(angle*2),boss.getZ()+3.5*Math.sin(angle));
    }
    private int disrupted;
    void interruptRepair() { disrupted=60; }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        if (--life<=0 || owner==null) { discard(); return; }
        if (!(level.getEntity(owner) instanceof FurnaceWarden boss)) return;
        if (!boss.isAlive() || boss.battle.phase!=2) { discard(); return; }
        orbit(boss);
        if (disrupted>0) { disrupted--; return; }
        if (life%30==0) {
            boss.heal(2); FurnaceBattle.beam(level,position(),boss.position().add(0,5,0),ParticleTypes.HAPPY_VILLAGER);
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); if(owner!=null)tag.putUUID("Warden",owner); tag.putInt("Slot",slot); tag.putInt("Life",life); }
    @Override public void readAdditionalSaveData(CompoundTag tag) { super.readAdditionalSaveData(tag); if(tag.hasUUID("Warden"))owner=tag.getUUID("Warden"); slot=tag.getInt("Slot"); life=tag.getInt("Life"); }
}
