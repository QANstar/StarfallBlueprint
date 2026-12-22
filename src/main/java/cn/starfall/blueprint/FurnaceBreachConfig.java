package cn.starfall.blueprint;

import net.neoforged.neoforge.common.ModConfigSpec;

final class FurnaceBreachConfig {
    private static final ModConfigSpec.Builder BUILDER=new ModConfigSpec.Builder();
    static final ModConfigSpec.BooleanValue ENABLED=BUILDER.comment("Allow Warden terrain damage when mobGriefing permits it.")
            .define("wardenBreach",true);
    static final ModConfigSpec.IntValue LIMIT=BUILDER.comment("Maximum blocks per Warden per 20 ticks, shared across attacks and missiles.")
            .defineInRange("wardenBlocksPerSecond",24,0,128);
    static final ModConfigSpec.BooleanValue DROPS=BUILDER.comment("Drop items from broken blocks. Disable to reduce item entities.")
            .define("wardenBlockDrops",true);
    static final ModConfigSpec.BooleanValue SCALING=BUILDER.comment("Scale Warden resistance and recovery for 2-4 nearby players. Does not affect missile targeting.")
            .define("wardenMultiplayerScaling",true);
    static final ModConfigSpec SPEC=BUILDER.build();
}
