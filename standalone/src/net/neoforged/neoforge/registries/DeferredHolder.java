/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 * Adapted 2026-12-25 for the standalone 1.8 custom registry API using string identifiers.
 */
package net.neoforged.neoforge.registries;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public final class DeferredHolder<R, T extends R> implements Supplier<T> {
    private final String registry;
    private final String id;
    private Supplier<? extends T> factory;
    private T value;
    private boolean computing;
    private RuntimeException failure;

    DeferredHolder(String registry, String id, Supplier<? extends T> factory) {
        this.registry = registry;
        this.id = id;
        this.factory = Objects.requireNonNull(factory, "factory");
    }

    public String getId() { return id; }
    public boolean is(String key) { return id.equals(key); }

    public boolean isBound() {
        return Registries.isFrozen() || (Registries.resolving() && value != null);
    }

    public Optional<T> asOptional() {
        return isBound() ? Optional.of(value) : Optional.empty();
    }

    public T value() { return get(); }

    @Override
    public T get() {
        if (isBound()) return value;
        if (!Registries.resolving()) throw new IllegalStateException("Unbound entry " + this);
        if (computing) throw new IllegalStateException("Circular registry dependency at " + this);
        if (failure != null) throw failure;
        computing = true;
        try {
            value = Objects.requireNonNull(factory.get(), "Null registry value");
            factory = null;
            return value;
        } catch (RuntimeException cause) {
            failure = new IllegalStateException("Failed to register " + this, cause);
            throw failure;
        } finally {
            computing = false;
        }
    }

    @Override
    public String toString() { return registry + " / " + id; }
}
