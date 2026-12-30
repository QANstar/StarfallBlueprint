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
    public static final String REPAIR_BEAM = "best_mech_repair_beam";
    private static final String LAST_PILOT = "BestSupportPilot";
    public static final String MAINTENANCE_DRONE = "best_mech_maintenance_drone";
    public static final String HEALING_DRONE = "best_mech_healing_drone";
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
        return MAINTENANCE_DRONE.equals(key) || HEALING_DRONE.equals(key);
    }
    /** Pilot qualification is authoritative on the server, not mirrored to the HUD. */
    public static boolean isFriendly(BestMechEntity source, LivingEntity target) {
        if (!(source.getControllingPassenger() instanceof Player pilot) || !source.qualifiedFor(pilot)) return false;
        return friendlyToPilot(source,pilot,target);
    }
    private static boolean friendlyToPilot(BestMechEntity source, Player pilot, LivingEntity target) {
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
        boolean builtin = BestMechProgression.UNIVERSAL.equals(mech.platformType());
        boolean finalSupport = builtin && mech.hasUpgrade(BestMechProgression.CHANGCHUAN);
        if (finalSupport) {
            if (isChangchuanEnabled(mech) && mech.tickCount % CHANGCHUAN_INTERVAL == 0)
                changchuanPulse(level, mech, pilot);
        }
        int maintCount = BestMechDrones.count(mech, BestMechDrones.Kind.MAINTENANCE);
        int healCount = BestMechDrones.count(mech, BestMechDrones.Kind.HEALING);
        // Run medical drone pulse independently when healing drones are installed
        if (healCount > 0 && mech.tickCount % Math.ceilDiv(40, healCount) == 0) {
            runSupportPulse(level, mech, 10, true, false, false, true);
        }
        // Run maintenance / repair pulse independently (maintenance drones repair both self and allies)
        int repairCount = Math.max(1, maintCount);
        int interval=Math.ceilDiv(40,repairCount)*(mech.repairBeaming()?2:1);
        if ((builtin || maintCount > 0) && mech.tickCount % interval == 0) {
            double radius = maintCount > 0 ? 10 : 5;
            boolean allowSelf = builtin || maintCount > 0;
            boolean allowAllyMech = maintCount > 0;
            runSupportPulse(level, mech, radius, false, allowSelf, allowAllyMech, maintCount > 0);
        }
    }
    private static void runSupportPulse(ServerLevel level, BestMechEntity mech, double radius,
                                        boolean medical, boolean allowSelf, boolean allowAllyMech, boolean isDrone) {
        var targets = level.getEntitiesOfClass(LivingEntity.class, mech.getBoundingBox().inflate(radius),
                target -> target.isAlive() && !(target instanceof BestMechEntity hull && hull.wrecked()) && target.getHealth() < target.getMaxHealth()
                        && mech.distanceToSqr(target) <= radius * radius && isFriendly(mech, target)
                        && (medical ? !(target instanceof BestMechEntity)
                            : target == mech ? allowSelf : (target instanceof BestMechEntity && allowAllyMech))
                        && mech.hasLineOfSight(target));
        if (!medical && allowSelf && mech.getHealth() < mech.getMaxHealth() && !targets.contains(mech)) targets.add(mech);
        if (medical && mech.getControllingPassenger() instanceof LivingEntity pilot
                && pilot.isAlive() && pilot.getHealth() < pilot.getMaxHealth() && !targets.contains(pilot)) targets.add(pilot);
        targets.sort(Comparator.comparingDouble((LivingEntity t) -> t.getHealth() / t.getMaxHealth())
                .thenComparingDouble(mech::distanceToSqr).thenComparing(t -> t.getUUID().toString()));
        for (LivingEntity target : targets) {
            boolean isMech = target instanceof BestMechEntity;
            int cost = isMech ? 4000 : 3000;
            if (!mech.consumeSupportEnergy(cost)) return;
            target.heal(isDrone ? 4 : 2);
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

    public static boolean needsService(LivingEntity target) {
        if (!target.isAlive()) return false;
        if (target instanceof BestMechEntity m) return !m.wrecked() && (m.getHealth()<m.getMaxHealth() || !m.isolated() && m.energy()<m.capacity());
        return target.getHealth()<target.getMaxHealth();
    }
    private static final java.util.Map<LivingEntity,java.util.Map<java.util.UUID,Long>> BEAMS=new java.util.WeakHashMap<>();
    static void release(BestMechEntity source,LivingEntity target) {
        var beams=BEAMS.get(target);
        if (beams==null) return;
        beams.remove(source.getUUID());
        if (beams.isEmpty()) BEAMS.remove(target);
    }
    // Register every working tick, not just pulses: rigs can have different tick phases.
    private static float share(BestMechEntity source,LivingEntity target) {
        long now=source.level().getGameTime();
        var beams=BEAMS.computeIfAbsent(target,key->new java.util.HashMap<>());
        beams.values().removeIf(t->t<now-1 || t>now);
        beams.put(source.getUUID(),now);
        return 2f/(1+beams.size());
    }
    public static int transfer(BestMechEntity from,BestMechEntity to,boolean creative) {
        if (from==to || from.isolated() || from.wrecked() || to.isolated() || to.wrecked()) return 0;
        int limit=Math.min(20_000,to.capacity()-to.energy());
        if (creative) return limit;
        long available=from.energy()-from.actionEnergy(1500);
        long equal=(available*to.capacity()-(long)to.energy()*from.capacity())/((long)from.capacity()+to.capacity());
        return (int)Math.max(0,Math.min(limit,Math.min(equal,available-from.capacity()/5)));
    }
    private static boolean eligible(BestMechEntity source, Player pilot, LivingEntity target) {
        return target != source && target != pilot && target.isAlive() && !target.isSpectator()
                && needsService(target)
                && (!(target instanceof BestMechEntity hull) || hull.getHealth()<hull.getMaxHealth() || transfer(source,hull,pilot.isCreative())>0)
                && isFriendly(source, target) && target.level().mayInteract(pilot, target.blockPosition());
    }
    private static final double REPAIR_RANGE = 14;
    private record Aim(LivingEntity target, net.minecraft.world.phys.Vec3 point) {}
    /** Inspection is a direct sightline only. Never start a beam or spend resources. */
    public static LivingEntity inspectRepairTarget(BestMechEntity mech, Player pilot) {
        if (mech.getControllingPassenger()!=pilot) return null;
        return aim(pilot, e -> e!=mech && e!=pilot && e.isAlive() && !e.isSpectator()
                && friendlyToPilot(mech,pilot,e)).target();
    }
    private static Aim aim(Player pilot, java.util.function.Predicate<LivingEntity> filter) {
        var level=pilot.level();
        var eye=pilot.getEyePosition();
        var end=eye.add(pilot.getLookAngle().scale(REPAIR_RANGE));
        var block=level.clip(new net.minecraft.world.level.ClipContext(eye,end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,pilot));
        if (block.getType()!=net.minecraft.world.phys.HitResult.Type.MISS) end=block.getLocation();
        LivingEntity target=null;
        var point=end;
        for (var e:level.getEntitiesOfClass(LivingEntity.class,new net.minecraft.world.phys.AABB(eye,end).inflate(1.2),filter)) {
            var hit=e.getBoundingBox().clip(eye,end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get())<eye.distanceToSqr(point)) {
                point=hit.get();
                target=e;
            }
        }
        return new Aim(target,point);
    }
    /** Active Engineering Mech repair welder: left-hold repairs aimed allied mech, right-hold self-repairs. */
    static boolean sustainRepairBeam(BestMechEntity mech, Player pilot, boolean selfMode) {
        if (!(mech.level() instanceof ServerLevel level) || !mech.engineeringCapable() || !mech.isAlive()
                || mech.getControllingPassenger() != pilot || !mech.qualifiedFor(pilot) || !level.mayInteract(pilot, mech.blockPosition())) return false;
        boolean creative = pilot.isCreative();
        int pulseCost = creative ? 0 : 1500;
        if (!mech.ready(pulseCost)) return false;

        boolean boosted = BestMechDrones.count(mech, BestMechDrones.Kind.MAINTENANCE) > 0;
        if (selfMode) {
            if (mech.getHealth() >= mech.getMaxHealth()) return false;
            if (mech.repairBeaming() && mech.repairTarget()!=mech.getId()) mech.stopRepairBeam();
            mech.trackRepair(mech.getId());
            mech.setRepairBeam(true, mech.position().add(0, mech.getBbHeight() * 0.55, 0));
            float factor=share(mech,mech);
            if (mech.tickCount % 5 == 0) {
                if (!mech.repairFromBeam((boosted?5f:3f)*factor,0)) return false;
                if (!creative) mech.spend(pulseCost);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mech.getX(), mech.getY() + 0.65, mech.getZ(), 2, .7, .25, .7, 0);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, mech.getX(), mech.getY() + 0.75, mech.getZ(), 4, .65, .25, .65, .05);
                level.playSound(null, mech.blockPosition(), net.minecraft.sounds.SoundEvents.GRINDSTONE_USE,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.35f, 1.45f);
            }
            return true;
        }

        net.minecraft.world.phys.Vec3 eye = pilot.getEyePosition();
        double reach = REPAIR_RANGE;
        var direct=aim(pilot,e -> eligible(mech,pilot,e));
        LivingEntity bestTarget=direct.target();
        var hitPos=direct.point();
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

        if (mech.repairBeaming() && mech.repairTarget()!=bestTarget.getId()) mech.stopRepairBeam();
        mech.trackRepair(bestTarget.getId());
        mech.setRepairBeam(true, hitPos);
        float factor=share(mech,bestTarget);
        if (mech.tickCount % 4 == 0) {
            boolean applied = false;
            if (bestTarget instanceof BestMechEntity allyMech) {
                boolean hasSteel = allyMech.getHealth() < allyMech.getMaxHealth() && findSupply(mech, "steel") >= 0;
                int energyShare=Math.round(transfer(mech,allyMech,creative)*factor);
                float hpGain = (boosted ? 6f : 4f) * (hasSteel ? 1.5f : 1f)*factor;
                applied = allyMech.repairFromBeam(hpGain, energyShare);
                if (applied && !creative) {
                    mech.spendRepairPulse(pulseCost, energyShare);
                    if (hasSteel) level.sendParticles(ParticleTypes.FLAME, hitPos.x, hitPos.y, hitPos.z, 3, .12, .12, .12, .025);
                    if (hasSteel && ++mech.steelPulses >= 6) {
                        mech.steelPulses = 0;
                        int sSlot = findSupply(mech, "steel");
                        if (sSlot >= 0) { mech.cargo().getItem(sSlot).shrink(1); mech.cargo().setChanged(); }
                    }
                }
            } else if (bestTarget.getHealth() < bestTarget.getMaxHealth()) {
                float before=bestTarget.getHealth();
                bestTarget.heal((boosted ? 3f : 2f)*factor);
                applied=bestTarget.getHealth()>before;
                if (applied && !creative) mech.spend(pulseCost);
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
                        && !(target instanceof BestMechEntity hull && hull.wrecked())
                        && isFriendly(mech, target) && mech.hasLineOfSight(target));
        // Passengers and the source may not be returned by a spatial query in all situations.
        if (mech.isAlive() && !targets.contains(mech)) targets.add(mech);
        if (pilot.isAlive() && !pilot.isSpectator() && mech.distanceToSqr(pilot) <= CHANGCHUAN_RADIUS * CHANGCHUAN_RADIUS
                && mech.hasLineOfSight(pilot) && !targets.contains(pilot)) targets.add(pilot);
        if (targets.isEmpty() || !mech.ready(CHANGCHUAN_COST)) return;
        mech.spend(CHANGCHUAN_COST);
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
