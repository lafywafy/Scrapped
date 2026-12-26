// SPDX-License-Identifier: LGPL-2.1-only
import java.io.InputStream;
import java.util.jar.JarFile;
import net.neoforged.legacy.worldfluid.WorldFluidHandler;
import net.neoforged.legacy.worldfluid.WorldFluidHandler.State;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class WorldFluidTest {
    private static final class Cell implements WorldFluidHandler.Cell {
        State state = State.AIR;
        boolean hot, reject;
        public State read() { return state; }
        public boolean vaporizesWater() { return hot; }
        public boolean setSource(FluidType fluid) {
            if (reject) return false;
            state = fluid.equals(FluidType.WATER) ? State.WATER_SOURCE : State.LAVA_SOURCE;
            return true;
        }
        public boolean removeSource() {
            if (reject) return false;
            state = State.AIR;
            return true;
        }
    }

    public static void main(String[] args) throws Exception {
        Cell cell = new Cell();
        WorldFluidHandler world = new WorldFluidHandler(cell);
        FluidTank tank = new FluidTank(2000);
        FluidStack water = new FluidStack(FluidType.WATER, 1000);
        FluidStack lava = new FluidStack(FluidType.LAVA, 1000);
        assert world.fill(new FluidStack("example:oil", 1000), EXECUTE) == 0;
        assert world.fill(water.copyWithAmount(999), EXECUTE) == 0;
        assert world.fill(water, SIMULATE) == 1000 && cell.state == State.AIR;
        tank.setFluid(water);
        cell.reject = true;
        assert FluidUtil.tryFluidTransfer(world, tank, 1000, true).isEmpty();
        assert tank.getFluidAmount() == 1000;
        cell.reject = false;
        assert FluidUtil.tryFluidTransfer(world, tank, 1000, true).getAmount() == 1000;
        assert tank.isEmpty() && world.getFluidType().equals(FluidType.WATER);
        assert world.drain(999, EXECUTE).isEmpty() && world.drain(lava, EXECUTE).isEmpty();
        assert world.fill(lava, EXECUTE) == 0;
        assert FluidUtil.tryFluidTransfer(tank, world, water, false).getAmount() == 1000 && tank.isEmpty();
        assert FluidUtil.tryFluidTransfer(tank, world, water, true).getAmount() == 1000;
        assert cell.state == State.AIR && tank.getFluidAmount() == 1000;
        cell.hot = true;
        assert world.fill(water, EXECUTE) == 0 && world.fill(lava, EXECUTE) == 1000;
        assert world.drain(1000, EXECUTE).isFluidEqual(lava);
        for (State state : new State[]{State.UNAVAILABLE, State.SOLID, State.WATER_FLOW, State.LAVA_FLOW}) {
            cell.state = state;
            assert world.isFlowing() == (state == State.WATER_FLOW || state == State.LAVA_FLOW);
            assert world.drain(1000, EXECUTE).isEmpty();
            assert world.fill(lava, EXECUTE) == 0;
        }
        for (String game : args) try (JarFile jar = new JarFile(game)) {
            verify(jar, "qt", "aH()Z");
            verify(jar, "aqu", "e(Ldt;)Z", "p(Ldt;)Lbec;", "a(Ldt;Lbec;I)Z");
            verify(jar, "dt", "<init>(III)V");
            verify(jar, "atr", "b(Ljava/lang/String;)Latr;", "P()Lbec;", "c(Lbec;)I");
            verify(jar, "bec", "c()Latr;");
            verify(jar, "bgd", "n()Z");
            System.out.println("World fluid bindings verified in " + game);
        }
        System.out.println("WorldFluidTest passed");
    }

    private static void verify(JarFile jar, String name, String... required) throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream input = jar.getInputStream(jar.getJarEntry(name + ".class"))) {
            new ClassReader(input).accept(node, ClassReader.SKIP_CODE);
        }
        for (String signature : required) {
            boolean present = false;
            for (MethodNode m : node.methods)
                if ((m.access & Opcodes.ACC_PUBLIC) != 0 && signature.equals(m.name + m.desc)) present = true;
            if (!present) throw new AssertionError(name + "." + signature);
        }
    }
}
