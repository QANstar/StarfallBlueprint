package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

public final class IndustryEnergy {
    static final int WIND=640, WATER=500, SOLAR=1200, LAVA_FLOW=4000, GEOTHERMAL=640;
    static final int BIO_PER_MB=2000, MAX_LAYERS=6;
    static int outputLimit(IndustryBlockEntity be){
        return switch(be.kind()){
            case "g01" -> be.fuelRate;
            case "g02" -> WIND;
            case "g03" -> WATER;
            case "g04" -> SOLAR;
            case "g05" -> bioRate(Math.max(1,be.bioLayers)); // Allow stored charge out even after dismantling.
            case "g06" -> LAVA_FLOW;
            case "g07" -> GEOTHERMAL;
            default -> 0;
        };
    }
    public static void tick(IndustryBlockEntity be){
        Level level=be.getLevel();String key=be.kind();long room=be.capacity()-be.getPower();int generated=0;
        if(be.peakCooldown>0){be.peakCooldown--;if(be.peakCooldown==0)be.peakTicks=0;}
        switch(key){
            case "g01"->{if(room>0){if(be.fuelHeat==0)GeneratorFuel.refuel(be);generated=(int)Math.min(Math.min(be.fuelRate,be.fuelHeat),room);be.fuelHeat-=generated;}}
            case "g02"->{if(level.dimensionType().hasSkyLight()&&level.canSeeSky(be.getBlockPos().above()))generated=(int)Math.min(room,be.getBlockPos().getY()>=96?WIND:WIND/2);}
            case "g04"->{if(level.dimensionType().hasSkyLight()&&level.isDay()&&level.canSeeSky(be.getBlockPos().above()))generated=(int)Math.min(room,level.isRaining()?SOLAR/2:SOLAR);}
            case "g03", "g06" -> {
                if(room>0 && be.lastFlowTick!=level.getGameTime()){
                    generated=flowPower(be,room,key.equals("g06"));
                    if(generated>0)be.lastFlowTick=level.getGameTime();
                }
            }
            case "g07"->generated=(int)Math.min(room,geothermalPower(level,be.getBlockPos().below()));
            case "g05"->generated=bioPower(be,room);
            case "pump","industrial_pump","dew"->pump(be);
            default->{}
        }
        if(generated>0){be.setPower(be.getPower()+generated);be.status=1;}else if(be.generator())be.status=room==0?5:2;
        var chargeSlot=be.stock.get(18);
        if(PowerCell.accepts(chargeSlot)&&be.getPower()>0){var target=CatalogueEquipment.energy(chargeSlot);int accepted=target.receiveEnergy((int)Math.min(512,be.getPower()),false);be.setPower(be.getPower()-accepted);}
        else if(chargeSlot.getItem() instanceof BestMechItem&&(be.generator()||be.kind().equals("s02"))&&be.getPower()>0){var target=BestMechItem.energy(chargeSlot);int accepted=target.receiveEnergy((int)Math.min(50_000,be.getPower()),false);if(accepted>0)be.setPower(be.getPower()-accepted);}
    }
    private static int flowPower(IndustryBlockEntity be,long room,boolean lava){
        Level level=be.getLevel();
        for(Direction d:Direction.values()){
            BlockPos flow=be.getBlockPos().relative(d);
            if(!level.hasChunkAt(flow))continue;
            var fluid=level.getFluidState(flow);
            if(fluid.isSource() || !fluid.is(lava?Fluids.FLOWING_LAVA:Fluids.FLOWING_WATER))continue;
            if(!lava || lavaOrigin(level,flow)!=null)return (int)Math.min(room,lava?LAVA_FLOW:WATER);
        }
        return 0;
    }

    public static int bioRate(int layers){return layers<=0?0:8000 << (Math.min(layers,MAX_LAYERS)-1);}

    // Only contiguous full stages above the controller count. Never force-load a neighbour.
    private static int bioLayers(Level level,BlockPos base){
        for(int layer=1;layer<=MAX_LAYERS;layer++){
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
                BlockPos pos=base.offset(x,layer,z);
                var block=x==0&&z==0?Blocks.BLAST_FURNACE:x*z==0?Blocks.COPPER_BLOCK:Blocks.IRON_BLOCK;
                if(!level.hasChunkAt(pos))return layer-1;
                var state=level.getBlockState(pos);
                if(!state.is(block) && !(block==Blocks.COPPER_BLOCK && state.is(Blocks.WAXED_COPPER_BLOCK)))return layer-1;
            }
        }
        return MAX_LAYERS;
    }

    private static int bioPower(IndustryBlockEntity be,long room){
        be.bioLayers=bioLayers(be.getLevel(),be.getBlockPos());
        var fuel=be.tanks[0];var water=be.tanks[1];
        if(be.bioLayers==0 || !fuel.getFluid().is(CatalogueFluids.fluid("bio")) || !water.getFluid().is(Fluids.WATER))return 0;
        int n=(int)Math.min(Math.min(room,bioRate(be.bioLayers))/BIO_PER_MB,Math.min(fuel.getFluidAmount(),water.getFluidAmount()));
        if(n<=0)return 0;
        fuel.drain(n,FluidAction.EXECUTE);
        water.drain(n,FluidAction.EXECUTE);
        return n*BIO_PER_MB;
    }
    private static boolean isLava(Level level,BlockPos pos){
        return level.hasChunkAt(pos)&&(level.getFluidState(pos).is(Fluids.LAVA)||level.getFluidState(pos).is(Fluids.FLOWING_LAVA));
    }
    /** Find a real source within 64 loaded upstream positions; unresolved flows supply no power. */
    private static BlockPos lavaOrigin(Level level,BlockPos start){
        BlockPos current=start;Set<BlockPos> seen=new HashSet<>();
        for(int i=0;i<64&&seen.add(current);i++){
            if(!isLava(level,current))return null;
            if(level.getFluidState(current).is(Fluids.LAVA)&&level.getFluidState(current).isSource())return current;
            BlockPos up=current.above();if(isLava(level,up)){current=up;continue;}
            BlockPos next=null;int amount=level.getFluidState(current).getAmount();
            for(Direction d:Direction.Plane.HORIZONTAL){
                BlockPos p=current.relative(d);
                if(isLava(level,p)&&level.getFluidState(p).getAmount()>amount&&(next==null||p.asLong()<next.asLong()))next=p;
            }
            if(next==null)return null;current=next;
        }
        return null;
    }
    private static int geothermalPower(Level level,BlockPos below){
        if(!level.hasChunkAt(below))return 0;
        var state=level.getBlockState(below);
        // Heat sources are persistent: this simplified utilization never consumes them.
        if(level.getFluidState(below).is(Fluids.LAVA)&&level.getFluidState(below).isSource())return GEOTHERMAL;
        if(state.is(Blocks.MAGMA_BLOCK))return 320;
        if(state.is(Blocks.SOUL_CAMPFIRE)&&state.getValue(CampfireBlock.LIT))return 180;
        if(state.is(Blocks.CAMPFIRE)&&state.getValue(CampfireBlock.LIT))return 120;
        return 0;
    }
    private static void pump(IndustryBlockEntity be){
        boolean fast=be.kind().equals("industrial_pump"),pump=fast||be.kind().equals("pump");Level level=be.getLevel();BlockPos below=be.getBlockPos().below();
        boolean source=!pump||level.hasChunkAt(below)&&level.getBlockState(below).is(Blocks.WATER)&&level.getFluidState(below).isSource();
        if(!source || pump && !level.getGameRules().getBoolean(GameRules.RULE_WATER_SOURCE_CONVERSION) && !Outpost.allows(level,below)){be.status=3;return;}
        FluidStack output=new FluidStack(Fluids.WATER,1000);
        if(be.tanks[0].fill(output,FluidAction.SIMULATE)<1000){be.status=5;return;}
        int cost=fast?1000:pump?50:200;if(be.getPower()<cost){be.status=4;return;}
        be.setPower(be.getPower()-cost);be.progressTicks++;be.processTicks=fast?1:20;be.status=1;
        if(be.progressTicks>=be.processTicks){
            if(pump&&!level.getGameRules().getBoolean(GameRules.RULE_WATER_SOURCE_CONVERSION))level.setBlock(below,Blocks.AIR.defaultBlockState(),3);
            be.tanks[0].fill(output,FluidAction.EXECUTE);be.progressTicks=0;
        }
        be.setChanged();
    }
}
