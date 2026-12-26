// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml;

import java.lang.reflect.Constructor;
import java.nio.file.Path;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

public final class ModContainer {
    private final Mod metadata;
    private final Path source;
    private final Constructor<?> constructor;
    private final IEventBus eventBus = NeoForge.createEventBus();
    private Object instance;
    String version;
    final java.util.Map<String,String> required = new java.util.LinkedHashMap<>();
    final java.util.Map<String,Boolean> subscribers = new java.util.LinkedHashMap<>();

    ModContainer(Mod metadata, Path source, Constructor<?> constructor) {
        this.metadata = metadata;
        version = metadata.version();
        for (String id : metadata.requires()) required.put(id, "");
        this.source = source;
        this.constructor = constructor;
    }

    void construct() throws ReflectiveOperationException {
        Class<?>[] types = constructor.getParameterTypes();
        Object[] args = new Object[types.length];
        for (int i=0; i<types.length; i++) args[i] = types[i] == IEventBus.class ? eventBus : this;
        instance = constructor.newInstance(args);
    }

    public String getModId() { return metadata.value(); }
    public String getVersion() { return version; }
    public String[] getDependencies() { return required.keySet().toArray(new String[0]); }
    public Path getSource() { return source; }
    public IEventBus getEventBus() { return eventBus; }
    public Object getMod() { return instance; }
}
