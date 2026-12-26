// SPDX-License-Identifier: LGPL-2.1-only
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.neoforged.neoforge.legacy.LegacyMod;
import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class BridgeTest {
    public static void main(String[] args) {
        LegacyMod bridge = new LegacyMod();
        List<TickEvent> ticks = new ArrayList<>();
        Consumer<TickEvent> sink = ticks::add;
        EVENT_BUS.addListener(TickEvent.class, sink);
        bridge.server(new ServerTickEvent(Phase.START));
        bridge.client(new ClientTickEvent(Phase.END));
        bridge.render(new RenderTickEvent(Phase.START, 0.25f));
        EVENT_BUS.unregister(sink);
        bridge.server(new ServerTickEvent(Phase.END));
        assert ticks.size() == 3;
        assert ticks.get(0).side.isServer() && ticks.get(0).phase == TickEvent.Phase.START;
        assert ticks.get(1).side.isClient() && ticks.get(1).phase == TickEvent.Phase.END;
        assert ((TickEvent.RenderTickEvent) ticks.get(2)).renderTickTime == 0.25f;
        EVENT_BUS.addListener(ServerChatEvent.class, e -> e.setCanceled(true));
        EVENT_BUS.addListener(ServerChatEvent.class, e -> { throw new AssertionError(); });
        assert EVENT_BUS.post(new ServerChatEvent(null, "test", "raw", "text")).isCanceled();
        System.out.println("Bridge tests passed");
    }
}
