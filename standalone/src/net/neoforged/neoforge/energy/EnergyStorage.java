// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.energy;

/**
 * Independent Java 8 counter implementation. Rates constrain each call.
 * Storage belongs to one game thread. No implicit tick or network updates.
 */
public class EnergyStorage implements IEnergyStorage {
    private final int limit;
    private final int inputRate;
    private final int outputRate;
    private int balance;

    public EnergyStorage(int size) { this(size, size); }
    public EnergyStorage(int size, int rate) { this(size, rate, rate); }
    public EnergyStorage(int size, int input, int output) { this(size, input, output, 0); }

    public EnergyStorage(int size, int input, int output, int initial) {
        if (size < 0 || input < 0 || output < 0)
            throw new IllegalArgumentException("Negative capacity or rate");
        limit = size;
        inputRate = input;
        outputRate = output;
        balance = initial < 0 ? 0 : initial > size ? size : initial;
    }

    @Override public int getEnergyStored() { return balance; }
    @Override public int getMaxEnergyStored() { return limit; }
    @Override public boolean canReceive() { return inputRate != 0; }
    @Override public boolean canExtract() { return outputRate != 0; }

    private int change(int units, boolean credit, boolean preview) {
        if (units <= 0) return 0;
        int available = credit ? limit - balance : balance;
        int rate = credit ? inputRate : outputRate;
        int moved = Math.min(units, rate < available ? rate : available);
        if (!preview && moved != 0) balance += credit ? moved : -moved;
        return moved;
    }

    @Override public int receiveEnergy(int requested, boolean simulate) {
        return change(requested, true, simulate);
    }

    @Override public int extractEnergy(int requested, boolean simulate) {
        return change(requested, false, simulate);
    }

    /** Move up to the requested amount while respecting both counters' limits. */
    public int transferTo(EnergyStorage destination, int requested, boolean simulate) {
        if (destination == this) return 0;
        int offer = change(requested, false, true);
        int accepted = destination.change(offer, true, simulate);
        if (!simulate) balance -= accepted;
        return accepted;
    }
}
