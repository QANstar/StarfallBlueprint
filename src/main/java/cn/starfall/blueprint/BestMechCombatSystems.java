package cn.starfall.blueprint;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.network.chat.Component;
import java.util.List;
import cn.starfall.blueprint.BestOrdnance.Profile;

/** Server-owned combat, with physical components and cargo ammunition. */
public final class BestMechCombatSystems {
    public static final String STATE = "CombatSystems";
    public static final String MELEE="best_mech_melee_weapon", MACHINE_GUN="best_mech_machine_gun", SNIPER="best_mech_sniper", LASER="best_mech_laser", EXPLOSIVE="best_mech_explosive_launcher", RAILGUN="best_mech_railgun", SHIELD="best_energy_shield";
    public static final String ATTACK_DRONE="best_mech_attack_drone", DEFENSE_DRONE="best_mech_defense_drone";
    public static final String BULLET="best_mech_bullet", SNIPER_ROUND="best_mech_sniper_round", EXPLOSIVE_ROUND="best_mech_explosive_round";
    private static final List<String> WEAPONS=List.of(MELEE,MACHINE_GUN,SNIPER,LASER,EXPLOSIVE,RAILGUN,SHIELD);
    private final BestMechEntity mech;
    private BestMissileMode missiles = BestMissileMode.decode(0);
    public BestMissileMode missiles() { return missiles; }
    public void cycleMissiles(Player pilot, boolean ammo) {
        if (!podActive() || mech.level().isClientSide || !mech.isAlive()
                || mech.getControllingPassenger()!=pilot || !mech.qualifiedFor(pilot)) return;
        missiles=missiles.cycle(ammo);
        salvo=null;
        mech.clearMissileLocks();
    }
    void releaseControls() {
        salvo=null;
        resetRailgunCharge();
        mech.clearMissileLocks();
        mech.setLaserBeam(false,null);
    }
    void switchGear() {
        resetRailgunCharge();
        mech.setLaserBeam(false,null);
        if (!podActive()) {
            salvo=null;
            mech.clearMissileLocks();
        }
    }
    void changeFireControl() {
        releaseControls();
        // On merging or splitting the shared bank, neither slot gets a free reload.
        cooldown=missileCooldown=Math.max(Math.max(cooldown,laserInterval),missileCooldown);
    }
    public static final int MODE_MG = 1, MODE_LASER = 2, MODE_MISSILE = 4, MODE_RAILGUN = 8;
    private int weaponModes;
    public static int modeBit(String key) {
        if (MACHINE_GUN.equals(key)) return MODE_MG;
        if (LASER.equals(key)) return MODE_LASER;
        if (EXPLOSIVE.equals(key)) return MODE_MISSILE;
        if (RAILGUN.equals(key)) return MODE_RAILGUN;
        return 0;
    }
    public int weaponModes() { return weaponModes; }
    public boolean isAltMode(String key) { int b = modeBit(key); return b != 0 && (weaponModes & b) != 0; }
    public boolean toggleWeaponMode(Player pilot) {
        if (mech.level().isClientSide || !mech.isAlive() || !mech.weaponOut()
                || mech.getControllingPassenger() != pilot || !mech.qualifiedFor(pilot)) return false;
        String key = weapon();
        int bit = modeBit(key);
        if (bit == 0) return false;
        weaponModes ^= bit;
        boolean alt = (weaponModes & bit) != 0;
        if (RAILGUN.equals(key)) resetRailgunCharge();
        String msg = switch (key) {
            case MACHINE_GUN -> alt ? "机枪模式：速射压制" : "机枪模式：标准连射";
            case LASER -> alt ? "激光模式：持续光束" : "激光模式：脉冲射击";
            case EXPLOSIVE -> alt ? "导弹模式：六联齐射" : "导弹模式：单发发射";
            case RAILGUN -> alt ? "轨道炮模式：过载攻城" : "轨道炮模式：常规穿透";
            default -> "";
        };
        if (!msg.isEmpty()) mech.notifyPilot(pilot, Component.literal(msg));
        return true;
    }
    private int cooldown, missileCooldown, railCooldown, droneCooldown, railChargeTicks;
    private boolean railChargeOver;
    private int laserInterval;
    private static final int RAIL_CHARGE_NORMAL = 16, RAIL_CHARGE_OVER = 32;
    private boolean friendlyFire, terrainDamage;
    public boolean friendlyFire() { return friendlyFire; }
    public boolean terrainDamage() { return terrainDamage; }
    public void setFriendlyFire(boolean enabled) { friendlyFire=enabled; }
    public void setTerrainDamage(boolean enabled) { terrainDamage=enabled; }
    public BestMechCombatSystems(BestMechEntity mech) { this.mech=mech; }
    public String weapon() { return mech.weaponOut() ? mech.visualWeaponKey() : mech.baseWeapon(); }
    public static String weaponKey(ItemStack stack) {
        if (stack.isEmpty()) return "";
        for (String key : WEAPONS) if (stack.is(CatalogueContent.item(key))) return key;
        return "";
    }
    private boolean joint() { return universal() && mech.hasUpgrade(BestMechProgression.TIANPU); }
    public boolean podActive() {
        if (!mech.weaponOut()) return false;
        if (!EXPLOSIVE.equals(weapon()) && !(joint() && (MACHINE_GUN.equals(weapon()) || LASER.equals(weapon())))) return false;
        int slots=mech.level().isClientSide ? mech.availableGear() : BestPilotLayout.available(mech);
        return (slots & BestPilotLayout.bit(EXPLOSIVE))!=0;
    }
    public int cooldown() {
        if (!joint()) return Math.max(cooldown,missileCooldown);
        return RAILGUN.equals(weapon()) ? railCooldown : EXPLOSIVE.equals(weapon()) ? missileCooldown : cooldown;
    }
    int groupTimers() { return Math.max(cooldown,laserInterval) | (missileCooldown<<8) | (railCooldown<<16); }
    void linkedSalvo(Player pilot) {
        if (!joint() || !podActive() || EXPLOSIVE.equals(weapon()) || !missiles.cruise()
                || missileCooldown>0 || !active(pilot,0)) return;
        var locks=cruiseTargets(pilot).stream().filter(e->mech.locked(e.getId())).limit(6).toList();
        if (!locks.isEmpty()) startSalvo(pilot,locks.getFirst().getBoundingBox().getCenter(),locks,true);
    }
    private boolean universal() { return BestMechProgression.UNIVERSAL.equals(mech.platformType()); }
    public void save(CompoundTag root) {
        var t=new CompoundTag();
        t.putInt("MissileCooldown",missileCooldown);
        t.putInt("RailCooldown",railCooldown);
        t.putInt("LaserInterval",laserInterval);
        t.putInt("CadenceRemainder",cadenceRemainder);
        t.putInt("Cooldown",cooldown); t.putInt("DroneCooldown",droneCooldown);
        if(missiles.code()!=0) t.putInt("MissileMode",missiles.code());
        if(weaponModes!=0) t.putInt("WeaponModes",weaponModes);
        if(friendlyFire)t.putBoolean("FriendlyFire",true);
        if(terrainDamage)t.putBoolean("TerrainDamage",true);
        root.put(STATE,t);
    }
    public void load(CompoundTag root) {
        var state = root.getCompound(STATE);
        missiles=BestMissileMode.decode(state.getInt("MissileMode"));
        weaponModes=state.getInt("WeaponModes") & (MODE_MG | MODE_LASER | MODE_MISSILE | MODE_RAILGUN);
        cooldown = Math.clamp(state.getInt("Cooldown"), 0, 100);
        missileCooldown=Math.clamp(state.getInt("MissileCooldown"),0,100);
        railCooldown=Math.clamp(state.getInt("RailCooldown"),0,100);
        laserInterval=Math.clamp(state.getInt("LaserInterval"),0,3);
        cadenceRemainder=Math.clamp(state.getInt("CadenceRemainder"),0,4);
        releaseControls();
        droneCooldown = Math.clamp(state.getInt("DroneCooldown"), 0, 100);
        friendlyFire = state.getBoolean("FriendlyFire");
        terrainDamage = state.getBoolean("TerrainDamage");
    }
    /** Conservative faction rule: no player, pet, passenger, team ally or neutral creature is ever a target. */
    public boolean hostile(Player p, LivingEntity e) {
        if(e==mech || e==p || !e.isAlive() || e.isSpectator() || e instanceof Player || e instanceof TamableAnimal || e.getVehicle()==mech || mech.isAlliedTo(e) || p.isAlliedTo(e)) return false;
        return e instanceof Monster || e instanceof FurnaceTurret || e instanceof FurnaceRepairDrone
                || e instanceof Mob mob && (mob.getTarget()==p || mob.getTarget()==mech);
    }
    private boolean visible(Vec3 from, Vec3 to) { return mech.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mech)).getType()==HitResult.Type.MISS; }
    /** A drone or blast cannot shoot through another living body. */
    private boolean clearShot(Vec3 from, LivingEntity target, Player pilot, LivingEntity sourceBody) {
        Vec3 to=target.getEyePosition();
        if(!visible(from,to)) return false;
        for(var body:mech.level().getEntitiesOfClass(LivingEntity.class,new AABB(from,to).inflate(.3),e->e!=mech && e!=pilot && e!=target && e!=sourceBody && e.isAlive()))
            if(!ShieldFire.passes(body,pilot,from,to) && body.getBoundingBox().inflate(.1).clip(from,to).isPresent()) return false;
        return true;
    }
    private boolean permitted(Player p, LivingEntity e) { return hostile(p,e) && mech.level().getWorldBorder().isWithinBounds(e.blockPosition()) && mech.level().mayInteract(p,e.blockPosition()); }
    boolean damageAllowed(Player p, LivingEntity e, boolean unrestricted) {
        return e.level()==mech.level() && e!=mech && e!=p && !e.isPassengerOfSameVehicle(mech)
                && e.isAlive() && !e.isSpectator() && !e.isInvulnerable()
                && (!(e instanceof Player other) || !other.isCreative() && p.canHarmPlayer(other))
                && (hostile(p,e) || unrestricted && friendlyFire)
                && mech.level().hasChunkAt(e.blockPosition()) && mech.level().getWorldBorder().isWithinBounds(e.blockPosition())
                && mech.level().mayInteract(p,e.blockPosition());
    }
    private double rangedReach() {
        return mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || mech.hasUpgrade(BestMechProgression.TIANPU) ? 84 : 56;
    }
    private double missileReach() {
        return mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || mech.hasUpgrade(BestMechProgression.TIANPU) ? 96 : 64;
    }
    private double laserReach() {
        return mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || mech.hasUpgrade(BestMechProgression.TIANPU) ? 76 : 52;
    }
    public java.util.List<LivingEntity> cruiseTargets(Player pilot) {
        if (pilot==null || !missiles.cruise() || !podActive()) return java.util.List.of();
        Vec3 eye=pilot.getEyePosition(), look=pilot.getLookAngle();
        double reach=missileReach();
        boolean ap=missiles.round()==BestMissileMode.Round.AP;
        var targets=mech.level().getEntitiesOfClass(LivingEntity.class,new AABB(eye,eye).inflate(reach),e->{
            Vec3 center=BestLegionArmor.aimPoint(e,eye,ap), delta=center.subtract(eye);
            return delta.lengthSqr()<=reach*reach && delta.normalize().dot(look)>=.8660254
                    && !e.isInvisibleTo(pilot) && damageAllowed(pilot,e,true)
                    && BestMechMissile.chunksLoaded(mech.level(),eye,center) && visible(eye,center);
        });
        targets.sort(java.util.Comparator.<LivingEntity>comparingDouble(e -> -e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look))
                .thenComparingDouble(e -> e.distanceToSqr(eye)).thenComparingInt(LivingEntity::getId));
        if (missiles.round()==BestMissileMode.Round.AP)
            targets.sort(java.util.Comparator.comparingInt(e->BestLegionArmor.priority(e,eye)));
        return targets;
    }
    private boolean active(Player p,int cost) { return !mech.level().isClientSide && (mech.combatCapable() || MELEE.equals(weapon()) || MACHINE_GUN.equals(weapon())) && mech.getControllingPassenger()==p && mech.qualifiedFor(p) && mech.ready(cost) && mech.level().mayInteract(p,mech.blockPosition()); }
    public static String ammunition(String w) { return MACHINE_GUN.equals(w)?BULLET:SNIPER.equals(w)?SNIPER_ROUND:EXPLOSIVE.equals(w)?EXPLOSIVE_ROUND:""; }
    public int currentAmmoCount() {
        if(mech.hasUpgrade(BestMechProgression.TIANPU)) return -1;
        String ammo = selectedAmmo();
        if(ammo.isEmpty()) return -1;
        int total = 0;
        for(int i = 0; i < mech.cargoSlots(); i++) {
            var stack = mech.cargo().getItem(i);
            if(stack.is(ammoItem(ammo))) total += stack.getCount();
        }
        return total;
    }
    private String selectedAmmo() { return EXPLOSIVE.equals(weapon()) ? missiles.round().key : ammunition(weapon()); }
    private net.minecraft.world.item.Item ammoItem(String ammo) {
        return ammo.equals(missiles.round().key) ? missiles.round().item() : CatalogueContent.item(ammo);
    }
    private boolean hasAmmo(String ammo) { if(ammo.isEmpty()) return true; for(int i=0;i<mech.cargoSlots();i++) if(mech.cargo().getItem(i).is(ammoItem(ammo))) return true; return false; }
    private boolean consume(String ammo) { if(ammo.isEmpty()) return true; for(int i=0;i<mech.cargoSlots();i++) { var stack=mech.cargo().getItem(i); if(stack.is(ammoItem(ammo))) { stack.shrink(1); mech.cargo().setChanged(); return true; } } return false; }
    private Vec3 sightTarget(Player pilot, Vec3 eye, Vec3 end) {
        Vec3 result = end;
        for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye,end).inflate(.15),
                e -> e != pilot && e != mech && e.isAlive() && !e.isSpectator())) {
            if (ShieldFire.passes(e,pilot,eye,end)) continue;
            var hit = e.getBoundingBox().clip(eye,end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < eye.distanceToSqr(result)) result = hit.get();
        }
        return result;
    }
    boolean sustainLaser(Player p) {
        if (!mech.weaponOut() || !LASER.equals(weapon())) return false;
        boolean tianpu = mech.hasUpgrade(BestMechProgression.TIANPU);
        boolean creative = p.isCreative();
        int beamCost = creative ? 0 : tianpu ? 200 : 2400;
        if (cooldown() > 0 || !active(p, beamCost)) return false;

        Vec3 eye = p.getEyePosition();
        double range = laserReach();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        var block = mech.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        end = sightTarget(p,eye,end);
        eye = barrelStart(p, LASER);
        if (eye == null) return false;
        end = mech.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
        LivingEntity target = null;
        double nearest = eye.distanceToSqr(end);
        Vec3 impact = end;
        for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(.35), e -> e != mech && e != p && e.isAlive())) {
            if (ShieldFire.passes(e,p,eye,end)) continue;
            var hit = e.getBoundingBox().inflate(.15).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < nearest) {
                nearest = eye.distanceToSqr(hit.get());
                target = e;
                impact = hit.get();
            }
        }
        if (!tianpu && !friendlyFire && target != null && !permitted(p, target)) return false;

        mech.setLaserBeam(true, impact);
        if (laserInterval == 0) {
            if (!creative) mech.spend(beamCost);
            laserInterval = 3;
            if (target != null && damageAllowed(p, target, true)) {
                BestOrdnance.hit(p,target,tianpu ? 12f : 9f,Profile.STANDARD,eye,end.add(end.subtract(eye).normalize().scale(target.getBbWidth())));
            }
        }
        if (mech.level() instanceof ServerLevel level) {
            if (mech.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, impact.x, impact.y, impact.z, 4, .16, .16, .16, .08);
                level.sendParticles(ParticleTypes.FLAME, impact.x, impact.y, impact.z, 2, .12, .12, .12, .04);
                level.sendParticles(ParticleTypes.SMOKE, impact.x, impact.y + .15, impact.z, 1, .10, .08, .10, .03);
            }
            if (mech.tickCount % 7 == 0) {
                level.playSound(null, mech.blockPosition(), net.minecraft.sounds.SoundEvents.GUARDIAN_ATTACK,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.35f, 1.55f);
            }
        }
        return true;
    }

    void resetRailgunCharge() {
        railChargeTicks = 0;
        railChargeOver = false;
        mech.setRailgunCharge(0);
    }

    /** Advance only from the server tick; request packets must not shorten the charge. */
    boolean tickRailgunCharge(Player p, boolean primaryHeld, boolean altHeld) {
        if (!mech.hasUpgrade(BestMechProgression.TIANPU) || !mech.railgunOut()) {
            resetRailgunCharge();
            return false;
        }
        boolean wantOver = altHeld && !primaryHeld;
        boolean holding = primaryHeld || altHeld;
        if (holding && railChargeTicks > 0 && wantOver != railChargeOver) resetRailgunCharge();
        int cost = p.isCreative() ? 0 : wantOver ? 6000 : 2500;
        if (!holding || railCooldown > 0 || !active(p, cost)) {
            if (railChargeTicks > 0) {
                railChargeTicks = Math.max(0, railChargeTicks - 3);
                int maxT = railChargeOver ? RAIL_CHARGE_OVER : RAIL_CHARGE_NORMAL;
                int pct = railChargeTicks * 100 / maxT;
                mech.setRailgunCharge(pct <= 0 ? 0 : (railChargeOver ? 100 + pct : pct));
                return pct > 0;
            }
            mech.setRailgunCharge(0);
            return false;
        }
        if (railChargeTicks == 0) railChargeOver = wantOver;
        int targetTicks = railChargeOver ? RAIL_CHARGE_OVER : RAIL_CHARGE_NORMAL;
        railChargeTicks++;
        int pct = Math.clamp(railChargeTicks * 100 / targetTicks, 1, 100);
        mech.setRailgunCharge(railChargeOver ? 100 + pct : pct);

        if (mech.level() instanceof ServerLevel level) {
            Vec3 muzzle = muzzlePosition(p, RAILGUN);
            if (railChargeTicks % 2 == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, muzzle.x, muzzle.y, muzzle.z, railChargeOver ? 6 : 3, .35, .35, .35, .12);
                level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, .15, .15, .15, .02);
            }
            if (railChargeTicks == 1 || railChargeTicks % 5 == 0) {
                float pitch = 0.55f + 0.95f * (pct / 100f);
                level.playSound(null, mech.blockPosition(), net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_CHARGE,
                        net.minecraft.sounds.SoundSource.PLAYERS, railChargeOver ? 0.95f : 0.70f, pitch);
            }
        }
        if (railChargeTicks >= targetTicks) {
            boolean over = railChargeOver;
            resetRailgunCharge();
            if (fireRailgun(p, over)) {
                mech.bumpShotSequence();
            }
            return false;
        }
        return true;
    }

    public boolean fire(Player p) { return fire(p, false, false); }
    public boolean fire(Player p, boolean altFire, boolean aimed) {
        if (mech.shieldSelected()) return false;
        String w = weapon();
        boolean laser = LASER.equals(w), tianpu = mech.hasUpgrade(BestMechProgression.TIANPU), sustained = mech.hasUpgrade(BestMechProgression.SUSTAINED_FIRE);
        boolean creative = p.isCreative();

        // Sniper right-click alone is ADS zoom (handled client-side + boosts left-click shot).
        if (SNIPER.equals(w) && altFire) return false;
        // Continuous laser right-click is handled tick-by-tick by sustainLaser().
        if (laser && altFire) return sustainLaser(p);
        if (RAILGUN.equals(w)) return false;
        if (laserInterval > 0 && !(joint() && EXPLOSIVE.equals(w))) return false;

        // Melee heavy arc cleave on right-click.
        if (MELEE.equals(w) && altFire) {
            int cleaveCost = creative ? 0 : tianpu ? 600 : 3000;
            if (cooldown() > 0 || !active(p, cleaveCost)) return false;
            Vec3 origin = muzzlePosition(p, MELEE);
            Vec3 look = p.getLookAngle().normalize();
            double reach = tianpu ? 15.0 : 13.0;
            if (!creative) mech.spend(cleaveCost);
            cooldown = tianpu ? 20 : 28;
            for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, mech.getBoundingBox().inflate(reach), e -> e != mech && e != p && e.isAlive())) {
                Vec3 toTarget = e.getBoundingBox().getCenter().subtract(p.getEyePosition());
                double dist = toTarget.length();
                if (dist <= reach && dist > 1e-4 && toTarget.normalize().dot(look) > 0.30 && damageAllowed(p, e, true)
                        && visible(origin,e.getBoundingBox().getCenter())) {
                    if (e instanceof BestLegion) BestOrdnance.hit(p,e,tianpu?30f:22f,Profile.STANDARD,origin,e.getBoundingBox().getCenter());
                    else e.hurt(mech.damageSources().playerAttack(p), tianpu ? 30f : 22f);
                    e.push(look.x * 0.72, 0.28, look.z * 0.72);
                }
            }
            shotEffect(MELEE, p, origin.add(look.scale(5.0)), true);
            return true;
        }

        int cost = creative ? 0 : tianpu ? 500 : laser ? 10000 : MELEE.equals(w) ? 1500 : 2000;
        if (cooldown() > 0 || !active(p, cost)) return false;
        Vec3 eye = p.getEyePosition();
        double range = MELEE.equals(w) ? (tianpu ? 14.0 : 12.0)
                : SNIPER.equals(w) ? (aimed ? 128 : 96)
                : EXPLOSIVE.equals(w) ? missileReach()
                : laser ? laserReach()
                : rangedReach();
        Vec3 aimDirection=p.getLookAngle();
        if (MACHINE_GUN.equals(w) || SNIPER.equals(w)) {
            double spread=(MACHINE_GUN.equals(w) ? (altFire ? .095 : .009) : .003)*(aimed?.45:1)*(mech.fireDeployed()?.4:1);
            aimDirection=aimDirection.offsetRandom(mech.getRandom(),(float)spread).normalize();
        }
        Vec3 end = eye.add(aimDirection.scale(range));
        var block = mech.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();

        if (EXPLOSIVE.equals(w)) {
            if (!podActive()) return false;
            String ammo = selectedAmmo();
            if (!creative && !tianpu && !hasAmmo(ammo)) { mech.notifyPilot(p, Component.literal("货舱缺少").append(missiles.round().item().getDescription())); return false; }
            if (!(p instanceof net.minecraft.server.level.ServerPlayer server)) return false;
            var targets = cruiseTargets(p).stream().filter(t->mech.locked(t.getId())).toList();
            if (missiles.cruise() && targets.isEmpty()) return false;
            return startSalvo(server,sightTarget(p,eye,end),targets.stream().limit(aimed?1:6).toList(),altFire);
        }

        LivingEntity target = null;
        double nearest = eye.distanceToSqr(end);
        Vec3 impact = end;
        double hitPad = MELEE.equals(w) ? 0.55 : BestMechProgression.COMBAT.equals(mech.platformType())?.18:.1;
        // Ordinary allies still obstruct fire. Only an outward shot through an allied shield is exempt.
        for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(MELEE.equals(w) ? 0.85 : .3), e -> e != mech && e != p && e.isAlive())) {
            if (!MELEE.equals(w) && ShieldFire.passes(e,p,eye,end)) continue;
            var hit = e.getBoundingBox().inflate(hitPad).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < nearest) { nearest = eye.distanceToSqr(hit.get()); target = e; impact = hit.get(); }
        }
        // Fallback narrow forward slash arc for melee so swinging the greatsword reliably hits targets in front of the mech.
        if (MELEE.equals(w) && target == null) {
            Vec3 look = p.getLookAngle().normalize();
            double best = range * range;
            for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, mech.getBoundingBox().inflate(range), e -> e != mech && e != p && e.isAlive())) {
                Vec3 toCenter = e.getBoundingBox().getCenter().subtract(eye);
                double d2 = toCenter.lengthSqr();
                if (d2 <= best && d2 > 1e-4 && toCenter.normalize().dot(look) > 0.80 && clearShot(eye, e, p, null)) {
                    best = d2;
                    target = e;
                    impact = e.getBoundingBox().getCenter();
                }
            }
        }
        if (!tianpu && !friendlyFire && target != null && !permitted(p, target)) { mech.notifyPilot(p, Component.literal("火控已拦截非敌对目标")); return false; }
        if (!creative && !tianpu && !hasAmmo(ammunition(w))) { mech.notifyPilot(p, Component.literal("货舱缺少对应弹药")); return false; }
        if (!creative && !tianpu) consume(ammunition(w));
        boolean overdriveMg = MACHINE_GUN.equals(w) && altFire;
        cooldown = laser ? (tianpu ? 8 : sustained ? 10 : 14)
                : overdriveMg ? (tianpu ? 2 : 3)
                : MACHINE_GUN.equals(w) ? (tianpu ? 3 : mech.combatCapable()?4:5)
                : SNIPER.equals(w) ? (tianpu ? 24 : 30)
                : (tianpu ? 14 : 18);
        if(mech.fireDeployed() && (MACHINE_GUN.equals(w) || SNIPER.equals(w))) {
            cadenceRemainder+=cooldown*4; cooldown=cadenceRemainder/5; cadenceRemainder%=5;
        }
        if (!creative) mech.spend(cost);
        if (target != null && damageAllowed(p, target, true)) {
            float dmg = switch (w) {
                case MELEE -> tianpu ? 36f : mech.combatCapable()?26f:18f;
                case SNIPER -> aimed ? (tianpu ? 90f : 68f) : (tianpu ? 60f : 45f);
                case MACHINE_GUN -> tianpu ? 13f : mech.combatCapable()?10f:7f;
                default -> tianpu ? 26f : 16f;
            };
            if (MACHINE_GUN.equals(w)) BestOrdnance.hit(p,target,dmg,Profile.STANDARD,eye,end);
            else if (SNIPER.equals(w) && aimed) {
                boolean light=BestOrdnance.light(target);
                if (precisionHit(p,target,dmg,eye,end) && light) {
                    for (var contact:contacts(p,eye,end,hitPad)) {
                        if (contact.body()==target || eye.distanceToSqr(contact.point())<=nearest) continue;
                        impact=contact.point();
                        if (damageAllowed(p,contact.body(),true)) precisionHit(p,contact.body(),dmg*.7f,eye,end);
                        break;
                    }
                }
            } else if (target instanceof BestLegion) BestOrdnance.hit(p,target,dmg,Profile.STANDARD,eye,end);
            else target.hurt(mech.damageSources().playerAttack(p), dmg);
        }
        if (target != null && permitted(p, target) && (mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || tianpu))
            for (var marked : mech.level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(6), e -> permitted(p, e) && visible(mech.getEyePosition(), e.getEyePosition())))
                marked.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 100, 0));
        if (MACHINE_GUN.equals(w) && mech.level() instanceof ServerLevel) {
            BestMechSounds.weapon(mech, w);
            int style = target != null ? BlackDogBeam.TRACER_HIT : block.getType() == HitResult.Type.BLOCK
                    ? BlackDogBeam.TRACER_BLOCK : BlackDogBeam.TRACER_MISS;
            var start=muzzlePosition(p,w);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(mech,
                    new BlackDogNetworking.Tracer(start,impact.subtract(start).toVector3f(),style));
        } else shotEffect(w, p, impact, false);
        return true;
    }

    private boolean precisionHit(Player p, LivingEntity target, float damage,Vec3 from,Vec3 to) {
        float scale=target instanceof FurnaceWarden boss && boss.action()==FurnaceBattle.Move.EXPOSED ? 1.5f
                : 1f;
        return BestOrdnance.hit(p,target,damage*scale,Profile.SNIPER,from,to);
    }

    private record Contact(LivingEntity body, Vec3 point) {}
    private List<Contact> contacts(Player p,Vec3 start,Vec3 end,double pad) {
        var hits=new java.util.ArrayList<Contact>();
        for (var e:mech.level().getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(pad),
                e->e!=mech && e!=p && e.isAlive() && !e.isSpectator())) {
            if (ShieldFire.passes(e,p,start,end)) continue;
            e.getBoundingBox().inflate(pad).clip(start,end).ifPresent(point->hits.add(new Contact(e,point)));
        }
        hits.sort(java.util.Comparator.comparingDouble(hit->start.distanceToSqr(hit.point())));
        return hits;
    }

    // The camera chooses an aim point. The physical barrel must also clear cover.
    private Vec3 barrelStart(Player pilot, String key) {
        Vec3 muzzle = muzzlePosition(pilot, key);
        Vec3 eye = pilot.getEyePosition();
        var cover = mech.level().clip(new ClipContext(eye, muzzle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pilot));
        return cover.getType() == HitResult.Type.MISS ? muzzle : null;
    }

    private boolean fireRailgun(Player p, boolean overcharge) {
        if (!mech.hasUpgrade(BestMechProgression.TIANPU)) return false;
        int cost = p.isCreative() ? 0 : overcharge ? 6000 : 2500;
        if (cooldown() > 0 || !active(p, cost)) return false;
        Vec3 muzzle = barrelStart(p, RAILGUN);
        if (muzzle == null) return false;
        Vec3 eye = p.getEyePosition();
        double reach=overcharge?192:160;
        var aim = mech.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 direction = sightTarget(p,eye,aim.getLocation()).subtract(muzzle).normalize();
        var block = mech.level().clip(new ClipContext(muzzle, muzzle.add(direction.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 end = block.getLocation();
        Vec3 look = end.subtract(muzzle).normalize();
        if (look.dot(p.getLookAngle()) <= 0) return false;
        if (!p.isCreative()) mech.spend(cost);
        railCooldown = overcharge ? 54 : 30;
        mech.railDelay(railCooldown);
        if (mech.level() instanceof ServerLevel world) world.sendParticles(ParticleTypes.CLOUD,
                muzzle.x,muzzle.y,muzzle.z,overcharge ? 12 : 5,.24,.12,.24,.055);
        double pad = overcharge ? 1.15 : .65;
        var struck = new java.util.HashSet<LivingEntity>();
        Vec3 impact = end;
        boolean stopped=false;
        Vec3 beamEnd=end;
        for (var hit:contacts(p,muzzle,end,pad)) {
            var e=hit.body();
            if (struck.isEmpty()) impact=hit.point();
            struck.add(e);
            boolean allowed=damageAllowed(p,e,true) && visible(hit.point(),e.getBoundingBox().getCenter());
            boolean shield=e instanceof BestMechEntity hull && hull.shielding();
            if (!allowed || !BestOrdnance.hit(p,e,overcharge?210f:110f,overcharge?Profile.OVERLOAD:Profile.RAIL,muzzle,end)
                    || shield || e instanceof Player) {
                stopped=true;
                beamEnd=hit.point();
                break;
            }
            if (e instanceof FurnaceTurret turret) turret.interrupt(false);
            if (e instanceof FurnaceWarden boss && boss.isAlive()) boss.battle.interruptWeapon(false);
            e.push(look.x * (overcharge ? 1.4 : .9), .35, look.z * (overcharge ? 1.4 : .9));
        }
        // Pierce along the beam, detonate once at the first contact, never double-hit.
        Vec3 origin = impact.subtract(look.scale(.04));
        double radius = overcharge ? 7 : 4.5;
        for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(radius),
                e -> !struck.contains(e) && damageAllowed(p, e, true))) {
            var box = e.getBoundingBox();
            double distance = Math.sqrt(box.distanceToSqr(origin));
            if (distance >= radius) continue;
            Vec3 center = box.getCenter();
            int clear = (visible(origin, center) ? 1 : 0) + (visible(origin, e.getEyePosition()) ? 1 : 0)
                    + (visible(origin, e.position().add(0, .15, 0)) ? 1 : 0);
            if (clear == 0 || stopped && center.subtract(beamEnd).dot(look)>0) continue;
            float power = (float)((1 - distance / radius) * clear / 3);
            Vec3 push = center.subtract(origin).normalize().scale(power);
            if (BestOrdnance.hit(p,e,(overcharge ? 70 : 36)*power,Profile.BLAST,origin,center)) e.push(push.x, .4 * power, push.z);
        }
        if (!stopped && terrainDamage && block.getType() == HitResult.Type.BLOCK && p instanceof net.minecraft.server.level.ServerPlayer server)
            breakRailCrater(server, end, overcharge ? 2 : 1);
        if (mech.level() instanceof ServerLevel level) {
            BlackDogWeapons.beam(level, muzzle, beamEnd, overcharge ? 10 : 9,impact);
            Vec3 side=look.cross(Math.abs(look.y)>.95 ? new Vec3(1,0,0) : new Vec3(0,1,0)).normalize();
            Vec3 up=side.cross(look);
            for (int i=0;i<24;i++) {
                double a=i*Math.PI/12;
                Vec3 radial=side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                Vec3 ring=muzzle.add(radial.scale(overcharge?1.6:1));
                level.sendParticles(ParticleTypes.END_ROD,ring.x,ring.y,ring.z,0,radial.x,radial.y,radial.z,.22);
            }
            level.sendParticles(ParticleTypes.CRIT,impact.x,impact.y,impact.z,24,.6,.6,.6,.32);
            var shards=new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.IRON_BLOCK.defaultBlockState());
            level.sendParticles(shards,impact.x,impact.y,impact.z,overcharge?32:16,.45,.45,.45,.28);
            level.sendParticles(ParticleTypes.CLOUD,impact.x,impact.y,impact.z,0,look.x,look.y,look.z,.6);
            end = impact;
            level.sendParticles(ParticleTypes.SONIC_BOOM, end.x, end.y, end.z, overcharge ? 3 : 1, .5, .4, .5, 0);
            level.sendParticles(ParticleTypes.FLASH, end.x, end.y, end.z, overcharge ? 4 : 2, .3, .3, .3, 0);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, end.x, end.y, end.z, overcharge ? 3 : 1, 1.2, .7, 1.2, 0);
            level.sendParticles(ParticleTypes.FLAME, end.x, end.y, end.z, overcharge ? 18 : 10, 2.4, 1.5, 2.4, .34);
            level.sendParticles(ParticleTypes.LAVA, end.x, end.y + .3, end.z, overcharge ? 8 : 4, 1.8, 1.2, 1.8, .22);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, end.x, end.y + .5, end.z, overcharge ? 8 : 4, 2.0, 1.4, 2.0, .08);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, overcharge ? 28 : 16, 2.6, 1.6, 2.6, .40);
            level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 26, .45, .45, .45, .20);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, muzzle.x, muzzle.y, muzzle.z, 30, .5, .5, .5, .24);
            var at = mech.blockPosition();
            level.playSound(null, at, net.minecraft.sounds.SoundEvents.WARDEN_SONIC_BOOM, net.minecraft.sounds.SoundSource.PLAYERS, overcharge ? 2.6f : 1.9f, overcharge ? 0.62f : 0.80f);
            level.playSound(null, at, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.PLAYERS, overcharge ? 2.2f : 1.5f, overcharge ? 0.52f : 0.68f);
            level.playSound(null, at, net.minecraft.sounds.SoundEvents.TRIDENT_THUNDER.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.4f, overcharge ? 0.75f : 1.02f);
            level.playSound(null, net.minecraft.core.BlockPos.containing(end), net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.PLAYERS, overcharge ? 2.6f : 1.8f, overcharge ? 0.58f : 0.80f);
        }
        return true;
    }

    private void breakRailCrater(net.minecraft.server.level.ServerPlayer pilot, Vec3 center, int radius) {
        var world = pilot.serverLevel();
        var origin = net.minecraft.core.BlockPos.containing(center);
        int r2 = radius * radius + 1;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r2) continue;
                    var pos = origin.offset(dx, dy, dz);
                    if (!world.hasChunkAt(pos) || !world.getWorldBorder().isWithinBounds(pos) || !Outpost.allows(world,pos) || !world.mayInteract(pilot, pos)) continue;
                    var state = world.getBlockState(pos);
                    if (state.isAir() || state.getDestroySpeed(world, pos) < 0 || state.hasBlockEntity()) continue;
                    pilot.gameMode.destroyBlock(pos);
                }
            }
        }
    }

    private Vec3 muzzlePosition(Player pilot, String weapon) {
        var rig = universal() ? BestMechRig.UNIVERSAL : BestMechRig.COMBAT;
        if (RAILGUN.equals(weapon)) {
            return mech.position().add(rig.railgunOffset(mech.yBodyRot, pilot.getXRot()));
        }
        return mech.position().add(rig.effectOffset(mech.yBodyRot, pilot.getXRot(), BestMechRig.Socket.of(weapon)));
    }

    private void shotEffect(String weapon, Player pilot, Vec3 to, boolean altStyle) {
        if (!(mech.level() instanceof ServerLevel level)) return;
        if (!altStyle || mech.tickCount % 6 == 0) BestMechSounds.weapon(mech, weapon);
        Vec3 muzzle = muzzlePosition(pilot, weapon);
        Vec3 dir = to.subtract(muzzle);
        Vec3 norm = dir.lengthSqr() > 1e-6 ? dir.normalize() : pilot.getLookAngle();
        int tier = mech.hasUpgrade(BestMechProgression.TIANPU) ? 2 :
                mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || mech.hasUpgrade(BestMechProgression.SUSTAINED_FIRE) ? 1 : 0;
        if (!altStyle) BestMechFlare.rings(level, to, norm.scale(-1), tier);
        if (LASER.equals(weapon)) {
            BlackDogWeapons.beam(level, muzzle, to, 5);
        } else if (SNIPER.equals(weapon)) {
            BlackDogWeapons.beam(level, muzzle, to, 1);
        } else {
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, to.x, to.y, to.z, altStyle ? 5 : 2, altStyle ? .85 : .25, .15, altStyle ? .85 : .25, 0);
        }
        level.sendParticles(MELEE.equals(weapon) ? ParticleTypes.SWEEP_ATTACK : ParticleTypes.FLAME,
                muzzle.x, muzzle.y, muzzle.z, altStyle ? 1 : 2, .06, .06, .06, .01);
        level.sendParticles(LASER.equals(weapon) ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.POOF,
                muzzle.x, muzzle.y, muzzle.z, altStyle ? 2 : 4, .10, .10, .10, .035);
        level.sendParticles(ParticleTypes.CRIT, to.x, to.y, to.z, altStyle ? 2 : 5, .12, .12, .12, .05);
    }
    private void beam(Vec3 from,Vec3 to) {
        if(!(mech.level() instanceof ServerLevel level)) return;
        BlackDogWeapons.beam(level, from, to, 2);
    }
    private int cadenceRemainder;
    private boolean startSalvo(Player pilot,Vec3 aim,List<LivingEntity> locks,boolean multiple) {
        if (!(pilot instanceof net.minecraft.server.level.ServerPlayer server) || salvo!=null) return false;
        Salvo shot=new Salvo(server,missiles,aim,locks,multiple,new BestMechMissile.Volley());
        if (!launchTube(shot,0)) return false;
        if (multiple) { salvo=shot; nextTube=1; delay=2; }
        int reload=multiple ? (joint()?20:26) : (joint()?24:30);
        if (joint()) missileCooldown=reload;
        else cooldown=reload;
        return true;
    }

    private record Salvo(net.minecraft.server.level.ServerPlayer pilot, BestMissileMode mode,
                         Vec3 aim, List<LivingEntity> targets, boolean multiple, BestMechMissile.Volley volley) {}
    private Salvo salvo;
    private int nextTube, delay;

    private boolean launchTube(Salvo shot, int tube) {
        var pilot = shot.pilot();
        boolean free = pilot.isCreative(), upgraded = mech.hasUpgrade(BestMechProgression.TIANPU);
        int cost = free ? 0 : upgraded ? 500 : 2000;
        if (!pilot.isAlive() || !active(pilot, cost) || !podActive() || !missiles.equals(shot.mode())) return false;
        String ammo = shot.mode().round().key;
        if (!free && !upgraded && !hasAmmo(ammo)) return false;
        var rig = universal() ? BestMechRig.UNIVERSAL : BestMechRig.COMBAT;
        Vec3 start = mech.position().add(rig.tubeOffset(mech.yBodyRot, tube));
        if (!visible(pilot.getEyePosition(), start)) return false;
        LivingEntity lock=null;
        Vec3 aim=shot.aim();
        int count=shot.targets().size();
        // Redistribute only inside the pilot's original lock set. Never launch blind after losing all locks.
        for (int i=0;i<count;i++) {
            var candidate=shot.targets().get((tube+i)%count);
            if (!damageAllowed(pilot,candidate,true) || candidate.isInvisibleTo(pilot)) continue;
            Vec3 point=BestLegionArmor.aimPoint(candidate,start,shot.mode().round()==BestMissileMode.Round.AP);
            if (pilot.getEyePosition().distanceToSqr(point)>missileReach()*missileReach()
                    || !BestMechMissile.chunksLoaded(mech.level(),start,point) || !visible(start,point)) continue;
            lock=candidate;
            aim=point;
            break;
        }
        if (count>0 && lock==null) return false;
        Vec3 delta = aim.subtract(start);
        Vec3 spread = delta.cross(new Vec3(0,1,0)).normalize().scale(shot.multiple() ? BestMechRig.tubeX(tube) * .36 * (mech.fireDeployed()?.4:1) : 0);
        if (!BestMechMissiles.launch(pilot, mech, start, delta, aim.add(spread), missileReach(), 0,
                upgraded, friendlyFire, terrainDamage, mech.hasUpgrade(BestMechProgression.FIRE_CONTROL), lock, shot.volley())) return false;
        if (!free && !upgraded) consume(ammo);
        if (!free) mech.spend(cost);
        mech.firedTubes(mech.firedTubes() | (1 << tube));
        return true;
    }

    public void tick() {
        if(mech.level().isClientSide) return;
        if (salvo != null && (!mech.weaponOut() || mech.getControllingPassenger() != salvo.pilot()
                || !podActive() || !missiles.equals(salvo.mode()))) salvo = null;
        if (salvo != null && --delay <= 0) {
            if (!launchTube(salvo, nextTube) || ++nextTube >= 6) salvo = null;
            delay = 2;
        }
        if ((joint()?missileCooldown:cooldown) <= 1 && mech.firedTubes() != 0) mech.firedTubes(0);
        if (missileCooldown>0) missileCooldown--;
        if (railCooldown>0) railCooldown--;
        if (laserInterval > 0) laserInterval--;
        if(cooldown>0) cooldown--; if(droneCooldown>0) droneCooldown--;
        if(!(mech.getControllingPassenger() instanceof Player p) || !active(p,0)) return;
        boolean attack = BestMechDrones.installed(mech, BestMechDrones.Kind.ATTACK);
        boolean defense = BestMechDrones.installed(mech, BestMechDrones.Kind.DEFENSE);
        if(!attack && !defense) return;
        if(!attack || droneCooldown>0 || !mech.ready(3000)) return;
        Vec3 checkOrigin = mech.getEyePosition();
        var targets=mech.level().getEntitiesOfClass(LivingEntity.class,mech.getBoundingBox().inflate(14),e->permitted(p,e) && clearShot(checkOrigin,e,p,null));
        targets.sort(java.util.Comparator.comparingDouble(mech::distanceToSqr));
        if(!targets.isEmpty()) {
            var target = targets.getFirst();
            Vec3 toEnemy = target.getEyePosition().subtract(mech.position());
            double dist = toEnemy.length();
            Vec3 dir = dist > 1e-4 ? toEnemy.scale(1.0 / dist) : p.getLookAngle();
            Vec3 side = dir.cross(new Vec3(0, 1, 0));
            if (side.lengthSqr() > 1e-4) side = side.normalize().scale((mech.tickCount % 2 == 0 ? 1 : -1) * 1.4);
            Vec3 vantage = mech.position().add(dir.scale(Math.min(Math.max(2.5, dist - 2.6), 9.5))).add(side).add(0, Math.max(2.2, target.getBbHeight() + 1.1), 0);
            var drone = BestMechDrones.dispatch(mech, BestMechDrones.Kind.ATTACK, vantage, 28);
            Vec3 fireOrigin = drone != null ? drone.position() : checkOrigin;
            mech.spend(3000);
            droneCooldown=Math.ceilDiv(30, BestMechDrones.count(mech, BestMechDrones.Kind.ATTACK));
            target.hurt(mech.damageSources().playerAttack(p),4);
            beam(fireOrigin, target.getEyePosition());
        }
    }
    public float reduceDamage(DamageSource source,float amount) {
        if(amount<=0 || mech.level().isClientSide || !(source.getEntity() instanceof LivingEntity enemy)) return amount;
        for(var provider:mech.level().getEntitiesOfClass(BestMechEntity.class,mech.getBoundingBox().inflate(8))) {
            var system=provider.combatSystems();
            if(!(provider.getControllingPassenger() instanceof Player p) || !BestMechDrones.installed(provider, BestMechDrones.Kind.DEFENSE) || !system.active(p,2500) || !BestMechSupport.isFriendly(provider,mech) || !system.hostile(p,enemy) || !system.visible(provider.getEyePosition(),mech.getEyePosition())) continue;
            int layers = BestMechDrones.count(provider, BestMechDrones.Kind.DEFENSE);
            for (int i = 0; i < layers && provider.ready(2500); i++) {
                provider.spend(2500);
                amount *= .75f;
            }
            Vec3 toward = enemy.getEyePosition().subtract(mech.position());
            Vec3 dir = toward.lengthSqr() > 1e-4 ? toward.normalize() : new Vec3(0, 0, 1);
            Vec3 guardPos = mech.position().add(dir.scale(2.2)).add(0, mech.getBbHeight() * 0.65, 0);
            var drone = BestMechDrones.dispatch(provider, BestMechDrones.Kind.DEFENSE, guardPos, 24);
            system.beam(drone != null ? drone.position() : provider.getEyePosition(), mech.getEyePosition());
            return amount;
        }
        return amount;
    }
}
