package cn.starfall.blueprint;

import java.util.Comparator;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Server-authoritative maintenance and Changchuan support pulses. */
public final class BestMechSupport {
    public static final String REPAIR = "best_mech_repair_module";
    public static final String FRIENDLY_REPAIR = "best_mech_friendly_repair_module";
    public static final String REPAIR_BEAM = "best_mech_repair_beam";
    private static final String LAST_PILOT = "BestSupportPilot";
    public static final String MAINTENANCE_DRONE = "best_mech_maintenance_drone";
    public static final String HEALING_DRONE = "best_mech_healing_drone";
    public static final String MEDICAL_SUPPLY = "best_mech_medical_supply";
    public static final String CHANGCHUAN_ENABLED = "BestChangchuanSupportEnabled";
    public static final int CHANGCHUAN_COST = 3000;
    public static final int CHANGCHUAN_INTERVAL = 40;
    public static final int CHANGCHUAN_DURATION = 100;
    public static final double CHANGCHUAN_RADIUS = 10;
    private BestMechSupport() {}

    public static boolean isChangchuanEnabled(BestMechEntity mech) {
        CompoundTag data = mech.getPersistentData();
        return !data.contains(CHANGCHUAN_ENABLED) || data.getBoolean(CHANGCHUAN_ENABLED);
    }
    public static void setChangchuanEnabled(BestMechEntity mech, boolean enabled) {
        if (!mech.level().isClientSide) mech.getPersistentData().putBoolean(CHANGCHUAN_ENABLED, enabled);
    }
    /** Include this field in stateTag so packing/redeployment retains the switch. */
    public static void writeChangchuanState(BestMechEntity mech, CompoundTag state) {
        state.putBoolean(CHANGCHUAN_ENABLED, isChangchuanEnabled(mech));
    }
    /** Restore from loadState; missing legacy fields default to enabled. */
    public static void readChangchuanState(BestMechEntity mech, CompoundTag state) {
        setChangchuanEnabled(mech, !state.contains(CHANGCHUAN_ENABLED) || state.getBoolean(CHANGCHUAN_ENABLED));
    }

    public static boolean isModule(String key) {
        return REPAIR.equals(key) || FRIENDLY_REPAIR.equals(key) || MAINTENANCE_DRONE.equals(key) || HEALING_DRONE.equals(key);
    }
    /** No neutral mobs, unoccupied mechs or ownerless pets qualify as allies. */
    public static boolean isFriendly(BestMechEntity source, LivingEntity target) {
        if (!(source.getControllingPassenger() instanceof Player pilot) || !source.qualifiedFor(pilot)) return false;
        if (target == source || target == pilot) return true;
        if (target instanceof BestMechEntity other) {
            if (other.getControllingPassenger() instanceof Player driver) return allied(pilot, driver);
            return other.getPassengers().isEmpty();
        }
        if (target instanceof Player player) return allied(pilot, player);
        if (target instanceof TamableAnimal pet)
            return pet.isTame() && pet.getOwnerUUID() != null && (pilot.getUUID().equals(pet.getOwnerUUID())
                    || pet.getOwner() instanceof Player owner && allied(pilot, owner));
        if (target instanceof AbstractHorse horse)
            return horse.isTamed() && pilot.getUUID().equals(horse.getOwnerUUID());
        return false;
    }
    private static boolean allied(Player a, Player b) {
        return b.isAlive() && !b.isSpectator() && (a == b || a.getTeam() != null && a.getTeam() == b.getTeam());
    }
    /** Call once from the server entity tick. Universal chassis has a modest built-in repair/healing pulse. */
    public static void tick(BestMechEntity mech) {
        if (!(mech.level() instanceof ServerLevel level)) return;
        if (mech.getControllingPassenger() instanceof Player driver && mech.qualifiedFor(driver))
            mech.getPersistentData().putUUID(LAST_PILOT, driver.getUUID());
        if (!mech.engineeringCapable() || !mech.ready(2000)
                || !(mech.getControllingPassenger() instanceof Player pilot) || !mech.qualifiedFor(pilot)) return;
        String module = mech.moduleKey();
        boolean builtin = BestMechProgression.UNIVERSAL.equals(mech.platformType());
        boolean finalSupport = builtin && mech.hasUpgrade(BestMechProgression.CHANGCHUAN);
        if (finalSupport) {
            if (isChangchuanEnabled(mech) && mech.tickCount % CHANGCHUAN_INTERVAL == 0)
                changchuanPulse(level, mech, pilot);
            return;
        }
        int maintCount = mech.droneCountOf(BestMechDrones.Kind.MAINTENANCE);
        int healCount = mech.droneCountOf(BestMechDrones.Kind.HEALING);
        boolean hasRepair = mech.hasRepairModule();
        boolean hasFriendly = mech.hasFriendlyRepairModule();
        // Run medical drone pulse independently when healing drones are installed
        if (healCount > 0 && mech.tickCount % Math.ceilDiv(40, healCount) == 0) {
            runSupportPulse(level, mech, 10, true, false, false, true);
        }
        // Run maintenance / repair pulse independently
        int repairCount = Math.max(1, maintCount);
        if ((builtin || hasRepair || hasFriendly || maintCount > 0) && mech.tickCount % Math.ceilDiv(40, repairCount) == 0) {
            double radius = maintCount > 0 ? 10 : builtin ? 5 : 4;
            boolean allowSelf = builtin || hasRepair;
            boolean allowAllyMech = maintCount > 0 || hasFriendly;
            runSupportPulse(level, mech, radius, false, allowSelf, allowAllyMech, maintCount > 0);
        }
    }
    private static void runSupportPulse(ServerLevel level, BestMechEntity mech, double radius,
                                        boolean medical, boolean allowSelf, boolean allowAllyMech, boolean isDrone) {
        var targets = level.getEntitiesOfClass(LivingEntity.class, mech.getBoundingBox().inflate(radius),
                target -> target.isAlive() && target.getHealth() < target.getMaxHealth()
                        && mech.distanceToSqr(target) <= radius * radius && isFriendly(mech, target)
                        && (medical ? !(target instanceof BestMechEntity)
                            : target == mech ? allowSelf : (target instanceof BestMechEntity && allowAllyMech))
                        && mech.hasLineOfSight(target));
        if (!medical && allowSelf && mech.getHealth() < mech.getMaxHealth() && !targets.contains(mech)) targets.add(mech);
        targets.sort(Comparator.comparingDouble((LivingEntity t) -> t.getHealth() / t.getMaxHealth())
                .thenComparingDouble(mech::distanceToSqr).thenComparing(t -> t.getUUID().toString()));
        for (LivingEntity target : targets) {
            String supply = target instanceof BestMechEntity ? "steel" : MEDICAL_SUPPLY;
            int slot = findSupply(mech, supply);
            if (slot < 0) continue;
            int cost = target instanceof BestMechEntity ? 4000 : 3000;
            if (!mech.consumeSupportEnergy(cost)) return;
            ItemStack stack = mech.cargo().getItem(slot);
            stack.shrink(1); mech.cargo().setChanged();
            target.heal(isDrone ? 4 : 2);
            if (target instanceof BestMechEntity repairedMech) {
                repairedMech.repairFromBeam(0, isDrone ? 80 : 40, isDrone ? 80 : 40, 0);
            }
            if (isDrone) {
                boolean ownTarget = target == mech || target == mech.getControllingPassenger();
                net.minecraft.world.phys.Vec3 hoverPos;
                if (ownTarget) {
                    float yawRad = mech.yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD;
                    double sideSign = medical ? -1.0 : 1.0;
                    hoverPos = mech.position().add(
                            Math.sin(yawRad) * 1.55 - Math.cos(yawRad) * (1.75 * sideSign),
                            Math.max(1.2, mech.getBbHeight() * 0.55),
                            -Math.cos(yawRad) * 1.55 - Math.sin(yawRad) * (1.75 * sideSign));
                } else {
                    hoverPos = target.position().add(0, target.getBbHeight() + 0.65, 0);
                }
                BestMechDrones.dispatch(mech, medical ? BestMechDrones.Kind.HEALING : BestMechDrones.Kind.MAINTENANCE, hoverPos, 30);
            }
            if (target == mech || target == mech.getControllingPassenger()) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mech.getX(), mech.getY() + 0.65,
                        mech.getZ(), 2, .65, .25, .65, 0);
            } else {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1,
                        target.getZ(), 4, .4, .4, .4, 0);
            }
            return;
        }
    }

    private static boolean eligible(BestMechEntity source, Player pilot, LivingEntity target) {
        return target != source && target != pilot && target.isAlive() && !target.isSpectator()
                && (target.getHealth() < target.getMaxHealth() || target instanceof BestMechEntity m
                    && (m.wear() > 0 || m.heat() > 0 || m.energy() < m.capacity()))
                && isFriendly(source, target) && target.level().mayInteract(pilot, target.blockPosition());
    }
    /** Active Engineering Mech repair welder: left-hold repairs aimed allied mech, right-hold self-repairs. */
    static boolean sustainRepairBeam(BestMechEntity mech, Player pilot, boolean selfMode) {
        if (!(mech.level() instanceof ServerLevel level) || !mech.engineeringCapable() || !mech.isAlive()
                || mech.getControllingPassenger() != pilot || !mech.qualifiedFor(pilot) || !level.mayInteract(pilot, mech.blockPosition())) return false;
        boolean creative = pilot.isCreative();
        int pulseCost = creative ? 0 : 1500;
        if (!creative && !mech.ready(pulseCost)) return false;

        boolean boosted = mech.hasRepairModule() || mech.hasFriendlyRepairModule();
        if (selfMode) {
            if (mech.getHealth() >= mech.getMaxHealth() && mech.wear() == 0 && mech.heat() == 0) return false;
            mech.trackRepair(mech.getId());
            mech.setRepairBeam(true, mech.position().add(0, mech.getBbHeight() * 0.55, 0));
            if (mech.tickCount % 5 == 0) {
                if (!creative) mech.spendSystems(pulseCost, 0, 0);
                mech.repairFromBeam(boosted ? 5f : 3f, boosted ? 55 : 35, boosted ? 75 : 50, 0);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mech.getX(), mech.getY() + 0.65, mech.getZ(), 2, .7, .25, .7, 0);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, mech.getX(), mech.getY() + 0.75, mech.getZ(), 4, .65, .25, .65, .05);
                level.playSound(null, mech.blockPosition(), net.minecraft.sounds.SoundEvents.GRINDSTONE_USE,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.35f, 1.45f);
            }
            return true;
        }

        net.minecraft.world.phys.Vec3 eye = pilot.getEyePosition();
        double reach = 14.0;
        net.minecraft.world.phys.Vec3 end = eye.add(pilot.getLookAngle().scale(reach));
        var block = level.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, pilot));
        if (block.getType() != net.minecraft.world.phys.HitResult.Type.MISS) end = block.getLocation();

        LivingEntity bestTarget = null;
        double nearest = eye.distanceToSqr(end);
        net.minecraft.world.phys.Vec3 hitPos = end;
        for (var e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(eye, end).inflate(1.2),
                c -> eligible(mech, pilot, c))) {
            var clip = e.getBoundingBox().clip(eye, end);
            if (clip.isPresent() && eye.distanceToSqr(clip.get()) < nearest) {
                nearest = eye.distanceToSqr(clip.get());
                bestTarget = e;
                hitPos = clip.get();
            }
        }
        // Fallback: prefer nearest friendly damaged mech in front cone within 14 blocks.
        if (bestTarget == null) {
            net.minecraft.world.phys.Vec3 look = pilot.getLookAngle().normalize();
            double bestScore = Double.MAX_VALUE;
            for (var other : level.getEntitiesOfClass(BestMechEntity.class, mech.getBoundingBox().inflate(reach),
                    m -> eligible(mech, pilot, m))) {
                net.minecraft.world.phys.Vec3 center = other.getBoundingBox().getCenter();
                net.minecraft.world.phys.Vec3 to = center.subtract(eye);
                double d2 = to.lengthSqr();
                double dot = to.normalize().dot(look);
                boolean locked = other.getId() == mech.repairTarget();
                if (d2 > reach * reach || dot < (locked ? .91 : .96)) continue;
                if (level.clip(new net.minecraft.world.level.ClipContext(eye, center,
                        net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, pilot))
                        .getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                double score = 1 - dot + d2 * .00005 - (locked ? .025 : 0);
                if (score < bestScore) {
                    bestScore = score;
                    bestTarget = other;
                    hitPos = center;
                }
            }
        }
        if (bestTarget == null) return false;

        mech.trackRepair(bestTarget.getId());
        mech.setRepairBeam(true, hitPos);
        if (mech.tickCount % 4 == 0) {
            boolean applied = false;
            if (bestTarget instanceof BestMechEntity allyMech) {
                boolean hasSteel = allyMech.getHealth() < allyMech.getMaxHealth() && findSupply(mech, "steel") >= 0;
                int energyShare = (!creative && mech.energy() > mech.capacity() / 5 && allyMech.energy() < allyMech.capacity())
                        ? Math.min(20_000, allyMech.capacity() - allyMech.energy()) : (creative && allyMech.energy() < allyMech.capacity() ? 20_000 : 0);
                if (!creative) energyShare = Math.min(energyShare, mech.energy() - pulseCost);
                boolean cooling = allyMech.heat() > 0;
                float hpGain = (boosted ? 6f : 4f) * (hasSteel ? 1.5f : 1f);
                applied = allyMech.repairFromBeam(hpGain, boosted ? 65 : 45, boosted ? 80 : 60, energyShare);
                if (applied && !creative) {
                    mech.spendSystems(pulseCost + energyShare, 2, 0);
                    if (cooling) level.sendParticles(ParticleTypes.CLOUD, hitPos.x, hitPos.y, hitPos.z, 3, .22, .24, .22, .035);
                    if (hasSteel) level.sendParticles(ParticleTypes.FLAME, hitPos.x, hitPos.y, hitPos.z, 3, .12, .12, .12, .025);
                    if (hasSteel && ++mech.steelPulses >= 6) {
                        mech.steelPulses = 0;
                        int sSlot = findSupply(mech, "steel");
                        if (sSlot >= 0) { mech.cargo().getItem(sSlot).shrink(1); mech.cargo().setChanged(); }
                    }
                }
            } else if (bestTarget.getHealth() < bestTarget.getMaxHealth()) {
                bestTarget.heal(boosted ? 3f : 2f);
                applied = true;
                if (!creative) mech.spendSystems(pulseCost, 2, 0);
            }
            if (applied) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, hitPos.x, hitPos.y, hitPos.z, 4, .45, .45, .45, 0);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, hitPos.x, hitPos.y, hitPos.z, 8, .35, .35, .35, .09);
                level.playSound(null, bestTarget.blockPosition(), net.minecraft.sounds.SoundEvents.GRINDSTONE_USE,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.35f, 1.55f);
            }
        }
        return true;
    }
    private static void changchuanPulse(ServerLevel level, BestMechEntity mech, Player pilot) {
        var targets = level.getEntitiesOfClass(LivingEntity.class, mech.getBoundingBox().inflate(CHANGCHUAN_RADIUS),
                target -> target.isAlive() && mech.distanceToSqr(target) <= CHANGCHUAN_RADIUS * CHANGCHUAN_RADIUS
                        && isFriendly(mech, target) && mech.hasLineOfSight(target));
        // Passengers and the source may not be returned by a spatial query in all situations.
        if (mech.isAlive() && !targets.contains(mech)) targets.add(mech);
        if (pilot.isAlive() && !pilot.isSpectator() && mech.distanceToSqr(pilot) <= CHANGCHUAN_RADIUS * CHANGCHUAN_RADIUS
                && mech.hasLineOfSight(pilot) && !targets.contains(pilot)) targets.add(pilot);
        if (targets.isEmpty() || !mech.ready(CHANGCHUAN_COST)) return;
        mech.spendSystems(CHANGCHUAN_COST, 0, 0);
        for (LivingEntity target : targets) {
            target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, CHANGCHUAN_DURATION, 0));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, CHANGCHUAN_DURATION, 0));
            target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, CHANGCHUAN_DURATION, 0));
            target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, CHANGCHUAN_DURATION, 0));
            target.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, CHANGCHUAN_DURATION, 0));
            if (target != mech && target != pilot) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 0.85,
                        target.getZ(), 3, .4, .35, .4, 0);
            } else if (target == mech) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mech.getX(), mech.getY() + 0.55,
                        mech.getZ(), 2, .75, .2, .75, 0);
            }
        }
    }
    private static int findSupply(BestMechEntity mech, String key) {
        for (int slot = 0; slot < mech.cargoSlots(); slot++)
            if (mech.cargo().getItem(slot).is(CatalogueContent.item(key))) return slot;
        return -1;
    }
}
