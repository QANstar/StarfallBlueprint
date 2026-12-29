package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.world.item.ItemStack;

/** Stable output keys are saved; numeric IDs are used only by the menu. */
public record Fabrication(int action, String output, int grade, Map<String,Integer> cost) {
    private static final int[] SECONDS = {0,10,20,40,60,90,120,180};
    public static final Map<Integer,Fabrication> ALL;
    static {
        var plans = new LinkedHashMap<Integer,Fabrication>();
        String[] basics = {"best_industrial_mech","best_cutter","best_service_kit","best_stride_module",
                "best_diagnostic_tool","best_mech","best_mech_efficiency_module","best_mech_drive","best_mech_drill_arm",
                "best_mech_reinforced_body","best_mech_generator_core","best_mech_cruise_wheels"};
        int i=0;
        for (int id : new int[]{2,3,6,9,14,18,19,20,21,23,24,25}) {
            plans.put(id,new Fabrication(id,basics[i++],grade(id),BestEngineering.cost(id)));
        }
        int id=40;
        for (var recipe : BestMechAssembly.RECIPES) {
            plans.put(id,new Fabrication(id,recipe.output(),grade(id),recipe.cost()));
            id++;
        }
        ALL=Collections.unmodifiableMap(plans);
    }
    public Fabrication {
        // Identical row numbering across the server and every client, even for Map.of bills.
        cost=Collections.unmodifiableMap(new TreeMap<>(cost));
        if(cost.isEmpty() || cost.size()>9) throw new IllegalArgumentException(output);
    }
    private static int grade(int id) {
        return switch(id) {
            case 3,6,14 -> 1;
            case 9,49,50,51 -> 2;
            case 19,20,21,23,24,25 -> 3;
            case 2,40,41,42,43,44,45 -> 4;
            case 52,53 -> 5;
            case 18,46,47,48,54 -> 6;
            case 55 -> 7;
            default -> throw new IllegalArgumentException("Missing fabrication tier: "+id);
        };
    }
    public int seconds(){return SECONDS[grade];}
    public int watts(){return 200 << (grade-1);}
    public int total(){return seconds()*20*watts();}
    public ItemStack product(){return action==18?BestMechItem.starterEngineeringStack():CatalogueContent.stack(output,1);}
    public boolean accepts(String key,ItemStack stack){
        return !stack.isEmpty() && CatalogueContent.matches(key,stack) && BestMechAssembly.pristine(stack);
    }
}
