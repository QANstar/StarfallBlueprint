package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.level.GameType;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_ammunition")
@PrefixGameTestTemplate(false)
public final class AmmunitionGameTests {
    private static ServerPlayer pilot(GameTestHelper h){var profile=new GameProfile(UUID.randomUUID(),"Orbit_"+UUID.randomUUID().toString().substring(0,8));var p=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),profile,ClientInformation.createDefault());var c=new Connection(PacketFlow.SERVERBOUND);new EmbeddedChannel(c);p.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),c,p,CommonListenerCookie.createInitial(profile,false)){@Override public void send(net.minecraft.network.protocol.Packet<?> packet){}};p.setGameMode(GameType.SURVIVAL);var tag=new CompoundTag();for(String k:Haijia.KNOWLEDGE)tag.putBoolean(k,true);p.getPersistentData().put("HaijiaKnowledge",tag);return p;}
    private static IndustryBlockEntity machine(GameTestHelper h,String kind){
        var pos=new BlockPos(1,2,1);h.setBlock(pos,kind.equals("prep")?StarfallBlueprint.PREPARATION.get():CatalogueContent.BLOCKS.get(kind).get());return (IndustryBlockEntity)h.getBlockEntity(pos);
    }
    private static void run(IndustryBlockEntity be,int ticks){for(int i=0;i<ticks;i++)IndustryProcessing.tick(be);}
    private static int output(IndustryBlockEntity be,Item item){return be.stock.subList(9,13).stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();}
    @GameTest(batch="ammunition",template="empty")
    public static void aircraftBatterySwapAndPacking(GameTestHelper h){
        var p=pilot(h);
        var f=Haijia.FIGHTER.get().create(h.getLevel());
        f.setPos(h.absoluteVec(new Vec3(3,15,3)));
        h.getLevel().addFreshEntity(f);
        p.setPos(f.position());
        p.setShiftKeyDown(true);
        f.interact(p,InteractionHand.MAIN_HAND);
        var menu=(PeregrineMenu)p.containerMenu;
        var cell=PowerCell.ITEM.get().getDefaultInstance();
        var data=CatalogueEquipment.getData(cell);
        data.putInt("Energy",1000);
        CatalogueEquipment.setData(cell,data);
        p.getInventory().setItem(9,cell);
        menu.quickMoveStack(p,2);
        f.tick();
        h.assertTrue(f.energy()==512 && p.getInventory().getItem(9).isEmpty(),"Installed battery transfers once");
        var restored=Haijia.FIGHTER.get().create(h.getLevel());
        restored.unpack(f.pack());
        var slot=PeregrineMenu.BATTERY_SLOT;
        var saved=new PeregrineMenu(2,p.getInventory(),restored);
        h.assertTrue(restored.energy()==512 && CatalogueEquipment.energy(saved.getSlot(slot).getItem()).getEnergyStored()==488,"Packing preserves both balances");
        menu.setCarried(CatalogueContent.stack("s01",1));
        menu.clicked(slot,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
        h.assertTrue(CatalogueEquipment.energy(menu.getCarried()).getEnergyStored()==488 && menu.getSlot(slot).getItem().is(CatalogueContent.item("s01")),"Swap returns partially discharged battery");
        menu.quickMoveStack(p,slot);
        h.assertTrue(!menu.getSlot(slot).hasItem(),"Shift-click unloads battery");
        f.discard();
        h.succeed();
    }

    @GameTest(batch="ammunition",template="empty")
    public static void shiftInteractionOpensStatusAndDragSwapsLiveAmmo(GameTestHelper h){
        var p=pilot(h);var f=Haijia.FIGHTER.get().create(h.getLevel());f.setPos(h.absoluteVec(new Vec3(3,15,3)));h.getLevel().addFreshEntity(f);p.setPos(f.position());
        var t=new CompoundTag();t.putInt("FlightEnergy",1234567);t.putFloat("Hull",80);t.putInt("Missiles",16);t.putInt("Bombs",4);f.unpack(t);
        p.setShiftKeyDown(true);p.setItemInHand(InteractionHand.MAIN_HAND,Haijia.stack("hj_cluster_missile",64));f.interact(p,InteractionHand.MAIN_HAND);
        h.assertTrue(p.containerMenu instanceof PeregrineMenu&&p.getMainHandItem().getCount()==64&&p.getVehicle()==null,"Shift-right-click opens terminal without loading or boarding");
        var menu=(PeregrineMenu)p.containerMenu;h.assertTrue(menu.energy()==1234567&&menu.data.get(2)==80&&menu.slots.get(0).getItem().getCount()==16,"Real status and ammunition slots");
        menu.setCarried(Haijia.stack("hj_cluster_missile",64));p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        menu.clicked(0,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
        h.assertTrue(f.ammoType(1)==3&&f.ammo()==64&&menu.getCarried().is(Haijia.item("hj_missile"))&&menu.getCarried().getCount()==16,"Drag swaps the exact old load onto the cursor");
        menu.clicked(2,0,net.minecraft.world.inventory.ClickType.PICKUP,p);h.assertTrue(menu.getCarried().isEmpty(),"Old ammunition can be stored in player inventory");
        h.assertTrue(!menu.slots.get(0).mayPlace(new ItemStack(Items.STONE)),"Non-ammunition rejected");
        menu.quickMoveStack(p,0);h.assertTrue(f.ammo()==0&&p.getInventory().items.stream().filter(s->s.is(Haijia.item("hj_cluster_missile"))).mapToInt(ItemStack::getCount).sum()==64,"Shift-click unloads exactly one full stack");
        h.assertTrue(menu.clickMenuButton(p,2)&&f.weapon()==2,"Status button selects the second hardpoint");
        var second=new PeregrineMenu(42,p.getInventory(),f);f.setAmmoSlot(2,Haijia.stack("hj_bomb",2));second.quickMoveStack(p,1);
        h.assertTrue(f.bombs()==0&&p.getInventory().items.stream().filter(s->s.is(Haijia.item("hj_bomb"))).mapToInt(ItemStack::getCount).sum()==2,"Stale menu refreshes current live ammunition instead of duplicating an old load");
        p.setPos(f.position().add(20,0,0));menu.setCarried(Haijia.stack("hj_bomb",1));menu.clicked(0,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
        h.assertTrue(!menu.stillValid(p)&&f.ammo()==0&&menu.getCarried().getCount()==1&&!menu.clickMenuButton(p,0),"Distance invalidation blocks clicks and buttons without consuming carried items");
        menu.setCarried(ItemStack.EMPTY);p.closeContainer();f.discard();h.succeed();
    }
    @GameTest(batch="ammunition",template="empty")
    public static void terminalQuickLoadAndPackingRespectCapacityAndEntityLifetime(GameTestHelper h){
        var p=pilot(h);var f=Haijia.FIGHTER.get().create(h.getLevel());f.setPos(h.absoluteVec(new Vec3(3,15,3)));h.getLevel().addFreshEntity(f);p.setPos(f.position());
        p.getInventory().setItem(9,Haijia.stack("hj_cluster_missile",64));p.getInventory().setItem(10,Haijia.stack("hj_cluster_missile",64));p.getInventory().setItem(11,Haijia.stack("hj_cluster_missile",1));
        var menu=new PeregrineMenu(1,p.getInventory(),f);menu.quickMoveStack(p,2);menu.quickMoveStack(p,3);menu.quickMoveStack(p,4);
        h.assertTrue(f.ammo()==64&&f.bombs()==64&&f.ammoType(1)==3&&f.ammoType(2)==3&&p.getInventory().getItem(11).getCount()==1,"Two 64-round hardpoints reject overflow without loss");
        h.assertTrue(!menu.clickMenuButton(p,3)&&!f.isRemoved(),"Airborne aircraft cannot be packed");
        f.setOnGround(true);f.setDeltaMovement(Vec3.ZERO);h.assertTrue(menu.clickMenuButton(p,3)&&f.isRemoved()&&!menu.stillValid(p),"Pack button stores the complete loadout and invalidates old menus");
        var packed=p.getInventory().items.stream().filter(s->s.is(Haijia.item("hj_fighter"))).findFirst().orElseThrow();var saved=CatalogueEquipment.getData(packed);
        h.assertTrue(saved.getInt("AmmoType1")==3&&saved.getInt("Missiles")==64&&saved.getInt("Bombs")==64,"Packing preserves both installed stacks");h.succeed();
    }
    @GameTest(batch="ammunition",template="empty")
    public static void sharedMaterialRecipesIncludingPowderConserveInputs(GameTestHelper h){
        CatalogueGameTests.everyIndustrialProcessSurvivesReloadAndConservesInputs(h);
    }
    @GameTest(batch="ammunition",template="empty")
    public static void powderPausesAndResumesWithoutDuplicateReservation(GameTestHelper h){
        var be=(PreparationBlockEntity)machine(h,"prep");be.stock.set(0,new ItemStack(Items.CHARCOAL,4));be.stock.set(1,new ItemStack(Items.BONE_MEAL,4));be.stock.set(2,new ItemStack(Items.REDSTONE,2));be.water=249;be.setPower(1000);run(be,3);
        h.assertTrue(be.idle()&&be.water==249&&be.stock.get(0).getCount()==4,"Missing water reserves nothing");
        be.water=500;run(be,20);h.assertTrue(be.progressTicks==10&&be.water==250&&be.getPower()==0,"One reservation pauses at exact paid progress");
        var saved=be.saveWithoutMetadata(h.getLevel().registryAccess());be.loadWithComponents(saved,h.getLevel().registryAccess());
        for(int i=9;i<13;i++)be.stock.set(i,new ItemStack(Items.STONE,64));be.setPower(15000);run(be,5);
        h.assertTrue(be.progressTicks==10&&be.water==250&&be.getPower()==15000,"Backpressure pauses a restored batch without payment");
        for(int i=9;i<13;i++)be.stock.set(i,ItemStack.EMPTY);run(be,150);
        h.assertTrue(output(be,Items.GUNPOWDER)==16&&be.water==0&&be.getPower()==0&&be.idle(),"Two continuous batches conserve inputs water and 16000 energy");h.succeed();
    }
    @GameTest(batch="ammunition",template="empty")
    public static void dedicatedAmmoLinesWaitForEveryIngredient(GameTestHelper h){
        for(String id:List.of("AP-R02","AP-R03","AP-R04")){
            var be=machine(h,"press");var operator=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"AmmoOperator"));var menu=(IndustryMenu)be.createMenu(1,operator.getInventory(),operator);h.assertTrue(menu.canSelectRecipe(),"Press exposes ammunition selection");for(int n=0;n<5&&!be.template.equals(id);n++)menu.clickMenuButton(operator,1);h.assertTrue(be.template.equals(id),"Menu selects the actual ammunition recipe");be.setPower(100000);be.stock.set(0,new ItemStack(Items.IRON_INGOT,4));run(be,10);
            h.assertTrue(be.idle()&&be.stock.get(0).getCount()==4,"Partial deliveries cannot become rolled plates: "+id);
            var r=CatalogueContent.recipe(id);int slot=0;for(var in:r.getAsJsonArray("inputs"))be.stock.set(slot++,CatalogueContent.stack(CatalogueContent.key(in),2*CatalogueContent.qty(in)));
            int ticks=(int)(r.get("seconds").getAsDouble()*20);run(be,ticks*2);
            var out=r.getAsJsonArray("outputs").get(0);h.assertTrue(output(be,CatalogueContent.item(CatalogueContent.key(out)))==2*CatalogueContent.qty(out)&&be.idle(),"Two complete automatic batches: "+id);
        }h.succeed();
    }
    @GameTest(batch="ammunition",template="empty")
    public static void hardpointsSwapReturnAndPersistStacksAtomically(GameTestHelper h){
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"AmmoTester"));var f=Haijia.FIGHTER.get().create(h.getLevel());
        for(int slot=1;slot<=2;slot++){
            p.setItemInHand(InteractionHand.MAIN_HAND,Haijia.stack("hj_cluster_missile",64));
            h.assertTrue(f.loadAmmo(p,InteractionHand.MAIN_HAND,slot)&&f.ammoCount(slot)==64&&p.getMainHandItem().isEmpty(),"Either hardpoint accepts a full stack");
            p.setItemInHand(InteractionHand.MAIN_HAND,Haijia.stack("hj_cluster_missile",1));h.assertTrue(!f.loadAmmo(p,InteractionHand.MAIN_HAND,slot)&&p.getMainHandItem().getCount()==1,"64 cap consumes nothing");
        }
        p.setItemInHand(InteractionHand.MAIN_HAND,Haijia.stack("hj_bomb",32));h.assertTrue(f.loadAmmo(p,InteractionHand.MAIN_HAND,1)&&f.ammoType(1)==2&&f.ammoCount(1)==32&&p.getMainHandItem().is(Haijia.item("hj_cluster_missile")),"Replacing returns the previous stack and consumes the real inventory reference");
        h.assertTrue(p.getInventory().items.stream().filter(s->s.is(Haijia.item("hj_cluster_missile"))).mapToInt(ItemStack::getCount).sum()==64,"Old ammunition returned exactly once");
        for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.STONE,64));p.setItemInHand(InteractionHand.MAIN_HAND,Haijia.stack("hj_missile",64));
        // Replacing a whole held stack frees its slot, and therefore must succeed even in a full bag.
        h.assertTrue(f.loadAmmo(p,InteractionHand.MAIN_HAND,1)&&p.getMainHandItem().is(Haijia.item("hj_bomb")),"Consumed hand slot can hold the returned load");
        p.setItemInHand(InteractionHand.MAIN_HAND,Haijia.stack("hj_bomb",64));
        // Partial top-up leaves a held remainder, so a different returned stack has nowhere to go.
        var t=f.pack();t.putInt("Missiles",32);t.putInt("AmmoType1",1);f.unpack(t);
        // New type installs all 64, freeing a slot; use offhand to exercise refusal instead.
        p.setItemInHand(InteractionHand.OFF_HAND,Haijia.stack("hj_bomb",1));
        h.assertTrue(!f.loadAmmo(p,InteractionHand.OFF_HAND,1)&&f.ammoCount(1)==32&&p.getOffhandItem().getCount()==1,"Full return inventory rolls back offhand consumption");
        var restored=Haijia.FIGHTER.get().create(h.getLevel());restored.unpack(f.pack());h.assertTrue(restored.ammoType(2)==3&&restored.ammoCount(2)==64&&restored.ammoCount(1)==32,"Loadout survives packing");
        restored.unpack(new CompoundTag());h.assertTrue(restored.ammoType(1)==1&&restored.ammoType(2)==2,"Legacy saves keep missile/bomb defaults");h.succeed();
    }
    @GameTest(batch="ammunition",template="empty",timeoutTicks=80)
    public static void clusterSplitsOnceAndBombletsDestroyTerrain(GameTestHelper h){
        var center=h.absoluteVec(new Vec3(3,8,3));var carrier=Haijia.STRIKE.get().create(h.getLevel());carrier.configure(5,UUID.randomUUID(),1);carrier.setPos(center);carrier.clusterAim(center.add(0,0,5));carrier.setDeltaMovement(new Vec3(0,0,2));h.getLevel().addFreshEntity(carrier);
        for(int i=0;i<4&&!carrier.isRemoved();i++)carrier.tick();
        var children=h.getLevel().getEntitiesOfClass(OrbitalStrike.class,carrier.getBoundingBox().inflate(15),s->s.style()==6);
        h.assertTrue(carrier.isRemoved()&&children.size()==7,"Carrier is replaced by exactly seven bomblets");
        for(var child:children){var saved=new CompoundTag();child.saveWithoutId(saved);var copy=Haijia.STRIKE.get().create(h.getLevel());copy.load(saved);h.assertTrue(copy.style()==6,"Bomblet style survives save/load");child.discard();}
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"ClusterOwner"));p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);p.setPos(center.add(15,0,0));h.getLevel().addNewPlayer(p);
        var base=h.absolutePos(new BlockPos(3,5,3));for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){h.getLevel().setBlock(base.offset(x,0,z),Blocks.DIRT.defaultBlockState(),3);for(int y=1;y<10;y++)h.getLevel().setBlock(base.offset(x,y,z),Blocks.AIR.defaultBlockState(),3);}
        var child=Haijia.STRIKE.get().create(h.getLevel());child.configure(6,p.getUUID(),1);child.setPos(Vec3.atCenterOf(base).add(0,2,0));child.setDeltaMovement(new Vec3(0,-1,0));h.getLevel().addFreshEntity(child);
        for(int i=0;i<15&&!child.isRemoved();i++)child.tick();
        int left=0;for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)if(h.getLevel().getBlockState(base.offset(x,0,z)).is(Blocks.DIRT))left++;
        h.assertTrue(child.isRemoved()&&left<9,"Physical bomblet collision explodes and destroys dirt; left="+left+" removed="+child.isRemoved()+" y="+child.getY()+" owner="+(h.getLevel().getPlayerByUUID(p.getUUID())!=null));p.discard();
        h.succeed();
    }
    @GameTest(batch="ammunition",template="empty",timeoutTicks=500)
    public static void realHoppersContinuouslyFeedPowderIntoBombLine(GameTestHelper h){
        var top=new BlockPos(1,4,1);var bottom=new BlockPos(1,2,1);
        h.setBlock(top,StarfallBlueprint.PREPARATION.get());h.setBlock(top.below(),Blocks.HOPPER);h.setBlock(bottom,CatalogueContent.BLOCKS.get("press").get());h.setBlock(bottom.below(),Blocks.HOPPER);h.setBlock(bottom.below(2),Blocks.CHEST);
        var prep=(PreparationBlockEntity)h.getBlockEntity(top);var press=(IndustryBlockEntity)h.getBlockEntity(bottom);press.template="AP-R03";
        prep.stock.set(0,new ItemStack(Items.CHARCOAL,2));prep.stock.set(1,new ItemStack(Items.BONE_MEAL,2));prep.stock.set(2,new ItemStack(Items.REDSTONE,1));prep.water=250;prep.setPower(8000);
        press.stock.set(0,new ItemStack(Items.IRON_INGOT,4));press.setPower(24000);
        h.runAfterDelay(400,()->{var chest=(net.minecraft.world.level.block.entity.ChestBlockEntity)h.getBlockEntity(bottom.below(2));int n=0;for(int i=0;i<chest.getContainerSize();i++)if(chest.getItem(i).is(Haijia.item("hj_bomb")))n+=chest.getItem(i).getCount();
            h.assertTrue(n==8&&prep.idle()&&press.idle()&&prep.getPower()==0&&press.getPower()==0,"Real hopper line completes two bomb batches with exact material and energy ledgers; bombs="+n);h.succeed();});
    }
    @GameTest(batch="ammunition",template="empty")
    public static void selectedLoadoutFiresAndCannotBypassSharedCooldown(GameTestHelper h){
        var p=pilot(h);
        var f=Haijia.FIGHTER.get().create(h.getLevel());var t=new CompoundTag();t.putInt("FlightEnergy",100000);t.putInt("Missiles",3);t.putInt("Bombs",3);t.putInt("AmmoType1",2);t.putInt("AmmoType2",3);f.unpack(t);
        f.setPos(h.absoluteVec(new Vec3(3,20,3)));h.getLevel().addFreshEntity(f);p.setPos(f.position());p.startRiding(f);
        h.assertTrue(f.selectWeapon(p,1),"Pilot selects first hardpoint");
        f.controls(p,PeregrineEntity.FIRE);f.tick();h.assertTrue(f.ammo()==2&&f.pack().getInt("BombCooldown")==12,"First hardpoint fires its installed bomb");
        h.assertTrue(f.selectWeapon(p,2),"Pilot selects second hardpoint");
        f.controls(p,PeregrineEntity.FIRE);f.tick();h.assertTrue(f.bombs()==2&&f.pack().getInt("MissileCooldown")==8,"Second hardpoint fires its installed cluster missile");
        h.assertTrue(h.getLevel().getEntitiesOfClass(OrbitalStrike.class,f.getBoundingBox().inflate(6),s->s.style()==5).size()==1,"Cluster carrier is a real projectile");
        t=f.pack();t.putInt("AmmoType1",3);f.unpack(t);f.selectWeapon(p,1);f.controls(p,PeregrineEntity.FIRE);f.tick();
        h.assertTrue(f.ammo()==2,"Switching hardpoints cannot bypass shared missile cooldown");
        f.selectWeapon(p,0);h.assertTrue(f.weapon()==0,"Laser stays in the fixed selectable slot");
        for(var shot:h.getLevel().getEntitiesOfClass(OrbitalStrike.class,f.getBoundingBox().inflate(10)))shot.discard();p.stopRiding();f.discard();h.succeed();
    }
}
