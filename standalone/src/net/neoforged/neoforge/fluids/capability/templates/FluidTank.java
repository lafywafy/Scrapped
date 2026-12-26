// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.fluids.capability.templates;

import java.util.Objects;
import java.util.function.Predicate;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.IFluidTank;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** One single-fluid tank for use on the owning game thread. */
public class FluidTank implements IFluidTank, IFluidHandler {
    private FluidStack contents = FluidStack.EMPTY;
    private int capacity;
    private Predicate<FluidStack> filter;

    public FluidTank(int capacity) { this(capacity, stack -> true); }
    public FluidTank(int capacity, Predicate<FluidStack> filter) {
        if (capacity < 0) throw new IllegalArgumentException("Negative capacity");
        this.capacity = capacity;
        this.filter = Objects.requireNonNull(filter);
    }

    public FluidTank setCapacity(int size) {
        if (size < getFluidAmount()) throw new IllegalArgumentException("Contents exceed new capacity");
        capacity = size;
        return this;
    }
    public FluidTank setValidator(Predicate<FluidStack> validator) {
        Objects.requireNonNull(validator);
        if (!isEmpty() && !validator.test(getFluid())) throw new IllegalArgumentException("Contents rejected");
        filter = validator;
        return this;
    }

    public void setFluid(FluidStack fluid) {
        if (fluid.getAmount() > capacity || (!fluid.isEmpty() && !isFluidValid(fluid)))
            throw new IllegalArgumentException("Invalid tank contents");
        if (!contents.isFluidStackIdentical(fluid)) replace(fluid.copy());
    }

    private void replace(FluidStack stack) {
        contents = stack;
        onContentsChanged();
    }
    protected void onContentsChanged() {}
    @Override public int getCapacity() { return capacity; }
    @Override public int getFluidAmount() { return contents.getAmount(); }
    @Override public FluidStack getFluid() { return contents.copy(); }
    public int getSpace() { return capacity - getFluidAmount(); }
    public boolean isEmpty() { return contents.isEmpty(); }
    @Override public boolean isFluidValid(FluidStack stack) { return !stack.isEmpty() && filter.test(stack.copy()); }
    @Override public int getTanks() { return 1; }
    private void check(int slot) { if (slot != 0) throw new IndexOutOfBoundsException("Tank " + slot); }
    @Override public FluidStack getFluidInTank(int slot) { check(slot); return getFluid(); }
    @Override public int getTankCapacity(int slot) { check(slot); return capacity; }
    @Override public boolean isFluidValid(int slot, FluidStack stack) { check(slot); return isFluidValid(stack); }

    @Override public int fill(FluidStack offered, FluidAction mode) {
        if (!isFluidValid(offered) || (!isEmpty() && !contents.isFluidEqual(offered))) return 0;
        int added = Math.min(getSpace(), offered.getAmount());
        if (added > 0 && mode.execute()) replace(offered.copyWithAmount(getFluidAmount() + added));
        return added;
    }

    @Override public FluidStack drain(FluidStack requested, FluidAction mode) {
        return contents.isFluidEqual(requested) ? drain(requested.getAmount(), mode) : FluidStack.EMPTY;
    }

    @Override public FluidStack drain(int limit, FluidAction mode) {
        if (limit <= 0 || isEmpty()) return FluidStack.EMPTY;
        int removed = Math.min(limit, getFluidAmount());
        FluidStack result = contents.copyWithAmount(removed);
        if (mode.execute()) replace(contents.copyWithAmount(getFluidAmount() - removed));
        return result;
    }
}
