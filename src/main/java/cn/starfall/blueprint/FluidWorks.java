package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

final class FluidWorks {
    static final Set<String> DEVICES=Set.of("industrial_pipe","pressure_pipe","phase_pipe","small_tank",
        "industrial_tank","bulk_tank","industrial_pump","bio_reactor","grid_monitor");
    static final List<String> FILTERS=List.of("","water","bio");
    static boolean large(String k){return k.equals("bio_reactor")||k.equals("bulk_tank");}
    static boolean tank(String k){return k.equals("small_tank")||k.equals("industrial_tank")||k.equals("bulk_tank");}
    static boolean passive(String k){return tank(k)||k.equals("grid_monitor");}
    static int capacity(String k,int fallback){
        return switch(k){
            case "small_tank","industrial_pump","bio_reactor" -> 64000;
            case "industrial_tank" -> 1024000;
            case "bulk_tank" -> 16384000;
            default -> fallback;
        };
    }
    static int rate(List<IndustryBlockEntity> nodes){
        // Valves set direction, not pipe grade. A standalone valve retains its old rate.
        return nodes.stream().filter(n->!n.kind().equals("fluid_valve")).mapToInt(n->switch(n.kind()){
            case "industrial_pipe" -> 1000;
            case "pressure_pipe" -> 8000;
            case "phase_pipe" -> 32000;
            default -> 100;
        }).min().orElse(100);
    }
    static boolean online(IndustryBlockEntity be){
        return !be.isRemoved()&&(!large(be.kind())||AggregateMachines.ready(be))&&!be.redstoneStopped();
    }
    static BlockPos root(Level l,BlockPos p){
        if(l.getBlockEntity(p) instanceof Fabricator f && f.root()!=null)return f.root().getBlockPos();
        if(l.getBlockEntity(p) instanceof LargeMachinePartEntity part){
            var owner=part.owner();if(owner!=null)return owner.getBlockPos();
        }
        return p;
    }
    static boolean sameTank(Level l,BlockPos a,BlockPos b){return root(l,a).equals(root(l,b));}
    static String savedFilter(String k,CompoundTag tag){
        String key=tag.getString("PipeFilter");
        return ConduitBlock.FLUID.contains(k)&&FILTERS.contains(key)?key:"";
    }
    static void filter(IndustryBlockEntity be,Player player){
        be.fluidFilter=FILTERS.get((FILTERS.indexOf(be.fluidFilter)+1)%FILTERS.size());be.setChanged();
        player.displayClientMessage(Component.translatable("pipe.filter."+be.fluidFilter),true);
    }
}
