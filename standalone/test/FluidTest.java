// SPDX-License-Identifier: LGPL-2.1-only
import net.neoforged.neoforge.capabilities.Capability;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

public final class FluidTest {
    public static void main(String[] args) {
        FluidStack water = new FluidStack("minecraft:water", FluidType.BUCKET_VOLUME);
        FluidStack lava = new FluidStack(FluidType.LAVA, 1000);
        FluidTank source = new FluidTank(800);
        FluidTank sink = new FluidTank(500, stack -> stack.getFluid().equals(FluidType.WATER));
        assert source.fill(water, SIMULATE) == 800 && source.isEmpty();
        assert source.fill(water, EXECUTE) == 800;
        water.shrink(500);
        source.getFluidInTank(0).setAmount(0);
        assert source.getFluidAmount() == 800 && source.getSpace() == 0;
        assert source.fill(lava, EXECUTE) == 0 && sink.fill(lava, EXECUTE) == 0;
        assert source.drain(lava, EXECUTE).isEmpty();
        assert source.drain(-3, EXECUTE).isEmpty();
        assert FluidUtil.tryFluidTransfer(sink, source, lava, true).isEmpty();
        assert FluidUtil.tryFluidTransfer(source, source, 10, true).isEmpty();
        assert FluidUtil.tryFluidTransfer(sink, source, 800, false).isFluidStackIdentical(water);
        assert source.getFluidAmount() == 800 && sink.isEmpty();
        assert FluidUtil.tryFluidTransfer(sink, source, water, true).isFluidStackIdentical(water);
        assert sink.getFluidAmount() == 500 && source.getFluidAmount() == 300;
        assert sink.drain(Integer.MAX_VALUE, EXECUTE).isFluidStackIdentical(water);
        FluidTank partial = new FluidTank(500) {
            @Override public int fill(FluidStack stack, FluidAction mode) {
                return super.fill(mode.execute() ? stack.copyWithAmount(10) : stack, mode);
            }
        };
        assert FluidUtil.tryFluidTransfer(partial, source, 300, true).getAmount() == 10;
        assert source.getFluidAmount() == 290;
        reject(() -> source.setCapacity(1));
        reject(() -> source.setValidator(s -> false));
        reject(() -> sink.setFluid(lava));
        reject(() -> FluidStack.EMPTY.setAmount(42));
        reject(() -> new FluidStack("unnamed", 10));
        assert FluidStack.EMPTY.isEmpty();
        assert source.drain(290, EXECUTE).getAmount() == 290 && source.isEmpty();
        assert source.fill(lava, EXECUTE) == 800;
        Capability.Registration reg = IFluidHandler.CAPABILITY.registerItem(FluidTank.class, (s, ctx) -> s);
        assert IFluidHandler.CAPABILITY.getItem(sink, null).get() == sink;
        reg.close();
        assert !IFluidHandler.CAPABILITY.getItem(sink, null).isPresent();
        System.out.println("FluidTest passed");
    }
    private static void reject(Runnable test) {
        try { test.run(); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { }
    }
}
