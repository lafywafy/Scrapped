// SPDX-License-Identifier: LGPL-2.1-only
import java.util.jar.JarFile;
import java.io.InputStream;
import net.neoforged.legacy.hooks.TickHooks;
import net.neoforged.legacy.render.*;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class RenderTest {
    private static class Canvas implements RenderHooks.Canvas {
        int count;
        public int nf18$drawText(String text, int x, int y, int argb) {
            assert "Hello".equals(text) && x == 4 && y == 5 && argb == -1;
            count++;
            return x + nf18$textWidth(text);
        }
        public int nf18$textWidth(String text) { return text.length() * 6; }
        public void nf18$fill(int left, int top, int right, int bottom, int argb) {
            assert left == 2 && top == 3 && right == 36 && bottom == 15 && argb == 0x88000000;
            count++;
        }
    }

    public static void main(String[] args) throws Exception {
        Canvas canvas = new Canvas();
        RenderGuiEvent[] captured = new RenderGuiEvent[1];
        RenderLevelEvent[] level = new RenderLevelEvent[1];
        EVENT_BUS.addListener(RenderGuiEvent.class, e -> {
            captured[0] = e;
            assert e.getWidth() == 320 && e.getHeight() == 200 && e.getPartialTick() == 0.5f;
            e.fill(2, 3, 6 + e.textWidth("Hello"), 15, 0x88000000);
            int end = e.drawText("Hello", 4, 5, -1);
            assert end == 34;
        });
        EVENT_BUS.addListener(RenderLevelEvent.class, e -> level[0] = e);
        RenderHooks.hud(canvas, 320, 200, 0.5f);
        assert canvas.count == 2;
        try {
            captured[0].textWidth("stale");
            throw new AssertionError("Expired HUD access");
        } catch (IllegalStateException expected) {}
        RenderHooks.level(2, 0.75f);
        assert level[0].getPass() == 2 && level[0].getPartialTick() == 0.75f;
        for (String game : args) verify(game);
        System.out.println("RenderTest passed");
    }

    private static void verify(String game) throws Exception {
        try (JarFile jar = new JarFile(game)) {
            if (jar.getEntry("cji.class") == null) return;
            byte[] original;
            try (InputStream input = jar.getInputStream(jar.getEntry("cji.class"))) {
                original = new ClassReader(input).b;
            }
            byte[] chained = RenderHooks.transform("cji", TickHooks.transform("cji", original));
            assert chained != null && RenderHooks.transform("cji", chained) == null;
            ClassNode cls = new ClassNode();
            new ClassReader(chained).accept(cls, 0);
            int verified = 0;
            for (Object member : cls.methods) {
                MethodNode method = (MethodNode) member;
                boolean changed = method.name.startsWith("nf18$");
                for (AbstractInsnNode op : method.instructions.toArray()) {
                    if (op instanceof MethodInsnNode && ((MethodInsnNode) op).owner.equals(
                            "net/neoforged/legacy/render/RenderHooks")) changed = true;
                }
                if (!changed) continue;
                new Analyzer(new BasicVerifier()).analyze(cls.name, method);
                verified++;
            }
            assert verified == 5;
            System.out.println("Verified HUD, level, font and fill hooks in " + game);
        }
    }
}
