package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.registries.DeferredItem;

public final class PowerCell extends Item {
    public static final int CAPACITY = 1_000_000;
    public static final DeferredItem<PowerCell> ITEM = StarfallBlueprint.ITEMS.register("power_cell",
            () -> new PowerCell(new Properties().stacksTo(1)));
    private PowerCell(Properties properties) { super(properties); }
    static void register(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent e) -> e.registerItem(Capabilities.EnergyStorage.ITEM,
                (stack, context) -> CatalogueEquipment.energy(stack), ITEM.get()));
    }
    static boolean accepts(ItemStack stack) {
        return stack.is(ITEM.get()) || stack.is(CatalogueContent.item("s01"));
    }
    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return CatalogueEquipment.energy(stack).getEnergyStored()*13/CAPACITY; }
    @Override public int getBarColor(ItemStack stack) { return 0x55eac7; }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal(CatalogueEquipment.energy(stack).getEnergyStored()+" / "+CAPACITY+" XH")
                .withStyle(net.minecraft.ChatFormatting.AQUA));
    }
}
