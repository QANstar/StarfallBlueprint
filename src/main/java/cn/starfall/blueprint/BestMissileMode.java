package cn.starfall.blueprint;

import net.minecraft.world.item.Item;

/** Shared cargo selections. Zero is the legacy manual explosive setting. */
public record BestMissileMode(Round round, boolean cruise) {
    public enum Round {
        BLAST("高爆", BestMechCombatSystems.EXPLOSIVE_ROUND),
        CLUSTER("集束", "hj_cluster_missile"),
        PULSE("脉冲", "hj_missile"),
        AP("穿甲", "best_mech_ap_round");

        public final String label, key;
        Round(String label, String key) { this.label=label; this.key=key; }
        public Item item() { return this==BLAST || this==AP ? CatalogueContent.item(key) : Haijia.item(key); }
    }
    private static final Round[] ROUNDS=Round.values();
    public int code() { return round.ordinal() + (cruise ? ROUNDS.length : 0); }
    public static BestMissileMode decode(int value) {
        if(value<0 || value>=2*ROUNDS.length) value=0;
        return new BestMissileMode(ROUNDS[value%ROUNDS.length],value>=ROUNDS.length);
    }
    public BestMissileMode cycle(boolean ammo) {
        return ammo ? new BestMissileMode(ROUNDS[(round.ordinal()+1)%ROUNDS.length],cruise)
                : new BestMissileMode(round,!cruise);
    }
    public String label() { return (cruise ? "自动巡航 · " : "手动瞄准 · ")+round.label; }
}
