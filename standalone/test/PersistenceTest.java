// SPDX-License-Identifier: LGPL-2.1-only
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.jar.JarFile;
import net.neoforged.legacy.hooks.TickHooks;
import net.neoforged.legacy.persistence.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

public final class PersistenceTest {
    private static void rejected(Runnable action) {
        try { action.run(); throw new AssertionError("Expected validation failure"); }
        catch (IllegalStateException | IllegalArgumentException expected) {}
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("neoforge18-persistence-");
        Path data = root.resolve("data");
        Path path = data.resolve("neoforge18-0.dat");
        Path other = data.resolve("neoforge18--1.dat");
        try {
            Object level = new Object();
            rejected(() -> WorldData.of(level));
            WorldData.load(level, root.toFile(), 0);
            WorldData world = WorldData.of(level);
            assert world.dimension() == 0;
            rejected(() -> world.put("bad-key", "abc"));
            rejected(() -> world.energy("test:power", 100, -1));
            world.put("test:label", "value-\u00e9");
            world.energy("test:power", 100, 25).receiveEnergy(35, false);
            world.tank("test:water", 1000, new FluidStack("minecraft:water", 900))
                    .drain(250, FluidAction.EXECUTE);
            rejected(() -> world.energy("test:power", 30, 0));
            rejected(() -> world.put("test:power", "string"));
            WorldData.save(level);
            world.energy("test:power", 100, 0).extractEnergy(2, false);
            WorldData.save(level);
            Object reopened = new Object();
            WorldData.load(reopened, root.toFile(), 0);
            WorldData again = WorldData.of(reopened);
            assert "value-\u00e9".equals(again.get("test:label", null));
            assert again.energy("test:power", 100, 0).getEnergyStored() == 58;
            assert again.tank("test:water", 1000, FluidStack.EMPTY).getFluidAmount() == 650;
            assert again.tank("test:water", 1000, FluidStack.EMPTY).getFluid().getFluid().getId().equals("minecraft:water");
            Object nether = new Object();
            WorldData.load(nether, root.toFile(), -1);
            assert WorldData.of(nether).get("test:label", null) == null;
            WorldData.of(nether).put("test:label", "nether");
            WorldData.save(nether);
            byte[] corrupt = Files.readAllBytes(path);
            corrupt[corrupt.length-1] ^= 1;
            Files.write(path, corrupt);
            rejected(() -> WorldData.load(new Object(), root.toFile(), 0));
            assert Arrays.equals(corrupt, Files.readAllBytes(path));
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(other);
            Files.deleteIfExists(data);
            Files.deleteIfExists(root);
        }
        for (String game : args) {
            try (JarFile jar = new JarFile(game); InputStream in = jar.getInputStream(jar.getEntry("qt.class"))) {
                byte[] original = new byte[(int)jar.getEntry("qt.class").getSize()];
                new DataInputStream(in).readFully(original);
                byte[] patched = PersistenceHooks.transform("qt", TickHooks.transform("qt", original));
                assert patched != null && PersistenceHooks.transform("qt", patched) == null;
                ClassNode cls = new ClassNode();
                new ClassReader(patched).accept(cls, 0);
                int hits = 0;
                for (MethodNode m : cls.methods) {
                    for (AbstractInsnNode op : m.instructions.toArray()) {
                        if (op instanceof MethodInsnNode && ((MethodInsnNode)op).owner.endsWith("/WorldData")) {
                            new Analyzer<BasicValue>(new BasicVerifier()).analyze("qt", m);
                            hits++;
                        }
                    }
                }
                assert hits == 2;
            }
        }
        System.out.println("PersistenceTest passed");
    }
}
