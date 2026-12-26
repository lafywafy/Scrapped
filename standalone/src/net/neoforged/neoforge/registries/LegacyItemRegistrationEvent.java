// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.registries;

import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

/** Dispatched once at the end of vanilla 1.8 item registration. */
public final class LegacyItemRegistrationEvent extends Event {
    private final Thread owner = Thread.currentThread();
    private boolean open = true;
    private LegacyItemRegistrationEvent() {}

    public static void dispatch() {
        LegacyItemRegistrationEvent event = new LegacyItemRegistrationEvent();
        try { NeoForge.EVENT_BUS.post(event); }
        finally { event.open = false; }
    }

    /** Explicit IDs must stay identical across peers and saves. */
    public Object register(String name, int id, int stackSize) {
        if (Thread.currentThread() != owner || !open) throw new IllegalStateException("Registration closed");
        Registries.id(name);
        if (name.startsWith("minecraft:") || id < 5000 || id >= 32000 || stackSize < 1 || stackSize > 64)
            throw new IllegalArgumentException("Invalid item definition: " + name);
        try {
            Class<?> type = Class.forName("alq");
            Class<?> key = Class.forName("oa");
            Object registry = type.getField("e").get(null);
            Object resource = key.getConstructor(String.class).newInstance(name);
            if (type.getMethod("b", int.class).invoke(null, id) != null ||
                    registry.getClass().getMethod("a", Object.class).invoke(registry, resource) != null)
                throw new IllegalStateException("Duplicate item " + name + " or numeric ID " + id);
            Object item = type.getConstructor().newInstance();
            type.getMethod("c", int.class).invoke(item, stackSize);
            type.getMethod("c", String.class).invoke(item, name.replace(':', '.'));
            registry.getClass().getMethod("a", int.class, Object.class, Object.class)
                    .invoke(registry, id, resource, item);
            if (type.getMethod("b", int.class).invoke(null, id) != item ||
                    type.getMethod("d", String.class).invoke(null, name) != item)
                throw new IllegalStateException("Item lookup failed: " + name);
            return item;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot register " + name, error);
        }
    }
}
