// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.network;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Vanilla 1.8 custom payload transport. Register receivers during mod initialization.
 * Handlers run on the game thread. Treat all payload contents as untrusted and
 * check the sending player's permissions before changing the world. */
public final class Network {
    public static final int SERVERBOUND_LIMIT = 32767;
    public static final int CLIENTBOUND_LIMIT = 1048576;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final ConcurrentMap<String, Receiver> SERVER = new ConcurrentHashMap<>();
    private static final ConcurrentMap<String, Receiver> CLIENT = new ConcurrentHashMap<>();

    private Network() {}

    private static final class Receiver {
        final int max;
        final BiConsumer<Object, byte[]> handler;
        Receiver(int max, BiConsumer<Object, byte[]> handler) {
            this.max = max;
            this.handler = Objects.requireNonNull(handler);
        }
    }

    private static void validate(String channel, int size, int limit) {
        if (channel == null || channel.length() > 20 || !NAME.matcher(channel).matches()
                || channel.startsWith("minecraft:"))
            throw new IllegalArgumentException("Expected modid:path of at most 20 characters");
        if (size < 0 || size > limit) throw new IllegalArgumentException("Payload limit: " + limit);
    }

    public static void registerServerbound(String channel, int maxBytes, BiConsumer<Object, byte[]> handler) {
        validate(channel, maxBytes, SERVERBOUND_LIMIT);
        if (SERVER.putIfAbsent(channel, new Receiver(maxBytes, handler)) != null)
            throw new IllegalStateException("Duplicate serverbound channel " + channel);
    }

    public static void registerClientbound(String channel, int maxBytes, Consumer<byte[]> handler) {
        validate(channel, maxBytes, CLIENTBOUND_LIMIT);
        Objects.requireNonNull(handler);
        if (CLIENT.putIfAbsent(channel, new Receiver(maxBytes, (ignored, data) -> handler.accept(data))) != null)
            throw new IllegalStateException("Duplicate clientbound channel " + channel);
    }

    /** Called after vanilla has handed the packet to its game thread. Never consume vanilla channels. */
    public static void receive(boolean serverbound, Object sender, String channel, Object buffer) {
        Receiver receiver = (serverbound ? SERVER : CLIENT).get(channel);
        if (receiver == null) return;
        byte[] copy;
        try {
            Class<?> type = buffer.getClass();
            try {
                int size = (int) type.getMethod("readableBytes").invoke(buffer);
                if (size < 0 || size > receiver.max) return;
                copy = new byte[size];
                type.getMethod("readBytes", byte[].class).invoke(buffer, (Object) copy);
            } finally {
                type.getMethod("release").invoke(buffer);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read Minecraft packet", e);
        }
        try {
            receiver.handler.accept(sender, copy);
        } catch (RuntimeException problem) {
            // Reject malformed content without taking down the game thread or logging raw payloads.
            System.err.println("[NeoForge18] Rejected " + channel + " (" + problem.getClass().getName() + ")");
        }
    }

    public static void sendToPlayer(Object serverPlayer, String channel, byte[] payload) {
        validate(channel, payload.length, CLIENTBOUND_LIMIT);
        try {
            Object connection = Class.forName("qw").getField("a").get(serverPlayer);
            send(connection, "ji", channel, payload);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot send to Minecraft player", e);
        }
    }

    public static void sendToServer(String channel, byte[] payload) {
        validate(channel, payload.length, SERVERBOUND_LIMIT);
        try {
            Class<?> client = Class.forName("bsu");
            Object connection = client.getMethod("t").invoke(client.getMethod("z").invoke(null));
            send(connection, "mc", channel, payload);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot send to Minecraft server", e);
        }
    }

    private static void send(Object connection, String packetType, String channel, byte[] payload)
            throws ReflectiveOperationException {
        if (connection == null) throw new IllegalStateException("No active Minecraft connection");
        Object packet = packet(packetType, channel, payload);
        connection.getClass().getMethod("a", Class.forName("id")).invoke(connection, packet);
    }

    private static Object packet(String packetType, String channel, byte[] payload)
            throws ReflectiveOperationException {
        Class<?> buf = Class.forName("hd");
        Object bytes = Class.forName("io.netty.buffer.Unpooled").getMethod("copiedBuffer", byte[].class)
                .invoke(null, (Object) payload);
        Object data = buf.getConstructor(Class.forName("io.netty.buffer.ByteBuf")).newInstance(bytes);
        return Class.forName(packetType).getConstructor(String.class, buf).newInstance(channel, data);
    }
}
