// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.worldfluid;

import java.lang.reflect.*;
import java.util.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.legacy.worldfluid.WorldFluidHandler.State;

/** Java 8 bindings resolved lazily from the running game. No game classes are bundled. */
final class VanillaCell implements WorldFluidHandler.Cell {
    private static final Class<?> SERVER, LEVEL, BLOCK, POSITION, STATE, PROVIDER;
    private static final Constructor<?> NEW_POSITION;
    private static final Method ON_THREAD, LOADED, GET, SET, BLOCK_OF, DEFAULT, META, VAPORIZES, SCHEDULE, RATE;
    private static final Field DIMENSION;
    private static final Method UPDATE;
    private static final Field RANDOM;
    private static final Map<Object,Map<Object,Pending>> pending = new WeakHashMap<>();
    private static final class Pending {
        final Object block;
        int ticks;
        Pending(Object block, int ticks) { this.block = block; this.ticks = ticks; }
    }
    private static final Object AIR, WATER, FLOWING_WATER, LAVA, FLOWING_LAVA;
    static {
        try {
            SERVER = Class.forName("qt");
            LEVEL = Class.forName("aqu");
            BLOCK = Class.forName("atr");
            POSITION = Class.forName("dt");
            STATE = Class.forName("bec");
            PROVIDER = Class.forName("bgd");
            NEW_POSITION = POSITION.getConstructor(int.class, int.class, int.class);
            ON_THREAD = SERVER.getMethod("aH");
            LOADED = LEVEL.getMethod("e", POSITION);
            GET = LEVEL.getMethod("p", POSITION);
            SET = LEVEL.getMethod("a", POSITION, STATE, int.class);
            SCHEDULE = LEVEL.getMethod("a", POSITION, BLOCK, int.class);
            RATE = BLOCK.getMethod("a", LEVEL);
            UPDATE = BLOCK.getMethod("b", LEVEL, POSITION, STATE, Random.class);
            RANDOM = LEVEL.getField("s");
            BLOCK_OF = STATE.getMethod("c");
            DEFAULT = BLOCK.getMethod("P");
            META = BLOCK.getMethod("c", STATE);
            DIMENSION = LEVEL.getField("t");
            VAPORIZES = PROVIDER.getMethod("n");
            Method lookup = BLOCK.getMethod("b", String.class);
            AIR = lookup.invoke(null, "minecraft:air");
            WATER = lookup.invoke(null, "minecraft:water");
            FLOWING_WATER = lookup.invoke(null, "minecraft:flowing_water");
            LAVA = lookup.invoke(null, "minecraft:lava");
            FLOWING_LAVA = lookup.invoke(null, "minecraft:flowing_lava");
            if (AIR == null || WATER == null || FLOWING_WATER == null || LAVA == null || FLOWING_LAVA == null)
                throw new IllegalStateException("World fluid access requires initialized vanilla block registries");
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
        NeoForge.EVENT_BUS.addListener(TickEvent.LevelTickEvent.class, event -> {
            if (event.side.isServer() && event.phase == TickEvent.Phase.END) advance(event.level);
        });
    }

    // At startup a vanilla scheduled update can be delayed. Give only newly
    // placed, still unsettled sources their first native fluid tick at the normal rate.
    private static void advance(Object level) {
        Map<Object,Pending> placements = pending.get(level);
        if (placements == null) return;
        List<Object> due = new ArrayList<>();
        placements.forEach((point, task) -> { if (--task.ticks <= 0) due.add(point); });
        for (Object point : due) {
            Pending task = placements.remove(point);
            if (task == null || !(Boolean) invoke(LOADED, level, point)) continue;
            Object state = invoke(GET, level, point);
            if (invoke(BLOCK_OF, state) != task.block || (Integer) invoke(META, task.block, state) != 0) continue;
            try { invoke(UPDATE, task.block, level, point, state, RANDOM.get(level)); }
            catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
        }
        if (placements.isEmpty()) pending.remove(level);
    }

    private final Object level, pos, provider;
    VanillaCell(Object level, int x, int y, int z) {
        if (!SERVER.isInstance(level)) throw new IllegalArgumentException("Expected a 1.8 server level");
        this.level = level;
        try {
            pos = NEW_POSITION.newInstance(x, y, z);
            provider = DIMENSION.get(level);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static Object invoke(Method method, Object target, Object... args) {
        try { return method.invoke(target, args); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("World fluid access failed", e); }
    }

    private void checkThread() {
        if (!(Boolean) invoke(ON_THREAD, level))
            throw new IllegalStateException("World fluid operations require the server thread");
    }

    public State read() {
        checkThread();
        if (!(Boolean) invoke(LOADED, level, pos)) return State.UNAVAILABLE;
        Object state = invoke(GET, level, pos);
        Object block = invoke(BLOCK_OF, state);
        if (block == AIR) return State.AIR;
        if (block == WATER || block == FLOWING_WATER)
            return (Integer) invoke(META, block, state) == 0 ? State.WATER_SOURCE : State.WATER_FLOW;
        if (block == LAVA || block == FLOWING_LAVA)
            return (Integer) invoke(META, block, state) == 0 ? State.LAVA_SOURCE : State.LAVA_FLOW;
        return State.SOLID;
    }

    public boolean vaporizesWater() {
        checkThread();
        return (Boolean) invoke(VAPORIZES, provider);
    }

    public boolean setSource(FluidType type) {
        Object fluid = type.equals(FluidType.WATER) ? FLOWING_WATER : FLOWING_LAVA;
        if (!set(fluid)) return false;
        // The scheduler deduplicates entries for the same position and block.
        int rate = (Integer) invoke(RATE, fluid, level);
        invoke(SCHEDULE, level, pos, fluid, rate);
        pending.computeIfAbsent(level, key -> new HashMap<>()).put(pos, new Pending(fluid, rate));
        return true;
    }
    public boolean removeSource() {
        if (!set(AIR)) return false;
        Map<Object,Pending> tasks = pending.get(level);
        if (tasks != null) tasks.remove(pos);
        return true;
    }
    private boolean set(Object block) {
        checkThread();
        return (Boolean) invoke(SET, level, pos, invoke(DEFAULT, block), 3);
    }
}
