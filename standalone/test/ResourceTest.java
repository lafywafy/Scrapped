// SPDX-License-Identifier: LGPL-2.1-only
import java.io.InputStream;
import java.util.ArrayList;
import java.util.jar.JarFile;
import net.neoforged.legacy.hooks.TickHooks;
import net.neoforged.legacy.render.ResourceHooks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

public final class ResourceTest {
    public static void main(String[] args) throws Exception {
        ArrayList<Object> packs = new ArrayList<>();
        ResourceHooks.appendPacks(packs);
        assert packs.isEmpty();
        for (String game : args) try (JarFile jar = new JarFile(game)) {
            if (jar.getEntry("bsu.class") == null) continue;
            for (String name : new String[] {"bsu", "cqh"}) {
                byte[] original;
                try (InputStream stream = jar.getInputStream(jar.getEntry(name + ".class"))) {
                    original = new ClassReader(stream).b;
                }
                if ("bsu".equals(name)) original = TickHooks.transform(name, original);
                byte[] changed = ResourceHooks.transform(name, original);
                assert changed != null && ResourceHooks.transform(name, changed) == null;
                ClassNode cls = new ClassNode();
                new ClassReader(changed).accept(cls, 0);
                int calls = 0;
                for (Object member : cls.methods) {
                    MethodNode method = (MethodNode) member;
                    for (AbstractInsnNode op : method.instructions.toArray()) {
                        if (op instanceof MethodInsnNode && ((MethodInsnNode) op).owner.equals(
                                "net/neoforged/legacy/render/ResourceHooks")) {
                            new Analyzer(new BasicVerifier()).analyze(name, method);
                            calls++;
                        }
                    }
                }
                assert calls == 1;
            }
        }
        System.out.println("ResourceTest passed");
    }
}
