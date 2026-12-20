package cn.starfall.blueprint;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class AirWeaponGameTests {
    private static AirWeapons.Gun place(GameTestHelper h,BlockPos p,AirWeapons.Mount block,int energy) {
        var l=h.getLevel();
        l.setBlockAndUpdate(p,block.defaultBlockState().setValue(AirWeapons.Mount.FACING,Direction.EAST));
        var input=l.getCapability(Capabilities.EnergyStorage.BLOCK,p,Direction.WEST);
        for (int n=energy;n>0;n-=2000) h.assertTrue(input.receiveEnergy(Math.min(n,2000),false)==Math.min(n,2000),"Input");
        return (AirWeapons.Gun)l.getBlockEntity(p);
    }

    @GameTest(template="combat_arena",batch="gun_pulse")
    public static void pulseFire(GameTestHelper h) {
        var l=h.getLevel();
        var p=h.absolutePos(new BlockPos(3,6,5));
        var gun=place(h,p,AirWeapons.PULSE.get(),240);
        var target=EntityType.IRON_GOLEM.create(l);
        target.setPos(Vec3.atBottomCenterOf(p.east(6)));
        target.setNoAi(true);
        target.setNoGravity(true);
        l.addFreshEntity(target);
        l.setBlockAndUpdate(p.east(9),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(p.below(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(2,()->{
            h.assertTrue(target.getHealth()<target.getMaxHealth() && !gun.fire(l),"Redstone pulse and cooldown");
            h.assertTrue(l.getCapability(Capabilities.EnergyStorage.BLOCK,p,null).getEnergyStored()==120,"First pulse cost");
        });
        h.runAfterDelay(8,()->{
            h.assertTrue(l.getCapability(Capabilities.EnergyStorage.BLOCK,p,null).getEnergyStored()==0,"Repeat pulse cost");
            h.assertTrue(l.getBlockState(p.east(9)).is(Blocks.STONE),"No terrain damage");
            h.succeed();
        });
    }

    @GameTest(template="combat_arena",batch="gun_lance",timeoutTicks=140)
    public static void boreStopsAtOutpost(GameTestHelper h) {
        var l=h.getLevel();
        // Keep the entire beam above the arena's barrier roof.
        var p=h.absolutePos(new BlockPos(3,15,6));
        var gun=place(h,p,AirWeapons.LANCE.get(),80000);
        var terminal=p.east(44);
        l.setBlockAndUpdate(terminal,Outpost.BLOCK.get().defaultBlockState());
        for (int x=6;x<=14;x++) for (int y=-4;y<=4;y++)
            l.setBlockAndUpdate(p.offset(x,y,0),Blocks.STONE.defaultBlockState());
        h.assertTrue(gun.fire(l) && !gun.fire(l),"Only one shot");
        h.succeedWhen(()->{
            h.assertTrue(l.isEmptyBlock(p.east(11)) && l.isEmptyBlock(p.east(8).above(4)) &&
                    l.isEmptyBlock(p.east(8).below(4)),"Nine block bore: "+l.getBlockState(p.east(11))+" top "+l.getBlockState(p.east(8).above(4))+" bottom "+l.getBlockState(p.east(8).below(4)));
            h.assertTrue(l.getBlockState(p.east(12)).is(Blocks.STONE),"Protected block");
            l.setBlockAndUpdate(terminal,Blocks.AIR.defaultBlockState());
        });
    }

    @GameTest(template="combat_arena",batch="gun_diagonal")
    public static void diagonalBore(GameTestHelper h) {
        var level=h.getLevel();
        var origin=h.absolutePos(new BlockPos(2,15,2));
        var bore=new AirWeaponShot(Vec3.atCenterOf(origin),new Vec3(1,0,1).normalize()).lance(level);
        var wall=origin.offset(7,0,7);
        for (int z=-6;z<=6;z++) level.setBlockAndUpdate(wall.south(z),Blocks.STONE.defaultBlockState());
        h.succeedWhen(()->{
            bore.advance(level);
            for (int z=-5;z<=5;z++) h.assertTrue(level.isEmptyBlock(wall.south(z)),"Continuous diagonal cut");
            h.assertTrue(level.getBlockState(wall.south(6)).is(Blocks.STONE),"Outside beam");
        });
    }

    @GameTest(template="combat_arena",batch="gun_ammo")
    public static void missileFeed(GameTestHelper h) {
        var l=h.getLevel();
        var p=h.absolutePos(new BlockPos(3,6,5));
        var gun=place(h,p,AirWeapons.LAUNCHER.get(),0);
        var loader=l.getCapability(Capabilities.ItemHandler.BLOCK,p,Direction.UP);
        h.assertTrue(!loader.insertItem(0,new ItemStack(Items.STICK),false).isEmpty(),"Reject wrong ammo");
        loader.insertItem(0,Haijia.stack("hj_missile",2),false);
        h.assertTrue(!gun.fire(l) && loader.getStackInSlot(0).getCount()==2,"No power");
        var input=l.getCapability(Capabilities.EnergyStorage.BLOCK,p,null);
        input.receiveEnergy(480,false);
        var target=EntityType.IRON_GOLEM.create(l);
        target.setPos(Vec3.atBottomCenterOf(p.east(7)));
        target.setNoAi(true);
        target.setNoGravity(true);
        l.addFreshEntity(target);
        h.assertTrue(gun.fire(l) && !gun.fire(l) && input.getEnergyStored()==240 && loader.getStackInSlot(0).getCount()==1,"One missile");
        loader.extractItem(0,1,false);
        h.runAfterDelay(23,()->{
            h.assertTrue(!gun.fire(l) && input.getEnergyStored()==240,"Empty launcher");
            h.assertTrue(target.getHealth()<target.getMaxHealth(),"Unpiloted missile explodes");
            h.succeed();
        });
    }
}
