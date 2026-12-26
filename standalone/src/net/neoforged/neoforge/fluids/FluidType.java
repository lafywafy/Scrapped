// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.fluids;

/** Standalone fluid identity. No world block or texture is created implicitly. */
public final class FluidType {
    public static final int BUCKET_VOLUME = 1000;
    public static final FluidType WATER = new FluidType("minecraft:water");
    public static final FluidType LAVA = new FluidType("minecraft:lava");
    public static final FluidType EMPTY = new FluidType("minecraft:empty");
    private final String id;

    public FluidType(String id) {
        if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Expected namespace:path");
        this.id = id;
    }

    public String getId() { return id; }
    @Override public String toString() { return id; }
    @Override public int hashCode() { return id.hashCode(); }
    @Override public boolean equals(Object obj) {
        return obj instanceof FluidType && id.equals(((FluidType) obj).id);
    }
}
