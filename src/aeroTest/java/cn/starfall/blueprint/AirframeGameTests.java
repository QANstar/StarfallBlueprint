package cn.starfall.blueprint;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class AirframeGameTests {
    @GameTest(template="combat_arena", batch="airframe_weapons")
    public static void rotatingLauncher(GameTestHelper h) {
        var l=h.getLevel();
        var p=h.absolutePos(new BlockPos(5,8,5));
        l.setBlockAndUpdate(p,AirWeapons.LAUNCHER.get().defaultBlockState().setValue(AirWeapons.Mount.FACING,Direction.EAST));
        var gun=(AirWeapons.Gun)l.getBlockEntity(p);
        gun.magazine.setItem(0,Haijia.stack("hj_missile",2));
        l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,p,null).receiveEnergy(480,false);
        int x=p.getX(),y=p.getY(),z=p.getZ();
        var craft=SubLevelAssemblyHelper.assembleBlocks(l,p,java.util.List.of(p),new BoundingBox3i(x,y,z,x,y,z));
        var center=craft.getPlot().getCenterBlock();
        var moved=(AirWeapons.Gun)l.getBlockEntity(center);
        craft.logicalPose().orientation().rotationY(Math.PI/2);
        h.assertTrue(moved.fire(l) && moved.magazine.getItem(0).getCount()==1,"Assembled gun retains charge and missiles");
        var shots=l.getEntitiesOfClass(OrbitalStrike.class,new net.minecraft.world.phys.AABB(p).inflate(3));
        h.assertTrue(shots.size()==1 && shots.getFirst().getDeltaMovement().z<-3,"Rotated world-space missile");
        h.assertTrue(l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(p).inflate(2),e -> e.getItem().is(Haijia.item("hj_missile"))).isEmpty(),"No duplicate ammo");
        shots.getFirst().discard();
        h.succeed();
    }

    @GameTest(template="combat_arena", batch="airframe")
    public static void airframeDrive(GameTestHelper h) {
        var l=h.getLevel();
        BlockPos p=h.absolutePos(new BlockPos(4,5,4));
        l.setBlockAndUpdate(p,CreateEngine.BLOCK.get().defaultBlockState().setValue(CreateEngine.Motor.FACING,Direction.EAST));
        l.setBlockAndUpdate(p.east(),AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
        var drive=(CreateEngine.Drive)l.getBlockEntity(p);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var menu=new CreateEngine.Menu(1,player.getInventory(),drive);
        var cell=PowerCell.ITEM.get().getDefaultInstance();
        CatalogueEquipment.energy(cell).receiveEnergy(512,false);
        menu.getSlot(0).set(cell);
        h.runAfterDelay(2,()->{
            int x=p.getX(),y=p.getY(),z=p.getZ();
            var craft=SubLevelAssemblyHelper.assembleBlocks(l,p,java.util.List.of(p,p.east()),new BoundingBox3i(x,y,z,x+1,y,z));
            var center=craft.getPlot().getCenterBlock();
            h.runAfterDelay(5,()->{
                var moved=(CreateEngine.Drive)l.getBlockEntity(center);
                var shaft=(KineticBlockEntity)l.getBlockEntity(center.east());
                var movedMenu=new CreateEngine.Menu(2,player.getInventory(),moved);
                h.assertTrue(!craft.isRemoved() && movedMenu.getSlot(0).getItem().is(PowerCell.ITEM.get()),"Battery aboard");
                h.assertTrue(Math.abs(shaft.getSpeed())==32,"Powered shaft after assembly: "+shaft.getSpeed()+" motor="+moved.getSpeed()+" cmd="+moved.getGeneratedSpeed()+" energy="+CatalogueEquipment.energy(movedMenu.getSlot(0).getItem()).getEnergyStored());
                h.assertTrue(l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(p).inflate(2), e -> e.getItem().is(PowerCell.ITEM.get())).isEmpty(),"No duplicate battery");
                h.succeed();
            });
        });
    }
}
