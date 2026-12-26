// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.blocks;

import java.util.ArrayList;
import java.util.List;
import net.neoforged.neoforge.common.NeoForge;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import static org.objectweb.asm.Opcodes.*;

/** Targets determined from the vanilla 1.8 bootstrap and registry bytecode. */
public final class BlockHooks {
    private static final String SELF = "net/neoforged/legacy/blocks/BlockHooks";
    private static final List<LegacyBlockRegistrationEvent.Entry> pending = new ArrayList<>();

    private BlockHooks() {}

    public static byte[] transform(String internalName, byte[] bytes) {
        if (!"atr".equals(internalName) || bytes == null) return null;
        ClassReader reader = new ClassReader(bytes);
        if (!internalName.equals(reader.getClassName())) return null;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        for (Object member : node.methods) {
            MethodNode method = (MethodNode) member;
            if (!"R".equals(method.name) || !"()V".equals(method.desc) || (method.access & ACC_STATIC) == 0) continue;
            MethodInsnNode validation = null;
            for (AbstractInsnNode op : method.instructions.toArray()) {
                if (!(op instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) op;
                if (SELF.equals(call.owner)) return null;
                if (call.getOpcode() == INVOKEVIRTUAL && "eh".equals(call.owner)
                        && "a".equals(call.name) && "()V".equals(call.desc)) {
                    if (validation != null) return null;
                    validation = call;
                }
            }
            if (validation == null) return null;
            // Before vanilla iterates the blocks to calculate lighting and populate its state ID map.
            method.instructions.insertBefore(validation, new MethodInsnNode(INVOKESTATIC, SELF, "blocks", "()V", false));
            ClassWriter writer = new ClassWriter(reader, 0);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    public static void blocks() {
        LegacyBlockRegistrationEvent event = new LegacyBlockRegistrationEvent(pending);
        try {
            NeoForge.EVENT_BUS.post(event);
        } finally {
            event.close();
        }
    }

    /** Called at the end of vanilla item registration and before other custom items. */
    public static void items() {
        for (LegacyBlockRegistrationEvent.Entry entry : pending) entry.attachItem();
        pending.clear();
    }
}
