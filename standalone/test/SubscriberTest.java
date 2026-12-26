// SPDX-License-Identifier: LGPL-2.1-only
import java.io.*;
import java.nio.file.*;
import java.net.URLClassLoader;
import java.util.function.Consumer;
import java.util.jar.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.*;
import net.neoforged.fml.common.*;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;

public final class SubscriberTest {
    public static final StringBuilder trace = new StringBuilder();

    @Mod("sample")
    public static final class Sample {
        public Sample(IEventBus bus) { bus.addListener(this::setup); }
        private void setup(FMLCommonSetupEvent event) { trace.append("1"); }
    }

    @EventBusSubscriber(modid="sample", bus=EventBusSubscriber.Bus.MOD)
    public static final class Lifecycle {
        @SubscribeEvent public static void setup(FMLCommonSetupEvent event) { trace.append("2"); }
    }

    @Mod.EventBusSubscriber(value=Dist.CLIENT, bus=Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Client {
        @SubscribeEvent public static void chat(ServerChatEvent event) { trace.append("C"); }
    }

    @EventBusSubscriber(value=Dist.DEDICATED_SERVER)
    public static final class Server {
        @SubscribeEvent public static void chat(ServerChatEvent event) { trace.append("S"); }
    }

    private static void reference(ServerChatEvent event) { trace.append("3"); }
    private static void erased(IEventBus bus) {
        Consumer<ServerChatEvent> consumer = SubscriberTest::reference;
        bus.addListener(consumer);
    }

    public static void main(String[] args) throws Exception {
        Dist dist = args.length == 0 ? Dist.DEDICATED_SERVER : Dist.valueOf(args[0]);
        Path root = Files.createTempDirectory("subscriber");
        Path jar = root.resolve("sample.jar");
        try {
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
                for (Class<?> type : new Class<?>[]{Lifecycle.class, Server.class, Client.class, Sample.class}) {
                    String file = type.getName() + ".class";
                    out.putNextEntry(new JarEntry(file));
                    try (InputStream input = type.getResourceAsStream("/" + file)) {
                        byte[] bytes = new byte[2048];
                        for (int n; (n = input.read(bytes)) != -1;) out.write(bytes, 0, n);
                    }
                    out.closeEntry();
                }
            }
            ClassLoader parent = new ClassLoader(SubscriberTest.class.getClassLoader()) {
                @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                    if (name.startsWith("SubscriberTest$")) throw new ClassNotFoundException(name);
                    return super.loadClass(name, resolve);
                }
            };
            ModContainer mod = ModLoader.load(root, parent, dist).get(0);
            try (URLClassLoader child = (URLClassLoader) mod.getMod().getClass().getClassLoader()) {
                IEventBus bus = NeoForge.EVENT_BUS;
                bus.addListener(EventPriority.HIGH, SubscriberTest::reference);
                bus.addListener(EventPriority.LOW, (ServerChatEvent e) -> e.setCanceled(true));
                bus.addListener(EventPriority.LOWEST, true, new Consumer<ServerChatEvent>() {
                    @Override public void accept(ServerChatEvent e) { trace.append("4"); }
                });
                bus.post(new ServerChatEvent(null, "", "", ""));
                assert trace.toString().equals(dist.isClient() ? "123C4" : "123S4") : trace;
                // Simulate the agent transformation of an already compiled Consumer variable.
                byte[] original;
                try (InputStream input = SubscriberTest.class.getResourceAsStream("/SubscriberTest.class")) {
                    original = new org.objectweb.asm.ClassReader(input).b;
                }
                byte[] transformed = new ListenerInference().transform(child, "SubscriberTest", null, null, original);
                class Definer extends ClassLoader {
                    Class<?> define() { return defineClass("SubscriberTest", transformed, 0, transformed.length); }
                }
                Class<?> copy = new Definer().define();
                java.lang.reflect.Method method = copy.getDeclaredMethod("erased", IEventBus.class);
                method.setAccessible(true);
                IEventBus second = NeoForge.createEventBus();
                method.invoke(null, second);
                second.post(new ServerChatEvent(null, "", "", ""));
                assert copy.getField("trace").get(null).toString().equals("3");
            }
        } finally {
            Files.deleteIfExists(jar);
            Files.delete(root);
        }
        System.out.println("SubscriberTest passed (" + dist + ")");
    }
}
