// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.network;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** In-memory custom payload callbacks for the original 1.8 play handlers. */
public final class NetworkHooks {
    private static final String API = "net/neoforged/legacy/network/Network";

    private NetworkHooks() {}

    public static byte[] transform(String internalName, byte[] bytes) {
        boolean server = "rj".equals(internalName);
        if (bytes == null || (!server && !"cee".equals(internalName))) return null;
        ClassReader reader = new ClassReader(bytes);
        if (!internalName.equals(reader.getClassName())) return null;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        String packet = server ? "mc" : "ji";
        for (Object member : node.methods) {
            MethodNode method = (MethodNode) member;
            if (!"a".equals(method.name) || !("(L" + packet + ";)V").equals(method.desc)) continue;
            MethodInsnNode check = null;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                if (API.equals(call.owner)) return null;
                if ("ig".equals(call.owner) && "a".equals(call.name) && "(Lid;Lhg;Lvn;)V".equals(call.desc))
                    check = call;
            }
            if (check == null) return null;
            // Keep the original frame and control flow. Vanilla's channel checks only match
            // reserved MC| channels, which Network never registers.
            InsnList code = new InsnList();
            code.add(new InsnNode(server ? ICONST_1 : ICONST_0));
            if (server) {
                code.add(new VarInsnNode(ALOAD, 0));
                code.add(new FieldInsnNode(GETFIELD, "rj", "b", "Lqw;"));
            } else code.add(new InsnNode(ACONST_NULL));
            code.add(new VarInsnNode(ALOAD, 1));
            code.add(new MethodInsnNode(INVOKEVIRTUAL, packet, "a", "()Ljava/lang/String;", false));
            code.add(new VarInsnNode(ALOAD, 1));
            code.add(new MethodInsnNode(INVOKEVIRTUAL, packet, "b", "()Lhd;", false));
            code.add(new MethodInsnNode(INVOKESTATIC, API, "receive",
                    "(ZLjava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)V", false));
            method.instructions.insert(check, code);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }
}
