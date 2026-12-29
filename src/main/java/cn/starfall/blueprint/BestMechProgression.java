package cn.starfall.blueprint;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Shared packed/runtime capability rules. Platform identity always comes from registry identity. */
public final class BestMechProgression {
    public static final String ENGINEERING="engineering", COMBAT="combat", UNIVERSAL="universal", STATE="UpgradeMask";
    public static final int ENGINEERING_EXTENSION=1, MOBILITY=2, ENDURANCE=4, FIRE_CONTROL=8, ARMOR=16, SUSTAINED_FIRE=32, ZHENYUAN=64, TIANPU=128, CHANGCHUAN=256;
    public static String type(ItemStack stack) { return stack.getItem() instanceof BestMechItem item ? item.platformType() : ""; }
    public static int mask(CompoundTag tag) { return tag.getInt(STATE)&511; }
    public static boolean has(CompoundTag tag,int bit) { return (mask(tag)&bit)!=0; }
    public static boolean compatible(String type,int bit) { return Integer.bitCount(bit)==1 && (bit & (ENGINEERING.equals(type)?7:COMBAT.equals(type)?56:UNIVERSAL.equals(type)?448:0))!=0; }
    public static int sanitize(String type,int mask) { return mask & (ENGINEERING.equals(type)?7:COMBAT.equals(type)?56:UNIVERSAL.equals(type)?448:0); }
    public static int capacity(String type,CompoundTag tag) {
        int base = UNIVERSAL.equals(type) ? (has(tag,CHANGCHUAN) ? 160_000_000 : 120_000_000)
                : COMBAT.equals(type) ? (has(tag,SUSTAINED_FIRE) ? 60_000_000 : 40_000_000)
                : (has(tag,ENDURANCE) ? 60_000_000 : 20_000_000);
        return base + BestMechBodies.bonusCapacity(BestMechBodies.read(tag));
    }
    public static final int RILL_HP=100, ENGINEERING_HP=180, COMBAT_HP=320, UNIVERSAL_HP=600;
    public static float damageFactor(String type,int upgrades) {
        return switch (type) {
            case COMBAT -> (upgrades & ARMOR)!=0 ? .65f : .80f;
            case UNIVERSAL -> (upgrades & ZHENYUAN)!=0 ? .65f : .75f;
            default -> .85f;
        };
    }
    public static float maxHealth(String type,CompoundTag tag) {
        float base = UNIVERSAL.equals(type) ? (has(tag,ZHENYUAN) ? 800 : UNIVERSAL_HP)
                : COMBAT.equals(type) ? (has(tag,ARMOR) ? 480 : COMBAT_HP)
                : ENGINEERING_HP;
        return base + BestMechBodies.bonusHealth(BestMechBodies.read(tag));
    }
    public static String itemKey(String type) { return COMBAT.equals(type)?"best_combat_mech":UNIVERSAL.equals(type)?"best_universal_mech":"best_mech"; }
    private BestMechProgression() {}
}
