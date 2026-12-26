// SPDX-License-Identifier: LGPL-2.1-only
package probe;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TickEvent;

/** Only for the disposable flat loopback fixture. */
@Mod("server_fluid_probe")
public final class ServerFluidProbe {
    public ServerFluidProbe() {
        if (!Boolean.getBoolean("neoforge.test.lava")) return;
        NeoForge.EVENT_BUS.addListener(TickEvent.LevelTickEvent.class, event -> {
            if (event.side.isServer() && event.phase == TickEvent.Phase.END) WorldRoundTrip.tick(event.level);
        });
    }
}
