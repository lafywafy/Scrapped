// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.fluids;

import java.util.Objects;

/** Quantities in millibuckets. Handlers retain private copies of mutable stacks. */
public final class FluidStack {
    public static final FluidStack EMPTY = new FluidStack(FluidType.EMPTY, 0);
    private final FluidType fluid;
    private int amount;

    public FluidStack(String id, int amount) { this(new FluidType(id), amount); }
    public FluidStack(FluidType fluid, int amount) {
        this.fluid = Objects.requireNonNull(fluid);
        setAmount(amount);
    }
    public FluidStack(FluidStack source, int amount) { this(source.fluid, amount); }

    public FluidType getFluid() { return isEmpty() ? FluidType.EMPTY : fluid; }
    public FluidType getFluidType() { return getFluid(); }
    public int getAmount() { return amount; }
    public boolean isEmpty() { return amount == 0; }
    public void setAmount(int amount) {
        if (amount < 0 || (amount > 0 && fluid.equals(FluidType.EMPTY)))
            throw new IllegalArgumentException("Invalid fluid quantity");
        this.amount = amount;
    }
    public void grow(int delta) { setAmount(Math.addExact(amount, delta)); }
    public void shrink(int delta) { setAmount(Math.subtractExact(amount, delta)); }
    public FluidStack copy() { return isEmpty() ? EMPTY : new FluidStack(this, amount); }
    public FluidStack copyWithAmount(int count) { return count == 0 ? EMPTY : new FluidStack(this, count); }

    public boolean isFluidEqual(FluidStack other) {
        return other != null && getFluid().equals(other.getFluid());
    }
    public boolean containsFluid(FluidStack other) { return isFluidEqual(other) && amount >= other.amount; }
    public boolean isFluidStackIdentical(FluidStack other) { return isFluidEqual(other) && amount == other.amount; }
}
