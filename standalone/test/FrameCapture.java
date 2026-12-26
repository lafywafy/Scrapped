// SPDX-License-Identifier: LGPL-2.1-only
package probe;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import javax.imageio.ImageIO;

/** Test-only snapshot of the active game framebuffer. Call on the render thread after HUD drawing. */
public final class FrameCapture {
    private FrameCapture() {}

    public static void capture() {
        try {
            Class<?> gl = Class.forName("org.lwjgl.opengl.GL11");
            IntBuffer viewport = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asIntBuffer();
            gl.getMethod("glGetInteger", int.class, IntBuffer.class).invoke(null, 0x0BA2, viewport);
            int width = viewport.get(2), height = viewport.get(3);
            if (width <= 0 || height <= 0) throw new IllegalStateException("Empty game viewport");
            ByteBuffer rgba = ByteBuffer.allocateDirect(Math.multiplyExact(Math.multiplyExact(width, height), 4));
            Method store = gl.getMethod("glPixelStorei", int.class, int.class);
            gl.getMethod("glPushClientAttrib", int.class).invoke(null, 1); // GL_CLIENT_PIXEL_STORE_BIT
            try {
                store.invoke(null, 0x0D02, 0); // GL_PACK_ROW_LENGTH
                store.invoke(null, 0x0D03, 0); // GL_PACK_SKIP_ROWS
                store.invoke(null, 0x0D04, 0); // GL_PACK_SKIP_PIXELS
                store.invoke(null, 0x0D05, 1); // GL_PACK_ALIGNMENT
                gl.getMethod("glReadPixels", int.class, int.class, int.class, int.class,
                        int.class, int.class, ByteBuffer.class).invoke(null, viewport.get(0), viewport.get(1),
                        width, height, 0x1908, 0x1401, rgba); // GL_RGBA, GL_UNSIGNED_BYTE
            } finally {
                gl.getMethod("glPopClientAttrib").invoke(null);
            }
            // The final framebuffer's alpha is not the opacity of the composited screen.
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            int[] row = new int[width];
            for (int y = height - 1; y >= 0; y--) {
                for (int x = 0; x < width; x++) row[x] = rgba.getInt() >>> 8;
                image.setRGB(0, y, width, 1, row, 0, width);
            }
            File output = new File("gameplay.png");
            if (!ImageIO.write(image, "png", output)) throw new IOException("PNG writer unavailable");
            System.out.println("[probe] Captured " + width + "x" + height + " to " + output.getAbsolutePath());
        } catch (ReflectiveOperationException | IOException error) {
            throw new IllegalStateException("Cannot capture the Minecraft framebuffer", error);
        }
    }
}
