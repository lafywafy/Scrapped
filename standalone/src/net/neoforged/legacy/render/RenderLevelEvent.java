// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.render;

import net.neoforged.bus.api.Event;

/** End of a world render pass, before hand rendering. Restore any GL state you change. */
public final class RenderLevelEvent extends Event {
    private final int pass;
    private final float partialTick;

    private final double cameraX, cameraY, cameraZ;
    private final Thread owner = Thread.currentThread();
    private boolean open = true;

    RenderLevelEvent(int pass, float partialTick, double x, double y, double z) {
        this.pass = pass;
        this.partialTick = partialTick;
        cameraX = x;
        cameraY = y;
        cameraZ = z;
    }

    void close() { open = false; }

    public int getPass() { return pass; }
    public float getPartialTick() { return partialTick; }
    /** Interpolated world-space view entity origin. Eye offsets are in the active modelview. */
    public double getCameraX() { return cameraX; }
    public double getCameraY() { return cameraY; }
    public double getCameraZ() { return cameraZ; }

    /** Depth-tested wireframe in absolute world coordinates, line width in framebuffer pixels. */
    public void drawBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
                        int argb, float width) {
        if (Thread.currentThread() != owner || !open)
            throw new IllegalStateException("Drawing is only available during the world callback");
        if (!(width > 0) || !Float.isFinite(width) || minX > maxX || minY > maxY || minZ > maxZ
                || !Double.isFinite(minX) || !Double.isFinite(minY) || !Double.isFinite(minZ)
                || !Double.isFinite(maxX) || !Double.isFinite(maxY) || !Double.isFinite(maxZ))
            throw new IllegalArgumentException("Invalid bounding box or stroke width");
        OverlayGL.box(minX - cameraX, minY - cameraY, minZ - cameraZ,
                maxX - cameraX, maxY - cameraY, maxZ - cameraZ, argb, width);
    }
}
