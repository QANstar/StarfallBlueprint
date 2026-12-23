package cn.starfall.blueprint;

import net.minecraft.world.item.ItemStack;

public final class BestMechArms {
    public static final String DRILL = "best_mech_drill_arm";
    private BestMechArms() {}

    public static boolean isCollector(ItemStack stack) {
        return !stack.isEmpty() && stack.is(CatalogueContent.item(DRILL));
    }
}
