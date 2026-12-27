package cn.starfall.blueprint;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_lingchuan")
@PrefixGameTestTemplate(false)
public final class NightwatchGameTests {
    public static void previewForges(net.minecraft.server.level.ServerPlayer p,boolean open){
        var level=p.serverLevel();
        var root=new BlockPos(-2,146,0);
        if(open){
            var pos=root.east(3);
            var rack=(BladeBench.Rack)level.getBlockEntity(pos);
            p.openMenu(new SimpleMenuProvider((id,inv,who)->new BladeTempering.Menu(id,inv,rack),BladeBench.TEMPER.get().getName()));
            return;
        }
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        p.getInventory().clearContent();
        p.getInventory().selected=0;
        p.getInventory().setItem(3,new ItemStack(Items.IRON_INGOT,16));
        p.getInventory().setItem(4,new ItemStack(Items.FLINT,16));
        level.setDayTime(3000);
        p.teleportTo(.5,146,4.5);
        for(int x=-10;x<=10;x++)for(int z=-9;z<=8;z++)
            level.setBlockAndUpdate(new BlockPos(x,145,z),Blocks.POLISHED_ANDESITE.defaultBlockState());
        for(int i=0;i<2;i++){
            var pos=root.east(i*3);
            var block=i==0?BladeBench.BLOCK.get():BladeBench.TEMPER.get();
            level.removeBlock(pos,false);
            var state=block.defaultBlockState().setValue(BladeBench.SIDE,net.minecraft.world.level.block.state.properties.ChestType.LEFT);
            level.setBlockAndUpdate(pos,state);
            block.setPlacedBy(level,pos,state,p,ItemStack.EMPTY);
            var rack=(BladeBench.Rack)level.getBlockEntity(pos);
            var item=new NightKatana.Build(i==1,false,NightKatana.Fitting.GALE,NightKatana.Fitting.STORM,NightKatana.Fitting.WITHER).model(false);
            rack.display.setItem(0,item);
            p.getInventory().setItem(1,item.copy());
        }
    }
    public static void preparePreview(net.minecraft.server.level.ServerPlayer p) {
        var sword=new ItemStack(NightKatana.SWORD.get());
        new NightKatana.Build(false,true,NightKatana.Fitting.FOCUS,NightKatana.Fitting.STORM,NightKatana.Fitting.MOON).write(sword);
        p.setItemInHand(InteractionHand.MAIN_HAND,sword);
        for (int i=0;i<2;i++) {
            BlockPos pos=p.blockPosition().south(3).east(i-1);
            p.level().setBlockAndUpdate(pos,WirelessPort.BLOCK.get().defaultBlockState());
            ((WirelessPort.Port)p.level().getBlockEntity(pos)).configure(i==0 ? "t:矿石一号" : "i:starfall_blueprint:blade_bench",i==1);
        }
    }
    public static void previewWorkbench(net.minecraft.server.level.ServerPlayer p) {
        var pos=p.blockPosition().west(2);
        var level=p.serverLevel();
        level.setBlockAndUpdate(pos,BladeBench.BLOCK.get().defaultBlockState());
        p.getInventory().setItem(9,new ItemStack(NightKatana.FIRE.get(),3));
        p.getInventory().setItem(10,new ItemStack(NightKatana.HEAVY.get()));
        p.getInventory().setItem(11,NightKatana.Fitting.GALE.stack());
        p.getInventory().setItem(12,NightKatana.Fitting.IRON.stack());
        p.getInventory().setItem(13,NightKatana.Fitting.LIFE.stack());
        p.openMenu(new SimpleMenuProvider((id,inv,player) -> {
            var menu=new BladeBench.Menu(id,inv,ContainerLevelAccess.create(level,pos));
            menu.getSlot(0).set(p.getMainHandItem().split(1));
            return menu;
        },BladeBench.BLOCK.get().getName()));
    }
    private static FakePlayer player(GameTestHelper h) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"NightTest"));
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,2))));
        return p;
    }

    @GameTest(template="empty")
    public static void channelsAndBackpressure(GameTestHelper h) {
        BlockPos a=new BlockPos(1,2,1), b=new BlockPos(3,2,1);
        for (BlockPos pos:List.of(a,b)) {
            h.setBlock(pos.below(),Blocks.BARREL);
            h.setBlock(pos,WirelessPort.BLOCK.get());
        }
        var from=(Container)h.getBlockEntity(a.below());
        var to=(Container)h.getBlockEntity(b.below());
        var input=(WirelessPort.Port)h.getBlockEntity(a);
        var output=(WirelessPort.Port)h.getBlockEntity(b);
        var inv=player(h).getInventory();
        inv.setItem(3,new ItemStack(Items.DIAMOND,4));
        String marker=WirelessPort.channel("",3,inv);
        String text=WirelessPort.channel("  矿石一号  ",-1,inv);
        h.assertTrue(marker.equals("i:minecraft:diamond") && inv.getItem(3).getCount()==4 && text.equals("t:矿石一号"),"Channel identity");
        from.setItem(0,new ItemStack(Items.EMERALD,25));
        input.configure(text,false);
        output.configure(marker,true);
        input.transfer();
        h.assertTrue(from.countItem(Items.EMERALD)==25,"Distinct channel picked up cargo");
        output.configure(text,true);
        input.transfer(); output.transfer();
        h.assertTrue(to.countItem(Items.EMERALD)==16 && from.countItem(Items.EMERALD)==9,"Text routing failed");
        for (int i=0;i<to.getContainerSize();i++) to.setItem(i,new ItemStack(Items.STONE,64));
        input.configure(marker,false); output.configure(marker,true);
        input.transfer(); output.transfer();
        h.assertTrue(from.isEmpty() && output.buffer.getStackInSlot(0).getCount()==9,"Lost blocked cargo");
        var saved=output.saveWithoutMetadata(h.getLevel().registryAccess());
        var display=output.getUpdateTag(h.getLevel().registryAccess());
        h.assertTrue(!display.contains("Cargo") && display.getString("Channel").equals(marker) && display.getBoolean("Output"),"Display sync includes only channel and role");
        var restored=new WirelessPort.Port(output.getBlockPos(),output.getBlockState());
        restored.loadWithComponents(saved,h.getLevel().registryAccess());
        h.assertTrue(restored.key.equals(marker) && restored.output && restored.buffer.getStackInSlot(0).getCount()==9,"Port reload");
        to.clearContent(); output.transfer(); output.transfer();
        h.assertTrue(to.countItem(Items.EMERALD)==9 && output.buffer.getStackInSlot(0).isEmpty(),"Backpressure recovery");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void assemblyAndReplacement(GameTestHelper h) {
        var p=player(h);
        var pos=new BlockPos(2,2,3);
        h.setBlock(pos,BladeBench.BLOCK.get());
        var m=new BladeBench.Menu(1,p.getInventory(),ContainerLevelAccess.create(h.getLevel(),h.absolutePos(pos)));
        m.getSlot(1).set(new ItemStack(NightKatana.ICE.get()));
        h.assertTrue(!m.clickMenuButton(p,0),"Missing grip accepted");
        m.getSlot(2).set(new ItemStack(NightKatana.LONG.get()));
        var chart=m.preview().chart();
        h.assertTrue(m.clickMenuButton(p,0) && !m.ready() && m.getSlot(0).getItem().is(NightKatana.SWORD.get()),"Assembly");
        m.getSlot(1).set(new ItemStack(NightKatana.FIRE.get()));
        h.assertTrue(!chart.equals(m.preview().chart()) && m.clickMenuButton(p,0),"Swap preview");
        h.assertTrue(p.getInventory().countItem(NightKatana.ICE.get())==1 && m.preview().fire() && m.preview().reach(),"Old blade returned");
        m.removed(p);
        var reopened=new BladeBench.Menu(2,p.getInventory(),ContainerLevelAccess.create(h.getLevel(),h.absolutePos(pos)));
        h.assertTrue(p.getInventory().countItem(NightKatana.SWORD.get())==0 && reopened.hasSword() && reopened.installed().fire(),"Close leaves weapon on rack");
        h.succeed();
    }

    @GameTest(template="combat",timeoutTicks=100)
    public static void wirelessDuctsEndToEnd(GameTestHelper h) {
        BlockPos send=new BlockPos(4,2,4), receive=new BlockPos(10,2,4);
        for (var pos:List.of(send,receive)) {
            h.setBlock(pos,WirelessPort.BLOCK.get());
            h.setBlock(pos.south(2),Blocks.BARREL);
            h.setBlock(pos.south(),CatalogueContent.BLOCKS.get("item_duct").get());
        }
        var source=(Container)h.getBlockEntity(send.south(2));
        var target=(Container)h.getBlockEntity(receive.south(2));
        var input=(WirelessPort.Port)h.getBlockEntity(send);
        var output=(WirelessPort.Port)h.getBlockEntity(receive);
        String marker="i:starfall_blueprint:blade_bench";
        input.configure(marker,false);
        output.configure(marker,false);
        source.setItem(0,new ItemStack(Items.BARREL));
        var menu=new WirelessPort.Menu(0,input,marker,false);
        h.runAfterDelay(23,() -> {
            menu.broadcastChanges();
            h.assertTrue(menu.receivers()==0 && menu.cargo()==1 && target.isEmpty(),"Two senders must keep the barrel queued");
            output.configure(marker,true);
            menu.broadcastChanges();
            h.assertTrue(menu.receivers()==1,"Receiver not visible in port menu");
        });
        h.runAfterDelay(60,() -> {
            h.assertTrue(source.isEmpty() && target.countItem(Items.BARREL)==1 &&
                    input.buffer.getStackInSlot(0).isEmpty() && output.buffer.getStackInSlot(0).isEmpty(),
                    "Plain ducts failed to drain paired output");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void fittingsAreRemovable(GameTestHelper h) {
        var p=player(h);
        var pos=new BlockPos(2,2,3);
        h.setBlock(pos,BladeBench.BLOCK.get());
        var menu=new BladeBench.Menu(1,p.getInventory(),ContainerLevelAccess.create(h.getLevel(),h.absolutePos(pos)));
        menu.getSlot(0).set(new ItemStack(NightKatana.SWORD.get()));
        var basic=menu.preview().chart();
        for (var part:List.of(NightKatana.Fitting.FOCUS,NightKatana.Fitting.STORM,NightKatana.Fitting.MOON)) {
            h.assertTrue(menu.getSlot(part.slot).mayPlace(part.stack()) && !menu.getSlot(1).mayPlace(part.stack()),"Slot constraints");
            menu.getSlot(part.slot).set(part.stack());
        }
        var skills=menu.preview().chart();
        h.assertTrue(skills.size()==basic.size()+3 && menu.clickMenuButton(p,0) && menu.installed().chart().equals(skills),"Skills not installed");
        for (var part:List.of(NightKatana.Fitting.GALE,NightKatana.Fitting.IRON,NightKatana.Fitting.LIFE))
            menu.getSlot(part.slot).set(part.stack());
        h.assertTrue(menu.clickMenuButton(p,0) && !skills.equals(menu.installed().chart()),"Changing kit did not change skills");
        p.getInventory().add(NightKatana.Fitting.WITHER.stack());
        h.assertTrue(menu.clickMenuButton(p,BladeBench.Menu.choose(5,2)) && menu.clickMenuButton(p,0)
                && menu.installed().knot()==NightKatana.Fitting.WITHER,"Third knot replaces the installed knot");
        for (int i=3;i<=5;i++) h.assertTrue(menu.clickMenuButton(p,i) && !menu.clickMenuButton(p,i),"Repeated removal");
        for (var part:NightKatana.Fitting.values()) if (part.slot>0)
            h.assertTrue(p.getInventory().countItem(part.item.get())==1,"Fitting count "+part);
        h.assertTrue(menu.installed().chart().equals(basic),"Base chart not restored");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void socketSelectionStagesAndReturnsRealItems(GameTestHelper h) {
        var p=player(h);
        var pos=new BlockPos(2,2,3);
        h.setBlock(pos,BladeBench.BLOCK.get());
        var m=new BladeBench.Menu(1,p.getInventory(),ContainerLevelAccess.create(h.getLevel(),h.absolutePos(pos)));
        var sword=new NightKatana.Build(false,true,NightKatana.Fitting.GALE,NightKatana.Fitting.STORM,NightKatana.Fitting.MOON).model(true);
        m.getSlot(0).set(sword);
        for (int i=1;i<=5;i++) h.assertTrue(!m.displayed(i).isEmpty() && !m.getSlot(i).hasItem(),"Mounted parts must not be loose items");
        int fire=BladeBench.Menu.choose(1,1);
        h.assertTrue(!m.clickMenuButton(p,fire),"Cannot reserve missing item");
        var inv=p.getInventory();
        inv.setItem(9,new ItemStack(NightKatana.FIRE.get(),3));
        h.assertTrue(m.clickMenuButton(p,fire) && !m.clickMenuButton(p,fire) && inv.getItem(9).getCount()==2,"Reserved more than one");
        h.assertTrue(m.preview().fire() && !m.installed().fire() && m.displayed(1).is(NightKatana.FIRE.get()),"Staging edited original");
        h.assertTrue(m.clickMenuButton(p,21) && inv.countItem(NightKatana.FIRE.get())==3 && !m.preview().fire(),"Revert must return part");
        h.assertTrue(m.clickMenuButton(p,fire) && m.clickMenuButton(p,0) && !m.clickMenuButton(p,0),"Apply once");
        h.assertTrue(m.installed().fire() && m.installed().reach() && m.installed().guard()==NightKatana.Fitting.STORM
                && inv.countItem(NightKatana.ICE.get())==1,"Replacement did not preserve other parts");
        h.assertTrue(m.clickMenuButton(p,BladeBench.Menu.choose(1,0)),"Cannot reselect original blade");
        m.removed(p);
        h.assertTrue(inv.countItem(NightKatana.SWORD.get())==0 && inv.countItem(NightKatana.ICE.get())==1 &&
                inv.countItem(NightKatana.FIRE.get())==2 && m.hasSword(),"Closing returns loose parts and leaves the sword mounted");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void temperedPartsSurviveSwapSaveAndEitherHalfBreaking(GameTestHelper h) {
        var p=player(h);
        var pos=h.absolutePos(new BlockPos(2,2,3));
        var level=h.getLevel();
        var forge=BladeBench.TEMPER.get();
        var state=forge.defaultBlockState().setValue(BladeBench.SIDE,net.minecraft.world.level.block.state.properties.ChestType.LEFT);
        level.setBlockAndUpdate(pos,state);
        forge.setPlacedBy(level,pos,state,p,ItemStack.EMPTY);
        var rack=(BladeBench.Rack)level.getBlockEntity(pos);
        var menu=new BladeTempering.Menu(1,p.getInventory(),rack);
        var knot=NightKatana.Fitting.WITHER.stack();
        menu.getSlot(0).set(knot);
        int action=menu.action(5);
        h.assertFalse(menu.clickMenuButton(p,action),"Cannot temper without materials");
        p.getInventory().add(new ItemStack(Items.IRON_INGOT,8));
        p.getInventory().add(new ItemStack(Items.LAPIS_LAZULI,6));
        h.assertTrue(menu.clickMenuButton(p,action) && !menu.clickMenuButton(p,action)
                && p.getInventory().countItem(Items.IRON_INGOT)==4,"Only charge once for quoted rank");
        var tuned=menu.getSlot(0).remove(1);
        var sword=new NightKatana.Build(false,false).model(false);
        menu.getSlot(0).set(sword);
        p.getInventory().add(new ItemStack(Items.FLINT,2));
        h.assertTrue(menu.clickMenuButton(p,menu.action(1)),"Temper installed blade");
        var bench=pos.west();
        level.setBlockAndUpdate(bench,BladeBench.BLOCK.get().defaultBlockState());
        var assembly=new BladeBench.Menu(2,p.getInventory(),ContainerLevelAccess.create(level,bench));
        assembly.getSlot(0).set(menu.getSlot(0).remove(1));
        assembly.getSlot(5).set(tuned);
        h.assertTrue(assembly.clickMenuButton(p,0)&&BladeTempering.rank(assembly.mounted(5),5)==1,"Mount tuned fitting");
        assembly.getSlot(1).set(new ItemStack(NightKatana.FIRE.get()));
        h.assertTrue(assembly.clickMenuButton(p,0)&&BladeTempering.rank(assembly.mounted(1),1)==0
                && p.getInventory().items.stream().anyMatch(s->s.is(NightKatana.ICE.get())&&BladeTempering.rank(s,1)==1),
                "Removed blade keeps its rank without copying it to replacement");
        menu.getSlot(0).set(assembly.getSlot(0).remove(1));
        menu.removed(p);
        var restored=new BladeBench.Rack(pos,state);
        restored.loadAdditional(rack.getUpdateTag(level.registryAccess()),level.registryAccess());
        h.assertTrue(ItemStack.matches(restored.item(),rack.item()) && BladeTempering.rank(restored.item(),5)==1,"Saved blade includes fitting levels");
        level.destroyBlock(pos.east(),true);
        var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(2));
        h.assertTrue(level.isEmptyBlock(pos)&&!menu.stillValid(p)
                && drops.stream().filter(d->d.getItem().is(NightKatana.SWORD.get())).count()==1
                && drops.stream().filter(d->d.getItem().is(BladeBench.TEMPER_ITEM.get())).count()==1,"Right half drops one bench and one sword");
        h.succeed();
    }

    @GameTest(template="combat")
    public static void fittingCommandsAndCharge(GameTestHelper h) {
        var sword=new ItemStack(NightKatana.SWORD.get());
        var build=new NightKatana.Build(false,false,NightKatana.Fitting.FOCUS,NightKatana.Fitting.STORM,NightKatana.Fitting.MOON);
        build.write(sword);
        for (var guard:List.of(true,false)) {
            var chain=new NightKatana.Chain();
            chain.next(sword,true,0);
            chain.next(sword,!guard,6);
            h.assertTrue(chain.next(sword,true,12)==(guard?NightKatana.Move.THUNDER:NightKatana.Move.WAVE),"Wrong fitting command");
        }
        var chain=new NightKatana.Chain();
        chain.next(sword,true,0);
        h.assertTrue(chain.finishCharge(sword,11)==0,"Short hold charged");
        chain.next(sword,true,20);
        h.assertTrue(chain.finishCharge(sword,51)==30 && chain.finishCharge(sword,52)==0,"Charge limit or double release");
        chain.next(sword,true,70);
        h.assertTrue(chain.finishCharge(sword.copy(),90)==0,"Charge transferred to a different weapon");
        new NightKatana.Build(true,true).write(sword);
        chain.next(sword,true,110);
        h.assertTrue(chain.finishCharge(sword,142)==0,"Charged without fitting");
        h.succeed();
    }

    @GameTest(template="combat")
    public static void waveAndLightningRespectWalls(GameTestHelper h) {
        var p=player(h);
        p.setYRot(0); p.setXRot(0);
        var level=h.getLevel();
        var first=EntityType.IRON_GOLEM.create(level);
        var second=EntityType.IRON_GOLEM.create(level);
        var blocked=EntityType.IRON_GOLEM.create(level);
        int z=0;
        for (var mob:List.of(first,second,blocked)) {
            mob.setPos(p.position().add(0,0,z+=4));
            mob.setNoAi(true);
            level.addFreshEntity(mob);
        }
        for (int i=0;i<4;i++) level.setBlockAndUpdate(p.blockPosition().south(10).above(i),Blocks.STONE.defaultBlockState());
        var build=new NightKatana.Build(false,false,NightKatana.Fitting.NONE,NightKatana.Fitting.STORM,NightKatana.Fitting.MOON);
        var wave=new KatanaSkills.Wave(p,KatanaSkills.path(p,false),build);
        for (int i=0;i<10;i++) if (wave.tick(p)) break;
        h.assertTrue(first.getHealth()==85 && second.getHealth()==85 && blocked.getHealth()==100,"Piercing wave should hit once, not through blocks");
        KatanaSkills.thunder(p,KatanaSkills.path(p,true),build);
        h.assertTrue(first.getHealth()<85 && blocked.getHealth()==100,"Thunder missed nearest visible target");
        first.discard(); second.discard(); blocked.discard();
        h.succeed();
    }

    @GameTest(template="combat")
    public static void fullTemperChangesCombatAndCooldown(GameTestHelper h){
        var p=player(h);
        p.setYRot(0);
        var build=new NightKatana.Build(true,false,NightKatana.Fitting.FOCUS,NightKatana.Fitting.STORM,NightKatana.Fitting.WITHER);
        var sword=build.model(false);
        h.assertTrue(NightKatana.flurryCooldown(sword)==60,"Base flurry cooldown is three seconds");
        for(int i=1;i<=5;i++)BladeTempering.set(sword,i,5);
        p.setItemInHand(InteractionHand.MAIN_HAND,sword);
        var dummy=h.spawn(EntityType.IRON_GOLEM,2,2,4);
        NightKatana.strike(p,build,NightKatana.Move.CHARGE,30);
        h.assertTrue(dummy.getHealth()==18 && dummy.isOnFire(),"Max blade, grip and scabbard add 45 damage to charged cut");
        h.assertTrue(NightKatana.flurryCooldown(sword)==40,"Max wither knot reduces cooldown to two seconds");
        h.succeed();
    }

    @GameTest(template="combat")
    public static void movesAndDamage(GameTestHelper h) {
        var p=player(h);
        p.setYRot(0);
        var sword=new ItemStack(NightKatana.SWORD.get());
        p.setItemInHand(InteractionHand.MAIN_HAND,sword);
        var target=EntityType.COW.create(h.getLevel());
        target.setPos(p.position().add(0,0,2));
        h.getLevel().addFreshEntity(target);
        NightKatana.press(p,false);
        h.assertTrue(target.getHealth()<target.getMaxHealth() && CatalogueEquipment.getData(sword).getBoolean("Drawn"),"Draw strike");
        target.discard();
        for (boolean fire:List.of(false,true)) for (boolean reach:List.of(false,true)) {
            var data=CatalogueEquipment.getData(sword);
            data.putBoolean("Ember",fire); data.putBoolean("Reach",reach); CatalogueEquipment.setData(sword,data);
            var seq=new NightKatana.Chain();
            h.assertTrue(seq.next(sword,false,1)==NightKatana.Move.FIRST && seq.next(sword,false,5)==NightKatana.Move.SECOND &&
                    seq.next(sword,false,9)==NightKatana.Move.THIRD,"Three stage sequence");
            for (String keys:List.of("RRL","LRL","LLR")) {
                var chain=new NightKatana.Chain();
                for (int i=0;i<2;i++) chain.next(sword,keys.charAt(i)=='R',i*5);
                var expected=switch(keys) {
                    case "RRL" -> NightKatana.Move.DASH;
                    case "LRL" -> fire ? NightKatana.Move.BLAZE : NightKatana.Move.FROST;
                    default -> reach ? NightKatana.Move.WIND : NightKatana.Move.BREAK;
                };
                h.assertTrue(chain.next(sword,keys.charAt(2)=='R',10)==expected && chain.next(sword,false,11)==null,"Combo "+keys);
            }
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void vaultPathsAndLoot(GameTestHelper h) {
        for (int seed=0;seed<100;seed++) {
            var layout=new SignalVault.Layout(seed);
            var pending=new ArrayDeque<Integer>();
            var visited=new HashSet<Integer>();
            pending.add(24);
            while (!pending.isEmpty()) {
                int a=pending.remove();
                if (!visited.add(a)) continue;
                for (int b:new int[]{a-7,a+7,a-1,a+1}) if (b>=0 && b<49 && Math.abs(a%7-b%7)<=1 &&
                        layout.open[2*(a%7+b%7)+2][2*(a/7+b/7)+2]) pending.add(b);
            }
            h.assertTrue(visited.size()==49 && layout.farthest!=24,"Unreachable vault for seed "+seed);
        }
        for (var type:List.of(VaultGuard.SHADE,VaultGuard.RELAY,VaultGuard.HAMMER))
            h.assertTrue(type.get().create(h.getLevel()).getMaxHealth()>=20,"Guard attributes");
        var params=new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN,Vec3.ZERO).create(LootContextParamSets.CHEST);
        for (String name:List.of("signal_cache","signal_core")) {
            var loot=h.getLevel().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,StarfallBlueprint.id("chests/"+name)));
            h.assertTrue(loot.getRandomItems(params).size() >= (name.equals("signal_cache") ? 5:9),"Empty loot table "+name);
        }
        h.succeed();
    }

    @GameTest(template="combat")
    public static void vaultAcrossChunks(GameTestHelper h) {
        var level=h.getLevel();
        var top=h.absolutePos(new BlockPos(30,19,30));
        var maze=new SignalVault.Maze(top);
        var base=top.below(16);
        for (var chunk:maze.getBoundingBox().intersectingChunks().toList()) {
            var clip=new net.minecraft.world.level.levelgen.structure.BoundingBox(
                    chunk.getMinBlockX(),level.getMinBuildHeight(),chunk.getMinBlockZ(),
                    chunk.getMaxBlockX(),level.getMaxBuildHeight()-1,chunk.getMaxBlockZ());
            maze.postProcess(level,level.structureManager(),level.getChunkSource().getGenerator(),
                    level.random,clip,chunk,top);
        }
        for (int i=1;i<=16;i++) h.assertTrue(level.getBlockState(base.above(i)).is(Blocks.LADDER),"Broken entry at "+i);
        int chests=0;
        for (int x=-12;x<=12;x+=4) for (int z=-12;z<=12;z+=4) {
            if (level.getBlockEntity(base.offset(x,1,z)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                h.assertTrue(!chest.isEmpty(),"Chest not populated");
                chests++;
            }
        }
        h.assertTrue(chests>=4,"Vault cache count: "+chests);
        var guards=level.getEntitiesOfClass(VaultGuard.class,new net.minecraft.world.phys.AABB(base).inflate(14,5,14));
        h.assertTrue(guards.size()>=6,"Missing guards");
        for (var guard:guards) {
            h.assertTrue(level.noCollision(guard,guard.getBoundingBox()),"Guard inside wall");
            guard.discard();
        }
        h.succeed();
    }
}
