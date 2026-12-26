// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.registries;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** A custom registry, separate from the vanilla item and block tables. */
public final class Registry<T> {
    private final String name;
    private final Map<String, DeferredHolder<T, ? extends T>> entries = new LinkedHashMap<>();

    Registry(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    <I extends T> DeferredHolder<T, I> defer(String id, Supplier<? extends I> factory) {
        Registries.requireOpen();
        DeferredHolder<T, I> holder = new DeferredHolder<>(name, Registries.id(id), factory);
        if (entries.putIfAbsent(id, holder) != null)
            throw new IllegalArgumentException("Duplicate entry " + id + " in " + name);
        return holder;
    }

    void bind() {
        for (DeferredHolder<T, ?> holder : entries.values()) holder.get();
    }

    private void requireReadable() {
        if (!Registries.isFrozen() && !Registries.resolving())
            throw new IllegalStateException("Registry is unavailable: " + name);
    }

    public Set<String> keySet() {
        requireReadable();
        return Collections.unmodifiableSet(entries.keySet());
    }

    public Optional<T> getOptional(String id) {
        requireReadable();
        DeferredHolder<T, ?> holder = entries.get(Registries.id(id));
        return holder == null ? Optional.empty() : Optional.of(holder.get());
    }

    public T get(String id) {
        return getOptional(id).orElse(null);
    }
}
