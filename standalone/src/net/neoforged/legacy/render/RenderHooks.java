// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.render;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** The standalone runtime only instruments the verified vanilla 1.8 client. */
public final class RenderHooks {
    private static final String SELF = "net/neoforged/legacy/render/RenderHooks";
    private static final String CANVAS = SELF + "$Canvas";

    private RenderHooks() {}

    /** Implemented on the game renderer to keep client classes out of common signatures. */
    public interface Canvas {
        int nf18$drawText(String text, int x, int y, int argb);
        int nf18$textWidth(String text);
        void nf18$fill(int left, int top, int right, int bottom, int argb);
    }

    public static void hud(Canvas canvas, int width, int height, float partialTick) {
        RenderGuiEvent event = new RenderGuiEvent(canvas, width, height, partialTick);
        try { EVENT_BUS.post(event); }
        finally { event.close(); }
    }

    public static void level(int pass, float partialTick) {
        level(pass, partialTick, 0, 0, 0);
    }

    public static void level(int pass, float partialTick, double x, double y, double z) {
        RenderLevelEvent event = new RenderLevelEvent(pass, partialTick, x, y, z);
        try { EVENT_BUS.post(event); }
        finally { event.close(); }
    }

    public static byte[] transform(String internalName, byte[] bytes) {
        if (!"cji".equals(internalName) || bytes == null) return null;
        ClassReader reader = new ClassReader(bytes);
        if (!internalName.equals(reader.getClassName())) return null;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        if (node.interfaces.contains(CANVAS)) return null;
        boolean gui = false, world = false;
        for (Object member : node.methods) {
            MethodNode method = (MethodNode) member;
            if ("b".equals(method.name) && "(F)V".equals(method.desc)) {
                for (AbstractInsnNode op : method.instructions.toArray()) {
                    if (!(op instanceof MethodInsnNode)) continue;
                    MethodInsnNode call = (MethodInsnNode) op;
                    if (!"btz".equals(call.owner) || !"a".equals(call.name) || !"(F)V".equals(call.desc)) continue;
                    InsnList code = new InsnList();
                    code.add(new VarInsnNode(ALOAD, 0));
                    // Vanilla's scaled width and height at the in-game HUD call.
                    code.add(new VarInsnNode(ILOAD, 4));
                    code.add(new VarInsnNode(ILOAD, 5));
                    code.add(new VarInsnNode(FLOAD, 1));
                    code.add(new MethodInsnNode(INVOKESTATIC, SELF, "hud", "(L" + CANVAS + ";IIF)V", false));
                    // Return to the white tint left by the HUD before drawing any screens.
                    for (int i = 0; i < 4; i++) code.add(new InsnNode(FCONST_1));
                    code.add(new MethodInsnNode(INVOKESTATIC, "cjm", "c", "(FFFF)V", false));
                    method.instructions.insert(op, code);
                    gui = true;
                    break;
                }
            } else if ("a".equals(method.name) && "(IFJ)V".equals(method.desc)) {
                for (AbstractInsnNode op : method.instructions.toArray()) {
                    if (!(op instanceof LdcInsnNode) || !"hand".equals(((LdcInsnNode) op).cst)) continue;
                    if (!(op.getNext() instanceof MethodInsnNode)) continue;
                    MethodInsnNode section = (MethodInsnNode) op.getNext();
                    if (!"uw".equals(section.owner) || !"(Ljava/lang/String;)V".equals(section.desc)) continue;
                    InsnList code = new InsnList();
                    code.add(new VarInsnNode(ILOAD, 1));
                    code.add(new VarInsnNode(FLOAD, 2));
                    // Reuse the interpolated entity origin used by vanilla's frustum.
                    code.add(new VarInsnNode(DLOAD, 10));
                    code.add(new VarInsnNode(DLOAD, 12));
                    code.add(new VarInsnNode(DLOAD, 14));
                    code.add(new MethodInsnNode(INVOKESTATIC, SELF, "level", "(IFDDD)V", false));
                    method.instructions.insert(section, code);
                    world = true;
                    break;
                }
            }
        }
        if (!gui || !world) return null;
        installCanvas(node);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    @SuppressWarnings("unchecked")
    private static void installCanvas(ClassNode node) {
        node.interfaces.add(CANVAS);
        int flags = ACC_PUBLIC | ACC_SYNTHETIC | ACC_FINAL;
        for (boolean measure : new boolean[] {true, false}) {
            String descriptor = measure ? "(Ljava/lang/String;)I" : "(Ljava/lang/String;III)I";
            MethodNode font = new MethodNode(flags, measure ? "nf18$textWidth" : "nf18$drawText", descriptor, null, null);
            font.visitVarInsn(ALOAD, 0);
            font.visitFieldInsn(GETFIELD, "cji", "h", "Lbsu;");
            font.visitFieldInsn(GETFIELD, "bsu", "k", "Lbty;");
            font.visitVarInsn(ALOAD, 1);
            if (!measure) for (int i = 2; i <= 4; i++) font.visitVarInsn(ILOAD, i);
            font.visitMethodInsn(INVOKEVIRTUAL, "bty", "a", descriptor, false);
            font.visitInsn(IRETURN);
            node.methods.add(font);
        }
        MethodNode fill = new MethodNode(flags, "nf18$fill", "(IIIII)V", null, null);
        for (int i = 1; i <= 5; i++) fill.visitVarInsn(ILOAD, i);
        fill.visitMethodInsn(INVOKESTATIC, "bub", "a", "(IIIII)V", false);
        fill.visitInsn(RETURN);
        node.methods.add(fill);
    }
}
