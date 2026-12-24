package cn.starfall.blueprint;

import java.math.BigInteger;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

/** Shared, manually serviced 6-slot upgrade bay (1 module per slot). Effects freeze when a batch is reserved. */
public final class MachineUpgrades {
    private MachineUpgrades() {}
    private static final Set<String> PROCESSORS = Set.of(
            "prep", "press", "quarry", "crusher", "phase_extractor", "plant_cultivator",
            "refiner", "recycler", "bio_processor", "bio_reactor", "autocrafter",
            "auto_furnace", "auto_brewer", "auto_smith", "auto_stonecutter", "auto_blast_furnace", "auto_smoker");
    private static final Set<String> UTILITIES = Set.of("s02", "g01", "g02", "g03", "g04", "g05", "g06", "g07", "pump", "industrial_pump", "dew");

    public static boolean supports(String kind) { return PROCESSORS.contains(kind) || UTILITIES.contains(kind); }
    public static boolean isSlot(String kind, int index) {
        return supports(kind) && (index == 16 || index == 17 || index == 20 || index == 21
                || kind.equals("quarry") && index == 18 || kind.equals("prep") && index == 19);
    }
    public static boolean idle(IndustryBlockEntity be) { return be.idle(); }
    private static boolean is(ItemStack stack, String... keys) {
        for (String key : keys) if (stack.is(CatalogueContent.item(key))) return true;
        return false;
    }

    public static boolean accepts(IndustryBlockEntity be, ItemStack stack) {
        if (!supports(be.kind()) || stack.isEmpty()) return false;
        if (is(stack, "capacity_1", "capacity_2")) return true;
        if (is(stack, "intake_1", "intake_2")) return !be.generator();
        if (is(stack, "fluid_capacity_1", "fluid_capacity_2")) return be.hasFluidPort();
        if (!PROCESSORS.contains(be.kind())) return false;
        if (is(stack, "speed_1", "speed_2", "energy_saving_1", "energy_saving_2", "efficiency_1", "efficiency_2")
                || stack.is(StarfallBlueprint.CONNECTOR.get())) return true;
        if (be.kind().equals("auto_furnace") && is(stack, "bulk_1", "bulk_2")) return true;
        if (!be.kind().equals("quarry")) return false;
        if (is(stack, "resonance_upgrade")) return count(be, "resonance_upgrade") == 0;
        if (is(stack, "mining_module")) return count(be, "mining_module") == 0 && !MiningUpgrades.conflicts(be, stack);
        if (is(stack, "auto_smelt")) return count(be, "auto_smelt") == 0 && !MiningUpgrades.conflicts(be, stack);
        return false;
    }

    /** Fixed 6-slot design: every upgrade slot holds at most 1 module. */
    public static int maxStack(ItemStack stack) { return 1; }

    public static long count(IndustryBlockEntity be, String key) {
        long count = 0;
        for (int i = 0; i < be.upgrades.getContainerSize(); i++) {
            ItemStack s = be.upgrades.getItem(i);
            if (!s.isEmpty() && s.is(CatalogueContent.item(key))) count++;
        }
        return count;
    }

    public static long connectors(IndustryBlockEntity be) {
        long count = 0;
        for (int i = 0; i < be.upgrades.getContainerSize(); i++) {
            ItemStack s = be.upgrades.getItem(i);
            if (!s.isEmpty() && s.is(StarfallBlueprint.CONNECTOR.get())) count++;
        }
        return count;
    }

    public static long speedPercent(IndustryBlockEntity be) {
        return 50 * count(be, "speed_1") + 120 * count(be, "speed_2")
                + 40 * count(be, "efficiency_1") + 90 * count(be, "efficiency_2");
    }

    public static int bulkLanes(IndustryBlockEntity be) {
        return (int) (2 * count(be, "bulk_1") + 6 * count(be, "bulk_2"));
    }

    public static int bulkPenaltyPercent(IndustryBlockEntity be) {
        return (int) (5 * count(be, "bulk_1") + 8 * count(be, "bulk_2"));
    }

    private static BigInteger ceil(BigInteger value, long divisor) {
        return value.add(BigInteger.valueOf(divisor - 1)).divide(BigInteger.valueOf(divisor));
    }

    public static int duration(IndustryBlockEntity be, int ticks) {
        long slowdown = 100 + 10 * count(be, "energy_saving_1") + 15 * count(be, "energy_saving_2");
        return ceil(BigInteger.valueOf(ticks).multiply(BigInteger.valueOf(slowdown)), 100 + speedPercent(be))
                .max(BigInteger.ONE).min(BigInteger.valueOf(Integer.MAX_VALUE)).intValue();
    }

    public static long cost(IndustryBlockEntity be, long base) {
        long premium = 100L + 25L * count(be, "speed_1") + 45L * count(be, "speed_2");
        long saving = connectors(be) + 3 * count(be, "energy_saving_1") + 7 * count(be, "energy_saving_2")
                + 3 * count(be, "efficiency_1") + 7 * count(be, "efficiency_2");
        BigInteger accelerated = ceil(BigInteger.valueOf(base).multiply(BigInteger.valueOf(premium)), 100);
        return ceil(accelerated.multiply(BigInteger.valueOf(9)), 9 + saving).min(BigInteger.valueOf(Long.MAX_VALUE)).longValue();
    }

    public static int baseCapacity(String kind) {
        return kind.startsWith("lc_") ? 2_000_000 : kind.equals("s02") ? 2_000_000 : kind.equals("g05") ? 1_000_000 : 320_000;
    }

    public static int baseFluidCapacity(String kind) {
        return FluidWorks.capacity(kind, 4000);
    }

    private static long expandPercent(IndustryBlockEntity be, String key) {
        return 50 * count(be, key + "_1") + 150 * count(be, key + "_2");
    }

    private static int expanded(int base, long percent) {
        return (int) Math.min(Integer.MAX_VALUE, (long) base + ((long) base * percent) / 100L);
    }

    public static int capacity(IndustryBlockEntity be) {
        return expanded(baseCapacity(be.kind()), expandPercent(be, "capacity"));
    }

    public static int receiveLimit(IndustryBlockEntity be, int base) {
        return expanded(base, expandPercent(be, "intake"));
    }

    public static int fluidCapacity(IndustryBlockEntity be) {
        return expanded(baseFluidCapacity(be.kind()), expandPercent(be, "fluid_capacity"));
    }

    /** Upgrades can be inserted or removed anytime; excess stored power/fluid clamps automatically. */
    public static boolean canRemove(IndustryBlockEntity be, ItemStack stack) {
        return true;
    }

    public static List<String> description(String key) {
        return switch (key) {
            case "speed_1" -> List.of("加工速度 +50%，单批能耗 +25%");
            case "speed_2" -> List.of("加工速度 +120%，单批能耗 +45%");
            case "energy_saving_1" -> List.of("省能权重 +3，工时 +10%");
            case "energy_saving_2" -> List.of("省能权重 +7，工时 +15%");
            case "efficiency_1" -> List.of("加工速度 +40%，省能权重 +3", "无增耗、无减速");
            case "efficiency_2" -> List.of("加工速度 +90%，省能权重 +7", "无增耗、无减速");
            case "capacity_1" -> List.of("基础储能容量 +50%");
            case "capacity_2" -> List.of("基础储能容量 +150%");
            case "intake_1" -> List.of("基础能量接收速率 +50%");
            case "intake_2" -> List.of("基础能量接收速率 +150%");
            case "fluid_capacity_1" -> List.of("基础液槽容量 +50%");
            case "fluid_capacity_2" -> List.of("基础液槽容量 +150%");
            case "mining_module" -> List.of("地脉共振仪：可附魔时运（不设上限）或精准采集", "每机限 1 件；精准采集与炽热熔炼互斥");
            case "auto_smelt" -> List.of("地脉共振仪：自动熔炼采集产物", "每件熔炼 +100 XH 基础能耗；与精准采集互斥");
            case "bulk_1" -> List.of("并列熔炼炉：+2 并行炉道，超额并行能耗 +5%");
            case "bulk_2" -> List.of("并列熔炼炉：+6 并行炉道，超额并行能耗 +8%");
            case "resonance_upgrade" -> List.of("地脉共振仪：开放全部 34 种原版共振基底");
            default -> List.of();
        };
    }

    public static long paymentTarget(long cost, int step, int duration) {
        return BigInteger.valueOf(cost).multiply(BigInteger.valueOf(step)).divide(BigInteger.valueOf(duration)).longValueExact();
    }

    public static void reserve(IndustryBlockEntity be) {
        be.baseProcessTicks = Math.max(1, be.processTicks);
        be.baseProcessCost = Math.max(0L, be.processCost);
        be.processTicks = duration(be, be.baseProcessTicks);
        be.processCost = cost(be, be.baseProcessCost);
    }
}
