package cn.starfall.blueprint;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class FieldGameTests {
    @GameTest(template="combat_arena", batch="field_protection")
    public static void outpostBoundary(GameTestHelper h) {
        var l=h.getLevel();
        BlockPos p=h.absolutePos(new BlockPos(4,2,4));
        l.setBlockAndUpdate(p,Outpost.BLOCK.get().defaultBlockState());
        h.assertTrue(!Outpost.allows(l,p.above(32)) && Outpost.allows(l,p.above(33)), "Sphere boundary");
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(p.above()));
        var menu=Outpost.menu(1,l,p);
        h.assertTrue(menu.clickMenuButton(player,1) && menu.radius()==24 && Outpost.allows(l,p.above(25)),"Resize");
        l.setBlockAndUpdate(p.east(),Outpost.BLOCK.get().defaultBlockState());
        h.assertTrue(menu.clickMenuButton(player,0) && !Outpost.allows(l,p),"Overlapping denial");
        l.setBlockAndUpdate(p.east(),Blocks.AIR.defaultBlockState());
        h.assertTrue(Outpost.allows(l,p),"Removal clears second zone");
        menu.clickMenuButton(player,0);
        l.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
        h.assertTrue(Outpost.allows(l,p) && !menu.stillValid(player),"Stale menu");
        h.succeed();
    }

    @GameTest(template="combat_arena", batch="field_equipment")
    public static void fieldEquipment(GameTestHelper h) {
        var stack=PowerCell.ITEM.get().getDefaultInstance();
        var battery=stack.getCapability(Capabilities.EnergyStorage.ITEM);
        h.assertTrue(battery!=null && battery.getMaxEnergyStored()==1_000_000,"Battery capability");
        battery.receiveEnergy(500,false);
        h.assertTrue(battery.getEnergyStored()==450 && battery.extractEnergy(200,true)==200 &&
                battery.extractEnergy(200,false)==200 && CatalogueEquipment.energy(stack.copy()).getEnergyStored()==250,"Charge and discharge");
        var l=h.getLevel();
        var a=SalvageBot.SAPPER.get().create(l);
        var b=SalvageBot.SENTRY.get().create(l);
        h.assertTrue(!a.sentry() && b.sentry() && a.getMaxHealth()>b.getMaxHealth(),"Independent bot types");
        h.succeed();
    }

    @GameTest(template="combat_arena", batch="field_dash")
    public static void devilRush(GameTestHelper h) {
        var l=h.getLevel();
        var p=h.absolutePos(new BlockPos(2,2,4));
        for (int x=0;x<=12;x++) l.setBlockAndUpdate(p.east(x).below(),Blocks.STONE.defaultBlockState());
        var boss=WandererWeapons.WHITE_DEVIL.get().create(l);
        var target=net.minecraft.world.entity.EntityType.IRON_GOLEM.create(l);
        target.setNoAi(true);
        target.setPos(Vec3.atBottomCenterOf(p.east(6)));
        boss.setPos(Vec3.atBottomCenterOf(p));
        l.addFreshEntity(target);
        l.addFreshEntity(boss);
        boss.setTarget(target);
        h.succeedWhen(()->h.assertTrue(boss.dashTime()<0 && target.getHealth()<target.getMaxHealth()
                && boss.getX()>p.getX()+4,"Dash hits along the swept path"));
    }

    @GameTest(template="combat_arena", batch="field_motor")
    public static void engineNetwork(GameTestHelper h) {
        var mods=net.neoforged.fml.ModList.get();
        if (Boolean.getBoolean("starfall.testAero")) h.assertTrue(mods.isLoaded("create") && mods.isLoaded("sable") && mods.isLoaded("aeronautics"),"Missing Create Aeronautics stack");
        if (mods.isLoaded("create")) EngineCheck.run(h);
        else h.succeed();
    }

    private static final class EngineCheck {
        static void run(GameTestHelper h) {
            var l=h.getLevel();
            BlockPos p=h.absolutePos(new BlockPos(4,2,4));
            l.setBlockAndUpdate(p,CreateEngine.BLOCK.get().defaultBlockState().setValue(CreateEngine.Motor.FACING,Direction.EAST));
            l.setBlockAndUpdate(p.east(),com.simibubi.create.AllBlocks.SHAFT.getDefaultState()
                    .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,Direction.Axis.X));
            var drive=(CreateEngine.Drive)l.getBlockEntity(p);
            var shaft=(com.simibubi.create.content.kinetics.base.KineticBlockEntity)l.getBlockEntity(p.east());
            var input=l.getCapability(Capabilities.EnergyStorage.BLOCK,p,Direction.WEST);
            var player=h.makeMockPlayer(GameType.SURVIVAL);
            player.setPos(Vec3.atCenterOf(p.above()));
            var menu=new CreateEngine.Menu(1,player.getInventory(),drive);
            h.assertTrue(input.receiveEnergy(512,false)==512 && !input.canExtract(),"Input port");
            h.runAfterDelay(4,()->{
                h.assertTrue(Math.abs(shaft.getSpeed())==32 && input.getEnergyStored()<512,"Connected Create shaft");
                menu.clickMenuButton(player,4);
                menu.clickMenuButton(player,5);
                var cell=PowerCell.ITEM.get().getDefaultInstance();
                CatalogueEquipment.energy(cell).receiveEnergy(500,false);
                menu.getSlot(0).set(cell);
            });
            h.runAfterDelay(15,()->{
                h.assertTrue(shaft.getSpeed()==-48 && CatalogueEquipment.energy(menu.getSlot(0).getItem()).getEnergyStored()<450,"Reverse under battery power");
                menu.clickMenuButton(player,2);
            });
            h.runAfterDelay(18,()->{
                h.assertTrue(shaft.getSpeed()==0,"Stops on zero command");
                l.setBlockAndUpdate(p.west(),CatalogueContent.BLOCKS.get("cable").get().defaultBlockState());
                l.setBlockAndUpdate(p.west(2),CatalogueContent.BLOCKS.get("g01").get().defaultBlockState());
                var generator=(IndustryBlockEntity)l.getBlockEntity(p.west(2));
                generator.setPower(1000);
                IndustryNetworks.tick((IndustryBlockEntity)l.getBlockEntity(p.west()));
                h.assertTrue(input.getEnergyStored()>0,"Generator via cable");
                int before=input.getEnergyStored();
                l.setBlockAndUpdate(p.south(),CatalogueContent.BLOCKS.get("s02").get().defaultBlockState());
                var bank=(IndustryBlockEntity)l.getBlockEntity(p.south());
                bank.setPower(2000);
                IndustryNetworks.tick(bank);
                h.assertTrue(input.getEnergyStored()>before,"Direct storage input");
                h.succeed();
            });
        }
    }
}
