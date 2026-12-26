// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.fml.event.lifecycle.SetupEvent;
import net.neoforged.neoforge.registries.Registries;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** Java 8 loader for trusted mod JARs. All mods share a child of the game loader. */
public final class ModLoader {
    private static final ThreadLocal<ModContainer> ACTIVE = new ThreadLocal<>();
    private static boolean started;

    private ModLoader() {}

    public static ModContainer activeMod() {
        ModContainer mod = ACTIVE.get();
        if (mod == null) throw new IllegalStateException("Outside mod construction or lifecycle");
        return mod;
    }

    /** Default to the dedicated server for headless use. */
    public static List<ModContainer> load(Path mods, ClassLoader parent) throws IOException {
        return load(mods, parent, Dist.DEDICATED_SERVER);
    }

    /** Validate all entry points and dependencies before invoking any constructors. */
    public static synchronized List<ModContainer> load(Path mods, ClassLoader parent, Dist dist) throws IOException {
        java.util.Objects.requireNonNull(dist, "dist");
        if (started) throw new IllegalStateException("Mod startup already attempted in this JVM");
        Files.createDirectories(mods);
        List<Path> jars;
        try (Stream<Path> paths = Files.list(mods)) {
            jars = paths.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted().collect(Collectors.toList());
        }
        URL[] urls = new URL[jars.size()];
        for (int i = 0; i < urls.length; i++) urls[i] = jars.get(i).toUri().toURL();
        URLClassLoader loader = new ListenerInference.ModClasses(urls, parent);
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(loader);
            Map<String, ModContainer> found = new TreeMap<>();
            for (Path jar : jars) discover(jar, loader, found, dist);
            List<ModContainer> order = order(found);
            // From here, constructors and registries can change process-wide state.
            started = true;
            ModList.publish(order);
            for (ModContainer mod : order) invoke(mod, "construction", () -> {
                mod.construct();
                for (String subscriber : mod.subscribers.keySet()) {
                    Class<?> type = Class.forName(subscriber, false, loader);
                    if (type.getClassLoader() != loader || !mod.getMod().getClass().getProtectionDomain()
                            .getCodeSource().getLocation().equals(type.getProtectionDomain().getCodeSource().getLocation()))
                        throw new IllegalStateException("Shadowed subscriber " + subscriber);
                    IEventBus bus = mod.subscribers.get(subscriber) ? mod.getEventBus()
                            : net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
                    bus.register(type);
                }
            });
            Registries.freeze();
            setup(order, "common setup", FMLCommonSetupEvent::new);
            if (dist.isClient()) setup(order, "client setup", FMLClientSetupEvent::new);
            else setup(order, "server setup", FMLDedicatedServerSetupEvent::new);
            for (ModContainer mod : order)
                invoke(mod, "load complete", () -> mod.getEventBus().post(new FMLLoadCompleteEvent(mod)));
            // Keep the loader alive for lazy class resolution and resource lookups.
            return ModList.get().getMods();
        } catch (IOException | RuntimeException | Error failure) {
            ModList.publish(Collections.emptyList());
            try { loader.close(); } catch (IOException close) { failure.addSuppressed(close); }
            throw failure;
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    private static void setup(List<ModContainer> order, String phase, Function<ModContainer, SetupEvent> factory) {
        List<SetupEvent> events = new ArrayList<>();
        for (ModContainer mod : order) {
            SetupEvent event = factory.apply(mod);
            events.add(event);
            invoke(mod, phase, () -> mod.getEventBus().post(event));
        }
        for (SetupEvent event : events)
            invoke(event.getContainer(), "deferred " + phase, event::runDeferredWork);
    }

    private interface Step { void run() throws ReflectiveOperationException; }

    private static void invoke(ModContainer mod, String phase, Step step) {
        ACTIVE.set(mod);
        try {
            step.run();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | AssertionError failure) {
            throw new IllegalStateException(mod.getModId() + " failed during " + phase + " in "
                    + mod.getSource(), failure);
        } finally {
            ACTIVE.remove();
        }
    }

    private static final class ModScan extends ClassVisitor {
        private boolean annotated;
        private boolean subscriber;
        private boolean modBus;
        private String owner = "";
        private final Set<Dist> subscriberSides = EnumSet.allOf(Dist.class);
        private final Set<Dist> sides = EnumSet.allOf(Dist.class);
        ModScan() { super(Opcodes.ASM9); }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            if (!visible) return null;
            boolean entry = Type.getDescriptor(Mod.class).equals(descriptor);
            if (entry) annotated = true;
            else if (Type.getDescriptor(Mod.EventBusSubscriber.class).equals(descriptor) ||
                    Type.getDescriptor(net.neoforged.fml.common.EventBusSubscriber.class).equals(descriptor))
                subscriber = true;
            else return null;
            // Read the distribution before linking a possibly client-only superclass.
            return new AnnotationVisitor(Opcodes.ASM9) {
                @Override public void visit(String name, Object value) {
                    if (!entry && "modid".equals(name)) owner = (String) value;
                }
                @Override public void visitEnum(String name, String descriptor, String value) {
                    if (!entry && "bus".equals(name)) modBus = "MOD".equals(value);
                }
                @Override public AnnotationVisitor visitArray(String name) {
                    if (!(entry ? "dist" : "value").equals(name)) return null;
                    Set<Dist> targets = entry ? sides : subscriberSides;
                    targets.clear();
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override public void visitEnum(String name, String descriptor, String value) {
                            targets.add(Dist.valueOf(value));
                        }
                    };
                }
            };
        }
    }

    private static void discover(Path path, ClassLoader loader, Map<String, ModContainer> found, Dist dist)
            throws IOException {
        boolean hasMod = false;
        List<ModContainer> owners = new ArrayList<>();
        Map<String,ModScan> subscribers = new TreeMap<>();
        try (JarFile jar = new JarFile(path.toFile())) {
            ModDescriptor descriptor = ModDescriptor.read(jar);
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/") || name.equals("module-info.class"))
                    continue;
                // Inspect bytecode without resolving unrelated classes or running static initializers.
                ModScan scan = new ModScan();
                String binaryName;
                try (InputStream input = jar.getInputStream(entry)) {
                    ClassReader reader = new ClassReader(input);
                    int major = reader.readUnsignedShort(6);
                    if (major > (int)Float.parseFloat(System.getProperty("java.class.version")))
                        throw new UnsupportedClassVersionError(path + "!/" + name + " requires Java " + (major - 44));
                    reader.accept(scan,
                            ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    binaryName = reader.getClassName().replace('/', '.');
                } catch (RuntimeException badClass) {
                    throw new IllegalStateException("Invalid or incompatible class (Java 8 required): "
                            + path + "!/" + name, badClass);
                }
                if (scan.subscriber && scan.subscriberSides.contains(dist)) subscribers.put(binaryName, scan);
                if (!scan.annotated) continue;
                hasMod = true;
                if (!scan.sides.contains(dist)) continue;
                ModContainer mod;
                try {
                    Class<?> type = Class.forName(binaryName, false, loader);
                    if (type.getClassLoader() != loader || !path.toUri().toURL().equals(
                            type.getProtectionDomain().getCodeSource().getLocation()))
                        throw new IllegalStateException("Shadowed entry point " + binaryName + " in " + path);
                    if (!Modifier.isPublic(type.getModifiers()) || Modifier.isAbstract(type.getModifiers()))
                        throw new IllegalStateException("Expected public concrete class " + binaryName + " in " + path);
                    Constructor<?> constructor = null;
                    for (Class<?>[] signature : new Class<?>[][] {
                            {IEventBus.class, ModContainer.class}, {ModContainer.class, IEventBus.class},
                            {IEventBus.class}, {ModContainer.class}, {}}) {
                        try { constructor = type.getConstructor(signature); break; }
                        catch (NoSuchMethodException unused) { }
                    }
                    if (constructor == null) throw new NoSuchMethodException("No supported entry point constructor");
                    mod = new ModContainer(type.getAnnotation(Mod.class), path, constructor);
                    descriptor.apply(mod, dist);
                } catch (ReflectiveOperationException | LinkageError failure) {
                    throw new IllegalStateException("Cannot load " + binaryName + " from " + path
                            + ". Expected a public constructor accepting IEventBus, ModContainer or neither", failure);
                }
                String id = mod.getModId();
                owners.add(mod);
                if (!id.matches("[a-z][a-z0-9_]{0,63}"))
                    throw new IllegalStateException("Invalid mod ID '" + id + "' in " + path);
                ModContainer other = found.putIfAbsent(id, mod);
                if (other != null)
                    throw new IllegalStateException("Duplicate mod ID " + id + " in " + other.getSource() + " and " + path);
            }
        } catch (IOException failure) {
            throw new IOException("Cannot read mod archive " + path, failure);
        }
        if (!hasMod) System.err.println("[NeoForge 1.8] No @Mod entry point in " + path);
        if (owners.isEmpty()) return;
        subscribers.forEach((name, scan) -> {
            if (scan.owner.isEmpty() && owners.size() != 1)
                throw new IllegalStateException("Specify modid on subscriber " + name + " in " + path);
            for (ModContainer owner : owners) {
                if (scan.owner.isEmpty() || scan.owner.equals(owner.getModId()))
                    owner.subscribers.put(name, scan.modBus);
            }
        });
    }

    private static List<ModContainer> order(Map<String, ModContainer> found) {
        for (ModContainer mod : found.values()) {
            for (String id : mod.getDependencies()) {
                if (!found.containsKey(id))
                    throw new IllegalStateException(mod.getModId() + " requires missing mod " + id);
                ModDescriptor.requireVersion(id, found.get(id).getVersion(), mod.required.get(id));
            }
        }
        List<ModContainer> sorted = new ArrayList<>();
        Set<String> ready = new HashSet<>();
        while (!found.isEmpty()) {
            int before = sorted.size();
            found.values().removeIf(mod -> {
                for (String id : mod.getDependencies()) if (!ready.contains(id)) return false;
                sorted.add(mod);
                ready.add(mod.getModId());
                return true;
            });
            if (before == sorted.size())
                throw new IllegalStateException("Dependency cycle blocks mods " + found.keySet());
        }
        return sorted;
    }
}
