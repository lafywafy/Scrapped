// SPDX-License-Identifier: LGPL-2.1-only
import java.io.IOException;
import java.io.InputStream;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.fml.javafmlmod.FMLJavaModLoadingContext;
import net.neoforged.neoforge.registries.Registries;

public final class LoaderTest {
    public static final List<String> CALLS = new ArrayList<>();

    @Mod(value = "zlib", version = "1.2")
    public static class Library {
        public Library() {
            assert ModList.get().isLoaded("app");
            assert !Registries.isFrozen();
            CALLS.add("lib");
            IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
            bus.addListener(FMLCommonSetupEvent.class, event -> {
                assert Registries.isFrozen();
                CALLS.add("setup-lib");
                event.enqueueWork(() -> "work-lib").thenAccept(CALLS::add);
            });
            bus.addListener(FMLLoadCompleteEvent.class, event -> CALLS.add("done-lib"));
        }
    }

    @Mod(value = "app", requires = "zlib")
    public static class App {
        public App(IEventBus bus) {
            assert bus == FMLJavaModLoadingContext.get().getModEventBus();
            CALLS.add("app");
            bus.addListener(FMLCommonSetupEvent.class, event -> {
                assert event.getContainer().getMod() == this;
                CALLS.add("setup-app");
                event.enqueueWork(() -> { CALLS.add("work-app"); });
            });
            bus.addListener(FMLLoadCompleteEvent.class, event -> CALLS.add("done-app"));
        }
    }

    @Mod("app") public static class Duplicate {}
    @Mod(value = "side", requires = "app", dist = Dist.CLIENT)
    public static class ClientOnly {
        public ClientOnly(IEventBus bus) {
            bus.addListener(FMLClientSetupEvent.class, event -> CALLS.add("client"));
        }
    }

    @Mod(value = "side", requires = "app", dist = Dist.DEDICATED_SERVER)
    public static class ServerOnly {
        public ServerOnly(IEventBus bus) {
            bus.addListener(FMLDedicatedServerSetupEvent.class, event -> CALLS.add("server"));
        }
    }
    @Mod(value = "left", requires = "right") public static class Left {}
    @Mod(value = "right", requires = "left") public static class Right {}
    public static class Unrelated {
        static { CALLS.add("must not initialize"); }
    }

    // Hide the compiled fixtures from the parent so they can be resolved only through mod JARs.
    private static final ClassLoader PARENT = new ClassLoader(LoaderTest.class.getClassLoader()) {
        @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("LoaderTest$")) throw new ClassNotFoundException(name);
            return super.loadClass(name, resolve);
        }
    };

    private static void writeJar(Path directory, String file, Class<?>... types) throws IOException {
        Files.createDirectories(directory);
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(directory.resolve(file)))) {
            for (Class<?> type : types) {
                String name = type.getName() + ".class";
                out.putNextEntry(new JarEntry(name));
                try (InputStream input = LoaderTest.class.getResourceAsStream("/" + name)) {
                    byte[] buffer = new byte[4096];
                    for (int n; (n = input.read(buffer)) != -1;) out.write(buffer, 0, n);
                }
                out.closeEntry();
            }
        }
    }

    private static void reject(Path dir, String message, Class<?>... types) throws IOException {
        writeJar(dir, "invalid.jar", types);
        try {
            ModLoader.load(dir, PARENT);
            throw new AssertionError("Expected loading failure");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains(message)) throw expected;
        }
        assert CALLS.isEmpty();
        assert !Registries.isFrozen();
    }

    public static void main(String[] args) throws Exception {
        if (!LoaderTest.class.desiredAssertionStatus()) throw new AssertionError("Run with -ea");
        Path root = Files.createTempDirectory("loader test ");
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        try {
            reject(root.resolve("missing"), "missing mod zlib", App.class);
            reject(root.resolve("duplicate"), "Duplicate mod ID app", App.class, Duplicate.class);
            reject(root.resolve("cycle"), "Dependency cycle", Left.class, Right.class);
            Path mods = root.resolve("mods");
            writeJar(mods, "app.jar", App.class, Unrelated.class, ClientOnly.class, ServerOnly.class);
            writeJar(mods, "zlib.JAR", Library.class);
            Dist side = args.length == 0 ? Dist.DEDICATED_SERVER : Dist.valueOf(args[0]);
            List<ModContainer> result = ModLoader.load(mods, PARENT, side);
            try (URLClassLoader loader = (URLClassLoader) result.get(0).getMod().getClass().getClassLoader()) {
                assert loader.getParent() == PARENT;
                assert result.size() == 3;
                assert result.get(0).getVersion().equals("1.2");
                assert CALLS.equals(Arrays.asList("lib", "app", "setup-lib", "setup-app",
                        "work-lib", "work-app", side.isClient() ? "client" : "server",
                        "done-lib", "done-app")) : CALLS;
                assert Thread.currentThread().getContextClassLoader() == original;
            }
        } finally {
            Path[] generated;
            try (Stream<Path> paths = Files.walk(root)) {
                generated = paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new);
            }
            for (Path path : generated) Files.delete(path);
        }
        System.out.println("LoaderTest passed (" + (args.length == 0 ? "DEDICATED_SERVER" : args[0]) + ")");
    }
}
