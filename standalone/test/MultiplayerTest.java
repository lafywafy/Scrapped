// SPDX-License-Identifier: LGPL-2.1-only
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.*;

/** Protocol 47 loopback fixture. Requires a disposable server with compression disabled. */
public final class MultiplayerTest {
    private static final int PORT = 25748;
    private static final String REGISTRY = "neo18:registries";
    private static final byte[] PROBE = {1, 8, 0, 1};
    private final Socket socket = new Socket();
    private final String name;
    private DataInputStream input;
    private DataOutputStream output;
    private int remaining = 48 * 1024 * 1024;
    private int packets = 8192;

    private MultiplayerTest(String name) { this.name = name; }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected registry table file");
        Path path = Paths.get(args[0]);
        long length = Files.size(path);
        if (length < 4 || length > 1048576) throw new IOException("Invalid registry size");
        byte[] table = new byte[(int) length];
        try (DataInputStream file = new DataInputStream(Files.newInputStream(path))) {
            file.readFully(table);
            if (file.read() != -1) throw new IOException("Table changed during read");
        }
        MultiplayerTest a = new MultiplayerTest("NeoPeerA");
        MultiplayerTest b = new MultiplayerTest("NeoPeerB");
        MultiplayerTest mismatch = new MultiplayerTest("NeoMismatch");
        Runnable close = () -> {
            for (MultiplayerTest peer : new MultiplayerTest[]{a, b, mismatch}) {
                try { peer.socket.close(); } catch (IOException ignored) { }
            }
        };
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        timer.schedule(close, 30, TimeUnit.SECONDS);
        try {
            CyclicBarrier bothJoined = new CyclicBarrier(2);
            Future<?> first = pool.submit(() -> { a.verify(table, bothJoined); return null; });
            Future<?> second = pool.submit(() -> { b.verify(table, bothJoined); return null; });
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
            mismatch.verify(table, null);
            System.out.println("MultiplayerTest passed");
        } finally {
            close.run();
            timer.shutdownNow();
            pool.shutdownNow();
        }
    }

    private void verify(byte[] table, CyclicBarrier bothJoined) throws Exception {
        boolean invalid = bothJoined == null;
        InetAddress local = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
        socket.connect(new InetSocketAddress(local, PORT), 3000);
        socket.setSoTimeout(10000);
        input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        output = new DataOutputStream(socket.getOutputStream());
        send(0, out -> {
            writeInt(out, 47);
            writeText(out, "127.0.0.1");
            out.writeShort(PORT);
            writeInt(out, 2);
        });
        send(0, out -> writeText(out, name));
        DataInputStream login = readFrame();
        int status = readInt(login);
        if (status == 0) throw new IOException(name + " rejected: " + readText(login));
        if (status != 2) throw new IOException("Unexpected login packet " + status + "; check local test settings");
        readText(login); // UUID
        if (!name.equals(readText(login))) throw new IOException("Wrong login name");
        boolean joined = false, synced = false, pong = false;
        while (true) {
            DataInputStream packet = readFrame();
            int kind = readInt(packet);
            if (kind == 0x40) {
                String reason = readText(packet);
                if (!invalid || !joined || !reason.contains("registry mismatch"))
                    throw new IOException(name + " disconnected: " + reason);
                System.out.println(name + ": rejected for registry mismatch");
                return;
            }
            if (kind == 0) {
                int id = readInt(packet);
                send(0, out -> writeInt(out, id));
            } else if (kind == 1 && !joined) {
                joined = true;
                if (!invalid) bothJoined.await(10, TimeUnit.SECONDS);
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(table);
                if (invalid) digest[0] ^= 1;
                payload(REGISTRY, digest);
                if (!invalid) payload("example:ping", PROBE);
            } else if (kind == 0x3f) {
                String channel = readText(packet);
                if (!channel.equals(REGISTRY) && !channel.equals("example:pong")) continue;
                if (!joined || invalid) throw new IOException("Unexpected payload on " + name);
                byte[] data = new byte[packet.available()];
                packet.readFully(data);
                if (channel.equals(REGISTRY)) {
                    if (!Arrays.equals(table, data)) throw new IOException("Registry mismatch for " + name);
                    synced = true;
                } else {
                    if (!Arrays.equals(PROBE, data)) throw new IOException("Pong mismatch for " + name);
                    pong = true;
                }
                if (pong && synced) {
                    System.out.println(name + ": verified pong and " + table.length + " registry bytes");
                    return;
                }
            }
        }
    }

    private DataInputStream readFrame() throws IOException {
        int size = readInt(input);
        if (size < 1 || size >= (1 << 21) || size > remaining || --packets < 0)
            throw new IOException("Frame budget exceeded");
        remaining -= size;
        byte[] bytes = new byte[size];
        input.readFully(bytes);
        return new DataInputStream(new ByteArrayInputStream(bytes));
    }

    private void payload(String channel, byte[] bytes) throws IOException {
        send(0x17, out -> { writeText(out, channel); out.write(bytes); });
    }

    private interface Body { void write(DataOutputStream out) throws IOException; }

    private void send(int kind, Body body) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        writeInt(out, kind);
        body.write(out);
        writeInt(output, bytes.size());
        bytes.writeTo(output);
        output.flush();
    }

    private static int readInt(DataInputStream in) throws IOException {
        int result = 0;
        for (int shift = 0; shift <= 28; shift += 7) {
            int part = in.readUnsignedByte();
            if (shift == 28 && part > 15) throw new IOException("VarInt overflow");
            result |= (part & 127) << shift;
            if (part < 128) return result;
        }
        throw new IOException("Invalid VarInt");
    }

    private static void writeInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~127) != 0) {
            out.writeByte(128 | (value & 127));
            value >>>= 7;
        }
        out.writeByte(value);
    }

    private static String readText(DataInputStream in) throws IOException {
        int size = readInt(in);
        if (size < 0 || size > 32767 || size > in.available()) throw new IOException("Bad string length");
        byte[] bytes = new byte[size];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void writeText(DataOutputStream out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        writeInt(out, bytes.length);
        out.write(bytes);
    }
}
