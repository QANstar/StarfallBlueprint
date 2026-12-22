package cn.starfall.blueprint;

import java.util.List;

/** Stable bit positions in saved slots. Actions 1 and 2 follow all compatible gear. */
public final class BestPilotLayout {
    public static final int SELECT = 100, EDIT = 500;
    public static final int SHIELD = 20, EMPTY_ID = 21, RESET_ID = 22;
    public static final List<String> GEAR = List.of(BestMechArms.DRILL, BestMechArms.EXCAVATOR,
            BestMechArms.HEAVY_DRILL, BestMechArms.HEAVY_EXCAVATOR, BestMechCombatSystems.MELEE,
            BestMechCombatSystems.MACHINE_GUN, BestMechCombatSystems.SNIPER, BestMechCombatSystems.LASER,
            BestMechCombatSystems.EXPLOSIVE, BestMechCombatSystems.RAILGUN, BestMechSupport.REPAIR_BEAM, BestMechCombatSystems.SHIELD);
    public static final int TOOLS = (15 << 9) | (1 << 19), WEAPONS = (63 << 13) | (1 << SHIELD);
    public static int group(int id) { return id < 9 ? 0 : (id < 13 || id == 19) ? TOOLS : WEAPONS; }
    public static String key(int id) { return GEAR.get(id - 9); }
    public static int bit(String key) { int i = GEAR.indexOf(key); return i < 0 ? 0 : 1 << (9 + i); }
    public static int[] defaults() { return new int[]{1,2,4,16,32,64,0,0,0}; }
    public static int[] load(int[] data) {
        int[] result = defaults();
        if (data.length == 9) for (int i = 0; i < 9; i++) {
            int v = data[i];
            if ((v & (14 << 9)) != 0) v = (v & ~(14 << 9)) | (1 << 9);
            if (v == 8 || v == 128 || v == 256) v = 0; // Lift moved to hand right-click; Guide & HUD style moved to Terminal Settings.
            if (v == 0 || (v & ~TOOLS) == 0 || (v & ~WEAPONS) == 0 || (v > 0 && v <= 64 && Integer.bitCount(v) == 1)) result[i] = v;
        }
        return result;
    }
    public static int options(int mask, int available) {
        if (mask == 2) mask = TOOLS;
        if (mask == 4) mask = WEAPONS;
        return mask & (available | 511);
    }
    public static int available(BestMechEntity m) {
        int mask = bit(m.baseArm()) | bit(m.baseWeapon());
        for (int i = 0; i < BestMechEntity.RACK_SIZE; i++) {
            var stack = m.rack().getItem(i);
            if (!stack.isEmpty()) mask |= bit(BestMechCombatSystems.weaponKey(stack));
        }
        for (int i = 0; i < m.cargoSlots(); i++) {
            var stack = m.cargo().getItem(i);
            if (!stack.isEmpty()) mask |= bit(BestMechCombatSystems.weaponKey(stack));
        }
        if (m.engineeringCapable()) {
            mask |= bit(BestMechSupport.REPAIR_BEAM);
        }
        if (BestMechProgression.UNIVERSAL.equals(m.platformType()) && m.hasUpgrade(BestMechProgression.TIANPU)) {
            mask |= bit(BestMechCombatSystems.RAILGUN);
        }
        if (!m.engineeringCapable()) mask &= ~(1 << 19);
        if (!m.combatCapable()) mask &= ~WEAPONS | bit(BestMechCombatSystems.MELEE) | bit(BestMechCombatSystems.MACHINE_GUN) | bit(BestMechCombatSystems.SHIELD);
        if (!m.supportsAreaTools()) for (int i = 9; i < 13; i++) if (BestMechArms.areaWork(key(i))) mask &= ~(1 << i);
        return mask;
    }
}
