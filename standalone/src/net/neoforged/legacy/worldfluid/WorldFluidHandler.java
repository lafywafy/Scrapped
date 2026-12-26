// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.worldfluid;

import java.util.Objects;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.FluidType.*;

/**
 * One server world cell exposed as a single bucket tank. Only loaded, empty cells
 * accept fluid. Moving streams cannot be picked up. Use on the server tick thread
 * after checking any applicable player permissions. Vanilla owns propagation,
 * mixing, block updates, saving, and replication once a source is placed.
 */
public final class WorldFluidHandler implements IFluidHandler {
    public enum State {
        UNAVAILABLE(EMPTY, false), AIR(EMPTY, false), SOLID(EMPTY, false),
        WATER_SOURCE(WATER, false), WATER_FLOW(WATER, true),
        LAVA_SOURCE(LAVA, false), LAVA_FLOW(LAVA, true);

        final FluidType type;
        final boolean flowing;
        State(FluidType type, boolean flowing) { this.type = type; this.flowing = flowing; }
    }

    /** Adapter for world implementations. Setters must notify neighbors and schedule fluid updates. */
    public interface Cell {
        State read();
        boolean vaporizesWater();
        boolean setSource(FluidType type);
        boolean removeSource();
    }

    private final Cell cell;
    public WorldFluidHandler(Cell cell) { this.cell = Objects.requireNonNull(cell); }

    /** Bind to a single position in a vanilla 1.8 server level. Avoid retaining unloaded levels. */
    public static WorldFluidHandler at(Object serverLevel, int x, int y, int z) {
        return new WorldFluidHandler(new VanillaCell(serverLevel, x, y, z));
    }

    public State getState() { return cell.read(); }
    public FluidType getFluidType() { return getState().type; }
    public boolean isFlowing() { return getState().flowing; }
    public int getTanks() { return 1; }

    private void check(int slot) {
        if (slot != 0) throw new IndexOutOfBoundsException("World fluid cell slot " + slot);
    }
    public int getTankCapacity(int slot) { check(slot); return BUCKET_VOLUME; }
    public FluidStack getFluidInTank(int slot) {
        check(slot);
        State state = getState();
        if (state.flowing || state.type.equals(EMPTY)) return FluidStack.EMPTY;
        return new FluidStack(state.type, BUCKET_VOLUME);
    }

    public boolean isFluidValid(int slot, FluidStack fluid) {
        check(slot);
        return LAVA.equals(fluid.getFluid()) || (WATER.equals(fluid.getFluid()) && !cell.vaporizesWater());
    }

    public int fill(FluidStack fluid, FluidAction action) {
        if (fluid.getAmount() < BUCKET_VOLUME || getState() != State.AIR || !isFluidValid(0, fluid)) return 0;
        return !action.execute() || cell.setSource(fluid.getFluid()) ? BUCKET_VOLUME : 0;
    }

    public FluidStack drain(int limit, FluidAction action) {
        if (limit < BUCKET_VOLUME) return FluidStack.EMPTY;
        return take(getFluidInTank(0), action);
    }

    public FluidStack drain(FluidStack request, FluidAction action) {
        if (request.getAmount() < BUCKET_VOLUME) return FluidStack.EMPTY;
        FluidStack available = getFluidInTank(0);
        return request.isFluidEqual(available) ? take(available, action) : FluidStack.EMPTY;
    }

    private FluidStack take(FluidStack source, FluidAction action) {
        if (source.isEmpty()) return FluidStack.EMPTY;
        return !action.execute() || cell.removeSource() ? source : FluidStack.EMPTY;
    }
}
