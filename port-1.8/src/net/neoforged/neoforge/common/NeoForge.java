// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.common;

import java.util.Objects;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import java.lang.reflect.*;
import java.util.ArrayList;

public final class NeoForge {
    private NeoForge() {}
    public static IEventBus createEventBus() { return new Bus(); }
    public static final IEventBus EVENT_BUS = new Bus();

    private static final class Bus implements IEventBus {
        private final EnumMap<EventPriority, LinkedHashSet<Handler>> byPriority = new EnumMap<>(EventPriority.class);
        private final IdentityHashMap<Object, ArrayList<Handler>> byOwner = new IdentityHashMap<>();
        private volatile Handler[] snapshot;

        public <T extends Event> void addListener(Class<T> type, Consumer<? super T> listener) {
            addListener(EventPriority.NORMAL, false, type, listener);
        }

        public <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled,
                                                Class<T> type, Consumer<? super T> listener) {
            Objects.requireNonNull(type);
            Objects.requireNonNull(listener);
            insert(new Handler(listener, priority, receiveCanceled, e -> {
                if (type.isInstance(e)) listener.accept(type.cast(e));
            }));
        }

        private synchronized void insert(Handler handler) {
            byPriority.computeIfAbsent(handler.priority, key -> new LinkedHashSet<>()).add(handler);
            byOwner.computeIfAbsent(handler.owner, key -> new ArrayList<>()).add(handler);
            snapshot = null;
        }

        private synchronized Handler[] handlers() {
            if (snapshot == null) {
                ArrayList<Handler> ordered = new ArrayList<>();
                byPriority.values().forEach(ordered::addAll);
                snapshot = ordered.toArray(new Handler[0]);
            }
            return snapshot;
        }

        public synchronized void register(Object subscriber) {
            boolean statics = subscriber instanceof Class;
            Class<?> type = statics ? (Class<?>) subscriber : subscriber.getClass();
            ArrayList<Handler> additions = new ArrayList<>();
            for (Method method : type.getMethods()) {
                SubscribeEvent sub = method.getAnnotation(SubscribeEvent.class);
                if (sub == null || Modifier.isStatic(method.getModifiers()) != statics || method.isBridge()) continue;
                if (method.getParameterCount() != 1 || method.getReturnType() != void.class ||
                        !Event.class.isAssignableFrom(method.getParameterTypes()[0]))
                    throw new IllegalArgumentException("Expected public void subscriber(Event): " + method);
                Class<?> eventType = method.getParameterTypes()[0];
                method.setAccessible(true);
                additions.add(new Handler(subscriber, sub.priority(), sub.receiveCanceled(), event -> {
                    if (!eventType.isInstance(event)) return;
                    try {
                        method.invoke(statics ? null : subscriber, event);
                    } catch (InvocationTargetException err) {
                        Throwable cause = err.getCause();
                        if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                        if (cause instanceof Error) throw (Error) cause;
                        throw new IllegalStateException(method.toString(), cause);
                    } catch (IllegalAccessException err) { throw new IllegalStateException(err); }
                }));
            }
            if (additions.isEmpty()) throw new IllegalArgumentException("No public subscribers on " + type);
            additions.forEach(this::insert);
        }

        public synchronized void unregister(Object listener) {
            ArrayList<Handler> owned = byOwner.remove(listener);
            if (owned == null) return;
            for (Handler handler : owned) byPriority.get(handler.priority).remove(handler);
            snapshot = null;
        }

        public <T extends Event> T post(T event) {
            Objects.requireNonNull(event);
            Handler[] current = snapshot;
            if (current == null) current = handlers();
            for (Handler handler : current) {
                if (event.isCanceled() && !handler.receiveCanceled) continue;
                handler.invoke.accept(event);
            }
            return event;
        }
    }

    private static final class Handler {
        final Object owner;
        final Consumer<Event> invoke;
        final EventPriority priority;
        final boolean receiveCanceled;
        Handler(Object owner, EventPriority priority, boolean receiveCanceled, Consumer<Event> invoke) {
            this.priority = Objects.requireNonNull(priority);
            this.receiveCanceled = receiveCanceled;
            this.owner = owner;
            this.invoke = invoke;
        }
    }
}
