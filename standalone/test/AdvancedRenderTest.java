// SPDX-License-Identifier: LGPL-2.1-only
import java.nio.ByteBuffer;
import net.neoforged.legacy.render.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class AdvancedRenderTest {
    private static final boolean OFFSCREEN = Boolean.getBoolean("neoforge.test.offscreen");

    public static void main(String[] args) throws Exception {
        Object buffer = null;
        if (OFFSCREEN) {
            Class<?> pbuffer = Class.forName("org.lwjgl.opengl.Pbuffer");
            Class<?> format = Class.forName("org.lwjgl.opengl.PixelFormat");
            buffer = pbuffer.getConstructor(int.class, int.class, format, Class.forName("org.lwjgl.opengl.Drawable"))
                    .newInstance(64, 64, format.getConstructor().newInstance(), null);
            pbuffer.getMethod("makeCurrent").invoke(buffer);
        }
        try { test(); }
        finally { if (buffer != null) buffer.getClass().getMethod("destroy").invoke(buffer); }
        System.out.println("AdvancedRenderTest passed, offscreen=" + OFFSCREEN);
    }

    private static void test() throws Exception {
        RenderLevelEvent[] captured = new RenderLevelEvent[1];
        EVENT_BUS.addListener(RenderLevelEvent.class, e -> {
            captured[0] = e;
            assert e.getCameraX() == 100 && e.getCameraY() == 64 && e.getCameraZ() == -202;
            try {
                e.drawBox(0, 0, 0, 1, 1, 1, -1, Float.NaN);
                throw new AssertionError("Invalid line width accepted");
            } catch (IllegalArgumentException expected) {}
            if (OFFSCREEN) e.drawBox(99.5, 63.5, -202.5, 100.5, 64.5, -201.5, 0xFF00FF00, 2f);
        });
        EVENT_BUS.addListener(RenderGuiEvent.class, e -> {
            if (OFFSCREEN) e.fillGradient(-1, -1, 1, 1, 0xFFFF0000, 0xFF0000FF);
        });
        RenderHooks.Canvas canvas = new RenderHooks.Canvas() {
            public int nf18$drawText(String s, int x, int y, int c) { return 0; }
            public int nf18$textWidth(String s) { return 0; }
            public void nf18$fill(int l, int t, int r, int b, int c) {}
        };
        if (OFFSCREEN) {
            Class<?> gl = Class.forName("org.lwjgl.opengl.GL11");
            gl.getMethod("glViewport", int.class, int.class, int.class, int.class).invoke(null, 0, 0, 64, 64);
            gl.getMethod("glEnable", int.class).invoke(null, 0x0DE1);
            gl.getMethod("glClear", int.class).invoke(null, 0x4100);
        }
        RenderHooks.hud(canvas, 64, 64, 0);
        RenderHooks.level(2, 0.25f, 100, 64, -202);
        try {
            captured[0].drawBox(0, 0, 0, 1, 1, 1, -1, 1f);
            throw new AssertionError("Drawing outside callback");
        } catch (IllegalStateException expected) {}
        if (OFFSCREEN) {
            Class<?> gl = Class.forName("org.lwjgl.opengl.GL11");
            ByteBuffer rgba = ByteBuffer.allocateDirect(64 * 64 * 4);
            gl.getMethod("glReadPixels", int.class, int.class, int.class, int.class, int.class, int.class,
                    ByteBuffer.class).invoke(null, 0, 0, 64, 64, 0x1908, 0x1401, rgba);
            assert (Integer) gl.getMethod("glGetError").invoke(null) == 0;
            assert (Boolean) gl.getMethod("glIsEnabled", int.class).invoke(null, 0x0DE1);
            assert !((Boolean) gl.getMethod("glIsEnabled", int.class).invoke(null, 0x0BE2));
            assert !((Boolean) gl.getMethod("glIsEnabled", int.class).invoke(null, 0x0B71));
            assert (rgba.get(0) & 255) > 220;
            assert (rgba.get(63 * 64 * 4 + 2) & 255) > 220;
            assert (rgba.get((16 * 64 + 32) * 4 + 1) & 255) > 220;
        }
    }
}
