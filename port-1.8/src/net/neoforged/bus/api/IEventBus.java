// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.bus.api;

import java.util.function.Consumer;

public interface IEventBus {
    /** Preserve the instantiated event parameter when compiling direct method references. */
    @FunctionalInterface
    interface Listener<T extends Event> extends Consumer<T>, java.io.Serializable {}

    default <T extends Event> void addListener(Consumer<T> listener) {
        addListener(EventPriority.NORMAL, false, listener);
    }

    default <T extends Event> void addListener(EventPriority priority, Consumer<T> listener) {
        addListener(priority, false, listener);
    }

    default <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Consumer<T> listener) {
        addListener(priority, receiveCanceled, ListenerTypes.resolve(listener), listener);
    }

    default <T extends Event> void addListener(Listener<T> listener) {
        addListener((Consumer<T>) listener);
    }

    default <T extends Event> void addListener(EventPriority priority, Listener<T> listener) {
        addListener(priority, (Consumer<T>) listener);
    }

    default <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Listener<T> listener) {
        addListener(priority, receiveCanceled, (Consumer<T>) listener);
    }

    default <T extends Event> void addListener(EventPriority priority, Class<T> type, Consumer<? super T> listener) {
        addListener(priority, false, type, listener);
    }

    void register(Object subscriber);
    <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Class<T> type, Consumer<? super T> listener);
    <T extends Event> void addListener(Class<T> type, Consumer<? super T> listener);
    void unregister(Object listener);
    <T extends Event> T post(T event);
}
