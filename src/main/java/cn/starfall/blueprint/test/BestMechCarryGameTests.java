package cn.starfall.blueprint.test;

import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestPilotLayout;
import cn.starfall.blueprint.BestMechLoadoutMenu;
import cn.starfall.blueprint.BestMechArms;
import cn.starfall.blueprint.ToolTierUpgrades;
import cn.starfall.blueprint.BestMechProgression;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.core.registries.Registries;
import cn.starfall.blueprint.BestEngineering;
import cn.starfall.blueprint.BestMechCombatSystems;
import cn.starfall.blueprint.CatalogueContent;
import cn.starfall.blueprint.BestMechLifting;
import cn.starfall.blueprint.BestMechs;
import cn.starfall.blueprint.IndustrialMech;
import cn.starfall.blueprint.HarvestMenu;
import cn.starfall.blueprint.PowerCell;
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

    private static ServerPlayer rider(GameTestHelper h) {
        var id = UUID.randomUUID();
        var profile = new GameProfile(id, "Lift" + id.toString().substring(0, 8));
        var pilot = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        pilot.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, pilot,
                CommonListenerCookie.createInitial(profile, false));
        return pilot;
    }
    private static Fixture fixture(GameTestHelper h) {
        var pilot = rider(h);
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
    public static void industrialPowerBay(GameTestHelper h) {
        var p=rider(h);
        var m=BestMechs.INDUSTRIAL.get().create(h.getLevel());
        var pos=h.absolutePos(new BlockPos(4,2,4));
        m.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(m);
        p.moveTo(m.position()); p.startRiding(m,true); p.stopRiding(); p.setPos(m.position());
        var menu=new HarvestMenu(1,p.getInventory(),m);
        p.containerMenu=menu;
        var bay=menu.getSlot(2);
        h.assertTrue(menu.slots.size()==67 && !bay.mayPlace(new ItemStack(Items.STONE)),"Dedicated filtered power slot");
        for (int i=4;i<31;i++) menu.getSlot(i).set(new ItemStack(Items.COAL,32));
        p.getInventory().setItem(9,new ItemStack(Items.OAK_LOG,2));
        menu.quickMoveStack(p,31);
        h.assertTrue(bay.getItem().getCount()==2 && bay.getItem().is(Items.OAK_LOG),"Shift-click sends logs to generator");
        m.tick();
        h.assertTrue(m.energy()==4000 && bay.getItem().getCount()==1,"One log begins generating");
        for (int i=4;i<31;i++) h.assertTrue(menu.getSlot(i).getItem().getCount()==32,"Power bay never draws from cargo");
        var save=new CompoundTag(); m.addAdditionalSaveData(save);
        m.readAdditionalSaveData(save);
        m.tick();
        h.assertTrue(m.energy()==8000 && bay.getItem().getCount()==1,"Stored fuel and residual heat survive reload");
        for (int i=4;i<31;i++) h.assertTrue(menu.getSlot(i).getItem().is(Items.COAL) && menu.getSlot(i).getItem().getCount()==32,"All 27 cargo stacks retain their slots on reload");
        save.putInt("Energy",IndustrialMech.CAPACITY); save.putInt("GeneratorReserve",0);
        m.readAdditionalSaveData(save); m.tick();
        h.assertTrue(bay.getItem().getCount()==1,"Full charge preserves fuel");
        var cell=new ItemStack(PowerCell.ITEM.get());
        var source=cell.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM);
        source.receiveEnergy(500,false);
        int initial=source.getEnergyStored();
        save.putInt("Energy",IndustrialMech.CAPACITY-100); m.readAdditionalSaveData(save);
        h.assertTrue(initial>100 && bay.mayPlace(cell),"Charged cell compatible");
        bay.set(cell); m.tick();
        h.assertTrue(m.energy()==IndustrialMech.CAPACITY && source.getEnergyStored()==initial-100 && bay.getItem()==cell,
                "Cell transfers only headroom and stays in bay");
        save.putInt("Energy",0); m.readAdditionalSaveData(save);
        bay.set(new ItemStack(Items.LAVA_BUCKET)); m.tick();
        h.assertTrue(bay.getItem().is(Items.BUCKET) && m.energy()>0,"Bucket returned to dedicated slot");
        h.assertTrue(!bay.mayPlace(new ItemStack(Items.WOODEN_PICKAXE)), "Tools are never fuel");
        menu.getSlot(3).set(new ItemStack(Items.STONE, 12));
        h.assertTrue(menu.clickMenuButton(p, 10) && m.cargo().isEmpty() && p.getInventory().countItem(Items.COAL) == 27 * 32,
                "Unload transfers only cargo to player");
        h.assertTrue(bay.getItem().is(Items.BUCKET) && menu.getSlot(3).getItem().getCount() == 12,
                "Dedicated slots stay intact after unload");
        m.discard(); h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void industrialHarvestUpgrades(GameTestHelper h) {
        var p = rider(h);
        var m = BestMechs.INDUSTRIAL.get().create(h.getLevel());
        var origin = h.absolutePos(new BlockPos(5, 3, 2));
        m.moveTo(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(m);
        p.moveTo(m.position());
        p.setShiftKeyDown(false);
        var menu = new HarvestMenu(2, p.getInventory(), m);
        h.assertTrue(!menu.stillValid(p) && !m.pack(p), "Unclaimed unit requires first driver");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_PICKAXE));
        m.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(m.getControllingPassenger() == p && p.getMainHandItem().is(Items.WOODEN_PICKAXE), "Mount never burns tools");
        p.containerMenu = menu;
        var book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH),1);
        h.assertTrue(menu.getSlot(1).mayPlace(book), "Silk Touch book accepted");
        menu.getSlot(1).set(book);
        menu.getSlot(0).set(new ItemStack(Items.DIAMOND_PICKAXE));
        h.assertTrue(m.maxSpan() == 5 && m.chainLimit() == 36, "Diamond upgrade expands work area");
        var material = menu.getSlot(3);
        h.assertTrue(material.x > menu.getSlot(2).x && material.mayPlace(new ItemStack(Items.STONE))
                && !material.mayPlace(new ItemStack(Items.CHEST)), "Dedicated building slot right of power");
        material.set(new ItemStack(Items.STONE, 12));
        m.cargo().setItem(26, new ItemStack(Items.IRON_ORE));
        var save = new CompoundTag(); m.addAdditionalSaveData(save);
        save.putInt("Energy", 30000); m.loadState(save);
        for (int t=0; t<IndustrialMech.SMELT_TICKS; t++) m.tick();
        h.assertTrue(material.getItem().getCount() == 12 && m.cargo().getItem(26).is(Items.IRON_ORE), "Building stack persists and silk protects ores");
        save.remove("AutoSmelt"); m.loadState(save);
        h.assertTrue(!m.autoSmeltOn(), "Legacy saves must opt in to processing");
        p.stopRiding(); m.discard(); h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void engineeringLinkedOre(GameTestHelper h) {
        var p = rider(h);
        var m = BestMechs.TYPE.get().create(h.getLevel());
        var origin = h.absolutePos(new BlockPos(5, 3, 2));
        m.moveTo(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(m);
        var state = new CompoundTag(); state.putInt("ChainMode",2); state.putInt("Energy",1000000); state.putFloat("Health",100);
        m.loadState(state); m.setOnGround(true);
        m.rack().setItem(BestMechEntity.RACK_DRILL,CatalogueContent.stack(BestMechArms.DRILL,1));
        p.startRiding(m,true); p.moveTo(m.position()); p.setYRot(0); p.setXRot(0);
        m.selectGear(p,1,9);
        var center = BlockPos.containing(p.getEyePosition()).south(3);
        for (int i=0;i<5;i++) h.getLevel().setBlockAndUpdate(center.south(i),Blocks.COAL_ORE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(center.east(),Blocks.IRON_ORE.defaultBlockState());
        h.assertTrue(m.work(p) && m.cargo().countItem(Items.COAL)==5,"Ore chain billed and collected");
        h.assertTrue(h.getLevel().getBlockState(center.east()).is(Blocks.IRON_ORE),"Different ore outside chain preserved");
        p.stopRiding(); m.discard(); h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void rectangularEngineeringDig(GameTestHelper h) {
        var p = rider(h);
        var m = BestMechs.TYPE.get().create(h.getLevel());
        var origin = h.absolutePos(new BlockPos(5, 4, 2));
        m.moveTo(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(m);
        p.startRiding(m,true);
        p.moveTo(m.position()); p.setYRot(0); p.setXRot(0);
        var center = BlockPos.containing(p.getEyePosition()).south(4);
        for (int size : new int[]{3,4,9}) {
            var state = new CompoundTag();
            state.putInt("Energy",1_000_000); state.putFloat("Health",100);
            if (size>3) state.putInt("UpgradeMask",BestMechProgression.ENGINEERING_EXTENSION);
            m.loadState(state); m.setOnGround(true);
            m.rack().setItem(BestMechEntity.RACK_DRILL, CatalogueContent.stack(BestMechArms.DRILL,1));
            m.selectGear(p,1,9);
            h.assertTrue(m.digWidth()==3 && m.digLength()==3 && m.digLimit()==(size==3?3:9),"Default range and limit");
            int length = size==4 ? 2 : size;
            var menu = new BestMechLoadoutMenu(1,p.getInventory(),m); p.containerMenu=menu;
            for(int i=3;i<size;i++) h.assertTrue(menu.clickMenuButton(p,BestMechLoadoutMenu.ACTION_DIG_WIDTH),"Adjust width");
            for(int i=3;i!=length;i=i%9+1) h.assertTrue(menu.clickMenuButton(p,BestMechLoadoutMenu.ACTION_DIG_LENGTH),"Adjust length");
            p.containerMenu=p.inventoryMenu;
            var copy=BestMechs.TYPE.get().create(h.getLevel()); copy.loadState(m.stateTag());
            h.assertTrue(copy.digWidth()==size && copy.digLength()==length,"Dimensions persist");
            for(int x=-4;x<=4;x++) for(int y=-4;y<=4;y++) h.getLevel().setBlockAndUpdate(center.offset(x,y,0),Blocks.STONE.defaultBlockState());
            int energy=m.energy();
            h.assertTrue(m.work(p),"Drill starts");
            for(int x=-4;x<=4;x++) for(int y=-4;y<=4;y++) {
                boolean removed=x>=-size/2 && x<=(size-1)/2 && y>=-(length-1)/2 && y<=length/2;
                h.assertTrue(h.getLevel().getBlockState(center.offset(x,y,0)).isAir()==removed,"Dig footprint "+size+" at "+x+","+y);
            }
            h.assertTrue(energy-m.energy()==size*length*m.actionEnergy(m.workCost()),"Only successful blocks billed");
            h.assertTrue(m.cargo().countItem(net.minecraft.world.item.Items.COBBLESTONE)==size*length,"Whole rectangle collected");
        }
        p.stopRiding(); m.discard(); h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void industrialSmelterResume(GameTestHelper h) {
        var m = BestMechs.INDUSTRIAL.get().create(h.getLevel());
        m.setPos(h.absolutePos(new BlockPos(3,1,3)).getCenter());
        h.getLevel().addFreshEntity(m);
        var state = new CompoundTag();
        state.putInt("Energy", IndustrialMech.SMELT_COST);
        state.putBoolean("AutoSmelt", true);
        m.loadState(state);
        for (int i=1; i<IndustrialMech.HOLD_SIZE; i++) m.cargo().setItem(i, new ItemStack(Items.DIRT, 64));
        m.cargo().setItem(0, new ItemStack(Items.RAW_IRON, 2));
        m.tick();
        h.assertTrue(m.smeltProgress() == 0, "Blocked output must not consume input");
        m.cargo().removeItem(0, 1);
        for (int i=0; i<10; i++) m.tick();
        m.loadState(m.stateTag());
        for (int i=10; i<IndustrialMech.SMELT_TICKS; i++) m.tick();
        h.assertTrue(m.energy() == 0 && m.cargo().getItem(0).is(Items.IRON_INGOT), "Resume in freed input slot with exact cost");
        m.discard(); h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void industrialMagnetAndScan(GameTestHelper h) {
        var m = BestMechs.INDUSTRIAL.get().create(h.getLevel());
        m.setPos(h.absolutePos(new BlockPos(3,1,3)).getCenter());
        h.getLevel().addFreshEntity(m);
        var state = new CompoundTag();
        state.putInt("Energy", IndustrialMech.SCAN_COST * 2);
        m.loadState(state);
        var p = rider(h); p.setPos(m.position()); p.startRiding(m);
        var drop = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), m.getX(), m.getY(), m.getZ(), new ItemStack(Items.DIAMOND));
        drop.setTarget(UUID.randomUUID()); drop.setNoPickUpDelay();
        h.getLevel().addFreshEntity(drop);
        m.tickCount = 4; m.tick();
        h.assertTrue(drop.isAlive() && m.cargo().isEmpty(), "Magnet respects reserved drops");
        drop.setTarget(p.getUUID()); m.tickCount = 8; m.tick();
        h.assertTrue(drop.isRemoved() && m.cargo().countItem(Items.DIAMOND) == 1, "Pilot may collect reserved item");
        h.assertTrue(m.triggerSonar(p) && !m.triggerSonar(p), "Only one sonar operation during cooldown");
        for (int i=0; i<8; i++) m.tick();
        h.assertTrue(m.energy() == IndustrialMech.SCAN_COST, "One charge per scan");
        p.stopRiding(); m.discard(); h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void industrialOwnerAndTerminal(GameTestHelper h) {
        var unit = BestMechs.INDUSTRIAL.get().create(h.getLevel());
        var owner = rider(h); var other = rider(h);
        unit.setPos(h.absolutePos(new BlockPos(3,1,3)).getCenter());
        h.getLevel().addFreshEntity(unit);
        owner.setPos(unit.position()); other.setPos(unit.position());
        h.assertTrue(owner.startRiding(unit) && !other.startRiding(unit), "Single-pilot cockpit rejects second rider");
        var menu = new cn.starfall.blueprint.HarvestMenu(11, owner.getInventory(), unit);
        owner.containerMenu = menu;
        h.assertTrue(menu.value(6) == 1 && menu.stillValid(owner), "Owner can configure terminal");
        h.assertTrue(menu.clickMenuButton(owner, 0) && menu.value(1) == 2, "Cycle excavation span");
        h.assertTrue(menu.clickMenuButton(owner, 3) && menu.value(0) == 1 && menu.clickMenuButton(owner, 3) && menu.value(0) == 2, "Vein mining toggles freely without late-game unlock");
        h.assertTrue(menu.clickMenuButton(owner, 5) && !unit.autoSmeltOn() && menu.clickMenuButton(owner, 5) && unit.autoSmeltOn(), "Auto-smelt toggles cleanly");
        h.assertTrue(!menu.clickMenuButton(owner, 6), "Headlamp toggle removed");
        h.assertTrue(menu.clickMenuButton(owner, 8) && menu.value(10) == 0, "Magnet disabled");
        for (int i=0; i<36; i++) owner.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        h.assertTrue(!unit.pack(owner) && owner.getVehicle() == unit && !unit.isRemoved(), "Full pack keeps pilot on board");
        owner.getAbilities().instabuild = true;
        h.assertTrue(owner.hasInfiniteMaterials() && !unit.pack(owner) && owner.getVehicle() == unit && !unit.isRemoved(), "Creative inventory cannot void packed cargo");
        owner.stopRiding();
        h.assertTrue(!other.startRiding(unit) && !unit.pack(other), "No takeover after dismount");
        unit.discard();
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void collectorAndShieldRoundTrip(GameTestHelper h) {
        var mech=BestMechs.COMBAT_TYPE.get().create(h.getLevel());
        var collector=ToolTierUpgrades.upgrade(CatalogueContent.stack(BestMechArms.DRILL,1),ToolTierUpgrades.DIAMOND);
        mech.rack().setItem(BestMechEntity.RACK_DRILL,collector.copy());
        mech.rack().setItem(BestMechEntity.RACK_SHIELD,CatalogueContent.stack(BestMechCombatSystems.SHIELD,1));
        var tag=mech.stateTag();
        h.assertTrue(tag.getList("Rack",10).getCompound(1).getInt("Slot")==15,"Shield save ID is stable");
        mech.loadState(tag); mech.loadState(mech.stateTag());
        h.assertTrue(ToolTierUpgrades.tier(mech.rack().getItem(BestMechEntity.RACK_DRILL))==ToolTierUpgrades.DIAMOND,"Collector keeps diamond tier");
        h.assertTrue(mech.rack().countItem(collector.getItem())==1 && mech.cargo().countItem(collector.getItem())==0,"Exactly one collector survives reload");
        h.assertTrue(mech.rack().getItem(BestMechEntity.RACK_SHIELD).is(CatalogueContent.item(BestMechCombatSystems.SHIELD)),"Shield stays mounted");
        h.succeed();
    }

    private static net.minecraft.world.scores.PlayerTeam pair(ServerPlayer a,ServerPlayer b) {
        var board=a.getScoreboard();
        var team=board.addPlayerTeam(a.getScoreboardName());
        board.addPlayerToTeam(a.getScoreboardName(),team);
        board.addPlayerToTeam(b.getScoreboardName(),team);
        return team;
    }
    @GameTest(template = "combat_arena")
    public static void strictShieldAccess(GameTestHelper h) {
        var f=fixture(h);
        f.mech.selectGear(f.pilot,2,BestPilotLayout.SHIELD);
        h.assertTrue(!f.mech.shielding(),"Shield requires standalone weapon item installed");
        f.mech.rack().setItem(BestMechEntity.RACK_SHIELD, CatalogueContent.stack(BestMechCombatSystems.SHIELD, 1));
        f.mech.selectGear(f.pilot,2,BestPilotLayout.SHIELD);
        var from=f.mech.position().add(0,1,-3); var to=from.add(0,0,10);
        var other=rider(h); other.setPos(from);
        h.assertTrue(f.mech.shielding(),"Shield activates once weapon item is mounted");
        h.assertTrue(!cn.starfall.blueprint.ShieldFire.passes(f.mech,other,from,to), "Pilot-only by default");
        f.mech.togglePublicShield();
        h.assertTrue(!cn.starfall.blueprint.ShieldFire.passes(f.mech,other,from,to),"No access for unrelated players");
        var team=pair(f.pilot,other);
        h.assertTrue(cn.starfall.blueprint.ShieldFire.passes(f.mech,other,from,to),"Nearby teammate shoots through shared shield");
        f.mech.togglePublicShield();
        h.assertTrue(!cn.starfall.blueprint.ShieldFire.passes(f.mech,other,from,to), "Second click returns to pilot only");
        f.mech.togglePublicShield();
        f.mech.combatSystems().setFriendlyFire(true);
        h.assertTrue(!cn.starfall.blueprint.ShieldFire.passes(f.mech,other,from,to),"Other player blocked when friendly fire is on");
        h.assertTrue(cn.starfall.blueprint.ShieldFire.passes(f.mech,f.pilot,from,to),"Pilot retains outbound fire");
        f.pilot.getScoreboard().removePlayerTeam(team);
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void publicShieldAllowsOnlyOutboundArrows(GameTestHelper h) {
        var f=fixture(h);
        f.mech.rack().setItem(BestMechEntity.RACK_SHIELD, CatalogueContent.stack(BestMechCombatSystems.SHIELD, 1));
        f.mech.selectGear(f.pilot,2,BestPilotLayout.SHIELD);
        var ally=rider(h);
        var team=pair(f.pilot,ally);
        f.mech.togglePublicShield();
        var from=f.mech.position().add(0,1,-3);
        var to=from.add(0,0,10);
        ally.setPos(from);
        h.assertTrue(cn.starfall.blueprint.ShieldFire.passes(f.pilot,ally,from,to),"Public access allows outbound player fire");
        h.assertTrue(!cn.starfall.blueprint.ShieldFire.passes(f.mech,ally,to,from),"No inbound exemption");
        h.assertTrue(!cn.starfall.blueprint.ShieldFire.passes(f.mech,f.target,from,to),"Hostile shots still collide");
        var arrow=EntityType.ARROW.create(h.getLevel());
        arrow.setOwner(ally);
        arrow.setPos(from);
        arrow.setDeltaMovement(0,0,1.6);
        int energy=f.mech.energy();
        float hp=f.target.getHealth();
        for(int i=0;i<7 && arrow.isAlive();i++) arrow.tick();
        h.assertTrue(f.target.getHealth()<hp && f.mech.energy()==energy,"Arrow reaches exterior target without shield drain");
        var fast=EntityType.ARROW.create(h.getLevel());
        fast.setOwner(ally); fast.setPos(from); fast.setDeltaMovement(0,0,12);
        f.target.invulnerableTime=0; hp=f.target.getHealth();
        fast.tick();
        h.assertTrue(f.target.getHealth()<hp && f.mech.energy()==energy,"Same-tick shield and exterior target collision");
        var wall=net.minecraft.core.BlockPos.containing(from.add(0,0,5));
        h.getLevel().setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var blocked=EntityType.ARROW.create(h.getLevel());
        blocked.setOwner(ally); blocked.setPos(from); blocked.setDeltaMovement(0,0,12); blocked.tick();
        h.assertTrue(blocked.getZ()<wall.getZ()+1 && f.mech.energy()==energy,"Same-tick cover still stops arrows");
        f.mech.toggleWeaponMode(f.pilot);
        h.assertTrue(!cn.starfall.blueprint.ShieldFire.passes(f.mech,ally,from,to),"Lowered shield restores normal collision");
        f.pilot.getScoreboard().removePlayerTeam(team);
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void shieldContactRespectsObstacles(GameTestHelper h) {
        var f=fixture(h);
        f.mech.rack().setItem(BestMechEntity.RACK_SHIELD, CatalogueContent.stack(BestMechCombatSystems.SHIELD, 1));
        f.mech.selectGear(f.pilot,2,BestPilotLayout.SHIELD);
        var wall=f.mech.blockPosition().offset(0,0,3);
        h.getLevel().setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var cow=EntityType.COW.create(h.getLevel());
        cow.setPos(f.mech.position().add(2,0,5));
        h.getLevel().addFreshEntity(cow);
        var other=EntityType.ZOMBIE.create(h.getLevel());
        other.setPos(f.mech.position().add(-2,0,5));
        h.getLevel().addFreshEntity(other);
        float hp=f.target.getHealth();
        h.assertTrue(f.mech.startShieldRush(f.pilot,40),"Rush available");
        h.assertTrue(f.target.getHealth()==hp && cow.getHealth()==cow.getMaxHealth(),"Wall and neutral protected");
        h.assertTrue(other.getHealth()<other.getMaxHealth(),"Adjacent unobstructed enemy hit");
        h.getLevel().removeBlock(wall,false);
        f.mech.cancelShieldRush(true);
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void directionalShieldAndEngineeringPermissions(GameTestHelper h) {
        var f = fixture(h);
        f.mech.rack().setItem(BestMechEntity.RACK_SHIELD, CatalogueContent.stack(BestMechCombatSystems.SHIELD, 1));
        f.mech.selectGear(f.pilot, 2, BestPilotLayout.SHIELD);
        h.assertTrue(f.mech.shielding(), "Shield selectable via weapon slot");
        int energyBeforeIdle = f.mech.energy();
        for (int i = 0; i < 5; i++) f.mech.tick();
        h.assertTrue(f.mech.energy() == energyBeforeIdle, "Holding shield costs zero passive energy");
        float hp = f.mech.getHealth();
        var sources = h.getLevel().damageSources();
        h.assertTrue(!f.mech.hurt(sources.mobAttack(f.target), 60), "Front melee blocked");
        h.assertTrue(f.mech.energy() < energyBeforeIdle, "Blocking an impact spends modest energy");
        var arrow = EntityType.ARROW.create(h.getLevel());
        arrow.setDeltaMovement(0,0,-1);
        h.assertTrue(!f.mech.hurt(sources.arrow(arrow,f.target), 80) && f.mech.getHealth() == hp, "Incoming projectile blocked");
        h.assertTrue(f.mech.toggleWeaponMode(f.pilot) && !f.mech.shielding(), "R key toggles shield off");
        h.assertTrue(f.mech.toggleWeaponMode(f.pilot) && f.mech.shielding(), "R key toggles shield back on");
        f.target.setPos(f.mech.position().add(0, 0, 3.2));
        // Keep the target alive through the 20 damage bash and several contact hits.
        f.target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        f.target.setHealth(100);
        float targetHp = f.target.getHealth();
        h.assertTrue(f.mech.shieldBash(f.pilot) && f.target.getHealth() < targetHp, "Left-click shield bash damages frontal target");
        f.target.setPos(f.mech.position().add(0, 0, 5.2));
        f.target.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        float rushHp = f.target.getHealth();
        h.assertTrue(f.mech.startShieldRush(f.pilot, 40) && f.mech.shieldRushing(), "Right-click rush starts");
        h.assertTrue(f.target.getHealth() < rushHp, "Rush damages on initial contact");
        rushHp = f.target.getHealth();
        for (int i = 1; i <= 8; i++) {
            f.mech.tick();
            float hpAfter = f.target.getHealth();
            h.assertTrue(i % 3 == 0 ? hpAfter < rushHp : hpAfter == rushHp, "Unexpected contact damage at rush tick " + i);
            rushHp = hpAfter;
            f.target.tick();
        }
        f.target.setPos(f.mech.position().add(12,0,0));
        for (int i = 0; i < 3; i++) f.mech.tick();
        h.assertTrue(f.target.getHealth() == rushHp, "No further damage after leaving the shield");
        f.mech.cancelShieldRush(true);
        h.assertTrue(!f.mech.shieldRushing(), "Rush cancels immediately on demand");
        f.target.setPos(f.mech.position().add(0,0,4));
        f.mech.tick();
        h.assertTrue(f.target.getHealth() == rushHp, "Cancelled rush cannot hit a returning target");
        f.target.setPos(f.mech.position().add(0,0,-4));
        h.assertTrue(f.mech.hurt(sources.mobAttack(f.target), 10) && f.mech.getHealth() < hp, "Back exposed");
        var eng = BestMechs.TYPE.get().create(h.getLevel());
        eng.cargo().setItem(0, CatalogueContent.stack(BestMechCombatSystems.MACHINE_GUN,1));
        eng.cargo().setItem(1, CatalogueContent.stack(BestMechCombatSystems.MELEE,1));
        eng.cargo().setItem(2, CatalogueContent.stack(BestMechCombatSystems.SNIPER,1));
        h.assertTrue((BestPilotLayout.available(eng) & BestPilotLayout.WEAPONS) == ((1<<13)|(1<<14)), "Only installed light weapons (shield not built-in)");
        eng.rack().setItem(BestMechEntity.RACK_SHIELD, CatalogueContent.stack(BestMechCombatSystems.SHIELD, 1));
        h.assertTrue((BestPilotLayout.available(eng) & BestPilotLayout.WEAPONS) == ((1<<13)|(1<<14)|(1<<20)), "Standalone shield unlocks when mounted");
        f.pilot.stopRiding();
        h.assertTrue(!f.mech.shielding(), "No unattended shielding");
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void industrialAssemblyAndLightWeapons(GameTestHelper h) {
        var p = rider(h);
        int i = 0;
        for (var entry : BestEngineering.cost(2).entrySet()) {
            h.assertTrue(!entry.getKey().equals("ore"), "No meteor phase ore required for light mech");
            p.getInventory().setItem(i++, CatalogueContent.stack(entry.getKey(), entry.getValue()));
        }
        h.assertTrue(BestEngineering.perform(p,2) && p.getInventory().getItem(0).getItem() instanceof cn.starfall.blueprint.IndustrialMech.Deployer,
                "Workbench produces deployable industrial chassis");
        h.assertTrue(!BestEngineering.perform(p,2) && !BestEngineering.perform(p,11), "Materials spent and old frame mode removed");
        for (int id : new int[]{13,14}) {
            var eng = BestMechs.TYPE.get().create(h.getLevel());
            var state = new CompoundTag(); state.putInt("Energy",100000); state.putFloat("Health",100);
            eng.loadState(state);
            var pos = h.absolutePos(new BlockPos(3,1,3));
            eng.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            h.getLevel().addFreshEntity(eng);
            p.moveTo(eng.position()); p.startRiding(eng,true);
            eng.cargo().setItem(0,CatalogueContent.stack(BestPilotLayout.key(id),1));
            eng.cargo().setItem(1,CatalogueContent.stack(BestMechCombatSystems.BULLET,3));
            eng.selectGear(p,2,id);
            h.assertTrue(eng.fireWeapon(p) && eng.energy() < 100000, "Engineering weapon fires: "+id);
            p.stopRiding(); eng.discard();
        }
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void industrialTandemAndCargo(GameTestHelper h) {
        var m = BestMechs.INDUSTRIAL.get().create(h.getLevel());
        var pos = h.absolutePos(new BlockPos(3,1,3));
        m.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        h.getLevel().addFreshEntity(m);
        var a = rider(h);
        a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL));
        var charge = new CompoundTag(); charge.putInt("Energy", 320000); charge.putBoolean("AutoSmelt", true);
        m.loadState(charge);
        m.mobInteract(a, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(a.getVehicle() == m && m.getControllingPassenger() == a && m.getBbWidth() < 2 && m.getBbHeight() < 3, "Two-wide tunnel chassis and pilot");
        var block = pos.offset(0,2,2);
        h.getLevel().setBlockAndUpdate(block,net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
        m.input(a, BestMechEntity.INPUT_PRIMARY);
        m.tick();
        h.assertTrue(!h.getLevel().getBlockState(block).isAir() && m.drilling(), "Light mech mines progressively instead of 1-tick instant pop");
        for (int t = 0; t < 12 && !h.getLevel().getBlockState(block).isAir(); t++) {
            m.input(a, BestMechEntity.INPUT_PRIMARY);
            m.tick();
        }
        h.assertTrue(h.getLevel().getBlockState(block).isAir() && m.cargo().countItem(Items.OAK_LOG) == 1, "Pilot harvests wood into 27-slot hold faster than vanilla iron tier");
        m.cargo().setItem(1, new ItemStack(Items.RAW_IRON, 1));
        for (int i = 0; i < IndustrialMech.SMELT_TICKS; i++) m.tick();
        h.assertTrue(m.cargo().countItem(Items.IRON_INGOT) == 1, "On-board auto-smelter refines raw ore into ingots");
        a.stopRiding();
        a.getInventory().clearContent();
        h.assertTrue(m.pack(a) && m.isRemoved() && a.getInventory().countItem(CatalogueContent.item("best_industrial_mech")) == 1, "Lossless pack-up stores mech into item");
        h.succeed();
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
                && !m.repairFromBeam(10, 0), "Disabled hull cannot operate or accept field repairs");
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
