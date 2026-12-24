package cn.starfall.blueprint;

import net.neoforged.neoforge.energy.EnergyStorage;

/** One ledger per controller, shared by all casing faces and wireless transfers. */
final class GridStorage extends EnergyStorage {
    static final int ARRAY_RATE = 2_097_152, RELAY_RATE = 262_144;
    private final OrbitalBlockEntity owner;
    private long tick = Long.MIN_VALUE;
    private int received, sent;

    GridStorage(OrbitalBlockEntity owner) {
        super(owner.array() ? 1 << 30 : 1 << 24, owner.array() ? ARRAY_RATE : RELAY_RATE);
        this.owner = owner;
    }

    private boolean online() {
        var level = owner.getLevel();
        if (level == null || owner.isRemoved() || level.hasNeighborSignal(owner.getBlockPos())
                || !OrbitalBlock.complete(owner)) return false;
        if (tick != level.getGameTime()) {
            tick = level.getGameTime();
            received = sent = 0;
        }
        return true;
    }

    @Override public boolean canReceive() { return owner.array() || !owner.receiver && !owner.links.isEmpty(); }
    @Override public boolean canExtract() { return owner.array() || owner.receiver || owner.links.isEmpty(); }

    @Override public int receiveEnergy(int amount, boolean simulate) {
        return canReceive() ? input(amount, simulate) : 0;
    }

    @Override public int extractEnergy(int amount, boolean simulate) {
        return canExtract() ? output(amount, simulate) : 0;
    }

    private int input(int amount, boolean simulate) {
        if (amount <= 0 || !online()) return 0;
        int n = Math.min(amount, Math.min(capacity - energy, maxReceive - received));
        if (!simulate && n > 0) {
            energy += n;
            received += n;
            owner.setChanged();
        }
        return n;
    }

    private int output(int amount, boolean simulate) {
        if (amount <= 0 || !online()) return 0;
        int n = Math.min(amount, Math.min(energy, maxExtract - sent));
        if (!simulate && n > 0) {
            energy -= n;
            sent += n;
            owner.setChanged();
        }
        return n;
    }

    void transmit(GridStorage target) {
        int n = target.input(output(RELAY_RATE, true), true);
        if (n > 0) target.input(output(n, false), false);
    }
}
