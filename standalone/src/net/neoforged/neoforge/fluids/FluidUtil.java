// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.fluids;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Synchronous transfer between handlers whose simulations match immediate execution. */
public final class FluidUtil {
    private FluidUtil() {}

    public static FluidStack tryFluidTransfer(IFluidHandler destination, IFluidHandler source,
                                              int limit, boolean execute) {
        if (source == destination || limit <= 0) return FluidStack.EMPTY;
        FluidStack available = source.drain(limit, SIMULATE);
        if (available.getAmount() > limit) throw new IllegalStateException("Source exceeded request");
        return transfer(destination, source, available, execute);
    }

    public static FluidStack tryFluidTransfer(IFluidHandler destination, IFluidHandler source,
                                              FluidStack request, boolean execute) {
        if (source == destination || request.isEmpty()) return FluidStack.EMPTY;
        FluidStack available = source.drain(request, SIMULATE);
        if (!available.isEmpty() && !request.containsFluid(available))
            throw new IllegalStateException("Source returned unexpected fluid");
        return transfer(destination, source, available, execute);
    }

    private static FluidStack transfer(IFluidHandler destination, IFluidHandler source,
                                       FluidStack available, boolean execute) {
        if (available.isEmpty()) return FluidStack.EMPTY;
        int accepted = destination.fill(available, SIMULATE);
        if (accepted < 0 || accepted > available.getAmount())
            throw new IllegalStateException("Destination returned invalid amount");
        FluidStack plan = available.copyWithAmount(accepted);
        if (!execute || plan.isEmpty()) return plan;
        FluidStack drained = source.drain(plan, EXECUTE);
        if (drained.isEmpty()) return FluidStack.EMPTY;
        if (!plan.containsFluid(drained)) {
            restore(source, drained);
            throw new IllegalStateException("Drain did not match request");
        }
        int moved = destination.fill(drained, EXECUTE);
        if (moved < 0 || moved > drained.getAmount())
            throw new IllegalStateException("Invalid destination result");
        if (moved < drained.getAmount()) restore(source, drained.copyWithAmount(drained.getAmount() - moved));
        return drained.copyWithAmount(moved);
    }

    private static void restore(IFluidHandler source, FluidStack remainder) {
        if (source.fill(remainder, EXECUTE) != remainder.getAmount())
            throw new IllegalStateException("Inconsistent handler refused to restore remainder");
    }
}
