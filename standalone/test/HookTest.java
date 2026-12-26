// SPDX-License-Identifier: LGPL-2.1-only
import java.io.DataInputStream;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import net.neoforged.legacy.hooks.TickHooks;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.TickEvent;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static org.objectweb.asm.Opcodes.*;

public final class HookTest extends ClassLoader {
    private static final class ServerVerifier extends URLClassLoader {
        ServerVerifier(String game) throws Exception {
            super(new URL[]{new File(game).toURI().toURL()});
        }

        void verifyClass(String name, byte[] bytes) {
            Class<?> cls = defineClass(name.replace('/', '.'), bytes, 0, bytes.length);
            cls.getDeclaredMethods(); // force linking and verification without running static initializers
        }
    }

    public static void main(String[] args) throws Exception {
        List<TickEvent> ticks = new ArrayList<>();
        EVENT_BUS.addListener(TickEvent.class, ticks::add);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(V1_8, ACC_PUBLIC, "cji", null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor render = writer.visitMethod(ACC_PUBLIC, "b", "(F)V", null, null);
        render.visitCode();
        Label positive = new Label();
        render.visitVarInsn(FLOAD, 1);
        render.visitInsn(FCONST_0);
        render.visitInsn(FCMPG);
        render.visitJumpInsn(IFGT, positive);
        render.visitInsn(RETURN);
        render.visitLabel(positive);
        render.visitInsn(RETURN);
        render.visitMaxs(0, 0);
        render.visitEnd();
        writer.visitEnd();
        assert TickHooks.transform("ignored", writer.toByteArray()) == null;
        byte[] binary = TickHooks.transform("cji", writer.toByteArray());
        Class<?> type = new HookTest().defineClass("cji", binary, 0, binary.length);
        Object target = type.getConstructor().newInstance();
        type.getMethod("b", float.class).invoke(target, 0.0f);
        type.getMethod("b", float.class).invoke(target, 0.75f);
        assert ticks.size() == 4;
        for (int i = 0; i < 4; ++i) {
            TickEvent.RenderTickEvent e = (TickEvent.RenderTickEvent) ticks.get(i);
            assert e.phase == ((i & 1) == 0 ? TickEvent.Phase.START : TickEvent.Phase.END);
            assert e.renderTickTime == (i < 2 ? 0f : 0.75f);
        }
        EVENT_BUS.addListener(ServerChatEvent.class, e -> {
            if ("cancel".equals(e.getRawText())) e.setCanceled(true);
            else e.setMessage("replaced");
        });
        assert TickHooks.chat(target, "Alex", "cancel", "text") == null;
        assert "replaced".equals(TickHooks.chat(target, "Alex", "send", "text"));
        for (String game : args) verify(game);
        System.out.println("HookTest passed");
    }

    // Optional real game fixture checks do not run the game or write modified classes.
    private static void verify(String game) throws Exception {
        try (JarFile jar = new JarFile(game)) {
            boolean client = jar.getEntry("bsu.class") != null;
            String[] targets = client
                    ? new String[]{"net/minecraft/server/MinecraftServer", "qt", "ahd", "rj", "bsu", "cen", "cji", "alq"}
                    : new String[]{"net/minecraft/server/MinecraftServer", "qt", "ahd", "rj", "alq"};
            for (String name : targets) {
                JarEntry entry = jar.getJarEntry(name + ".class");
                if (entry == null) throw new AssertionError("Missing " + name);
                byte[] original = new byte[(int) entry.getSize()];
                try (DataInputStream stream = new DataInputStream(jar.getInputStream(entry))) {
                    stream.readFully(original);
                }
                byte[] patched = TickHooks.transform(name, original);
                if (patched == null || TickHooks.transform(name, patched) != null)
                    throw new AssertionError("Expected exactly one transformation for " + name);
                ClassNode cls = new ClassNode();
                new ClassReader(patched).accept(cls, 0);
                int calls = 0;
                for (Object member : cls.methods) {
                    MethodNode method = (MethodNode) member;
                    int before = calls;
                    for (AbstractInsnNode op : method.instructions.toArray()) {
                        if (op instanceof MethodInsnNode && ((MethodInsnNode) op).owner.equals(
                                "net/neoforged/legacy/hooks/TickHooks")) calls++;
                    }
                    if (before != calls) new Analyzer(new BasicVerifier()).analyze(name, method);
                }
                if (calls < ("rj".equals(name) || "alq".equals(name) ? 1 : 2)) throw new AssertionError(name);
                if (!client) {
                    try (ServerVerifier verifier = new ServerVerifier(game)) {
                        verifier.verifyClass(name, patched);
                    }
                }
            }
            System.out.println("Verified " + targets.length + " hook targets in " + game);
        }
    }
}
