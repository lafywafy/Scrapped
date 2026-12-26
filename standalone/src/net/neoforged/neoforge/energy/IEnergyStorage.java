// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.energy;

import net.neoforged.neoforge.capabilities.Capability;

/** Standalone energy contract. Requests and return values count whole energy units. */
public interface IEnergyStorage {
    Capability<IEnergyStorage> CAPABILITY = Capability.create("neoforge:energy", IEnergyStorage.class);

    int getEnergyStored();
    int getMaxEnergyStored();
    boolean canReceive();
    boolean canExtract();
    int receiveEnergy(int requested, boolean simulate);
    int extractEnergy(int requested, boolean simulate);
}
