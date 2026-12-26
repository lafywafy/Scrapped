// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy.sync;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.regex.Pattern;
import net.neoforged.legacy.network.Network;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/**
 * Opt-in play-phase compatibility check. Vanilla clients send no hello. No numeric
 * IDs are rewritten in either process. This checks compatibility, not identity.
 */
public final class RegistrySync {
    private static final String CHANNEL = "neo18:registries";
    private static final String OWNER = "net/neoforged/legacy/sync/RegistrySync";
    private static final String ERROR = "NeoForge 1.8: block/item registry mismatch. Check mods and numeric IDs.";
    private static final int MAGIC = 0x4e313801;
    private static final int MAX_BYTES = Network.CLIENTBOUND_LIMIT;
    private static final int MAX_ROWS = 4096 + 32768;
    private static final Pattern NAME = Pattern.compile("(block|item):[a-z0-9_.-]+:[a-zA-Z0-9_./-]+");
    private static final Set<Object> answered = Collections.newSetFromMap(new WeakHashMap<>());
    private static volatile Map<String,Integer> view = Collections.emptyMap();
    private static boolean waiting;

    private RegistrySync() {}

    public static void install() {
        Network.registerServerbound(CHANNEL, 32, RegistrySync::hello);
        Network.registerClientbound(CHANNEL, MAX_BYTES, RegistrySync::response);
    }

    /** Immutable last verified table, empty before verification and after disconnect. */
    public static Map<String,Integer> serverView() { return view; }

    public static void reset() {
        waiting = false;
        view = Collections.emptyMap();
    }

    public static void joined() {
        reset();
        byte[] digest = digest(encode());
        waiting = true;
        Network.sendToServer(CHANNEL, digest);
    }

    private static void hello(Object player, byte[] request) {
        // At most one response per player. Vanilla and non-participating clients are unaffected.
        synchronized (answered) {
            if (!answered.add(player)) return;
        }
        try {
            byte[] table = encode();
            if (MessageDigest.isEqual(request, digest(table))) {
                Network.sendToPlayer(player, CHANNEL, table);
                return;
            }
        } catch (RuntimeException failure) {
            System.err.println("[NeoForge18] Cannot synchronize registries: " + failure);
        }
        try {
            Object connection = Class.forName("qw").getField("a").get(player);
            connection.getClass().getMethod("c", String.class).invoke(connection, ERROR);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot reject mismatched registries", e);
        }
    }

    private static void response(byte[] bytes) {
        if (!waiting) return;
        waiting = false;
        if (verify(bytes)) {
            view = decode(bytes);
            System.out.println("[NeoForge18] Registry sync verified (" + view.size() + " entries)");
            return;
        }
        reset();
        try {
            Class<?> game = Class.forName("bsu");
            Object handler = game.getMethod("t").invoke(game.getMethod("z").invoke(null));
            Object connection = handler.getClass().getMethod("a").invoke(handler);
            Object reason = Class.forName("hy").getConstructor(String.class).newInstance(ERROR);
            connection.getClass().getMethod("a", Class.forName("ho")).invoke(connection, reason);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot close incompatible session", e);
        }
    }

    private static byte[] digest(byte[] table) {
        try { return MessageDigest.getInstance("SHA-256").digest(table); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private static Map<String,Integer> snapshot() {
        Map<String,Integer> result = new TreeMap<>();
        try {
            read(result, "block:", Class.forName("atr").getField("c").get(null));
            read(result, "item:", Class.forName("alq").getField("e").get(null));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot enumerate vanilla registries", error);
        }
        return result;
    }

    private static void read(Map<String,Integer> result, String prefix, Object registry)
            throws ReflectiveOperationException {
        Method name = registry.getClass().getMethod("c", Object.class);
        Method number = registry.getClass().getMethod("b", Object.class);
        for (Object value : (Iterable<?>) registry) {
            String key = prefix + Objects.requireNonNull(name.invoke(registry, value));
            if (result.put(key, (Integer) number.invoke(registry, value)) != null)
                throw new IllegalStateException("Duplicate registry name " + key);
        }
    }

    public static byte[] encode() { return encode(snapshot()); }
    public static boolean verify(byte[] bytes) { return verify(bytes, snapshot()); }

    public static boolean verify(byte[] bytes, Map<String,Integer> local) {
        return bytes != null && bytes.length <= MAX_BYTES && Arrays.equals(bytes, encode(local));
    }

    private static void validate(String key, int id, BitSet seen) {
        boolean block = key.startsWith("block:");
        if (key.length() > 255 || !NAME.matcher(key).matches() || id < 0 || id >= (block ? 4096 : 32768))
            throw new IllegalArgumentException("Invalid registry entry");
        int slot = id + (block ? 0 : 4096);
        if (seen.get(slot)) throw new IllegalArgumentException("Duplicate registry ID");
        seen.set(slot);
    }

    /** Versioned canonical format with count, 1-byte ASCII key length and unsigned short numeric ID. */
    public static byte[] encode(Map<String,Integer> entries) {
        if (entries.size() > MAX_ROWS) throw new IllegalArgumentException("Too many registry entries");
        BitSet seen = new BitSet(MAX_ROWS);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(data)) {
            out.writeInt(MAGIC);
            out.writeShort(entries.size());
            for (Map.Entry<String,Integer> row : new TreeMap<>(entries).entrySet()) {
                String key = row.getKey();
                int id = row.getValue();
                validate(key, id, seen);
                if (data.size() + 3 + key.length() > MAX_BYTES)
                    throw new IllegalArgumentException("Registry table exceeds one payload");
                out.writeByte(key.length());
                out.writeBytes(key);
                out.writeShort(id);
            }
            return data.toByteArray();
        } catch (IOException impossible) { throw new AssertionError(impossible); }
    }

    public static Map<String,Integer> decode(byte[] bytes) {
        if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("Oversized table");
        BitSet seen = new BitSet(MAX_ROWS);
        Map<String,Integer> values = new TreeMap<>();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC) throw new IllegalArgumentException("Unknown registry version");
            int count = in.readUnsignedShort();
            if (count > MAX_ROWS) throw new IllegalArgumentException("Invalid row count");
            String previous = "";
            for (int i = 0; i < count; i++) {
                byte[] keyBytes = new byte[in.readUnsignedByte()];
                in.readFully(keyBytes);
                String key = new String(keyBytes, StandardCharsets.US_ASCII);
                int id = in.readUnsignedShort();
                validate(key, id, seen);
                if (key.compareTo(previous) <= 0) throw new IllegalArgumentException("Noncanonical key");
                previous = key;
                values.put(key, id);
            }
            if (in.read() != -1) throw new IllegalArgumentException("Trailing registry bytes");
            return Collections.unmodifiableMap(values);
        } catch (IOException error) { throw new IllegalArgumentException("Truncated registry", error); }
    }

    public static byte[] transform(String name, byte[] bytes) {
        if (!"cee".equals(name) || bytes == null) return null;
        ClassReader reader = new ClassReader(bytes);
        if (!name.equals(reader.getClassName())) return null;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        int count = 0;
        for (Object member : node.methods) {
            MethodNode method = (MethodNode) member;
            boolean join = "a".equals(method.name) && "(Ljw;)V".equals(method.desc);
            boolean close = "a".equals(method.name) && "(Lho;)V".equals(method.desc);
            boolean clear = "b".equals(method.name) && "()V".equals(method.desc);
            if (!join && !close && !clear) continue;
            for (AbstractInsnNode op : method.instructions.toArray()) {
                if (op instanceof MethodInsnNode && OWNER.equals(((MethodInsnNode)op).owner)) return null;
                if (op.getOpcode() == RETURN) {
                    method.instructions.insertBefore(op, new MethodInsnNode(INVOKESTATIC, OWNER,
                            join ? "joined" : "reset", "()V", false));
                    if (join) count++;
                }
            }
        }
        if (count != 1) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
