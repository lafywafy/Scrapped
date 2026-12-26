// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.fluids;

import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

public interface IFluidTank {
    int getCapacity();
    int getFluidAmount();
    FluidStack getFluid();
    boolean isFluidValid(FluidStack fluid);
    int fill(FluidStack offered, FluidAction mode);
    FluidStack drain(int limit, FluidAction mode);
    FluidStack drain(FluidStack requested, FluidAction mode);
}
