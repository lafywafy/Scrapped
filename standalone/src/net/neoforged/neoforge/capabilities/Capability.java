/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 * Modified 2026-12-25 for Java 8 standalone. Replaces the 1.20.2 common.capabilities
 * manager with typed keys and external providers for unmodified legacy objects.
 */
package net.neoforged.neoforge.capabilities;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;

/**
 * Canonical, namespaced capability key. Providers are tried in registration order.
 * A null result delegates to the next provider. Source objects are never retained
 * by the registry. Context may be null or a mod-defined side, position or query.
 * Providers run synchronously on the calling thread and own their state.
 */
public final class Capability<T> {
    private static final ConcurrentMap<String, Capability<?>> KEYS = new ConcurrentHashMap<>();
    private final String name;
    private final Class<T> type;
    private final Providers<T> entities = new Providers<>();
    private final Providers<T> items = new Providers<>();
    private final Providers<T> levels = new Providers<>();

    private Capability(String name, Class<T> type) {
        this.name = name;
        this.type = type;
    }

    @SuppressWarnings("unchecked")
    public static <T> Capability<T> create(String name, Class<T> type) {
        if (!name.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || type.isPrimitive())
            throw new IllegalArgumentException("Expected namespace:path and a reference type");
        Capability<?> key = KEYS.computeIfAbsent(name, n -> new Capability<>(n, type));
        if (key.type != type) throw new IllegalArgumentException("Capability type conflict: " + name);
        return (Capability<T>) key;
    }

    public String getName() { return name; }
    public Class<T> getType() { return type; }

    /** Closing removes only this registration. In-flight lookups continue on their original snapshot. */
    @FunctionalInterface
    public interface Registration extends AutoCloseable {
        @Override void close();
    }

    public <S> Registration registerEntity(Class<S> source, BiFunction<? super S,Object,? extends T> provider) {
        return entities.add(source, provider);
    }

    public <S> Registration registerItem(Class<S> source, BiFunction<? super S,Object,? extends T> provider) {
        return items.add(source, provider);
    }

    public <S> Registration registerLevel(Class<S> source, BiFunction<? super S,Object,? extends T> provider) {
        return levels.add(source, provider);
    }

    public Optional<T> getEntity(Object entity, Object context) {
        return entities.lookup(type, entity, context);
    }

    public Optional<T> getItem(Object stack, Object context) {
        return items.lookup(type, stack, context);
    }

    public Optional<T> getLevel(Object level, Object context) {
        return levels.lookup(type, level, context);
    }

    private static final class Providers<T> {
        private final CopyOnWriteArrayList<BiFunction<Object,Object,T>> entries = new CopyOnWriteArrayList<>();

        <S> Registration add(Class<S> source, BiFunction<? super S,Object,? extends T> provider) {
            Objects.requireNonNull(source);
            Objects.requireNonNull(provider);
            if (source.isPrimitive()) throw new IllegalArgumentException("Expected reference source type");
            BiFunction<Object,Object,T> entry = (target, context) ->
                    source.isInstance(target) ? provider.apply(source.cast(target), context) : null;
            entries.add(entry);
            return () -> entries.remove(entry);
        }

        Optional<T> lookup(Class<T> type, Object source, Object context) {
            Objects.requireNonNull(source);
            for (BiFunction<Object,Object,T> provider : entries) {
                T value = type.cast(provider.apply(source, context));
                if (value != null) return Optional.of(value);
            }
            return Optional.empty();
        }
    }
}
