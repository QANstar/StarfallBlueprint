package cn.starfall.blueprint;

import net.minecraft.world.item.Item;

/** Shared cargo selections. Zero is the legacy manual explosive setting. */
public record BestMissileMode(Round round, boolean cruise) {
    public enum Round {
        BLAST("高爆", BestMechCombatSystems.EXPLOSIVE_ROUND),
        CLUSTER("集束", "hj_cluster_missile"),
        PULSE("脉冲", "hj_missile"),
        AP("穿甲", "best_mech_ap_round"),
        FIREWORK("礼花", "best_mech_firework_round");

        public final String label, key;
        Round(String label, String key) { this.label=label; this.key=key; }
        public Item item() { return this==CLUSTER || this==PULSE ? Haijia.item(key) : CatalogueContent.item(key); }
    }
    private static final Round[] ROUNDS=Round.values();
    // Preserve manual 0..3 and cruise 4..7 in existing saves. Fireworks always use the reticle.
    public int code() { return round==Round.FIREWORK ? 8 : round.ordinal() + (cruise ? 4 : 0); }
    public static BestMissileMode decode(int value) {
        if(value==8)return new BestMissileMode(Round.FIREWORK,false);
        if(value<0 || value>=8) value=0;
        return new BestMissileMode(ROUNDS[value%4],value>=4);
    }
    public BestMissileMode cycle(boolean ammo) {
        if(!ammo)return round==Round.FIREWORK ? this : new BestMissileMode(round,!cruise);
        Round next=ROUNDS[(round.ordinal()+1)%ROUNDS.length];
        return new BestMissileMode(next,cruise && next!=Round.FIREWORK);
    }
    public String label() { return (cruise ? "自动巡航 · " : "手动瞄准 · ")+round.label; }
}
