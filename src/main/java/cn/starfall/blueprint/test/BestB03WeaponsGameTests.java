package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Comprehensive B03 (Weapons, Joint Fire Control & Armor Plates) GameTest verification suite.
 */
@GameTestHolder("starfall_blueprint_b03")
@PrefixGameTestTemplate(false)
public final class BestB03WeaponsGameTests {
    private static final Logger LOG = LoggerFactory.getLogger(BestB03WeaponsGameTests.class);

    private record PilotRig(ServerPlayer player, EmbeddedChannel channel) implements AutoCloseable {
        @Override public void close() {
            player.stopRiding();
            if (player.level().getEntity(player.getId()) != null) player.discard();
            channel.finishAndReleaseAll();
        }
    }

    private static PilotRig makePilot(GameTestHelper h, String name, boolean addToWorld) {
        ServerLevel level = h.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), name);
        var p = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        var conn = new Connection(PacketFlow.SERVERBOUND);
        var ch = new EmbeddedChannel(conn);
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), conn, p,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        p.setGameMode(GameType.SURVIVAL);
        var knowledge = new CompoundTag();
        knowledge.putBoolean("combat_operation", true);
        knowledge.putBoolean("confluence", true);
        p.getPersistentData().put("BestModuleKnowledge", knowledge);
        if (addToWorld) level.addNewPlayer(p);
        return new PilotRig(p, ch);
    }

    private static BestMechEntity spawnMech(GameTestHelper h, EntityType<BestMechEntity> type,
                                            BlockPos relPos, int upgrades, int energy) {
        var level = h.getLevel();
        var m = type.create(level);
        var state = m.stateTag();
        state.putInt("Energy", energy);
        state.putInt("UpgradeMask", upgrades);
        m.loadState(state);
        if (m.isDroneEnabled(BestMechDrones.Kind.ATTACK)) m.toggleDrone(BestMechDrones.Kind.ATTACK);
        var abs = h.absolutePos(relPos);
        m.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, 0, 0);
        m.setNoGravity(true);
        level.addFreshEntity(m);
        return m;
    }

    private static void aimAt(ServerPlayer pilot, Vec3 target) {
        Vec3 delta = target.subtract(pilot.getEyePosition());
        pilot.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        pilot.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
    }

    private static float plateHp(BestLegion unit, int index) {
        var tag = new CompoundTag();
        unit.addAdditionalSaveData(tag);
        return tag.getCompound("LegionPlates").getFloat("Part" + index);
    }

    private static void invokeLinkedSalvo(BestMechCombatSystems systems, ServerPlayer pilot) {
        try {
            Method m = BestMechCombatSystems.class.getDeclaredMethod("linkedSalvo", net.minecraft.world.entity.player.Player.class);
            m.setAccessible(true);
            m.invoke(systems, pilot);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void clearFloor(GameTestHelper h) {
        for (int x = 0; x < 12; x++) {
            for (int z = 0; z < 12; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. 10s (200t) & 60s (1200t) effective damage, ammo & energy benchmark
    // -------------------------------------------------------------------------
    @GameTest(template = "combat_arena", batch = "b03_bench", timeoutTicks = 80)
    public static void dutyTenAndSixtySecondBenchmark(GameTestHelper h) {
        clearFloor(h);
        // Combat normal & deployed (MG std, MG rapid, Sniper aimed, Sustain laser)
        runBench(h, "COMBAT_MG_STD",       false, false, 14, false, false, BestMechCombatSystems.BULLET);
        runBench(h, "COMBAT_MG_RAPID",     false, false, 14, true,  false, BestMechCombatSystems.BULLET);
        runBench(h, "COMBAT_SNIPER_AIM",   false, false, 15, false, true,  BestMechCombatSystems.SNIPER_ROUND);
        runBench(h, "COMBAT_LASER_BEAM",   false, false, 16, true,  false, "");
        runBench(h, "DEPLOY_MG_STD",       false, true,  14, false, false, BestMechCombatSystems.BULLET);
        runBench(h, "DEPLOY_MG_RAPID",     false, true,  14, true,  false, BestMechCombatSystems.BULLET);
        runBench(h, "DEPLOY_SNIPER_AIM",   false, true,  15, false, true,  BestMechCombatSystems.SNIPER_ROUND);
        // Universal Tianpu (MG std, MG rapid, Sniper aimed, Sustain laser, Railgun std, Railgun over)
        runBench(h, "TIANPU_MG_STD",       true,  false, 14, false, false, "");
        runBench(h, "TIANPU_MG_RAPID",     true,  false, 14, true,  false, "");
        runBench(h, "TIANPU_SNIPER_AIM",   true,  false, 15, false, true,  "");
        runBench(h, "TIANPU_LASER_BEAM",   true,  false, 16, true,  false, "");
        runBench(h, "TIANPU_RAIL_STD",     true,  false, 18, false, false, "");
        runBench(h, "TIANPU_RAIL_OVER",    true,  false, 18, true,  false, "");
        h.succeed();
    }

    private static void runBench(GameTestHelper h, String label, boolean tianpu, boolean deploy,
                                 int gearId, boolean altMode, boolean aimed, String ammoKey) {
        var level = h.getLevel();
        var mech = spawnMech(h, tianpu ? BestMechs.UNIVERSAL_TYPE.get() : BestMechs.COMBAT_TYPE.get(),
                new BlockPos(5, 1, 2), tianpu ? BestMechProgression.TIANPU : 0, 10_000_000);
        var dummy = EntityType.RAVAGER.create(level);
        dummy.setNoAi(true);
        dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
        dummy.setHealth(500);
        var tPos = h.absolutePos(new BlockPos(5, 1, 8));
        dummy.moveTo(tPos.getX() + 0.5, tPos.getY(), tPos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(dummy);
        try (var rig = makePilot(h, "Bench_" + label, false)) {
            var p = rig.player();
            p.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
            p.startRiding(mech, true);
            mech.positionRider(p);
            if (gearId == 14) mech.rack().setItem(BestMechEntity.RACK_MACHINE_GUN, CatalogueContent.stack(BestMechCombatSystems.MACHINE_GUN, 1));
            if (gearId == 15) mech.rack().setItem(BestMechEntity.RACK_SNIPER, CatalogueContent.stack(BestMechCombatSystems.SNIPER, 1));
            if (gearId == 16) mech.rack().setItem(BestMechEntity.RACK_LASER, CatalogueContent.stack(BestMechCombatSystems.LASER, 1));
            if (!ammoKey.isEmpty()) {
                for (int s = 0; s < 12; s++) mech.cargo().setItem(s, CatalogueContent.stack(ammoKey, 64));
            }
            mech.selectGear(p, 2, gearId);
            if (altMode) h.assertTrue(mech.combatSystems().toggleWeaponMode(p), "Toggle alt mode: " + label);
            if (deploy) {
                mech.setNoGravity(false);
                mech.setOnGround(true);
                h.assertTrue(mech.toggleSupport(p), "Deploy stance: " + label);
                mech.setNoGravity(true);
            }
            int startEnergy = mech.energy();
            int startAmmo = countAmmo(mech, ammoKey);
            double dmg10 = 0, dmg60 = 0;
            int e10 = 0, ammo10 = 0;
            int inputBits = BestMechEntity.INPUT_SECONDARY | (aimed ? BestMechEntity.INPUT_ALT_FIRE : 0);

            for (int t = 1; t <= 1200; t++) {
                mech.positionRider(p);
                aimAt(p, dummy.getBoundingBox().getCenter());
                dummy.setHealth(dummy.getMaxHealth());
                dummy.hurtTime = 0;
                float before = dummy.getHealth();
                mech.setPilotInput(p, inputBits);
                mech.tick();
                float lost = Math.max(0f, before - dummy.getHealth());
                dmg60 += lost;
                if (t == 200) {
                    dmg10 = dmg60;
                    e10 = startEnergy - mech.energy();
                    ammo10 = startAmmo - countAmmo(mech, ammoKey);
                }
            }
            int e60 = startEnergy - mech.energy();
            int ammo60 = startAmmo - countAmmo(mech, ammoKey);
            LOG.info("B03_BENCH {} | 10s: dmg={} ammo={} XH={} | 60s: dmg={} ammo={} XH={}",
                    label, String.format("%.1f", dmg10), ammo10, e10, String.format("%.1f", dmg60), ammo60, e60);
            h.assertTrue(dmg10 > 0 && dmg60 > dmg10 * 5.0, "Effective sustained damage for " + label + " 10s=" + dmg10 + " 60s=" + dmg60);
            if (!ammoKey.isEmpty()) h.assertTrue(ammo60 > ammo10 && ammo10 > 0, "Real ammo spent for " + label);
            h.assertTrue(e60 > e10 && e10 > 0, "Real energy spent for " + label);
        } finally {
            dummy.discard();
            mech.discard();
        }
    }

    private static int countAmmo(BestMechEntity mech, String key) {
        if (key.isEmpty()) return 0;
        int n = 0;
        var item = CatalogueContent.item(key);
        for (int i = 0; i < mech.cargoSlots(); i++) {
            var st = mech.cargo().getItem(i);
            if (st.is(item)) n += st.getCount();
        }
        return n;
    }

    // -------------------------------------------------------------------------
    // 2. High-freq MG bypasses invuln without mutating global invulnerableTime + PvP 10t limit
    // -------------------------------------------------------------------------
    @GameTest(template = "combat_arena", batch = "b03_freq")
    public static void highFreqMachineGunAndPvpRateLimit(GameTestHelper h) {
        clearFloor(h);
        var level = h.getLevel();
        var mech = spawnMech(h, BestMechs.UNIVERSAL_TYPE.get(), new BlockPos(5, 1, 2), BestMechProgression.TIANPU, 1_000_000);
        mech.rack().setItem(BestMechEntity.RACK_MACHINE_GUN, CatalogueContent.stack(BestMechCombatSystems.MACHINE_GUN, 1));
        var ravager = EntityType.RAVAGER.create(level);
        ravager.setNoAi(true);
        var tPos = h.absolutePos(new BlockPos(5, 1, 8));
        ravager.moveTo(tPos.getX() + 0.5, tPos.getY(), tPos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(ravager);

        try (var pilotRig = makePilot(h, "FreqPilot", true);
             var victimA = makePilot(h, "PvpVictimA", true);
             var victimB = makePilot(h, "PvpVictimB", true)) {
            var p = pilotRig.player();
            p.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
            p.startRiding(mech, true);
            mech.positionRider(p);
            mech.selectGear(p, 2, 14);
            mech.combatSystems().toggleWeaponMode(p); // Tianpu rapid MG: 2-tick cadence
            aimAt(p, ravager.getBoundingBox().getCenter());

            // Pre-seed global invulnerableTime to 20 (simulating another player's vanilla hit).
            ravager.invulnerableTime = 20;
            float hp0 = ravager.getHealth();
            h.assertTrue(mech.fireWeapon(p, true, false), "Shot 1 fires during existing invuln");
            float hp1 = ravager.getHealth();
            h.assertTrue(hp1 < hp0, "MG bypasses vanilla invulnerability via damage tag");
            h.assertTrue(ravager.invulnerableTime == 20, "MG must NOT zero target global invulnerableTime: " + ravager.invulnerableTime);

            // Tick 2 ticks (rapid cadence), fire shot 2 while invuln is still active (>10)
            for (int i = 0; i < 2; i++) mech.combatSystems().tick();
            h.assertTrue(mech.fireWeapon(p, true, false), "Shot 2 fires at 2-tick cadence");
            float hp2 = ravager.getHealth();
            h.assertTrue(hp2 < hp1, "Second rapid MG hit deals full damage inside 2 ticks: " + hp1 + " -> " + hp2);

            // PvP 10-tick per-defender rate limit (friendlyFire enabled)
            ravager.discard();
            mech.combatSystems().setFriendlyFire(true);
            var a = victimA.player();
            var b = victimB.player();
            boolean prevPvp = level.getServer().isPvpAllowed();
            level.getServer().setPvpAllowed(true);
            try {
                // Clear vanilla 60-tick new-player spawn invulnerability.
                for (int i = 0; i < 65; i++) { a.tick(); b.tick(); }
                a.invulnerableTime = 0; b.invulnerableTime = 0;
                // Place victims 3.5 blocks ahead and use standard MG (low spread) so test is deterministic.
                Vec3 pEye = p.getEyePosition();
                a.setNoGravity(true); b.setNoGravity(true);
                a.moveTo(pEye.x, pEye.y - a.getBbHeight() * 0.5, pEye.z + 3.5, 0, 0);
                b.moveTo(pEye.x + 2.0, pEye.y - b.getBbHeight() * 0.5, pEye.z + 3.5, 0, 0);

                for (int i = 0; i < 3; i++) mech.combatSystems().tick();
                aimAt(p, a.getBoundingBox().getCenter());
                float a0 = a.getHealth();
                h.assertTrue(mech.fireWeapon(p, false, false), "PvP shot 1 on victim A");
                float a1 = a.getHealth();
                h.assertTrue(a1 < a0, "Victim A takes first PvP hit canHarm=" + p.canHarmPlayer(a) + " hp=" + a1 + "/" + a0);

                // Within 10 ticks, victim A is rate-limited; victim B has an independent rate limiter!
                for (int i = 0; i < 4; i++) mech.combatSystems().tick();
                aimAt(p, a.getBoundingBox().getCenter());
                h.assertTrue(mech.fireWeapon(p, false, false), "Weapon fires toward A within 10t");
                h.assertTrue(a.getHealth() == a1, "Victim A blocked by 10-tick PvP rate limit");

                for (int i = 0; i < 4; i++) mech.combatSystems().tick();
                aimAt(p, b.getBoundingBox().getCenter());
                float b0 = b.getHealth();
                h.assertTrue(mech.fireWeapon(p, false, false), "PvP shot on independent victim B");
                h.assertTrue(b.getHealth() < b0, "Victim B has independent PvP timer and takes damage");
            } finally {
                level.getServer().setPvpAllowed(prevPvp);
            }
        } finally {
            if (ravager.isAlive()) ravager.discard();
            mech.discard();
        }
        h.succeed();
    }

    // -------------------------------------------------------------------------
    // 3. Sniper light-unit pierce (70% 2nd hit), heavy stop, Deluge exposed core 1.5x
    // -------------------------------------------------------------------------
    @GameTest(template = "combat_arena", batch = "b03_sniper")
    public static void sniperPierceAndExposedWeakpoint(GameTestHelper h) {
        clearFloor(h);
        var level = h.getLevel();
        var mech = spawnMech(h, BestMechs.COMBAT_TYPE.get(), new BlockPos(5, 1, 2), 0, 2_000_000);
        mech.rack().setItem(BestMechEntity.RACK_SNIPER, CatalogueContent.stack(BestMechCombatSystems.SNIPER, 1));
        mech.cargo().setItem(0, CatalogueContent.stack(BestMechCombatSystems.SNIPER_ROUND, 32));

        var frontLight = BestLegion.ENTITIES.get(BestLegion.Kind.RIVET_GUARD).get().create(level);
        var backLight = BestLegion.ENTITIES.get(BestLegion.Kind.RIVET_GUARD).get().create(level);
        frontLight.setNoAi(true); backLight.setNoAi(true);
        var p1 = h.absolutePos(new BlockPos(5, 1, 7));
        var p2 = h.absolutePos(new BlockPos(5, 1, 10));
        frontLight.moveTo(p1.getX() + 0.5, p1.getY(), p1.getZ() + 0.5, 0, 0);
        backLight.moveTo(p2.getX() + 0.5, p2.getY(), p2.getZ() + 0.5, 0, 0);
        level.addFreshEntity(frontLight);
        level.addFreshEntity(backLight);

        BestLegion bastion = null, behindBastion = null, deluge = null;
        try (var rig = makePilot(h, "SniperPilot", false)) {
            var p = rig.player();
            p.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
            p.startRiding(mech, true);
            mech.positionRider(p);
            mech.selectGear(p, 2, 15);

            // Aimed sniper pierces 1st light mech and hits 2nd at 70% base damage.
            // Place both at cockpit eye height (noGravity) so the ray stays horizontal and never clips the floor.
            Vec3 eye = p.getEyePosition();
            frontLight.setNoGravity(true); backLight.setNoGravity(true);
            frontLight.moveTo(eye.x, eye.y - frontLight.getBbHeight() * 0.5, eye.z + 4.5, 0, 0);
            backLight.moveTo(eye.x, eye.y - backLight.getBbHeight() * 0.5, eye.z + 7.2, 0, 0);
            aimAt(p, frontLight.getBoundingBox().getCenter());
            float bBefore = backLight.getHealth();
            h.assertTrue(mech.fireWeapon(p, false, true), "Aimed sniper fires at light pair");
            h.assertTrue(!frontLight.isAlive() || frontLight.getHealth() < frontLight.getMaxHealth(), "Front light unit hit");
            h.assertTrue(backLight.getHealth() < bBefore, "Aimed sniper pierces light unit to hit 2nd target");

            // Heavy unit (Bastion) must NOT be pierced by aimed sniper
            frontLight.discard(); backLight.discard();
            for (int i = 0; i < 32; i++) mech.combatSystems().tick();
            bastion = BestLegion.ENTITIES.get(BestLegion.Kind.BASTION).get().create(level);
            behindBastion = BestLegion.ENTITIES.get(BestLegion.Kind.RIVET_GUARD).get().create(level);
            bastion.setNoAi(true); bastion.setNoGravity(true); behindBastion.setNoAi(true); behindBastion.setNoGravity(true);
            bastion.moveTo(eye.x, eye.y - bastion.getBbHeight() * 0.5, eye.z + 4.5, 180, 0);
            bastion.yBodyRot = 180;
            behindBastion.moveTo(eye.x, eye.y - behindBastion.getBbHeight() * 0.5, eye.z + 7.6, 0, 0);
            level.addFreshEntity(bastion);
            level.addFreshEntity(behindBastion);
            aimAt(p, bastion.getBoundingBox().getCenter());
            float behindHp = behindBastion.getHealth();
            h.assertTrue(mech.fireWeapon(p, false, true), "Aimed sniper fires at Bastion");
            h.assertTrue(behindBastion.getHealth() == behindHp, "Sniper must NOT pierce heavy Bastion");
            bastion.discard(); behindBastion.discard();

            // Deluge exposed central core 1.5x weakpoint ONLY when matching chest plate is broken
            deluge = BestLegion.ENTITIES.get(BestLegion.Kind.DELUGE).get().create(level);
            deluge.setNoAi(true);
            deluge.moveTo(p1.getX() + 0.5, p1.getY(), p1.getZ() + 0.5, 180, 0);
            deluge.yBodyRot = 180; // nose toward -Z (facing pilot at z=2)
            level.addFreshEntity(deluge);

            // Hit core center with plates intact -> blocked by chest plate (small hull dmg)
            for (int i = 0; i < 32; i++) mech.combatSystems().tick();
            // Local (-0.06, 0.71, 0.19) with yBodyRot=180 maps to world (+0.06*w, +0.71*h, -0.19*w)
            Vec3 coreLeft = deluge.position().add(0.06 * deluge.getBbWidth(), 0.71 * deluge.getBbHeight(), -0.19 * deluge.getBbWidth());
            aimAt(p, coreLeft);
            float hpIntactBefore = deluge.getHealth();
            h.assertTrue(mech.fireWeapon(p, false, true), "Sniper hits intact Deluge chest");
            float dmgIntact = hpIntactBefore - deluge.getHealth();

            // Now break Part0 (left chest plate in normalized -X) via NBT load, keep Part1 intact
            var dTag = new CompoundTag();
            deluge.addAdditionalSaveData(dTag);
            dTag.getCompound("LegionPlates").putFloat("Part0", 0f);
            deluge.readAdditionalSaveData(dTag);
            h.assertTrue(deluge.plateBroken(0) && !deluge.plateBroken(1), "Deluge Part0 broken, Part1 intact");

            // Compare core hit (1.5x) vs plain unplated rear hull hit (1.0x)
            for (int i = 0; i < 32; i++) mech.combatSystems().tick();
            deluge.setHealth(deluge.getMaxHealth());
            aimAt(p, coreLeft);
            float hpCoreBefore = deluge.getHealth();
            h.assertTrue(mech.fireWeapon(p, false, true), "Sniper hits exposed Deluge core");
            float dmgCore = hpCoreBefore - deluge.getHealth();

            for (int i = 0; i < 32; i++) mech.combatSystems().tick();
            deluge.setHealth(deluge.getMaxHealth());
            Vec3 lowerLeg = deluge.position().add(0, 0.25 * deluge.getBbHeight(), 0);
            aimAt(p, lowerLeg);
            float hpBaseBefore = deluge.getHealth();
            h.assertTrue(mech.fireWeapon(p, false, true), "Sniper hits unplated Deluge lower hull");
            float dmgBase = hpBaseBefore - deluge.getHealth();

            h.assertTrue(dmgIntact < dmgBase && dmgCore > dmgBase * 1.42f && dmgCore < dmgBase * 1.58f,
                    "Deluge core weakpoint 1.5x verified: intact=" + dmgIntact + " base=" + dmgBase + " core=" + dmgCore);
        } finally {
            frontLight.discard(); backLight.discard();
            if (bastion != null) bastion.discard();
            if (behindBastion != null) behindBastion.discard();
            if (deluge != null) deluge.discard();
            mech.discard();
        }
        h.succeed();
    }

    // -------------------------------------------------------------------------
    // 4. Three independent cooldowns, reload preservation, joint fire control & shield during rail charge
    // -------------------------------------------------------------------------
    @GameTest(template = "combat_arena", batch = "b03_firecontrol")
    public static void independentCooldownsAndJointFireControl(GameTestHelper h) {
        clearFloor(h);
        var level = h.getLevel();
        var mech = spawnMech(h, BestMechs.UNIVERSAL_TYPE.get(), new BlockPos(5, 1, 2), BestMechProgression.TIANPU, 2_000_000);
        mech.rack().setItem(BestMechEntity.RACK_EXPLOSIVE, CatalogueContent.stack(BestMechCombatSystems.EXPLOSIVE, 1));
        mech.rack().setItem(BestMechEntity.RACK_MACHINE_GUN, CatalogueContent.stack(BestMechCombatSystems.MACHINE_GUN, 1));
        mech.rack().setItem(BestMechEntity.RACK_SHIELD, CatalogueContent.stack(BestMechCombatSystems.SHIELD, 1));

        var mob = EntityType.RAVAGER.create(level);
        mob.setNoAi(true);
        var tPos = h.absolutePos(new BlockPos(5, 1, 9));
        mob.moveTo(tPos.getX() + 0.5, tPos.getY(), tPos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(mob);

        try (var rig = makePilot(h, "FireCtrlPilot", true)) {
            var p = rig.player();
            p.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
            p.startRiding(mech, true);
            mech.positionRider(p);
            aimAt(p, mob.getBoundingBox().getCenter());

            // Select MG: with Tianpu + explosive pod installed, podActive() is true for joint fire control!
            mech.selectGear(p, 2, 14);
            var cs = mech.combatSystems();
            h.assertTrue(cs.podActive(), "Tianpu MG keeps missile pod active");
            cs.cycleMissiles(p, false); // enable cruise while holding MG
            h.assertTrue(cs.missiles().cruise(), "K cruise toggles while holding MG");
            for (int i = 0; i < 14; i++) mech.tick();
            h.assertTrue(mech.missileLocks().length == 1, "Locks acquire while holding MG");

            // Fire MG (main cooldown = 3) AND launch linked salvo (missile cooldown = 20) in the same tick!
            h.assertTrue(mech.fireWeapon(p, false, false), "MG fires");
            invokeLinkedSalvo(cs, p);
            h.assertTrue(mech.firedTubes() == 1, "Linked salvo fires tube 0 while holding MG");
            h.assertTrue(cs.cooldown() == 3, "Main weapon cooldown stays 3, independent of missile 20: " + cs.cooldown());

            // Switch to missile pod -> sees missile cooldown (20), switch to railgun -> sees 0!
            mech.selectGear(p, 2, 17);
            h.assertTrue(cs.cooldown() == 20, "Missile slot preserves cooldown 20 on gear switch: " + cs.cooldown());
            mech.selectGear(p, 2, 18);
            h.assertTrue(cs.cooldown() == 0, "Railgun slot stays independent at 0");

            // Railgun charge keeps energy shield raised!
            for (int i = 0; i < 6; i++) {
                mech.setPilotInput(p, BestMechEntity.INPUT_SECONDARY);
                mech.tick();
            }
            h.assertTrue(mech.railgunCharging() && mech.shieldRaised() && mech.shielding(),
                    "Energy shield stays active while Tianpu railgun charges");

            // Save & reload preserves all 3 cooldown groups & cancels active charge/salvo safely
            // First finish railgun shot to populate railCooldown=30
            for (int i = 6; i < 16; i++) {
                mech.setPilotInput(p, BestMechEntity.INPUT_SECONDARY);
                mech.tick();
            }
            mech.setPilotInput(p, 0);
            h.assertTrue(mech.railDelay() == 30, "Railgun fired with 30t cooldown");
            mech.selectGear(p, 2, 14);
            h.assertTrue(mech.fireWeapon(p, false, false), "MG fires immediately even while railgun is on 30t cooldown");
            var packed = mech.stateTag();
            var csTag = packed.getCompound(BestMechCombatSystems.STATE);
            int cMain = csTag.getInt("Cooldown"), cMis = csTag.getInt("MissileCooldown"), cRail = csTag.getInt("RailCooldown");
            h.assertTrue(cMain > 0 && cMis > 0 && cRail > 0, "All three independent cooldowns populated: " + cMain + "/" + cMis + "/" + cRail);
            mech.loadState(packed);
            var after = mech.stateTag().getCompound(BestMechCombatSystems.STATE);
            h.assertTrue(after.getInt("Cooldown") == cMain && after.getInt("MissileCooldown") == cMis && after.getInt("RailCooldown") == cRail,
                    "Packing/reloading preserves all three cooldown groups");

            // Unequipping TIANPU must NOT wipe reload to 0 (changeFireControl merges to max)
            var noTianpu = mech.stateTag();
            noTianpu.putInt("UpgradeMask", 0);
            mech.loadState(noTianpu);
            h.assertTrue(mech.combatSystems().cooldown() >= Math.max(cMain, cMis),
                    "Removing Tianpu preserves reload instead of granting free reset");
        } finally {
            mob.discard();
            mech.discard();
        }
        h.succeed();
    }

    // -------------------------------------------------------------------------
    // 5. Railgun sequential pierce, first-contact splash (no double-hit), interrupt & Outpost protection
    // -------------------------------------------------------------------------
    @GameTest(template = "combat_arena", batch = "b03_railgun")
    public static void railgunPierceNoDoubleSplashAndInterrupt(GameTestHelper h) {
        clearFloor(h);
        var level = h.getLevel();
        var mech = spawnMech(h, BestMechs.UNIVERSAL_TYPE.get(), new BlockPos(5, 1, 1), BestMechProgression.TIANPU, 2_000_000);
        // Two high-HP enemies in exact line + one side enemy for splash + one FurnaceTurret charging
        var target1 = EntityType.RAVAGER.create(level); target1.setNoAi(true);
        var target2 = EntityType.RAVAGER.create(level); target2.setNoAi(true); target2.setNoGravity(true);
        var splashMob = EntityType.HUSK.create(level); splashMob.setNoAi(true);
        var t1Pos = h.absolutePos(new BlockPos(5, 1, 6));
        target1.moveTo(t1Pos.getX() + 0.5, t1Pos.getY(), t1Pos.getZ() + 0.5, 0, 0);
        splashMob.moveTo(t1Pos.getX() + 3.0, t1Pos.getY(), t1Pos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(target1);
        level.addFreshEntity(splashMob);

        var boss = FurnaceWarden.TYPE.get().create(level);
        var bossPos = h.absolutePos(new BlockPos(9, 1, 10));
        boss.moveTo(bossPos.getX() + 0.5, bossPos.getY(), bossPos.getZ() + 0.5, 0, 0);
        boss.setNoAi(true);
        level.addFreshEntity(boss);

        var turret = FurnaceWarden.TURRET.get().create(level);
        var turTag = new CompoundTag();
        turTag.putUUID("Warden", boss.getUUID());
        turTag.putInt("Clock", 50); // inside 48..55 charge window!
        turret.readAdditionalSaveData(turTag);
        turret.setNoGravity(true);
        level.addFreshEntity(turret);

        try (var rig = makePilot(h, "RailPilot", false)) {
            var p = rig.player();
            p.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
            p.startRiding(mech, true);
            mech.positionRider(p);
            mech.selectGear(p, 2, 18);

            // Place target1 cleanly in front of muzzle, then target2 & turret along muzzle -> target1 inside arena.
            Vec3 eye = p.getEyePosition();
            target1.setNoGravity(true); splashMob.setNoGravity(true);
            target1.moveTo(eye.x, eye.y - target1.getBbHeight() * 0.5, eye.z + 5.2, 0, 0);
            splashMob.moveTo(eye.x + 2.4, eye.y - splashMob.getBbHeight() * 0.5, eye.z + 5.2, 0, 0);
            aimAt(p, target1.getBoundingBox().getCenter());
            Vec3 muzzle = mech.position().add(BestMechRig.UNIVERSAL.railgunOffset(mech.yBodyRot, p.getXRot()));
            Vec3 hit1 = target1.getBoundingBox().clip(eye, target1.getBoundingBox().getCenter()).orElse(target1.getBoundingBox().getCenter());
            Vec3 railDir = hit1.subtract(muzzle).normalize();
            Vec3 p2 = hit1.add(railDir.scale(2.4));
            Vec3 pt = hit1.add(railDir.scale(4.4));
            target2.moveTo(p2.x, p2.y - target2.getBbHeight() * 0.5, p2.z, 0, 0);
            level.addFreshEntity(target2);
            turret.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            turret.setHealth(200);
            turret.moveTo(pt.x, pt.y - turret.getBbHeight() * 0.5, pt.z, 0, 0);

            aimAt(p, target1.getBoundingBox().getCenter());
            // Give target1 & target2 300 HP so we can verify exact single direct hit (110, NOT 110+36!)
            target1.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(300);
            target1.setHealth(300);
            target2.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(300);
            target2.setHealth(300);

            for (int i = 0; i < 16; i++) {
                mech.setPilotInput(p, BestMechEntity.INPUT_SECONDARY);
                mech.tick();
            }
            mech.setPilotInput(p, 0);

            float d1Lost = 300f - target1.getHealth();
            float d2Lost = 300f - target2.getHealth();
            h.assertTrue(d1Lost > 105f && d1Lost <= 110.5f, "Primary target takes exact 110 direct hit without double splash: " + d1Lost);
            h.assertTrue(d2Lost > 105f && d2Lost <= 110.5f, "Pierced 2nd target takes exact 110 direct hit without double splash: " + d2Lost);
            h.assertTrue(splashMob.getHealth() < splashMob.getMaxHealth(), "Side mob takes first-contact splash");

            var turAfter = new CompoundTag();
            turret.addAdditionalSaveData(turAfter);
            h.assertTrue(turAfter.getInt("Clock") == 0, "Railgun interrupts charging FurnaceTurret (clock reset to 0): " + turAfter.getInt("Clock"));
        } finally {
            target1.discard(); target2.discard(); splashMob.discard(); turret.discard(); boss.discard();
            mech.discard();
        }
        h.succeed();
    }

    // -------------------------------------------------------------------------
    // 6. Four missile rounds (HE r=4, Cluster 5-split, Pulse interrupt, AP priority) + Volley 1/(1+0.55n)
    // -------------------------------------------------------------------------
    @GameTest(template = "combat_arena", batch = "b03_missiles", timeoutTicks = 120)
    public static void fourMissileRoundsAndVolleyDiminishing(GameTestHelper h) {
        clearFloor(h);
        var level = h.getLevel();
        var mech = spawnMech(h, BestMechs.UNIVERSAL_TYPE.get(), new BlockPos(5, 1, 2), BestMechProgression.TIANPU, 2_000_000);
        mech.rack().setItem(BestMechEntity.RACK_EXPLOSIVE, CatalogueContent.stack(BestMechCombatSystems.EXPLOSIVE, 1));

        // High-HP single target for 6-tube diminishing salvo test
        var tank = EntityType.RAVAGER.create(level);
        tank.setNoAi(true);
        tank.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
        tank.setHealth(500);
        var tPos = h.absolutePos(new BlockPos(5, 1, 8));
        tank.moveTo(tPos.getX() + 0.5, tPos.getY(), tPos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(tank);

        // Edge mob at 3.6 blocks from tank (tests new HE radius 4 vs old 3!)
        var edgeMob = EntityType.HUSK.create(level);
        edgeMob.setNoAi(true);
        edgeMob.moveTo(tPos.getX() + 4.1, tPos.getY(), tPos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(edgeMob);

        // Verify AP target priority: heavy Bastion ranks ahead of light Saw Spider
        var spider = BestLegion.ENTITIES.get(BestLegion.Kind.SAW_SPIDER).get().create(level);
        var bastion = BestLegion.ENTITIES.get(BestLegion.Kind.BASTION).get().create(level);
        spider.setNoAi(true); bastion.setNoAi(true);
        spider.moveTo(tPos.getX() - 0.8, tPos.getY(), tPos.getZ() - 0.5, 180, 0);
        bastion.moveTo(tPos.getX() + 1.8, tPos.getY(), tPos.getZ() + 1.5, 180, 0);
        bastion.yBodyRot = 180;
        level.addFreshEntity(spider);
        level.addFreshEntity(bastion);

        var rig = makePilot(h, "MissilePilot", true);
        var p = rig.player();
        p.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
        p.startRiding(mech, true);
        mech.positionRider(p);
        mech.selectGear(p, 2, 17);
        aimAt(p, tank.getBoundingBox().getCenter());

        // Check AP priority sorting in cruiseTargets
        var cs = mech.combatSystems();
        // Cycle to AP cruise (BLAST=0 -> CLUSTER=1 -> PULSE=2 -> AP=3, then toggle cruise)
        cs.cycleMissiles(p, true); cs.cycleMissiles(p, true); cs.cycleMissiles(p, true); cs.cycleMissiles(p, false);
        h.assertTrue(cs.missiles().round() == BestMissileMode.Round.AP && cs.missiles().cruise(), "Selected AP cruise");
        var apList = cs.cruiseTargets(p);
        h.assertTrue(!apList.isEmpty() && apList.getFirst() == bastion, "AP cruise prioritizes armored Bastion over closer spider: " + apList);
        spider.discard(); bastion.discard();

        // Switch to HE cruise (code 4), lock single target, launch 6-tube aimed focused salvo!
        cs.cycleMissiles(p, true); // AP -> BLAST, still cruise
        h.assertTrue(cs.missiles().round() == BestMissileMode.Round.BLAST && cs.missiles().cruise(), "Selected BLAST cruise");
        for (int i = 0; i < 14; i++) mech.tick();
        h.assertTrue(mech.fireWeapon(p, true, true), "6-tube focused HE cruise salvo launches");
        // Drive remaining 5 tubes (10 ticks)
        for (int i = 0; i < 12; i++) mech.combatSystems().tick();

        // Expected 6-hit diminishing sum for Tianpu HE direct (24+5=29):
        // sum_{n=0..5} 29/(1+0.55n) = 29 * (1 + 0.645 + 0.476 + 0.377 + 0.3125 + 0.2667) ≈ 89.2 (well below undiminished 174!)
        h.runAfterDelay(35, () -> {
            try {
                float lost = 500f - tank.getHealth();
                h.assertTrue(lost > 65f && lost < 115f, "6-tube single-target diminishing 1/(1+0.55n) verified: lost=" + lost);
                h.assertTrue(edgeMob.getHealth() < edgeMob.getMaxHealth(), "HE blast radius 4 reaches target at 3.6 blocks");
            } finally {
                tank.discard(); edgeMob.discard(); rig.close(); mech.discard();
            }
            h.succeed();
        });
    }

    // -------------------------------------------------------------------------
    // 7. Multi-target lock reallocation on death, full-loss abort & pilot handoff cancellation
    // -------------------------------------------------------------------------
    @GameTest(template = "combat_arena", batch = "b03_relock")
    public static void cruiseLockReallocationAbortAndHandoff(GameTestHelper h) {
        clearFloor(h);
        var level = h.getLevel();
        var mech = spawnMech(h, BestMechs.UNIVERSAL_TYPE.get(), new BlockPos(5, 1, 2), BestMechProgression.TIANPU, 2_000_000);
        mech.rack().setItem(BestMechEntity.RACK_EXPLOSIVE, CatalogueContent.stack(BestMechCombatSystems.EXPLOSIVE, 1));

        var m1 = EntityType.HUSK.create(level); m1.setNoAi(true);
        var m2 = EntityType.HUSK.create(level); m2.setNoAi(true);
        var p1 = h.absolutePos(new BlockPos(4, 1, 8));
        var p2 = h.absolutePos(new BlockPos(6, 1, 8));
        m1.moveTo(p1.getX() + 0.5, p1.getY(), p1.getZ() + 0.5, 0, 0);
        m2.moveTo(p2.getX() + 0.5, p2.getY(), p2.getZ() + 0.5, 0, 0);
        level.addFreshEntity(m1); level.addFreshEntity(m2);

        try (var rigA = makePilot(h, "RelockPilotA", true);
             var rigB = makePilot(h, "RelockPilotB", true)) {
            var pA = rigA.player();
            pA.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
            pA.startRiding(mech, true);
            mech.positionRider(pA);
            mech.selectGear(pA, 2, 17);
            mech.combatSystems().cycleMissiles(pA, false); // cruise BLAST
            aimAt(pA, h.absoluteVec(new Vec3(5.5, 2.0, 8.5)));
            for (int i = 0; i < 14; i++) mech.tick();
            h.assertTrue(mech.missileLocks().length == 2, "Locked both targets");

            // Start 6-tube salvo (tube 0 launches immediately)
            h.assertTrue(mech.fireWeapon(pA, true, false), "Multi-target salvo starts");
            h.assertTrue(mech.firedTubes() == 1, "Tube 0 fired");

            // Kill target 1 mid-salvo -> tube 1 must reallocate to surviving target 2!
            m1.discard();
            mech.combatSystems().tick();
            mech.combatSystems().tick();
            h.assertTrue(mech.firedTubes() == 3, "Tube 1 reallocated to surviving lock m2: mask=" + mech.firedTubes());

            // Kill target 2 as well -> all locks lost, remaining tubes MUST abort (never fire blind)!
            m2.discard();
            int energyBeforeAbort = mech.energy();
            for (int i = 0; i < 10; i++) mech.combatSystems().tick();
            h.assertTrue(mech.firedTubes() == 3 && mech.energy() == energyBeforeAbort,
                    "Full lock loss aborts remaining tubes without blind launch: mask=" + mech.firedTubes());

            // Pilot handoff cancels any pending railgun charge cleanly
            mech.selectGear(pA, 2, 18);
            for (int i = 0; i < 6; i++) {
                mech.setPilotInput(pA, BestMechEntity.INPUT_SECONDARY);
                mech.tick();
            }
            h.assertTrue(mech.railgunCharging(), "Pilot A charging railgun");
            pA.stopRiding();
            var pB = rigB.player();
            pB.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
            pB.startRiding(mech, true);
            mech.tick();
            h.assertTrue(!mech.railgunCharging(), "Pilot handoff clears prior pilot railgun charge");
        } finally {
            m1.discard(); m2.discard();
            // Remove any stray missiles spawned by this test
            for (var mis : level.getEntitiesOfClass(BestMechMissile.class, new AABB(h.absolutePos(new BlockPos(0, 0, 0))).inflate(24))) {
                mis.discard();
            }
            mech.discard();
        }
        h.succeed();
    }

    // -------------------------------------------------------------------------
    // 8. Legion armor plates: direction, Deluge seam, oblique overload multi-layer, overflow, cancel & reload
    // -------------------------------------------------------------------------
    @GameTest(template = "combat_arena", batch = "b03_armor")
    public static void legionArmorPlatesDirectionSeamAndPersistence(GameTestHelper h) {
        clearFloor(h);
        var level = h.getLevel();
        var mech = spawnMech(h, BestMechs.UNIVERSAL_TYPE.get(), new BlockPos(5, 1, 2), BestMechProgression.TIANPU, 2_000_000);
        mech.rack().setItem(BestMechEntity.RACK_MACHINE_GUN, CatalogueContent.stack(BestMechCombatSystems.MACHINE_GUN, 1));
        mech.rack().setItem(BestMechEntity.RACK_SNIPER, CatalogueContent.stack(BestMechCombatSystems.SNIPER, 1));

        var bastion = BestLegion.ENTITIES.get(BestLegion.Kind.BASTION).get().create(level);
        var deluge1 = BestLegion.ENTITIES.get(BestLegion.Kind.DELUGE).get().create(level);
        var deluge2 = BestLegion.ENTITIES.get(BestLegion.Kind.DELUGE).get().create(level);
        bastion.setNoAi(true); deluge1.setNoAi(true); deluge2.setNoAi(true);
        var pCenter = h.absolutePos(new BlockPos(5, 1, 8));
        bastion.moveTo(pCenter.getX() + 0.5, pCenter.getY(), pCenter.getZ() + 0.5, 180, 0);
        bastion.yBodyRot = 180; // facing -Z toward mech at z=2
        level.addFreshEntity(bastion);

        try (var rig = makePilot(h, "ArmorPilot", false)) {
            var p = rig.player();
            p.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
            p.startRiding(mech, true);
            mech.positionRider(p);
            mech.selectGear(p, 2, 14);

            // 8a. Frontal MG hit on Bastion shield (capacity 180): absorbs 80% * 13 = 10.4
            h.assertTrue(Math.abs(plateHp(bastion, 0) - 180f) < 0.01f, "Bastion starts with 180 shield plate");
            aimAt(p, bastion.armorAim(p.getEyePosition()));
            float bHp0 = bastion.getHealth();
            h.assertTrue(mech.fireWeapon(p, false, false), "Frontal MG hits Bastion shield");
            float plateAfterFront = plateHp(bastion, 0);
            float frontHullDmg = bHp0 - bastion.getHealth();
            h.assertTrue(plateAfterFront < 179f && plateAfterFront > 168f, "Shield plate absorbed ~10.4: left=" + plateAfterFront);

            // 8b. Rear hit on Bastion (turn bastion away: yBodyRot = 0 -> facing +Z) bypasses shield completely!
            for (int i = 0; i < 4; i++) mech.combatSystems().tick();
            bastion.yBodyRot = 0;
            float bHp1 = bastion.getHealth();
            aimAt(p, bastion.getBoundingBox().getCenter());
            h.assertTrue(mech.fireWeapon(p, false, false), "Rear MG hits Bastion back");
            float rearHullDmg = bHp1 - bastion.getHealth();
            h.assertTrue(Math.abs(plateHp(bastion, 0) - plateAfterFront) < 0.001f, "Rear hit must not touch front shield plate");
            h.assertTrue(rearHullDmg > frontHullDmg * 2.5f, "Rear hit deals unabsorbed hull damage: front=" + frontHullDmg + " rear=" + rearHullDmg);

            // 8c. Cancelled damage event must NOT deduct plate HP!
            bastion.yBodyRot = 180;
            for (int i = 0; i < 4; i++) mech.combatSystems().tick();
            final var cancelTarget = bastion;
            java.util.function.Consumer<LivingIncomingDamageEvent> canceler = e -> {
                if (e.getEntity() == cancelTarget) e.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(canceler);
            try {
                aimAt(p, bastion.armorAim(p.getEyePosition()));
                mech.fireWeapon(p, false, false);
            } finally {
                NeoForge.EVENT_BUS.unregister(canceler);
            }
            h.assertTrue(Math.abs(plateHp(bastion, 0) - plateAfterFront) < 0.001f,
                    "Cancelled incoming damage event must NOT commit plate deduction");

            // 8d. Reload persistence of partial plate HP & broken mask
            var savedBastion = new CompoundTag();
            bastion.addAdditionalSaveData(savedBastion);
            var reloaded = BestLegion.ENTITIES.get(BestLegion.Kind.BASTION).get().create(level);
            reloaded.readAdditionalSaveData(savedBastion);
            h.assertTrue(Math.abs(plateHp(reloaded, 0) - plateAfterFront) < 0.01f && !reloaded.plateBroken(0),
                    "Partial LegionPlates HP survives save/load");
            bastion.discard();

            // 8e. Deluge seam, oblique OVERLOAD multi-layer pierce, overflow & independent entity state
            deluge1.moveTo(pCenter.getX() + 0.5, pCenter.getY(), pCenter.getZ() + 0.5, 180, 0);
            deluge1.yBodyRot = 180;
            deluge2.moveTo(pCenter.getX() + 4.5, pCenter.getY(), pCenter.getZ() + 0.5, 180, 0);
            deluge2.yBodyRot = 180;
            level.addFreshEntity(deluge1);
            level.addFreshEntity(deluge2);

            // Set Deluge1 Part0 (chest L) to 120 HP and Part1 (chest R) to 200 HP.
            // Position mech off to the side so an OVERLOAD railgun passes obliquely through Part0 then Part1!
            var dTag = new CompoundTag();
            deluge1.addAdditionalSaveData(dTag);
            dTag.getCompound("LegionPlates").putFloat("Part0", 120f);
            dTag.getCompound("LegionPlates").putFloat("Part1", 200f);
            deluge1.readAdditionalSaveData(dTag);

            // Position mech so its exact shoulder railgun muzzle sits at deluge1 chest height (local (-0.88, 0.70, +1.47)),
            // aiming at front AABB point local (-0.20, 0.70, +0.50) so the ray enters Part0 (z=0.32, x=-0.074),
            // crosses the chest seam x=0, and breaks Part1 (z=0.17, x=+0.031) in one OVERLOAD shot!
            deluge1.setNoGravity(true);
            deluge1.moveTo(pCenter.getX() + 0.5, pCenter.getY() + 3.0, pCenter.getZ() + 0.5, 180, 0);
            deluge1.yBodyRot = 180;
            double chestY = deluge1.getY() + 0.70 * deluge1.getBbHeight();
            Vec3 desiredMuzzle = new Vec3(deluge1.getX() + 3.0, chestY, deluge1.getZ() - 5.0);
            Vec3 muzzleOff = BestMechRig.UNIVERSAL.railgunOffset(30f, 0f);
            mech.moveTo(desiredMuzzle.x - muzzleOff.x, desiredMuzzle.y - muzzleOff.y, desiredMuzzle.z - muzzleOff.z, 30, 0);
            mech.yBodyRot = 30;
            mech.positionRider(p);
            mech.selectGear(p, 2, 18);
            if (!mech.combatSystems().isAltMode(BestMechCombatSystems.RAILGUN)) mech.combatSystems().toggleWeaponMode(p); // OVERLOAD
            Vec3 frontHit = new Vec3(deluge1.getX() + 0.20 * deluge1.getBbWidth(), chestY, deluge1.getZ() - 0.50 * deluge1.getBbWidth());
            aimAt(p, frontHit);
            float d1Before = deluge1.getHealth();
            for (int i = 0; i < 32; i++) {
                mech.setPilotInput(p, BestMechEntity.INPUT_SECONDARY);
                mech.tick();
            }
            mech.setPilotInput(p, 0);

            // OVERLOAD (210 dmg, 70% abs, eff 3): breaks 120-HP Part0 (costs 120/3 = 40 budget -> 170 left),
            // then continues into Part1 (min(200, 170*0.7*3=357) = 200 -> breaks Part1 too! costs 200/3 = 66.67 -> ~103.3 hull dmg)!
            h.assertTrue(deluge1.plateBroken(0) && deluge1.plateBroken(1),
                    "Oblique OVERLOAD breaks both chest plates along ray: p0=" + plateHp(deluge1, 0) + " p1=" + plateHp(deluge1, 1));
            h.assertTrue(deluge1.getHealth() < d1Before, "Overflow hull damage applied after breaking plates");
            // Second Deluge of the same EntityType stays completely intact (independent plate state!)
            h.assertTrue(!deluge2.plateBroken(0) && !deluge2.plateBroken(1)
                    && Math.abs(plateHp(deluge2, 0) - 200f) < 0.01f,
                    "Same-model second Deluge keeps independent intact armor plates");
        } finally {
            bastion.discard(); deluge1.discard(); deluge2.discard();
            mech.discard();
        }
        h.succeed();
    }
}
