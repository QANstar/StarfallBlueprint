package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import static cn.starfall.blueprint.FusionPlant.Part.*;

/** Deterministic damage pattern shared by every chunk intersecting the annex. */
final class FusionRuin {
    static final Map<BlockPos,FusionPlant.Part> salvage;
    static {
        var pattern=new LinkedHashMap<BlockPos,FusionPlant.Part>();
        var quotas=Map.of(CASING,96,COIL,32,WINDOW,16,PORT,1,CONTROL,1);
        quotas.forEach((part,count)->{
            var candidates=FusionPlant.layout.entrySet().stream().filter(e->e.getValue()==part)
                    .map(Map.Entry::getKey).sorted(Comparator.comparingInt(p->p.getY()*3+p.getX()+p.getZ())).toList();
            for(int i=0;i<count;i++)pattern.put(candidates.get(i).above(),part);
        });
        // A detached section of the upper coil lies beside the maintenance walkway.
        var broken=pattern.entrySet().stream().filter(e->e.getValue()==COIL && e.getKey().getY()==4).map(Map.Entry::getKey).limit(4).toList();
        for(int i=0;i<broken.size();i++){pattern.remove(broken.get(i));pattern.put(new BlockPos(6+i,1,3),COIL);}
        salvage=Map.copyOf(pattern);
    }
    static Block block(int x,int h,int z){
        var part=salvage.get(new BlockPos(x,h,z));if(part!=null)return FusionPlant.block(part);
        if(h<0)return Blocks.TUFF;
        if(h==0)return (Math.abs(z)==6 || Math.abs(x)==6)?Blocks.YELLOW_TERRACOTTA:Blocks.CRACKED_DEEPSLATE_TILES;
        if(z==8 && x<9 && x!=2 && x!=3 && h==2)return x%4==0?Blocks.CUT_COPPER:Blocks.OXIDIZED_COPPER;
        if(z==8 && x%4==0 && h==1)return Blocks.POLISHED_BLACKSTONE;
        if((Math.abs(x)==12 || Math.abs(z)==12) && Math.abs(z)>3 && h<=1+Math.floorMod(x+z,3))return Blocks.CRACKED_STONE_BRICKS;
        return Blocks.AIR;
    }
}
