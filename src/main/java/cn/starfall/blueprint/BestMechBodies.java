package cn.starfall.blueprint;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** An independent physical chassis upgrade; absent and unknown keys mean the standard body. */
public final class BestMechBodies {
    public static final String STATE = "Body", REINFORCED = "best_mech_reinforced_body";
    public static final int BONUS_CAPACITY = 10_000_000, BONUS_CARGO = 9;
    public static final float BONUS_HEALTH = 60f;
    private BestMechBodies() {}

    public static String sanitize(String key) { return REINFORCED.equals(key) ? key : ""; }
    public static String read(CompoundTag tag) { return sanitize(tag.getString(STATE)); }
    public static int bonusCapacity(String key) { return REINFORCED.equals(key) ? BONUS_CAPACITY : 0; }
    public static float bonusHealth(String key) { return REINFORCED.equals(key) ? BONUS_HEALTH : 0f; }
    public static int capacity(String key) { return 20_000_000 + bonusCapacity(key); }
    public static float maxHealth(String key) { return BestMechProgression.ENGINEERING_HP + bonusHealth(key); }
    public static final int COMPACT_CARGO = 18, BASE_CARGO = 27, REINFORCED_CARGO = 36, EXPANDED_CARGO = 45;
    public static int cargoSlots(String key) { return REINFORCED.equals(key) ? BASE_CARGO : COMPACT_CARGO; }
    public static int cargoSlots(String type, int upgradeMask, String bodyKey) {
        int base = BestMechProgression.UNIVERSAL.equals(type) ? REINFORCED_CARGO
                : BestMechProgression.COMBAT.equals(type) ? BASE_CARGO
                : ((upgradeMask & BestMechProgression.ENGINEERING_EXTENSION) != 0 ? REINFORCED_CARGO : COMPACT_CARGO);
        return Math.min(EXPANDED_CARGO, base + (REINFORCED.equals(sanitize(bodyKey)) ? BONUS_CARGO : 0));
    }
    public static String key(ItemStack stack) { return !stack.isEmpty() && stack.is(CatalogueContent.item(REINFORCED)) ? REINFORCED : ""; }
    public static Component name(String key) {
        return Component.translatable(sanitize(key).isEmpty() ? "mech.starfall_blueprint.body.none" : "item.starfall_blueprint." + REINFORCED);
    }
    public static Component installed(String key) { return Component.translatable("mech.starfall_blueprint.body.installed", name(key)); }
    public static Component controls() { return Component.translatable("mech.starfall_blueprint.body.controls"); }
}
