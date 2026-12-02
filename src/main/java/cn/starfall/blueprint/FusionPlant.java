package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.registries.*;

/** Relative coordinates are measured from the centre of the foundation, looking into the console. */
final class FusionPlant {
    enum Part { CASING, COIL, WINDOW, CORE, PORT, CONTROL, AIR }
    static final Map<Part, DeferredBlock<? extends Block>> blocks = new EnumMap<>(Part.class);
    static final Map<Part, DeferredItem<BlockItem>> items = new EnumMap<>(Part.class);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FusionController>> ENTITY;
    static final Map<BlockPos,Part> layout;
    static {
        for (var part : Part.values()) {
            if (part == Part.AIR) continue;
            String id = "fusion_" + part.name().toLowerCase(Locale.ROOT);
            var block = StarfallBlueprint.BLOCKS.register(id, () -> {
                var p = BlockBehaviour.Properties.of().strength(4,12).requiresCorrectToolForDrops().sound(SoundType.METAL);
                return switch(part) {
                    case CONTROL -> new FusionConsoleBlock(p);
                    case WINDOW -> new TransparentBlock(p.noOcclusion());
                    case CORE -> new Block(p.lightLevel(s -> 10));
                    default -> new Block(p);
                };
            });
            blocks.put(part, block);
            items.put(part, StarfallBlueprint.ITEMS.registerSimpleBlockItem(block));
        }
        ENTITY = StarfallBlueprint.ENTITIES.register("fusion_control", () -> BlockEntityType.Builder.of(FusionController::new,block(Part.CONTROL)).build(null));
        Map<BlockPos, Part> cells = new LinkedHashMap<>();
        for (int y=0;y<5;y++) for (int z=-4;z<=4;z++) for (int x=-4;x<=4;x++) {
            int r=Math.max(Math.abs(x),Math.abs(z));
            Part part=null;
            if (y==0 || (y==4 && r==4) || (Math.abs(x)==4 && Math.abs(z)==4)) part=Part.CASING;
            else if (y>0 && y<4) {
                if (r==3) part=y==2 ? Part.WINDOW : Part.COIL;
                if (r<3) part=y==2 && r==0 ? Part.CORE : Part.AIR;
                if (y==2 && z==0 && r==4) part=Part.PORT;
                if (y==2 && x==0 && r==4) part=z==-4 ? Part.CONTROL : Part.CASING;
            }
            if (part!=null) cells.put(new BlockPos(x,y,z),part);
        }
        layout=Collections.unmodifiableMap(cells);
    }
    static Block block(Part p) {return p==Part.AIR ? Blocks.AIR : blocks.get(p).get();}
    static BlockPos world(BlockPos console, Direction front, BlockPos cell) {
        return console.relative(front.getOpposite(),cell.getZ()+4).relative(front.getClockWise(),cell.getX()).above(cell.getY()-2);
    }
}
