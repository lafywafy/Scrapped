// SPDX-License-Identifier: LGPL-2.1-only
package probe;

import java.lang.reflect.*;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.legacy.persistence.WorldData;
import net.neoforged.legacy.worldfluid.WorldFluidHandler;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Test-only server probe for the isolated demo world. Never installed as a runtime hook. */
public final class WorldRoundTrip {
    private static final boolean LAVA_TEST = Boolean.getBoolean("neoforge.test.lava");
    private static final FluidType FLUID = LAVA_TEST ? FluidType.LAVA : FluidType.WATER;
    private static int ticks;
    private static Basin basin;

    public static void tick(Object level) {
        if (ticks < 0 || !Boolean.getBoolean("neoforge.example.probe")) return;
        WorldData data = WorldData.of(level);
        if (data.dimension() != 0) return;
        try {
            if (++ticks == 1) {
                verifyData(data);
                basin = new Basin(level);
                basin.start();
            } else if (basin.neighbor.isFlowing() && FLUID.equals(basin.neighbor.getFluidType())) {
                if (FluidUtil.tryFluidTransfer(basin.bucket, basin.source, 1000, true).getAmount() != 1000)
                    throw new AssertionError("Could not recover fluid source");
                System.out.println("[probe] Native " + (LAVA_TEST ? "lava" : "water") + " propagated and 1000 mB recovered at tick " + ticks);
                ticks = -1;
            } else if (ticks >= (LAVA_TEST ? 40 : 10)) {
                System.err.println("[probe] Flow test failed: " + basin.source.getState() + " -> " + basin.neighbor.getState());
                ticks = -1;
            }
        } catch (ReflectiveOperationException | RuntimeException | AssertionError failure) {
            ticks = -1;
            throw new IllegalStateException("World round trip failed", failure);
        } finally {
            if (ticks < 0 && basin != null) {
                try { basin.restore(); }
                catch (ReflectiveOperationException e) { throw new IllegalStateException("Basin cleanup failed", e); }
                finally { basin = null; }
            }
        }
    }

    private static void verifyData(WorldData data) {
        int n = Integer.parseInt(data.get("probe:starts", "0"));
        EnergyStorage battery = data.energy("probe:charge", 1000000, 1000);
        FluidTank tank = data.tank("probe:contents", 1000000, new FluidStack(FluidType.WATER, 500));
        int oldEnergy = battery.getEnergyStored(), oldAmount = tank.getFluidAmount();
        if (n < 0 || oldEnergy != 1000 + n * 125 || oldAmount != 500 + n * 50 ||
                !FluidType.WATER.equals(tank.getFluid().getFluid()))
            throw new AssertionError("Persistence mismatch at start " + n);
        if (battery.receiveEnergy(125, false) != 125 ||
                tank.fill(new FluidStack(FluidType.WATER, 50), EXECUTE) != 50)
            throw new AssertionError("Probe stores full");
        data.put("probe:starts", Integer.toString(n + 1));
        System.out.println("[probe] Persistence starts " + n + " -> " + (n + 1) +
                ", FE " + oldEnergy + " -> " + battery.getEnergyStored() +
                ", water mB " + oldAmount + " -> " + tank.getFluidAmount());
    }

    private static final class Basin {
        private static final int X = LAVA_TEST ? -700 : -21, Y = 217, Z = LAVA_TEST ? -588 : -70;
        final Object level, stone, air;
        final Method set, get;
        final List<Object> shell = new ArrayList<>(), inner = new ArrayList<>();
        final WorldFluidHandler source, neighbor;
        final FluidTank bucket = new FluidTank(1000);

        Basin(Object level) throws ReflectiveOperationException {
            this.level = level;
            Class<?> block = Class.forName("atr"), position = Class.forName("dt"), state = Class.forName("bec");
            Method lookup = block.getMethod("b", String.class), defaultState = block.getMethod("P");
            air = defaultState.invoke(lookup.invoke(null, "minecraft:air"));
            stone = defaultState.invoke(lookup.invoke(null, "minecraft:stone"));
            set = level.getClass().getMethod("a", position, state, int.class);
            get = level.getClass().getMethod("p", position);
            Constructor<?> point = position.getConstructor(int.class, int.class, int.class);
            for (int dy = -1; dy <= 1; dy++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                if (WorldFluidHandler.at(level, X+x, Y+dy, Z+z).getState() != WorldFluidHandler.State.AIR)
                    throw new AssertionError("Basin is not empty and loaded");
                boolean wall = dy == -1 || Math.abs(x) == 2 || Math.abs(z) == 2;
                (wall ? shell : inner).add(point.newInstance(X+x, Y+dy, Z+z));
            }
            source = WorldFluidHandler.at(level, X,Y+1,Z);
            neighbor = WorldFluidHandler.at(level, X,Y,Z);
        }

        void start() throws ReflectiveOperationException {
            for (Object point : shell) if (!(Boolean)set.invoke(level, point, stone, 2))
                throw new AssertionError("Cannot seal basin");
            bucket.setFluid(new FluidStack(FLUID, 1000));
            if (FluidUtil.tryFluidTransfer(source, bucket, 1000, true).getAmount() != 1000 || !bucket.isEmpty())
                throw new AssertionError("Fluid placement failed");
        }

        void restore() throws ReflectiveOperationException {
            // Withdraw all fluid before removing any containment. No neighbor updates during cleanup.
            for (Object point : inner) set.invoke(level, point, air, 2);
            for (Object point : shell) set.invoke(level, point, air, 2);
            for (List<Object> cells : java.util.Arrays.asList(inner, shell))
                for (Object point : cells)
                    if (get.invoke(level, point) != air) throw new AssertionError("Cell restoration failed");
            System.out.println("[probe] Restored all 75 temporary basin cells");
        }
    }
}
