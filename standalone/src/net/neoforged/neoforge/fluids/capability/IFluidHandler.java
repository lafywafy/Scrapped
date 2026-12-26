// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.fluids.capability;

import net.neoforged.neoforge.capabilities.Capability;
import net.neoforged.neoforge.fluids.FluidStack;

public interface IFluidHandler {
    Capability<IFluidHandler> CAPABILITY = Capability.create("neoforge:fluid_handler", IFluidHandler.class);

    enum FluidAction {
        EXECUTE, SIMULATE;
        public boolean execute() { return this == EXECUTE; }
        public boolean simulate() { return this == SIMULATE; }
    }

    int getTanks();
    FluidStack getFluidInTank(int index);
    int getTankCapacity(int index);
    boolean isFluidValid(int index, FluidStack fluid);
    int fill(FluidStack offered, FluidAction mode);
    FluidStack drain(int limit, FluidAction mode);
    FluidStack drain(FluidStack requested, FluidAction mode);
}
