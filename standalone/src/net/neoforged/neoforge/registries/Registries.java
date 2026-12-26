// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.registries;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Process-wide custom registries. Mod construction and registration run on one startup thread. */
public final class Registries {
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
    private static final Map<String, Registry<?>> ALL = new LinkedHashMap<>();
    private enum State { OPEN, RESOLVING, FROZEN, FAILED }
    private static volatile State state = State.OPEN;
    private static Thread owner;

    private Registries() {}

    static String namespace(String value) {
        if (!NAMESPACE.matcher(value).matches()) throw new IllegalArgumentException("Invalid namespace: " + value);
        return value;
    }

    static String id(String value) {
        int split = value.indexOf(':');
        if (split <= 0 || !PATH.matcher(value.substring(split + 1)).matches())
            throw new IllegalArgumentException("Expected namespace:path, got " + value);
        namespace(value.substring(0, split));
        return value;
    }

    static synchronized void requireOpen() {
        if (owner == null && state == State.OPEN) owner = Thread.currentThread();
        if (state != State.OPEN || owner != Thread.currentThread())
            throw new IllegalStateException("Registration requires the startup thread and open registries: " + state);
    }

    static boolean resolving() {
        return state == State.RESOLVING && owner == Thread.currentThread();
    }

    public static boolean isFrozen() {
        return state == State.FROZEN;
    }

    public static <T> Registry<T> create(String name) {
        requireOpen();
        Registry<T> registry = new Registry<>(id(name));
        if (ALL.putIfAbsent(name, registry) != null)
            throw new IllegalArgumentException("Duplicate registry: " + name);
        return registry;
    }

    public static Optional<Registry<?>> find(String name) {
        if (!isFrozen() && !resolving()) requireOpen();
        return Optional.ofNullable(ALL.get(id(name)));
    }

    /** Resolve once in insertion order, following factory dependencies on demand.
     * A failed factory terminates startup without publishing a partially populated registry. */
    public static void freeze() {
        requireOpen();
        state = State.RESOLVING;
        try {
            for (Registry<?> registry : ALL.values()) registry.bind();
            state = State.FROZEN;
        } finally {
            if (state != State.FROZEN) state = State.FAILED;
            owner = null;
        }
    }
}
