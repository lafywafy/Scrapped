// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy;

import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.ProtectionDomain;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.jar.JarFile;
import net.neoforged.fml.ModLoader;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.legacy.hooks.TickHooks;

public final class Bootstrap {
    private static final String SERVER = "40e23f3823d6f0e3cbadc491cedb55b8ba53f8ab516b68182ddd1536babeb291";
    private static final String CLIENT = "ccccd0a92f76fbb24279691daad9b67f85d80471a37e59e0da76d7754982dfe8";
    private static final String MAIN = "net/minecraft/server/MinecraftServer";
    private static final Set<String> TARGETS = new HashSet<>(Arrays.asList(
            MAIN, "bsu", "cji", "qt", "cen", "ahd", "rj", "alq", "atr", "cee", "cqh"));

    private static byte[] patch(String name, byte[] input) {
        if ("cqh".equals(name)) return net.neoforged.legacy.render.ResourceHooks.transform(name, input);
        if ("atr".equals(name)) return net.neoforged.legacy.blocks.BlockHooks.transform(name, input);
        if ("cee".equals(name)) return net.neoforged.legacy.sync.RegistrySync.transform(name,
                net.neoforged.legacy.network.NetworkHooks.transform(name, input));
        byte[] base = TickHooks.transform(name, input);
        if (base == null) return null;
        if ("qt".equals(name)) return net.neoforged.legacy.persistence.PersistenceHooks.transform(name, base);
        if ("bsu".equals(name)) return net.neoforged.legacy.render.ResourceHooks.transform(name, base);
        if ("rj".equals(name)) return net.neoforged.legacy.network.NetworkHooks.transform(name, base);
        if ("cji".equals(name)) return net.neoforged.legacy.render.RenderHooks.transform(name, base);
        return base;
    }

    public static void premain(String args, Instrumentation instrumentation) throws Exception {
        ClassLoader loader = ClassLoader.getSystemClassLoader();
        URL resource = loader.getResource(MAIN + ".class");
        if (resource == null || !"jar".equals(resource.getProtocol()))
            throw new IllegalStateException("Start with the vanilla Minecraft 1.8 client or server");
        URL source = ((java.net.JarURLConnection) resource.openConnection()).getJarFileURL();
        Path game = Paths.get(source.toURI());
        String hash = digest(game);
        if (!CLIENT.equals(hash) && !SERVER.equals(hash))
            throw new IllegalArgumentException("Expected unmodified Minecraft 1.8, found " + game);
        System.out.println("[NeoForge18] Vanilla 1.8 " + (CLIENT.equals(hash) ? "client" : "server"));
        // Instrumentation normally ignores transformer exceptions. Validate before starting.
        try (JarFile jar = new JarFile(game.toFile())) {
            for (String name : TARGETS) {
                java.util.jar.JarEntry entry = jar.getJarEntry(name + ".class");
                if (entry == null) continue;
                try (java.io.DataInputStream in = new java.io.DataInputStream(jar.getInputStream(entry))) {
                    byte[] data = new byte[(int) entry.getSize()];
                    in.readFully(data);
                    if (patch(name, data) == null)
                        throw new IllegalStateException("Missing hook for " + name);
                }
            }
        }
        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader cl, String name, Class<?> old, ProtectionDomain domain, byte[] data) {
                if (cl != loader || name == null || !TARGETS.contains(name)) return null;
                if (domain == null || domain.getCodeSource() == null ||
                        !source.equals(domain.getCodeSource().getLocation())) return null;
                try {
                    byte[] result = patch(name, data);
                    if (result == null) throw new IllegalStateException(name);
                    System.out.println("[NeoForge18] Hooked " + name);
                    return result;
                } catch (Throwable failure) {
                    failure.printStackTrace();
                    return new byte[0]; // fail class definition instead of silently running unpatched
                }
            }
        });
        Path mods = Paths.get(System.getProperty("neoforge.mods", "mods")).toAbsolutePath();
        Files.createDirectories(mods);
        Dist dist = CLIENT.equals(hash) ? Dist.CLIENT : Dist.DEDICATED_SERVER;
        net.neoforged.legacy.sync.RegistrySync.install();
        net.neoforged.fml.ListenerInference.install(instrumentation);
        LegacyCommands.install();
        System.out.println("[NeoForge18] Loaded " + ModLoader.load(mods, loader, dist).size() + " mod(s) from " + mods);
    }

    private static String digest(Path path) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(path)) {
            byte[] buf = new byte[65536];
            int count;
            while ((count = input.read(buf)) != -1) sha.update(buf, 0, count);
        }
        StringBuilder result = new StringBuilder();
        for (byte b : sha.digest()) result.append(String.format("%02x", b & 255));
        return result.toString();
    }
}
