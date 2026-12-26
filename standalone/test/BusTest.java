// SPDX-License-Identifier: LGPL-2.1-only
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.common.NeoForge;

public class BusTest {
    static final class Sample extends Event implements ICancellableEvent {}
    private static String order = "";

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void first(Sample e) { order += "A"; e.setCanceled(true); }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    public static void last(Sample e) { order += "C"; }

    public static void main(String[] args) {
        IEventBus bus = NeoForge.createEventBus();
        BusTest instance = new BusTest();
        bus.register(BusTest.class);
        bus.addListener(Sample.class, e -> order += "B");
        bus.register(instance);
        assert bus.post(new Sample()).isCanceled();
        assert "AC".equals(order);
        bus.unregister(instance);
        bus.post(new Sample());
        assert "ACBC".equals(order);
        bus.unregister(BusTest.class);
        bus.post(new Sample());
        assert "ACBCB".equals(order);
        IEventBus dynamic = NeoForge.createEventBus();
        int[] calls = {0};
        java.util.function.Consumer<Sample> late = event -> calls[0]++;
        dynamic.addListener(Sample.class, event -> dynamic.unregister(late));
        dynamic.addListener(Sample.class, late);
        dynamic.addListener(Sample.class, late);
        dynamic.post(new Sample());
        dynamic.post(new Sample());
        assert calls[0] == 2 : "Listener mutations must affect only subsequent events";
        System.out.println("BusTest passed");
    }
}
