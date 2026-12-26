// SPDX-License-Identifier: LGPL-2.1-only
import java.io.DataInputStream;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import net.neoforged.legacy.network.NetworkHooks;
import net.neoforged.legacy.sync.RegistrySync;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

public final class SyncTest {
    private static void reject(Runnable op) {
        try { op.run(); throw new AssertionError("Invalid input accepted"); }
        catch (IllegalArgumentException expected) {}
    }

    public static void main(String[] args) throws Exception {
        if (Boolean.getBoolean("neo18.verifyVanilla")) {
            Class.forName("od").getMethod("c").invoke(null);
            byte[] data = RegistrySync.encode();
            Map<String,Integer> vanilla = RegistrySync.decode(data);
            assert RegistrySync.verify(data);
            assert vanilla.get("block:minecraft:stone") == 1;
            assert vanilla.get("item:minecraft:stone") == 1;
            System.out.println("Verified vanilla registry rows: " + vanilla.size());
        }
        Map<String,Integer> entries = new LinkedHashMap<>();
        entries.put("item:mod:cube", 2501);
        entries.put("block:mod:cube", 2501);
        entries.put("item:mod:token", 5100);
        byte[] valid = RegistrySync.encode(entries);
        assert RegistrySync.decode(valid).equals(entries);
        assert RegistrySync.verify(valid, new TreeMap<>(entries));
        assert RegistrySync.serverView().isEmpty();
        entries.put("item:mod:token", 5101);
        assert !RegistrySync.verify(valid, entries);
        entries.put("item:mod:token", 2501);
        reject(() -> RegistrySync.encode(entries));
        entries.clear();
        entries.put("block:mod:cube", 4096);
        reject(() -> RegistrySync.encode(entries));
        reject(() -> RegistrySync.decode(Arrays.copyOf(valid, valid.length - 1)));
        reject(() -> RegistrySync.decode(Arrays.copyOf(valid, valid.length + 1)));
        reject(() -> RegistrySync.decode(new byte[1048577]));
        for (String game : args) {
            try (JarFile jar = new JarFile(game)) {
                JarEntry entry = jar.getJarEntry("cee.class");
                if (entry == null) continue;
                byte[] original = new byte[(int) entry.getSize()];
                try (DataInputStream in = new DataInputStream(jar.getInputStream(entry))) {
                    in.readFully(original);
                }
                byte[] patched = RegistrySync.transform("cee", NetworkHooks.transform("cee", original));
                assert patched != null && RegistrySync.transform("cee", patched) == null;
                ClassNode cls = new ClassNode();
                new ClassReader(patched).accept(cls, 0);
                int hits = 0;
                for (Object m : cls.methods) {
                    MethodNode method = (MethodNode) m;
                    for (AbstractInsnNode n : method.instructions.toArray()) {
                        if (n instanceof MethodInsnNode && "net/neoforged/legacy/sync/RegistrySync".equals(((MethodInsnNode)n).owner)) {
                            new Analyzer(new BasicVerifier()).analyze(cls.name, method);
                            hits++;
                        }
                    }
                }
                assert hits >= 3;
            }
        }
        System.out.println("SyncTest passed");
    }
}
