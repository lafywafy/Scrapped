// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.render;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Lazy bindings to the client's LWJGL 2 compatibility context. No LWJGL linkage on servers. */
final class OverlayGL {
    private static MethodHandle bind(String name, Class<?>... args) {
        try {
            Class<?> type = Class.forName("org.lwjgl.opengl.GL11");
            return MethodHandles.publicLookup().findStatic(type, name, MethodType.methodType(void.class, args));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Missing LWJGL 2 function " + name, e);
        }
    }

    private static final MethodHandle PUSH = bind("glPushAttrib", int.class);
    private static final MethodHandle POP = bind("glPopAttrib");
    private static final MethodHandle ENABLE = bind("glEnable", int.class);
    private static final MethodHandle DISABLE = bind("glDisable", int.class);
    private static final MethodHandle DEPTH_MASK = bind("glDepthMask", boolean.class);
    private static final MethodHandle BLEND = bind("glBlendFunc", int.class, int.class);
    private static final MethodHandle SHADE = bind("glShadeModel", int.class);
    private static final MethodHandle LINE_WIDTH = bind("glLineWidth", float.class);
    private static final MethodHandle BEGIN = bind("glBegin", int.class);
    private static final MethodHandle END = bind("glEnd");
    private static final MethodHandle COLOR = bind("glColor4f", float.class, float.class, float.class, float.class);
    private static final MethodHandle VERTEX = bind("glVertex3d", double.class, double.class, double.class);

    private OverlayGL() {}

    private static void color(int argb) throws Throwable {
        COLOR.invokeExact(((argb >>> 16) & 255) / 255f, ((argb >>> 8) & 255) / 255f,
                (argb & 255) / 255f, (argb >>> 24) / 255f);
    }

    private interface Draw { void vertices() throws Throwable; }

    private static void draw(float width, Draw draw) {
        try {
            // Save current color, enables, depth and blend state, shading and line width.
            // No matrices or engine-side GL state caches are changed.
            // GL_ENABLE_BIT is 0x2000. Without it GL_TEXTURE_2D stays disabled
            // even though Minecraft's state cache still thinks it is enabled.
            PUSH.invokeExact(0x0001 | 0x0004 | 0x0040 | 0x0100 | 0x2000 | 0x4000 | 0x40000);
            try {
                DISABLE.invokeExact(0x0DE1); // GL_TEXTURE_2D
                DISABLE.invokeExact(0x0B50); // GL_LIGHTING
                DISABLE.invokeExact(0x0BC0); // GL_ALPHA_TEST
                DISABLE.invokeExact(0x0B44); // GL_CULL_FACE
                ENABLE.invokeExact(0x0BE2);  // GL_BLEND
                BLEND.invokeExact(0x0302, 0x0303);
                DEPTH_MASK.invokeExact(false);
                if (width > 0) {
                    ENABLE.invokeExact(0x0B71); // GL_DEPTH_TEST
                    LINE_WIDTH.invokeExact(width);
                } else {
                    DISABLE.invokeExact(0x0B71);
                    SHADE.invokeExact(0x1D01); // GL_SMOOTH
                }
                BEGIN.invokeExact(width > 0 ? 1 : 7); // GL_LINES / GL_QUADS
                try { draw.vertices(); }
                finally { END.invokeExact(); }
            } finally { POP.invokeExact(); }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Drawing failed", failure);
        }
    }

    static void gradient(int left, int top, int right, int bottom, int start, int end) {
        draw(0, () -> {
            color(start);
            VERTEX.invokeExact((double) left, (double) top, 0.0);
            VERTEX.invokeExact((double) right, (double) top, 0.0);
            color(end);
            VERTEX.invokeExact((double) right, (double) bottom, 0.0);
            VERTEX.invokeExact((double) left, (double) bottom, 0.0);
        });
    }

    static void box(double x, double y, double z, double x1, double y1, double z1, int argb, float width) {
        draw(width, () -> {
            color(argb);
            // Each bit chooses one endpoint on an axis. Emit each edge exactly once.
            for (int corner = 0; corner < 8; corner++) {
                for (int axis = 1; axis <= 4; axis <<= 1) {
                    if ((axis & corner) != 0) continue;
                    for (int endpoint = corner; endpoint <= corner + axis; endpoint += axis) {
                        VERTEX.invokeExact((endpoint & 1) == 0 ? x : x1, (endpoint & 2) == 0 ? y : y1,
                                (endpoint & 4) == 0 ? z : z1);
                    }
                }
            }
        });
    }
}
