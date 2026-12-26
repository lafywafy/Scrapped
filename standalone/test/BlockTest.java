// SPDX-License-Identifier: LGPL-2.1-only
import java.io.DataInputStream;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import net.neoforged.legacy.blocks.BlockHooks;
import net.neoforged.legacy.blocks.LegacyBlockRegistrationEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

public final class BlockTest {
    public static void main(String[] args) throws Exception {
        LegacyBlockRegistrationEvent[] captured = new LegacyBlockRegistrationEvent[1];
        NeoForge.EVENT_BUS.addListener(LegacyBlockRegistrationEvent.class, event -> {
            captured[0] = event;
            invalid(event, "minecraft:stone", 3000, 1);
            invalid(event, "invalid", 3000, 1);
            invalid(event, "example:stone", 4096, 1);
            invalid(event, "example:stone", 200, 1);
            invalid(event, "example:stone", 3000, Float.NaN);
            invalid(event, "example:stone", 3000, -1);
        });
        BlockHooks.blocks();
        try {
            captured[0].register("example:late", 3001, 1);
            throw new AssertionError("Late registration accepted");
        } catch (IllegalStateException expected) {
            assert expected.getMessage().contains("closed");
        }
        for (String game : args) {
            try (JarFile jar = new JarFile(game)) {
                JarEntry entry = jar.getJarEntry("atr.class");
                byte[] original = new byte[(int) entry.getSize()];
                try (DataInputStream in = new DataInputStream(jar.getInputStream(entry))) {
                    in.readFully(original);
                }
                byte[] data = BlockHooks.transform("atr", original);
                assert data != null && BlockHooks.transform("atr", data) == null;
                ClassNode cls = new ClassNode();
                new ClassReader(data).accept(cls, 0);
                for (Object member : cls.methods) {
                    MethodNode method = (MethodNode) member;
                    if ("R".equals(method.name)) new Analyzer(new BasicVerifier()).analyze("atr", method);
                }
            }
        }
        System.out.println("BlockTest passed");
    }

    private static void invalid(LegacyBlockRegistrationEvent event, String key, int id, float strength) {
        try {
            event.register(key, id, strength);
            throw new AssertionError("Invalid definition accepted");
        } catch (IllegalArgumentException expected) {
            // Validation must reject bad definitions before touching game classes.
        }
    }
}
