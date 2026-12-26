// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.render;

import java.util.Objects;
import net.neoforged.bus.api.Event;

/** Fired after the in-game HUD. Coordinates are scaled GUI pixels, colors are ARGB. */
public final class RenderGuiEvent extends Event {
    private final int width, height;
    private final float partialTick;
    private final Thread owner = Thread.currentThread();
    private RenderHooks.Canvas canvas;

    RenderGuiEvent(RenderHooks.Canvas canvas, int width, int height, float partialTick) {
        this.canvas = canvas;
        this.width = width;
        this.height = height;
        this.partialTick = partialTick;
    }

    void close() { canvas = null; }

    private RenderHooks.Canvas canvas() {
        if (Thread.currentThread() != owner || canvas == null)
            throw new IllegalStateException("Drawing is only available during the HUD callback");
        return canvas;
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public float getPartialTick() { return partialTick; }

    public int textWidth(String text) {
        return canvas().nf18$textWidth(Objects.requireNonNull(text));
    }

    /** Draw with the active game font, including vanilla formatting codes. */
    public int drawText(String text, int x, int y, int argb) {
        return canvas().nf18$drawText(Objects.requireNonNull(text), x, y, argb);
    }

    public void fill(int left, int top, int right, int bottom, int argb) {
        canvas().nf18$fill(left, top, right, bottom, argb);
    }

    /** Vertical alpha-blended gradient using scaled screen pixels. */
    public void fillGradient(int left, int top, int right, int bottom, int topArgb, int bottomArgb) {
        canvas();
        if (right <= left || bottom <= top) return;
        OverlayGL.gradient(left, top, right, bottom, topArgb, bottomArgb);
    }
}
