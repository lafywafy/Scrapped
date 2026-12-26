/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 * Adapted 2026-12-25 for Java 8 using UTF-8 properties instead of NightConfig.
 */
package net.neoforged.neoforge.common;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.function.Supplier;

/** Explicit file loading. A malformed entry rejects the whole reload without changing existing values. */
public final class ModConfigSpec {
    private final Map<String, ConfigValue<?>> entries;
    private Properties original = new Properties();

    private ModConfigSpec(Builder builder) {
        entries = new LinkedHashMap<>(builder.entries);
    }

    public synchronized void load(Path path) throws IOException {
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (NoSuchFileException absent) {
            // A new configuration starts with declared defaults.
        }
        Map<String, Runnable> updates = new LinkedHashMap<>();
        for (Map.Entry<String, ConfigValue<?>> entry : entries.entrySet()) {
            String key = entry.getKey();
            try {
                updates.put(key, entry.getValue().prepare(props.getProperty(key)));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid value for " + key + " in " + path, ex);
            }
        }
        updates.values().forEach(Runnable::run);
        original = props;
    }

    public synchronized void save(Path path) throws IOException {
        Properties props = new Properties();
        props.putAll(original);
        entries.forEach((key, value) -> props.setProperty(key, value.get().toString()));
        Path target = path.toAbsolutePath();
        Path dir = Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(dir, ".config-", ".tmp");
        try {
            try (Writer out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                props.store(out, "NeoForge 1.8");
            }
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unavailable) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public static final class Builder {
        private final Deque<String> prefix = new ArrayDeque<>();
        private final Map<String, ConfigValue<?>> entries = new LinkedHashMap<>();
        private boolean built;

        private String check(String key) {
            if (built) throw new IllegalStateException("Builder already used");
            if (key == null || !key.matches("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*"))
                throw new IllegalArgumentException("Invalid path: " + key);
            return key;
        }

        public Builder push(String path) { prefix.addLast(check(path)); return this; }
        public Builder pop() {
            if (built || prefix.isEmpty()) throw new IllegalStateException("No open section");
            prefix.removeLast();
            return this;
        }

        private <V extends ConfigValue<?>> V add(String path, V value) {
            String key = (prefix.isEmpty() ? "" : String.join(".", prefix) + ".") + check(path);
            if (entries.putIfAbsent(key, value) != null)
                throw new IllegalArgumentException("Duplicate key: " + key);
            return value;
        }

        public BooleanValue define(String path, boolean value) { return add(path, new BooleanValue(value)); }
        public IntValue defineInRange(String path, int value, int min, int max) {
            return add(path, new IntValue(value, min, max));
        }
        public ConfigValue<String> define(String path, String value) {
            return add(path, new ConfigValue<String>(value) {
                @Override String parse(String raw) { return raw; }
            });
        }
        public ModConfigSpec build() {
            if (built) throw new IllegalStateException("Builder already used");
            built = true;
            return new ModConfigSpec(this);
        }
    }

    public abstract static class ConfigValue<T> implements Supplier<T> {
        private final T initial;
        private volatile T value;
        private ConfigValue(T initial) { this.initial = this.value = Objects.requireNonNull(initial); }
        abstract T parse(String raw);
        void validate(T next) { Objects.requireNonNull(next); }
        private Runnable prepare(String raw) {
            T next = raw == null ? initial : parse(raw);
            validate(next);
            return () -> value = next;
        }
        @Override public final T get() { return value; }
        public final T getDefault() { return initial; }
        public final void set(T next) { validate(next); value = next; }
    }

    public static final class BooleanValue extends ConfigValue<Boolean> {
        private BooleanValue(boolean value) { super(value); }
        @Override Boolean parse(String raw) {
            if ("true".equalsIgnoreCase(raw)) return true;
            if ("false".equalsIgnoreCase(raw)) return false;
            throw new IllegalArgumentException("Expected true or false");
        }
    }

    public static final class IntValue extends ConfigValue<Integer> {
        private final int min, max;
        private IntValue(int value, int min, int max) {
            super(value);
            this.min = min;
            this.max = max;
            validate(value);
        }
        @Override Integer parse(String raw) { return Integer.valueOf(raw); }
        @Override void validate(Integer next) {
            if (next < min || next > max)
                throw new IllegalArgumentException("Expected " + min + " through " + max);
        }
    }
}
