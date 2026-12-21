package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_mech_support")
@PrefixGameTestTemplate(false)
public final class BestMechSupportGameTests {
    @GameTest(template="combat_arena")
    public static void repairConsumesRealCargoAndStopsWhenFull(GameTestHelper h) {
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"RepairPilot");
        var p=new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(),h.getLevel(),profile,net.minecraft.server.level.ClientInformation.createDefault());
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),connection,p,net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false));
        p.getPersistentData().putInt("BestResearchLevel",3);
        // Universal qualification is the exact learned predicate used by the runtime.
        var knowledge=new CompoundTag(); knowledge.putBoolean("confluence",true); p.getPersistentData().put("BestModuleKnowledge",knowledge);
        var mech=BestMechs.UNIVERSAL_TYPE.get().create(h.getLevel());
        var state=new CompoundTag(); state.putInt("Energy",20000); state.putFloat("Health",100);
        mech.loadState(state); var pos=h.absolutePos(new net.minecraft.core.BlockPos(4,1,2));
        mech.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0); h.getLevel().addFreshEntity(mech);
        p.moveTo(mech.getX(),mech.getY(),mech.getZ(),0,0); p.startRiding(mech,true);
        h.assertTrue(mech.qualifiedFor(p),"Pilot knowledge must qualify");
        mech.tickCount=40; BestMechSupport.tick(mech);
        h.assertTrue(mech.getHealth()==102 && mech.energy()==16800 && mech.cargo().isEmpty(),"Built-in repair spends energy only without requiring steel");
        mech.setHealth(mech.getMaxHealth()); BestMechSupport.tick(mech);
        h.assertTrue(mech.energy()==16800,"Full health does not consume resources");
        var cow=net.minecraft.world.entity.EntityType.COW.create(h.getLevel());
        h.assertTrue(!BestMechSupport.isFriendly(mech,cow),"Neutral wildlife is not a friendly treatment target");
        var enemy=net.minecraft.world.entity.EntityType.ZOMBIE.create(h.getLevel());
        float reduced=mech.combatSystems().reduceDamage(mech.damageSources().mobAttack(enemy),20);
        h.assertTrue(reduced==15 && mech.energy()==14800,"Built-in defense consumes energy for one mitigation");
        mech.toggleDrone(BestMechDrones.Kind.DEFENSE);
        h.assertTrue(!mech.isDroneEnabled(BestMechDrones.Kind.DEFENSE) && !BestMechDrones.installed(mech, BestMechDrones.Kind.DEFENSE),
                "Disabling defense drone stops active defense coverage");
        h.assertTrue(mech.combatSystems().reduceDamage(mech.damageSources().mobAttack(enemy),20)==20 && mech.energy()==14800,
                "Disabled defense drone grants no mitigation and spends no energy");
        mech.toggleDrone(BestMechDrones.Kind.DEFENSE);
        mech.setIsolated(true);
        h.assertTrue(mech.combatSystems().reduceDamage(mech.damageSources().mobAttack(enemy),20)==20 && mech.energy()==14800,"Isolated defense cannot grant mitigation or spend energy");
        mech.setIsolated(false);
        mech.rack().setItem(BestMechEntity.RACK_HEAL_DRONE, CatalogueContent.stack(BestMechSupport.HEALING_DRONE, 1));
        mech.cargo().clearContent();
        p.setHealth(10f);
        mech.toggleDrone(BestMechDrones.Kind.HEALING);
        mech.tickCount = 40;
        BestMechSupport.tick(mech);
        h.assertTrue(p.getHealth() == 10f && mech.energy() == 14800, "Disabled healing drone does not heal or spend energy");
        var saved = mech.stateTag();
        mech.toggleDrone(BestMechDrones.Kind.HEALING);
        mech.loadState(saved);
        h.assertTrue(!mech.isDroneEnabled(BestMechDrones.Kind.HEALING), "Drone toggle bitmask persists through stateTag/loadState");
        mech.toggleDrone(BestMechDrones.Kind.HEALING);
        mech.tickCount = 40;
        BestMechSupport.tick(mech);
        h.assertTrue(p.getHealth() == 14f && mech.energy() == 12400 && mech.cargo().isEmpty(),
                "Re-enabled healing drone heals pilot with energy only and requires no cargo supply");
        p.stopRiding(); mech.discard(); h.succeed();
    }
}
