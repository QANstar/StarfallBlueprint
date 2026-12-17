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

/** Server-owned combat, with physical components and cargo ammunition. */
public final class BestMechCombatSystems {
    public static final String STATE = "CombatSystems";
    public static final String MELEE="best_mech_melee_weapon", MACHINE_GUN="best_mech_machine_gun", SNIPER="best_mech_sniper", LASER="best_mech_laser", EXPLOSIVE="best_mech_explosive_launcher";
    public static final String ATTACK_DRONE="best_mech_attack_drone", DEFENSE_DRONE="best_mech_defense_drone";
    public static final String BULLET="best_mech_bullet", SNIPER_ROUND="best_mech_sniper_round", EXPLOSIVE_ROUND="best_mech_explosive_round";
    private static final List<String> WEAPONS=List.of(MELEE,MACHINE_GUN,SNIPER,LASER,EXPLOSIVE);
    private final BestMechEntity mech;
    private String weapon="", drone="";
    private BestMissileMode missiles = BestMissileMode.decode(0);
    public BestMissileMode missiles() { return missiles; }
    public void cycleMissiles(Player pilot, boolean ammo) {
        if (!mech.weaponOut() || !EXPLOSIVE.equals(weapon()) || mech.level().isClientSide || !mech.isAlive()
                || mech.getControllingPassenger()!=pilot || !mech.qualifiedFor(pilot)) return;
        missiles=missiles.cycle(ammo);
        pilot.displayClientMessage(Component.literal(missiles.label()+"  /  ").append(missiles.round().item().getDescription()),true);
    }
    private int cooldown, droneCooldown, droneCount;
    public int droneCount() { return droneCount; }
    private boolean friendlyFire, terrainDamage;
    public boolean friendlyFire() { return friendlyFire; }
    public boolean terrainDamage() { return terrainDamage; }
    public void setFriendlyFire(boolean enabled) { friendlyFire=enabled; }
    public void setTerrainDamage(boolean enabled) { terrainDamage=enabled; }
    public BestMechCombatSystems(BestMechEntity mech) { this.mech=mech; }
    public String weapon() { return mech.weaponOut() ? mech.visualWeaponKey() : weapon.isEmpty()?LASER:weapon; }
    public String drone() { return drone; }
    public String installedWeaponRaw() { return weapon; }
    public String installedDroneRaw() { return drone; }
    public static String weaponKey(ItemStack stack) {
        if (stack.isEmpty()) return "";
        for (String key : WEAPONS) if (stack.is(CatalogueContent.item(key))) return key;
        return "";
    }
    public static String droneKey(ItemStack stack) {
        if (stack.isEmpty()) return "";
        if (stack.is(CatalogueContent.item(ATTACK_DRONE))) return ATTACK_DRONE;
        if (stack.is(CatalogueContent.item(DEFENSE_DRONE))) return DEFENSE_DRONE;
        return "";
    }
    void setWeaponDirect(String key) {
        weapon = WEAPONS.contains(key) ? key : "";
        mech.syncCombatAppearance(weapon, drone);
    }
    void setDroneDirect(String key, int count) {
        drone = ATTACK_DRONE.equals(key) || DEFENSE_DRONE.equals(key) ? key : "";
        droneCount = drone.isEmpty() ? 0 : Math.clamp(count, 1, BestMechDrones.LIMIT);
        mech.syncCombatAppearance(weapon, drone);
    }
    public int cooldown() { return cooldown; }
    private boolean universal() { return BestMechProgression.UNIVERSAL.equals(mech.platformType()); }
    public void save(CompoundTag root) {
        var t=new CompoundTag();
        t.putString("Weapon",weapon); t.putString("Drone",drone); t.putInt("DroneCount",droneCount);
        t.putInt("Cooldown",cooldown); t.putInt("DroneCooldown",droneCooldown);
        if(missiles.code()!=0) t.putInt("MissileMode",missiles.code());
        if(friendlyFire)t.putBoolean("FriendlyFire",true);
        if(terrainDamage)t.putBoolean("TerrainDamage",true);
        root.put(STATE,t);
    }
    public void load(CompoundTag root) {
        var state = root.getCompound(STATE);
        missiles=BestMissileMode.decode(state.getInt("MissileMode"));
        String savedWeapon = state.getString("Weapon");
        String savedDrone = state.getString("Drone");
        weapon = WEAPONS.contains(savedWeapon) ? savedWeapon : "";
        setDroneDirect(savedDrone, state.getInt("DroneCount"));
        cooldown = Math.clamp(root.contains("WeaponCooldown") ? root.getInt("WeaponCooldown") : state.getInt("Cooldown"), 0, 100);
        droneCooldown = Math.clamp(state.getInt("DroneCooldown"), 0, 100);
        friendlyFire = state.getBoolean("FriendlyFire");
        terrainDamage = state.getBoolean("TerrainDamage");
        mech.syncCombatAppearance(weapon, drone);
    }
    private boolean service(Player p) { return mech.combatCapable() && mech.canEditHardware(p); }
    public boolean install(Player p, InteractionHand hand) {
        ItemStack held=p.getItemInHand(hand);
        // Sneak with a wrench (shears): main hand removes weapon, off hand removes drone.
        if(p.isShiftKeyDown() && held.is(Items.SHEARS)) return remove(p,hand==InteractionHand.OFF_HAND);
        for(String key:List.of(MELEE,MACHINE_GUN,SNIPER,LASER,EXPLOSIVE,ATTACK_DRONE,DEFENSE_DRONE)) {
            if(!held.is(CatalogueContent.item(key))) continue;
            if(!service(p)) { p.displayClientMessage(Component.literal("需要有权限的驾驶员，在机甲附近安装"),true); return true; }
            boolean isDrone=key.equals(ATTACK_DRONE)||key.equals(DEFENSE_DRONE);
            if(isDrone ? !drone.isEmpty() && (!drone.equals(key) || droneCount >= BestMechDrones.LIMIT) : !weapon.isEmpty()) { p.displayClientMessage(Component.literal("对应战斗槽已占用"),true); return true; }
            if(isDrone) setDroneDirect(key,droneCount + 1); else weapon=key;
            mech.syncCombatAppearance(weapon, drone);
            held.shrink(1); p.getInventory().setChanged(); p.displayClientMessage(Component.literal("战斗组件已安装"),true); return true;
        }
        return false;
    }
    public boolean remove(Player p, boolean removeDrone) {
        if(!service(p)) return false; String key=removeDrone?drone:weapon;
        if(key.isEmpty()) return false;
        int slot=p.getInventory().getFreeSlot(); if(slot<0) { p.displayClientMessage(Component.literal("背包需要一个空位"),true); return true; }
        p.getInventory().setItem(slot,CatalogueContent.stack(key,removeDrone ? droneCount : 1)); p.getInventory().setChanged();
        if(removeDrone) setDroneDirect("",0); else weapon="";
        mech.syncCombatAppearance(weapon, drone);
        p.displayClientMessage(Component.literal("战斗组件已卸载"),true); return true;
    }
    /** Conservative faction rule: no player, pet, passenger, team ally or neutral creature is ever a target. */
    public boolean hostile(Player p, LivingEntity e) {
        if(e==mech || e==p || !e.isAlive() || e.isSpectator() || e instanceof Player || e instanceof TamableAnimal || e.getVehicle()==mech || mech.isAlliedTo(e) || p.isAlliedTo(e)) return false;
        return e instanceof Monster || e instanceof Mob mob && (mob.getTarget()==p || mob.getTarget()==mech);
    }
    private boolean visible(Vec3 from, Vec3 to) { return mech.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mech)).getType()==HitResult.Type.MISS; }
    /** A drone or blast cannot shoot through another living body. */
    private boolean clearShot(Vec3 from, LivingEntity target, Player pilot, LivingEntity sourceBody) {
        Vec3 to=target.getEyePosition();
        if(!visible(from,to)) return false;
        for(var body:mech.level().getEntitiesOfClass(LivingEntity.class,new AABB(from,to).inflate(.3),e->e!=mech && e!=pilot && e!=target && e!=sourceBody && e.isAlive()))
            if(body.getBoundingBox().inflate(.1).clip(from,to).isPresent()) return false;
        return true;
    }
    private boolean permitted(Player p, LivingEntity e) { return hostile(p,e) && mech.level().getWorldBorder().isWithinBounds(e.blockPosition()) && mech.level().mayInteract(p,e.blockPosition()); }
    boolean damageAllowed(Player p, LivingEntity e, boolean unrestricted) {
        return e.level()==mech.level() && e!=mech && e!=p && !e.isPassengerOfSameVehicle(mech)
                && e.isAlive() && !e.isSpectator() && !e.isInvulnerable()
                && (!(e instanceof Player other) || !other.isCreative() && p.canHarmPlayer(other))
                && (hostile(p,e) || unrestricted && friendlyFire && mech.hasUpgrade(BestMechProgression.TIANPU))
                && mech.level().hasChunkAt(e.blockPosition()) && mech.level().getWorldBorder().isWithinBounds(e.blockPosition())
                && mech.level().mayInteract(p,e.blockPosition());
    }
    private double rangedReach() {
        return mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || mech.hasUpgrade(BestMechProgression.TIANPU) ? 64 : 40;
    }
    public java.util.List<LivingEntity> cruiseTargets(Player pilot) {
        if (pilot==null || !missiles.cruise() || !mech.weaponOut() || !EXPLOSIVE.equals(weapon())) return java.util.List.of();
        Vec3 eye=pilot.getEyePosition(), look=pilot.getLookAngle();
        double reach=rangedReach();
        var targets=mech.level().getEntitiesOfClass(LivingEntity.class,new AABB(eye,eye).inflate(reach),e->{
            Vec3 center=e.getBoundingBox().getCenter(), delta=center.subtract(eye);
            return delta.lengthSqr()<=reach*reach && delta.normalize().dot(look)>=.8660254
                    && !e.isInvisibleTo(pilot) && damageAllowed(pilot,e,true)
                    && BestMechMissile.chunksLoaded(mech.level(),eye,center) && visible(eye,center);
        });
        targets.sort(java.util.Comparator.<LivingEntity>comparingDouble(e -> -e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look))
                .thenComparingDouble(e -> e.distanceToSqr(eye)).thenComparingInt(LivingEntity::getId));
        return targets;
    }
    private boolean active(Player p,int cost) { return !mech.level().isClientSide && mech.combatCapable() && mech.getControllingPassenger()==p && mech.qualifiedFor(p) && mech.ready(cost) && mech.level().mayInteract(p,mech.blockPosition()); }
    public static String ammunition(String w) { return MACHINE_GUN.equals(w)?BULLET:SNIPER.equals(w)?SNIPER_ROUND:EXPLOSIVE.equals(w)?EXPLOSIVE_ROUND:""; }
    public int currentAmmoCount() {
        if(!mech.combatCapable() || mech.hasUpgrade(BestMechProgression.TIANPU)) return -1;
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
    public boolean fire(Player p) { return fire(p, false, false); }
    public boolean fire(Player p, boolean altFire, boolean aimed) {
        String w = weapon();
        boolean laser = LASER.equals(w), tianpu = mech.hasUpgrade(BestMechProgression.TIANPU), sustained = mech.hasUpgrade(BestMechProgression.SUSTAINED_FIRE);
        boolean creative = p.isCreative();

        // Sniper right-click alone is ADS zoom (handled client-side + boosts left-click shot).
        if (SNIPER.equals(w) && altFire) return false;

        // Continuous laser beam on right-click hold (every 3 ticks).
        if (laser && altFire) {
            int beamCost = creative ? 0 : tianpu ? 200 : 3000;
            if (cooldown > 0 || !active(p, beamCost)) return false;
            Vec3 eye = p.getEyePosition();
            double range = mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || tianpu ? 56 : 38;
            Vec3 end = eye.add(p.getLookAngle().scale(range));
            var block = mech.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
            LivingEntity target = null;
            double nearest = eye.distanceToSqr(end);
            Vec3 impact = end;
            for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(.35), e -> e != mech && e != p && e.isAlive())) {
                var hit = e.getBoundingBox().inflate(.15).clip(eye, end);
                if (hit.isPresent() && eye.distanceToSqr(hit.get()) < nearest) {
                    nearest = eye.distanceToSqr(hit.get());
                    target = e;
                    impact = hit.get();
                }
            }
            if (!tianpu && target != null && !permitted(p, target)) return false;
            if (!creative) mech.spendSystems(beamCost, tianpu ? 0 : sustained ? 5 : 9, 0);
            cooldown = 3;
            if (target != null && damageAllowed(p, target, tianpu)) {
                target.invulnerableTime = 0;
                target.hurt(mech.damageSources().playerAttack(p), tianpu ? 11f : 7f);
            }
            shotEffect(LASER, p, impact, true);
            return true;
        }

        // Melee heavy arc cleave on right-click.
        if (MELEE.equals(w) && altFire) {
            int cleaveCost = creative ? 0 : tianpu ? 600 : 3000;
            if (cooldown > 0 || !active(p, cleaveCost)) return false;
            Vec3 origin = muzzlePosition(p, MELEE);
            Vec3 look = p.getLookAngle().normalize();
            double reach = tianpu ? 8.5 : 7.5;
            if (!creative) mech.spendSystems(cleaveCost, tianpu ? 0 : 18, tianpu ? 0 : 1);
            cooldown = tianpu ? 20 : 28;
            for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, mech.getBoundingBox().inflate(reach), e -> e != mech && e != p && e.isAlive())) {
                Vec3 toTarget = e.getEyePosition().subtract(p.getEyePosition());
                double dist = toTarget.length();
                if (dist <= reach && dist > 1e-4 && toTarget.normalize().dot(look) > 0.35 && damageAllowed(p, e, tianpu)) {
                    e.hurt(mech.damageSources().playerAttack(p), tianpu ? 30f : 22f);
                    e.push(look.x * 0.65, 0.25, look.z * 0.65);
                }
            }
            shotEffect(MELEE, p, origin.add(look.scale(4.0)), true);
            return true;
        }

        int cost = creative ? 0 : tianpu ? 500 : laser ? 10000 : MELEE.equals(w) ? 1500 : 2000;
        if (cooldown > 0 || !active(p, cost)) return false;
        Vec3 eye = p.getEyePosition();
        double range = MELEE.equals(w) ? (tianpu ? 8.0 : 7.0)
                : SNIPER.equals(w) ? (aimed ? 110 : 80)
                : rangedReach();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        var block = mech.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();

        if (EXPLOSIVE.equals(w)) {
            String ammo = selectedAmmo();
            if (!creative && !tianpu && !hasAmmo(ammo)) { mech.notifyPilot(p, Component.literal("货舱缺少").append(missiles.round().item().getDescription())); return false; }
            if (!(p instanceof net.minecraft.server.level.ServerPlayer server)) return false;
            Vec3 muzzle = muzzlePosition(p, EXPLOSIVE);
            Vec3 aimDir = end.subtract(muzzle);
            if (aimDir.lengthSqr() < 1e-4) aimDir = p.getLookAngle();
            aimDir = aimDir.normalize();
            int count = altFire ? 3 : 1;
            var targets=cruiseTargets(p);
            int fired = 0;
            Vec3 rightAxis = aimDir.cross(new Vec3(0, 1, 0));
            if (rightAxis.lengthSqr() > 1e-6) rightAxis = rightAxis.normalize();
            for (int k = 0; k < count; k++) {
                if (!mech.ready(cost*(fired+1)) || !creative && !tianpu && !hasAmmo(ammo)) break;
                double spread = k == 0 ? 0 : k == 1 ? -.085 : .085;
                Vec3 dir = aimDir.add(rightAxis.scale(spread)).normalize();
                LivingEntity lock=targets.isEmpty()?null:targets.get(k%targets.size());
                if (BestMechMissiles.launch(server, mech, muzzle, dir, range, tianpu, friendlyFire, terrainDamage, mech.hasUpgrade(BestMechProgression.FIRE_CONTROL),lock)) {
                    if (!creative && !tianpu) consume(ammo);
                    fired++;
                }
            }
            if (fired == 0) return false;
            if (!creative) mech.spendSystems(cost * fired, tianpu ? 0 : (altFire ? 55 : 35), tianpu ? 0 : 1);
            cooldown = altFire ? (tianpu ? 32 : 42) : (tianpu ? 24 : 30);
            return true;
        }

        LivingEntity target = null;
        double nearest = eye.distanceToSqr(end);
        Vec3 impact = end;
        // Every living body stops the ray, including friends: shots never tunnel through allies.
        for (var e : mech.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(.3), e -> e != mech && e != p && e.isAlive())) {
            var hit = e.getBoundingBox().inflate(.1).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < nearest) { nearest = eye.distanceToSqr(hit.get()); target = e; impact = hit.get(); }
        }
        if (!tianpu && target != null && !permitted(p, target)) { mech.notifyPilot(p, Component.literal("火控已拦截非敌对目标")); return false; }
        if (!creative && !tianpu && !hasAmmo(ammunition(w))) { mech.notifyPilot(p, Component.literal("货舱缺少对应弹药")); return false; }
        if (!creative && !tianpu) consume(ammunition(w));
        boolean overdriveMg = MACHINE_GUN.equals(w) && altFire;
        int heat = tianpu ? 0 : MELEE.equals(w) ? 10 : overdriveMg ? 42 : laser && !sustained ? 50 : 30;
        if (!creative) mech.spendSystems(cost, heat, tianpu ? 0 : 1);
        cooldown = laser ? (tianpu ? 8 : sustained ? 10 : 14)
                : overdriveMg ? (tianpu ? 2 : 3)
                : MACHINE_GUN.equals(w) ? (tianpu ? 4 : 5)
                : SNIPER.equals(w) ? (tianpu ? 28 : 38)
                : (tianpu ? 14 : 18);
        if (target != null && damageAllowed(p, target, tianpu)) {
            float dmg = switch (w) {
                case MELEE -> tianpu ? 24f : 18f;
                case SNIPER -> aimed ? (tianpu ? 50f : 40f) : (tianpu ? 40f : 32f);
                case MACHINE_GUN -> tianpu ? 9f : 7f;
                default -> tianpu ? 26f : 16f;
            };
            target.hurt(mech.damageSources().playerAttack(p), dmg);
        }
        if (target != null && permitted(p, target) && (mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || tianpu))
            for (var marked : mech.level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(6), e -> permitted(p, e) && visible(mech.getEyePosition(), e.getEyePosition())))
                marked.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 100, 0));
        shotEffect(w, p, impact, false);
        return true;
    }

    private Vec3 muzzlePosition(Player pilot, String weapon) {
        var rig = universal() ? BestMechRig.UNIVERSAL : BestMechRig.COMBAT;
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
        } else if (MACHINE_GUN.equals(weapon)) {
            BlackDogWeapons.beam(level, muzzle, to, 2);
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
    public void tick() {
        if(mech.level().isClientSide) return;
        if(cooldown>0) cooldown--; if(droneCooldown>0) droneCooldown--;
        if(!(mech.getControllingPassenger() instanceof Player p) || !active(p,0)) return;
        boolean attack = BestMechDrones.installed(mech, BestMechDrones.Kind.ATTACK);
        boolean defense = BestMechDrones.installed(mech, BestMechDrones.Kind.DEFENSE);
        if(!attack && !defense) return;
        Vec3 orbit=mech.position().add(Math.cos(mech.tickCount*.12)*1.7,2.7,Math.sin(mech.tickCount*.12)*1.7);
        if(mech.tickCount%3==0) { var level=(ServerLevel)mech.level(); level.sendParticles(ParticleTypes.END_ROD,orbit.x,orbit.y,orbit.z,4,.12,.08,.12,0); if(defense) level.sendParticles(ParticleTypes.WAX_ON,mech.getX(),mech.getY()+1.3,mech.getZ(),5,1,.6,1,0); }
        if(!attack || droneCooldown>0 || !mech.ready(3000) || !visible(mech.getEyePosition(),orbit)) return;
        var targets=mech.level().getEntitiesOfClass(LivingEntity.class,mech.getBoundingBox().inflate(12),e->permitted(p,e) && clearShot(orbit,e,p,null));
        targets.sort(java.util.Comparator.comparingDouble(mech::distanceToSqr));
        if(!targets.isEmpty()) { var target=targets.getFirst(); mech.spendSystems(3000,8,0); droneCooldown=Math.ceilDiv(30, BestMechDrones.count(mech, BestMechDrones.Kind.ATTACK)); target.hurt(mech.damageSources().playerAttack(p),4); beam(orbit,target.getEyePosition()); }
    }
    public float reduceDamage(DamageSource source,float amount) {
        if(amount<=0 || mech.level().isClientSide || !(source.getEntity() instanceof LivingEntity enemy)) return amount;
        for(var provider:mech.level().getEntitiesOfClass(BestMechEntity.class,mech.getBoundingBox().inflate(8))) {
            var system=provider.combatSystems();
            if(!(provider.getControllingPassenger() instanceof Player p) || !BestMechDrones.installed(provider, BestMechDrones.Kind.DEFENSE) || !system.active(p,2500) || !BestMechSupport.isFriendly(provider,mech) || !system.hostile(p,enemy) || !system.visible(provider.getEyePosition(),mech.getEyePosition())) continue;
            int layers = BestMechDrones.count(provider, BestMechDrones.Kind.DEFENSE);
            for (int i = 0; i < layers && provider.ready(2500); i++) {
                provider.spendSystems(2500,5,0);
                amount *= .75f;
            }
            system.beam(provider.getEyePosition(),mech.getEyePosition());
            return amount;
        }
        return amount;
    }
}
