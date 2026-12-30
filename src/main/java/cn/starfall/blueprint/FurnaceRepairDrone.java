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
    private boolean field;
    boolean fieldRepair() { return field; }
    private BestLegion patient;
    private int continuous;
    void interruptRepair() { disrupted=60;continuous=0; }
    private boolean eligible(BestLegion e) {
        return e!=null && e.isAlive() && !e.isRemoved() && level()==e.level() && e.getHealth()<e.getMaxHealth() && e.delugePhase()!=3
                && BestSquad.sameGroup(this,e) && distanceToSqr(e)<=24*24 && BestSquad.clear(this,getEyePosition(),e.getBoundingBox().getCenter());
    }
    private double priority(BestLegion e) {
        return switch(e.kind()) {
            case BASTION,BORER,SIEGE_CARRIER,DELUGE -> 0;
            default -> 2;
        } + e.getHealth()/e.getMaxHealth()+distanceToSqr(e)/4096;
    }
    private void fieldTick(ServerLevel world) {
        if (world.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL) { discard();return; }
        setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        if (disrupted>0) { disrupted--;return; }
        if (!eligible(patient)) { patient=null;continuous=0; }
        if ((tickCount+getId())%10==0) {
            var next=world.getEntitiesOfClass(BestLegion.class,getBoundingBox().inflate(24),this::eligible).stream()
                    .min(java.util.Comparator.comparingDouble(this::priority)).orElse(null);
            if (next!=patient) { patient=next;continuous=0; }
        }
        if (patient==null) return;
        var point=patient.getBoundingBox().getCenter();
        if (distanceToSqr(patient)>36) {
            move(MoverType.SELF,point.add(0,1.7,0).subtract(position()).normalize().scale(.28));
            continuous=0;return;
        }
        if (++continuous<20) return;
        continuous=0;
        // Rolling per-patient slots prevent staggered pulses or replacement drones bypassing the cap.
        var data=patient.getPersistentData();long now=world.getGameTime();
        for(int i=0;i<2;i++) {
            String key="FieldRepairNext"+i;
            if (data.getLong(key)>now) continue;
            data.putLong(key,now+20);patient.heal(Math.min(12*patient.hullScale(),patient.getMaxHealth()*.015f));
            FurnaceBattle.beam(world,position(),point,ParticleTypes.HAPPY_VILLAGER);return;
        }
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        if (field) { fieldTick(level);return; }
        if (--life<=0 || owner==null) { discard(); return; }
        if (!(level.getEntity(owner) instanceof FurnaceWarden boss)) return;
        if (!boss.isAlive() || boss.battle.phase!=2) { discard(); return; }
        orbit(boss);
        if (disrupted>0) { disrupted--; return; }
        if (life%30==0) {
            boss.heal(2); FurnaceBattle.beam(level,position(),boss.position().add(0,5,0),ParticleTypes.HAPPY_VILLAGER);
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (field) { tag.putBoolean("FieldRepair",true);tag.putInt("RepairPause",disrupted);return; }
        if(owner!=null)tag.putUUID("Warden",owner);tag.putInt("Slot",slot);tag.putInt("Life",life);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        owner=tag.hasUUID("Warden")?tag.getUUID("Warden"):null;slot=tag.getInt("Slot");life=tag.getInt("Life");
        field=owner==null && tag.getBoolean("FieldRepair");
        if (field) {
            fieldMode();if (tag.contains("Health")) setHealth(tag.getFloat("Health"));
            disrupted=Math.clamp(tag.getInt("RepairPause"),0,60);
        }
    }
    void fieldMode() {
        field=true;getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(36);
        getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(4);
        setHealth(36);setNoGravity(true);setNoAi(true);setPersistenceRequired();
    }
}
