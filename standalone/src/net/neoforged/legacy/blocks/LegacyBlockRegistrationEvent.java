// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.blocks;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import net.neoforged.bus.api.Event;

/** Register solid stone-material cubes with a placeable item and a building-block creative tab entry. */
public final class LegacyBlockRegistrationEvent extends Event {
    private final Thread owner = Thread.currentThread();
    private final List<Entry> pending;
    private boolean open = true;

    LegacyBlockRegistrationEvent(List<Entry> pending) { this.pending = pending; }
    void close() { open = false; }

    /** Use the same numeric ID on every peer and for every load of a world. */
    public Object register(String name, int id, float hardness) {
        if (Thread.currentThread() != owner || !open) throw new IllegalStateException("Registration closed");
        if (name == null || !name.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || name.startsWith("minecraft:")
                || name.contains("..") || id < 2300 || id > 4095 || hardness < 0 || !Float.isFinite(hardness))
            throw new IllegalArgumentException("Invalid block definition: " + name);
        try {
            Class<?> type = Class.forName("atr");
            Method byId = type.getMethod("c", int.class);
            Method byName = type.getMethod("b", String.class);
            // The vanilla block registry returns air for unoccupied numeric IDs.
            if (byId.invoke(null, id) != byId.invoke(null, 0) || byName.invoke(null, name) != null)
                throw new IllegalStateException("Duplicate block " + name + " or numeric ID " + id);
            Class<?> material = Class.forName("bof");
            Constructor<?> constructor = type.getDeclaredConstructor(material);
            constructor.setAccessible(true);
            Object block = constructor.newInstance(material.getField("e").get(null));
            Method strength = type.getDeclaredMethod("c", float.class);
            strength.setAccessible(true);
            strength.invoke(block, hardness);
            type.getMethod("c", String.class).invoke(block, name.replace(':', '.'));
            Class<?> tab = Class.forName("akf");
            type.getMethod("a", tab).invoke(block, tab.getField("b").get(null));
            Method add = type.getDeclaredMethod("a", int.class, String.class, type);
            add.setAccessible(true);
            add.invoke(null, id, name, block);
            if (byId.invoke(null, id) != block || byName.invoke(null, name) != block)
                throw new IllegalStateException("Block lookup failed: " + name);
            pending.add(new Entry(name, id, block));
            return block;
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unable to register " + name, failure);
        }
    }

    static final class Entry {
        private final String name;
        private final int id;
        private final Object block;

        Entry(String name, int id, Object block) {
            this.name = name;
            this.id = id;
            this.block = block;
        }

        void attachItem() {
            try {
                Class<?> type = block.getClass();
                Object states = type.getField("d").get(null);
                Object state = type.getMethod("P").invoke(block);
                if (states.getClass().getMethod("a", int.class).invoke(states, id << 4) != state)
                    throw new IllegalStateException("Missing default block state: " + name);
                Class<?> item = Class.forName("alq");
                Method byId = item.getMethod("b", int.class);
                Method byName = item.getMethod("d", String.class);
                if (byId.invoke(null, id) != null || byName.invoke(null, name) != null)
                    throw new IllegalStateException("Duplicate item " + name + " or numeric ID " + id);
                // Use vanilla's ItemBlock factory so the reverse block -> item map is populated too.
                Method register = item.getDeclaredMethod("c", type);
                register.setAccessible(true);
                register.invoke(null, block);
                Object result = byId.invoke(null, id);
                if (result == null || result != byName.invoke(null, name)
                        || result != item.getMethod("a", type).invoke(null, block)
                        || block != type.getMethod("a", item).invoke(null, result))
                    throw new IllegalStateException("Block item lookup failed: " + name);
                System.out.println("[NeoForge18] Verified block and item " + name + " at ID " + id);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Unable to bind block item " + name, failure);
            }
        }
    }
}
