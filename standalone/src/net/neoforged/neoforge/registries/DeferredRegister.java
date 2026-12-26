/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 * Adapted 2026-12-25 for the standalone 1.8 custom registry API using string identifiers.
 */
package net.neoforged.neoforge.registries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/** Entries are attached to the registry immediately. Factories run during Registries.freeze(). */
public final class DeferredRegister<T> {
    private final Registry<T> registry;
    private final String namespace;
    private final List<DeferredHolder<T, ? extends T>> entries = new ArrayList<>();

    private DeferredRegister(Registry<T> registry, String namespace) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.namespace = Registries.namespace(namespace);
    }

    public static <T> DeferredRegister<T> create(Registry<T> registry, String namespace) {
        Registries.requireOpen();
        return new DeferredRegister<>(registry, namespace);
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Supplier<? extends I> factory) {
        Objects.requireNonNull(name, "name");
        DeferredHolder<T, I> holder = registry.defer(namespace + ":" + name, factory);
        entries.add(holder);
        return holder;
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Function<String, ? extends I> factory) {
        Objects.requireNonNull(factory, "factory");
        return register(name, () -> factory.apply(namespace + ":" + name));
    }

    public Supplier<Registry<T>> getRegistry() { return () -> registry; }
    public String getRegistryName() { return registry.getName(); }
    public String getNamespace() { return namespace; }

    public Collection<DeferredHolder<T, ? extends T>> getEntries() {
        return Collections.unmodifiableList(entries);
    }
}
