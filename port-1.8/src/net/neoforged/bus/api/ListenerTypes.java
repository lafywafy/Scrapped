// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.bus.api;

import java.lang.invoke.MethodType;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicReference;

/** Per-lambda-class metadata follows the lifetime of the defining class loader. */
public final class ListenerTypes {
    private ListenerTypes() {}

    private static final ClassValue<AtomicReference<Class<?>>> TYPES =
            new ClassValue<AtomicReference<Class<?>>>() {
                @Override protected AtomicReference<Class<?>> computeValue(Class<?> ignored) {
                    return new AtomicReference<>();
                }
            };

    /** Called at instrumented Consumer creation sites in mods, never during dispatch. */
    public static void remember(Object listener, Class<?> parameter) {
        if (Event.class.isAssignableFrom(parameter))
            TYPES.get(listener.getClass()).compareAndSet(null, parameter);
    }

    @SuppressWarnings("unchecked")
    static <T extends Event> Class<T> resolve(Consumer<T> listener) {
        Class<?> type = Objects.requireNonNull(listener).getClass();
        Class<?> event = TYPES.get(type).get();
        if (event == null && listener instanceof IEventBus.Listener && type.isSynthetic()) {
            try {
                // Serializable lambda classes expose the standard serialization replacement.
                // Inspect only the signature. Never serialize or deserialize captured objects.
                Method replacement = type.getDeclaredMethod("writeReplace");
                replacement.setAccessible(true);
                SerializedLambda lambda = (SerializedLambda) replacement.invoke(listener);
                event = MethodType.fromMethodDescriptorString(
                        lambda.getInstantiatedMethodType(), type.getClassLoader()).parameterType(0);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalArgumentException("Use addListener(EventClass.class, listener)", ex);
            }
        }
        if (event == null) {
            for (Method method : type.getMethods()) {
                if (!method.getName().equals("accept") || method.isBridge() || method.getParameterCount() != 1
                        || java.lang.reflect.Modifier.isStatic(method.getModifiers())) continue;
                Class<?> parameter = method.getParameterTypes()[0];
                if (!Event.class.isAssignableFrom(parameter)) continue;
                if (event != null && event != parameter)
                    throw new IllegalArgumentException("Ambiguous listener, specify the event class");
                event = parameter;
            }
        }
        if (event == null || !Event.class.isAssignableFrom(event))
            throw new IllegalArgumentException("Cannot infer event type for " + type + ", specify the event class");
        return (Class<T>) event;
    }
}
