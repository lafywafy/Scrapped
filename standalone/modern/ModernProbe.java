// SPDX-License-Identifier: LGPL-2.1-only
package example.modern;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod("modernprobe")
public final class ModernProbe {
    private record Marker(String version) {}

    public ModernProbe(IEventBus bus, ModContainer container) {
        Marker marker = new Marker(container.getVersion());
        if (!"1.2.3".equals(marker.version())) throw new AssertionError("Wrong TOML version");
        bus.addListener(FMLCommonSetupEvent.class, event ->
            System.out.println("[modernprobe] Java 17 entry point and TOML version " + marker.version()));
    }
}
