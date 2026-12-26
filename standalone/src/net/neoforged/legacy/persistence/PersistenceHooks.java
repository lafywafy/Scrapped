// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.persistence;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Instrument the vanilla server world in memory, including integrated singleplayer. */
public final class PersistenceHooks {
    private static final String DATA = "net/neoforged/legacy/persistence/WorldData";
    private PersistenceHooks() {}

    public static byte[] transform(String name, byte[] input) {
        if (!"qt".equals(name) || input == null) return null;
        ClassReader reader = new ClassReader(input);
        if (!name.equals(reader.getClassName())) return null;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        int hooks = 0;
        for (MethodNode m : node.methods) {
            boolean load = "<init>".equals(m.name) &&
                    "(Lnet/minecraft/server/MinecraftServer;Lbqy;Lbqo;ILuw;)V".equals(m.desc);
            if (!load && !("a".equals(m.name) && "(ZLuy;)V".equals(m.desc))) continue;
            AbstractInsnNode exit = null;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && DATA.equals(((MethodInsnNode)insn).owner)) return null;
                if (insn.getOpcode() == RETURN) exit = insn;
            }
            // Only the last return follows a successful save. Respect vanilla's early exit.
            if (exit == null) return null;
            InsnList code = new InsnList();
            code.add(new VarInsnNode(ALOAD, 0));
            if (load) {
                code.add(new VarInsnNode(ALOAD, 2));
                code.add(new MethodInsnNode(INVOKEINTERFACE, "bqy", "b", "()Ljava/io/File;", true));
                code.add(new VarInsnNode(ILOAD, 4));
                code.add(new MethodInsnNode(INVOKESTATIC, DATA, "load", "(Ljava/lang/Object;Ljava/io/File;I)V", false));
            } else {
                code.add(new MethodInsnNode(INVOKESTATIC, DATA, "save", "(Ljava/lang/Object;)V", false));
            }
            m.instructions.insertBefore(exit, code);
            hooks++;
        }
        if (hooks != 2) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
