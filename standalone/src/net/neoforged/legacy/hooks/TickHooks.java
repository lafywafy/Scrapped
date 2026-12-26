// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.hooks;

import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.TickEvent.*;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static org.objectweb.asm.Opcodes.*;

/** Call sites independently inspected in the vanilla 1.8 jars. Only in-memory classes are changed. */
public final class TickHooks {
    private static final String SELF = "net/neoforged/legacy/hooks/TickHooks";

    private TickHooks() {}

    public static byte[] transform(String internalName, byte[] bytes) {
        if (internalName == null || bytes == null) return null;
        String method;
        String descriptor = "()V";
        String hook;
        switch (internalName) {
            case "alq": method = "t"; hook = "items"; break;
            case "net/minecraft/server/MinecraftServer": method = "y"; hook = "server"; break;
            case "bsu": method = "r"; hook = "client"; break;
            case "cji": method = "b"; descriptor = "(F)V"; hook = "render"; break;
            case "qt": method = "c"; hook = "serverLevel"; break;
            case "cen": method = "c"; hook = "clientLevel"; break;
            case "ahd": method = "s_"; hook = "player"; break;
            case "rj": method = "a"; descriptor = "(Llu;)V"; hook = "chat"; break;
            default: return null;
        }

        ClassReader reader = new ClassReader(bytes);
        if (!internalName.equals(reader.getClassName())) return null;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        for (Object member : node.methods) {
            MethodNode target = (MethodNode) member;
            if (!method.equals(target.name) || !descriptor.equals(target.desc)
                    || (target.access & (ACC_ABSTRACT | ACC_NATIVE)) != 0
                    || ((target.access & ACC_STATIC) != 0) != "items".equals(hook)) continue;
            for (AbstractInsnNode op : target.instructions.toArray()) {
                if (op instanceof MethodInsnNode && SELF.equals(((MethodInsnNode) op).owner)) return null;
            }
            if ("items".equals(hook)) {
                for (AbstractInsnNode op : target.instructions.toArray()) {
                    if (op.getOpcode() == RETURN) target.instructions.insertBefore(op,
                            new MethodInsnNode(INVOKESTATIC, SELF, "items", "()V", false));
                }
            } else if ("chat".equals(hook)) {
                if (!injectChat(target.instructions)) return null;
            } else {
                for (AbstractInsnNode op : target.instructions.toArray()) {
                    if (op.getOpcode() == RETURN) target.instructions.insertBefore(op, tick(hook, true));
                }
                target.instructions.insert(tick(hook, false));
            }
            // Every inserted sequence is stack-neutral. Reusing the existing frames avoids
            // loading any other Minecraft classes while their class loader is transforming.
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }

    private static InsnList tick(String name, boolean end) {
        InsnList code = new InsnList();
        String desc = "(Z)V";
        code.add(new InsnNode(end ? ICONST_1 : ICONST_0));
        switch (name) {
            case "render":
                code.add(new VarInsnNode(FLOAD, 1));
                desc = "(ZF)V";
                break;
            case "player":
                code.add(new VarInsnNode(ALOAD, 0));
                code.add(new InsnNode(DUP));
                code.add(new FieldInsnNode(GETFIELD, "ahd", "o", "Laqu;"));
                code.add(new FieldInsnNode(GETFIELD, "aqu", "D", "Z"));
                desc = "(ZLjava/lang/Object;Z)V";
                break;
            case "serverLevel":
            case "clientLevel":
                code.add(new VarInsnNode(ALOAD, 0));
                desc = "(ZLjava/lang/Object;)V";
                break;
            default: break;
        }
        code.add(new MethodInsnNode(INVOKESTATIC, SELF, name, desc, false));
        return code;
    }

    // Intercept only normal chat, after vanilla validation. On cancellation jump to
    // the same continuation as commands, retaining vanilla spam accounting.
    private static boolean injectChat(InsnList body) {
        AbstractInsnNode store = null;
        for (AbstractInsnNode op : body.toArray()) {
            if (!(op instanceof MethodInsnNode)) continue;
            MethodInsnNode call = (MethodInsnNode) op;
            if ("hz".equals(call.owner) && "<init>".equals(call.name) && call.getNext() instanceof VarInsnNode
                    && call.getNext().getOpcode() == ASTORE && ((VarInsnNode) call.getNext()).var == 3) {
                store = call.getNext();
            }
            if (store == null || !"sn".equals(call.owner) || !"a".equals(call.name)
                    || !"(Lho;Z)V".equals(call.desc) || !(call.getNext() instanceof LabelNode)) continue;
            InsnList code = new InsnList();
            code.add(new VarInsnNode(ALOAD, 0));
            code.add(new FieldInsnNode(GETFIELD, "rj", "b", "Lqw;"));
            code.add(new InsnNode(DUP));
            code.add(new MethodInsnNode(INVOKEVIRTUAL, "qw", "d_", "()Ljava/lang/String;", false));
            code.add(new VarInsnNode(ALOAD, 2));
            code.add(new VarInsnNode(ALOAD, 3));
            code.add(new MethodInsnNode(INVOKESTATIC, SELF, "chat",
                    "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;", false));
            code.add(new TypeInsnNode(CHECKCAST, "ho"));
            code.add(new InsnNode(DUP));
            code.add(new VarInsnNode(ASTORE, 3));
            code.add(new JumpInsnNode(IFNULL, (LabelNode) call.getNext()));
            body.insert(store, code);
            return true;
        }
        return false;
    }

    public static void items() {
        net.neoforged.legacy.blocks.BlockHooks.items();
        net.neoforged.neoforge.registries.LegacyItemRegistrationEvent.dispatch();
    }

    private static Phase phase(boolean end) { return end ? Phase.END : Phase.START; }
    public static void server(boolean end) { EVENT_BUS.post(new ServerTickEvent(phase(end))); }
    public static void client(boolean end) { EVENT_BUS.post(new ClientTickEvent(phase(end))); }
    public static void render(boolean end, float time) { EVENT_BUS.post(new RenderTickEvent(phase(end), time)); }
    public static void serverLevel(boolean end, Object world) {
        EVENT_BUS.post(new LevelTickEvent(LogicalSide.SERVER, phase(end), world));
    }
    public static void clientLevel(boolean end, Object world) {
        EVENT_BUS.post(new LevelTickEvent(LogicalSide.CLIENT, phase(end), world));
    }
    public static void player(boolean end, Object player, boolean remote) {
        EVENT_BUS.post(new PlayerTickEvent(remote ? LogicalSide.CLIENT : LogicalSide.SERVER, phase(end), player));
    }
    public static Object chat(Object player, String username, String text, Object component) {
        ServerChatEvent event = EVENT_BUS.post(new ServerChatEvent(player, username, text, component));
        return event.isCanceled() ? null : event.getMessage();
    }
}
