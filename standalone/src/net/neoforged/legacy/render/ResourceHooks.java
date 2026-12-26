// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.render;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarFile;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Additional default packs have lower precedence than player-selected resource packs. */
public final class ResourceHooks {
    private static final String SELF = "net/neoforged/legacy/render/ResourceHooks";
    private ResourceHooks() {}

    public static void appendPacks(List<Object> packs) {
        Set<Path> seen = new LinkedHashSet<>();
        for (ModContainer mod : ModList.get().getMods()) {
            Path path = mod.getSource();
            if (!seen.add(path)) continue;
            try (JarFile jar = new JarFile(path.toFile())) {
                if (jar.getJarEntry("pack.mcmeta") == null) continue;
                Object pack = Class.forName("cve").getConstructor(File.class).newInstance(path.toFile());
                packs.add(pack);
                System.out.println("[NeoForge18] Loaded resources from " + path.getFileName());
            } catch (IOException | ReflectiveOperationException ex) {
                throw new IllegalStateException("Cannot load resources from " + path, ex);
            }
        }
    }

    /** Vanilla bakes namespaced item models already. Bind their default metadata to the item mesh. */
    public static void inventoryModels(Object renderer) {
        try {
            Class<?> type = Class.forName("alq");
            Object registry = type.getField("e").get(null);
            Method nameOf = registry.getClass().getMethod("c", Object.class);
            Method register = Class.forName("cqh").getDeclaredMethod("a", type, int.class, String.class);
            register.setAccessible(true);
            for (Object item : (Iterable<?>) registry) {
                String name = nameOf.invoke(registry, item).toString();
                if (name.startsWith("minecraft:") || name.indexOf(':') < 1) continue;
                register.invoke(renderer, item, 0, name);
                System.out.println("[NeoForge18] Bound inventory model " + name);
            }
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Failed to map item models", ex);
        }
    }

    public static byte[] transform(String internalName, byte[] bytes) {
        boolean packs = "bsu".equals(internalName);
        if ((!packs && !"cqh".equals(internalName)) || bytes == null) return null;
        ClassReader reader = new ClassReader(bytes);
        if (!internalName.equals(reader.getClassName())) return null;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        for (Object member : node.methods) {
            MethodNode method = (MethodNode) member;
            if (!(packs ? "aj" : "b").equals(method.name) || !"()V".equals(method.desc)) continue;
            AbstractInsnNode anchor = null;
            for (AbstractInsnNode op : method.instructions.toArray()) {
                if (op instanceof MethodInsnNode && SELF.equals(((MethodInsnNode) op).owner)) return null;
                if (packs && op instanceof FieldInsnNode && "ax".equals(((FieldInsnNode) op).name)
                        && "Lcvb;".equals(((FieldInsnNode) op).desc) && op.getNext() instanceof MethodInsnNode) {
                    MethodInsnNode add = (MethodInsnNode) op.getNext();
                    if ("java/util/List".equals(add.owner) && "add".equals(add.name)
                            && add.getNext().getOpcode() == POP) anchor = add.getNext();
                }
                if (!packs && op.getOpcode() == RETURN) anchor = op;
            }
            if (anchor == null) return null;
            InsnList code = new InsnList();
            code.add(new VarInsnNode(ALOAD, 0));
            if (packs) {
                code.add(new FieldInsnNode(GETFIELD, "bsu", "aw", "Ljava/util/List;"));
                code.add(new MethodInsnNode(INVOKESTATIC, SELF, "appendPacks", "(Ljava/util/List;)V", false));
                method.instructions.insert(anchor, code);
            } else {
                code.add(new MethodInsnNode(INVOKESTATIC, SELF, "inventoryModels", "(Ljava/lang/Object;)V", false));
                method.instructions.insertBefore(anchor, code);
            }
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }
}
