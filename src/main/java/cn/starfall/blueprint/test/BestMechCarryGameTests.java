package cn.starfall.blueprint.test;

import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestMechLifting;
import cn.starfall.blueprint.BestMechs;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("starfall_blueprint_mech_combat")
@PrefixGameTestTemplate(false)
public final class BestMechCarryGameTests {
    private record Fixture(BestMechEntity mech, ServerPlayer pilot, Zombie target) {}

    private static Fixture fixture(GameTestHelper h) {
        var profile = new GameProfile(UUID.randomUUID(), "LiftTest");
        var pilot = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        pilot.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, pilot,
                CommonListenerCookie.createInitial(profile, false));
        var knowledge = new CompoundTag();
        knowledge.putBoolean("combat_operation", true);
        pilot.getPersistentData().put("BestModuleKnowledge", knowledge);
        var mech = BestMechs.COMBAT_TYPE.get().create(h.getLevel());
        var state = new CompoundTag();
        state.putInt("Energy", 100000);
        state.putFloat("Health", 100);
        mech.loadState(state);
        var pos = h.absolutePos(new BlockPos(3, 1, 3));
        mech.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        h.getLevel().addFreshEntity(mech);
        pilot.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
        h.assertTrue(pilot.startRiding(mech, true), "Pilot mounts the mech");
        pilot.moveTo(mech.getX(), mech.getY(), mech.getZ(), 0, 0);
        pilot.setYRot(0);
        pilot.setXRot(0);
        var target = EntityType.ZOMBIE.create(h.getLevel());
        target.moveTo(mech.getX(), mech.getY(), mech.getZ() + 4.5, 0, 0);
        h.getLevel().addFreshEntity(target);
        return new Fixture(mech, pilot, target);
    }

    @GameTest(template = "combat_arena")
    public static void livingTargetFollowsUntilToggledOff(GameTestHelper h) {
        var f = fixture(h);
        var initial = f.target.position();
        BestMechLifting.toggle(f.mech, f.pilot);
        h.assertTrue(f.target.position().distanceToSqr(initial) > .1, "Aimed living target is picked up");
        var held = f.target.position();
        f.mech.setPos(f.mech.getX() + .5, f.mech.getY(), f.mech.getZ());
        BestMechLifting.tick(f.mech);
        h.assertTrue(f.target.position().distanceToSqr(held) > .1, "Held target follows the mech");
        BestMechLifting.toggle(f.mech, f.pilot);
        var released = f.target.position();
        f.mech.setPos(f.mech.getX() + .5, f.mech.getY(), f.mech.getZ());
        BestMechLifting.tick(f.mech);
        h.assertTrue(f.target.position().distanceToSqr(released) < .0001, "Toggling again releases the target");
        f.pilot.stopRiding(); f.target.discard(); f.mech.discard();
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void losingPilotReleasesTarget(GameTestHelper h) {
        var f = fixture(h);
        var initial = f.target.position();
        BestMechLifting.toggle(f.mech, f.pilot);
        h.assertTrue(f.target.position().distanceToSqr(initial) > .1, "Target was held before pilot leaves");
        f.pilot.stopRiding();
        BestMechLifting.tick(f.mech);
        var released = f.target.position();
        h.assertTrue(f.pilot.startRiding(f.mech, true), "Pilot can remount");
        f.mech.setPos(f.mech.getX() + .5, f.mech.getY(), f.mech.getZ());
        BestMechLifting.tick(f.mech);
        h.assertTrue(f.target.position().distanceToSqr(released) < .0001, "Remounting does not restore the released lift");
        f.pilot.stopRiding(); f.target.discard(); f.mech.discard();
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void standingPlayerFollowsTakeoff(GameTestHelper h) {
        var f = fixture(h);
        f.target.discard();
        var profile = new GameProfile(UUID.randomUUID(), "LiftPassenger");
        var carried = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        carried.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, carried,
                CommonListenerCookie.createInitial(profile, false));
        // Start above the arena ceiling to leave room for the full-height hull to ascend.
        double startY = f.mech.getY() + 20;
        f.mech.setPos(f.mech.getX(), startY, f.mech.getZ());
        f.pilot.setPos(f.mech.getX(), startY, f.mech.getZ());
        carried.moveTo(f.mech.getX(), f.mech.getY(), f.mech.getZ() + 4.5, 0, 0);
        h.getLevel().addNewPlayer(carried);
        BestMechLifting.toggle(f.mech, f.pilot);
        h.assertTrue(BestMechLifting.heldEntityId(f.mech) == carried.getId(), "Standing player can be picked up");
        h.assertTrue(f.mech.toggleFlight(f.pilot), "Flight starts with a player in hand");
        int before = f.mech.energy();
        for (int i = 0; i < 6; i++) {
            f.mech.setPilotInput(f.pilot, BestMechEntity.INPUT_JUMP);
            f.mech.travel(net.minecraft.world.phys.Vec3.ZERO);
            BestMechLifting.tick(f.mech);
        }
        h.assertTrue(carried.getY() > startY + 2
                && BestMechLifting.heldEntityId(f.mech) == carried.getId(), "Lift stays attached above air: " + carried.getY() + " / " + f.mech.getY() + " start=" + startY + " held=" + BestMechLifting.heldEntityId(f.mech));
        h.assertTrue(before - f.mech.energy() == 6 * 720, "Flight costs 720 per tick on a standard combat frame");
        BestMechLifting.toggle(f.mech, f.pilot);
        h.assertTrue(BestMechLifting.heldEntityId(f.mech) == -1, "Pilot releases in flight");
        carried.discard(); f.pilot.stopRiding(); f.mech.discard();
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void wreckSurvivesRecovery(GameTestHelper h) throws Exception {
        var f = fixture(h);
        var m = f.mech;
        m.hurt(m.damageSources().generic(), 5000);
        h.assertTrue(m.wrecked() && m.isAlive() && m.hullHealth() == 0 && m.canAccessLoadout(f.pilot), "Lethal damage leaves terminal accessible");
        h.assertTrue(!m.ready(0) && !m.toggleFlight(f.pilot) && !m.repairFromMaintenancePlatform()
                && !m.repairFromBeam(10, 0, 0, 0), "Disabled hull cannot operate or accept field repairs");
        f.pilot.stopRiding();
        h.assertTrue(f.pilot.startRiding(m, true), "Disabled cockpit remains accessible");
        f.pilot.stopRiding();
        m.setOnGround(true);
        m.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        int slot = f.pilot.getInventory().getFreeSlot();
        h.assertTrue(m.pack(f.pilot), "Wreck can be packed");
        var restored = BestMechs.COMBAT_TYPE.get().create(h.getLevel());
        restored.loadState(cn.starfall.blueprint.BestMechItem.state(f.pilot.getInventory().getItem(slot)));
        restored.heal(100);
        h.assertTrue(restored.wrecked() && !restored.ready(0) && restored.hullHealth() == 0, "Recovery preserves damage");
        var pos = h.absolutePos(new BlockPos(3, 1, 6));
        h.setBlock(new BlockPos(3, 1, 6), cn.starfall.blueprint.BestEngineering.WORKBENCH.get());
        restored.moveTo(m.getX(), m.getY(), m.getZ(), 0, 0);
        h.getLevel().addFreshEntity(restored);
        restored.setOnGround(true);
        var p = f.pilot;
        p.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5, 0, 0);
        var menu = new cn.starfall.blueprint.BestWorkbenchMenu(1, p.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(h.getLevel(), pos));
        p.containerMenu = menu;
        var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
        field.setAccessible(true);
        @SuppressWarnings("unchecked") var online = (java.util.Map<UUID, ServerPlayer>) field.get(h.getLevel().getServer().getPlayerList());
        online.put(p.getUUID(), p);
        try {
            h.assertTrue(!menu.clickMenuButton(p, 29) && restored.wrecked(), "No steel cannot restore a wreck");
            p.getInventory().setItem(slot, cn.starfall.blueprint.CatalogueContent.stack("steel", 1));
            h.assertTrue(menu.clickMenuButton(p, 29) && restored.ready(0) && restored.hullHealth() == 5
                    && p.getInventory().getItem(slot).isEmpty(), "Workbench spends one steel to restore five hull points");
        } finally {
            online.remove(p.getUUID());
            restored.discard(); f.target.discard();
        }
        h.succeed();
    }

    private BestMechCarryGameTests() {}
}
