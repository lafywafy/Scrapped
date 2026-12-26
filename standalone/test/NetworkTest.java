// SPDX-License-Identifier: LGPL-2.1-only
import java.io.DataInputStream;
import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import net.neoforged.legacy.network.Network;
import net.neoforged.legacy.network.NetworkHooks;
import net.neoforged.legacy.hooks.TickHooks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

public final class NetworkTest {
    public static final class Buffer {
        public boolean released;
        public int readableBytes() { return 3; }
        public void readBytes(byte[] bytes) { bytes[0] = 9; }
        public void release() { released = true; }
    }

    private static void reject(Runnable op) {
        try { op.run(); throw new AssertionError("Invalid input accepted"); }
        catch (IllegalArgumentException | IllegalStateException expected) {}
    }

    public static void main(String[] args) throws Exception {
        reject(() -> Network.registerServerbound("MC|Brand", 8, (p,b) -> {}));
        reject(() -> Network.registerClientbound("test:channeltoolong1234", 8, b -> {}));
        reject(() -> Network.registerServerbound("test:x", -1, (p,b) -> {}));
        reject(() -> Network.sendToServer("test:x", new byte[32768]));
        reject(() -> Network.sendToPlayer(null, "test:x", new byte[1048577]));
        int[] counts = new int[2];
        Network.registerServerbound("test:x", 3, (player, data) -> {
            assert "sender".equals(player) && data[0] == 9;
            counts[0]++;
        });
        Network.registerClientbound("test:x", 2, data -> counts[1]++);
        reject(() -> Network.registerClientbound("test:x", 2, data -> {}));
        Buffer buf = new Buffer();
        Network.receive(true, "sender", "MC|Brand", buf);
        assert !buf.released;
        Network.receive(true, "sender", "test:x", buf);
        assert buf.released && counts[0] == 1;
        buf = new Buffer();
        Network.receive(false, null, "test:x", buf);
        assert buf.released && counts[1] == 0;
        URL client = null, server = null;
        for (String game : args) {
            URL url = new File(game).toURI().toURL();
            if (verify(game)) client = url;
            else server = url;
        }
        if (server != null) roundTrip(client, server);
        System.out.println("NetworkTest passed");
    }

    private static boolean verify(String game) throws Exception {
        try (JarFile jar = new JarFile(game)) {
            boolean client = jar.getEntry("cee.class") != null;
            for (String name : client ? new String[]{"rj","cee"} : new String[]{"rj"}) {
                JarEntry entry = jar.getJarEntry(name + ".class");
                byte[] original = new byte[(int) entry.getSize()];
                try (DataInputStream in = new DataInputStream(jar.getInputStream(entry))) {
                    in.readFully(original);
                }
                if ("rj".equals(name)) original = TickHooks.transform(name, original);
                byte[] patched = NetworkHooks.transform(name, original);
                assert patched != null && NetworkHooks.transform(name, patched) == null;
                ClassNode cls = new ClassNode();
                new ClassReader(patched).accept(cls, 0);
                int hits = 0;
                for (Object m : cls.methods) {
                    MethodNode method = (MethodNode) m;
                    for (AbstractInsnNode n : method.instructions.toArray()) {
                        if (n instanceof MethodInsnNode && "net/neoforged/legacy/network/Network".equals(((MethodInsnNode)n).owner)) {
                            new Analyzer(new BasicVerifier()).analyze(name, method);
                            hits++;
                        }
                    }
                }
                assert hits == 1;
            }
            return client;
        }
    }

    // Exercise both vanilla packet codecs using the server's bundled Netty.
    private static void roundTrip(URL client, URL server) throws Exception {
        URL api = Network.class.getProtectionDomain().getCodeSource().getLocation();
        URL[] urls = client == null ? new URL[]{api, server} : new URL[]{api, client, server};
        try (URLClassLoader loader = new URLClassLoader(urls, null)) {
            Class<?> net = loader.loadClass(Network.class.getName());
            Method create = net.getDeclaredMethod("packet", String.class, String.class, byte[].class);
            create.setAccessible(true);
            Class<?> buffer = loader.loadClass("hd");
            // Dedicated server strips the client-only mc constructor and ji getters.
            // Both directions use the same channel + body encoding.
            for (String outgoing : client == null ? new String[]{"ji"} : new String[]{"ji","mc"}) {
                byte[] payload = {1, 2, 3};
                Object packet = create.invoke(null, outgoing, "test:codec", payload);
                payload[0] = 0;
                Object raw = loader.loadClass("io.netty.buffer.Unpooled").getMethod("buffer").invoke(null);
                Object wire = buffer.getConstructor(loader.loadClass("io.netty.buffer.ByteBuf")).newInstance(raw);
                Class<?> codec = loader.loadClass(client == null ? "mc" : outgoing);
                packet.getClass().getMethod("b", buffer).invoke(packet, wire);
                Object incoming = codec.newInstance();
                codec.getMethod("a", buffer).invoke(incoming, wire);
                assert "test:codec".equals(codec.getMethod("a").invoke(incoming));
                Object received = codec.getMethod("b").invoke(incoming);
                byte[] result = new byte[3];
                buffer.getMethod("readBytes", byte[].class).invoke(received, (Object) result);
                assert Arrays.equals(result, new byte[]{1, 2, 3});
                for (Object b : new Object[]{received, wire})
                    buffer.getMethod("release").invoke(b);
                if (client != null) buffer.getMethod("release").invoke(codec.getMethod("b").invoke(packet));
            }
            System.out.println("Vanilla 1.8 custom payload serialization and decode passed");
        }
    }
}
