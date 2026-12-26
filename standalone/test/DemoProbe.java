// SPDX-License-Identifier: LGPL-2.1-only
package probe;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TickEvent;

/** Test-only JAR, used exclusively with an isolated demo installation. */
@Mod("demo_probe")
public final class DemoProbe {
    private int ticks;
    private int levelTicks;
    private volatile boolean demo;
    private boolean checked;

    // Local client preview only. Never edit the server inventory or persist the display block.
    private void preview(Object game) throws ReflectiveOperationException {
        Object player = game.getClass().getField("h").get(game);
        Object world = game.getClass().getField("f").get(game);
        if (player == null || world == null) return;
        Object inventory = player.getClass().getField("bg").get(player);
        Object[] slots = (Object[]) inventory.getClass().getField("a").get(inventory);
        Class<?> item = Class.forName("alq"), stack = Class.forName("amj");
        for (int i = 0; i < 2; i++) {
            Object value = item.getMethod("d", String.class).invoke(null, i == 0 ? "example:slate" : "example:token");
            slots[1+i] = stack.getConstructor(item).newInstance(value);
        }
        Class<?> pos = Class.forName("dt"), block = Class.forName("atr");
        Object point = pos.getConstructor(int.class,int.class,int.class).newInstance(-18,69,-64);
        Object slate = block.getMethod("b", String.class).invoke(null, "example:slate");
        world.getClass().getMethod("a", pos, Class.forName("bec"), int.class)
            .invoke(world, point, block.getMethod("P").invoke(slate), 2);
    }

    private void checkBlock(Object world) throws ReflectiveOperationException {
        Class<?> pos = Class.forName("dt"), block = Class.forName("atr"), state = Class.forName("bec");
        Object point = pos.getConstructor(int.class, int.class, int.class).newInstance(-16, 220, -67);
        Object slate = block.getMethod("b", String.class).invoke(null, "example:slate");
        Object expected = block.getMethod("P").invoke(slate);
        java.lang.reflect.Method get = world.getClass().getMethod("p", pos);
        java.lang.reflect.Method set = world.getClass().getMethod("a", pos, state, int.class);
        Object old = get.invoke(world, point);
        if (state.getMethod("c").invoke(old) != block.getMethod("b", String.class).invoke(null, "minecraft:air"))
            throw new AssertionError("Probe position occupied");
        try {
            if (!Boolean.TRUE.equals(set.invoke(world, point, expected, 2)) || get.invoke(world, point) != expected)
                throw new AssertionError("Block placement failed");
        } finally {
            set.invoke(world, point, old, 2);
            if (get.invoke(world, point) != old) throw new AssertionError("Block restoration failed");
        }
        System.out.println("[probe] Placed, read back and restored example:slate");
    }

    public DemoProbe() {
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, false,
                net.neoforged.legacy.render.RenderGuiEvent.class, event -> {
            if (!demo || net.neoforged.legacy.sync.RegistrySync.serverView().isEmpty()) return;
            if (++frames == 8) {
                try { preview(Class.forName("bsu").getMethod("z").invoke(null)); }
                catch (ReflectiveOperationException problem) { throw new IllegalStateException(problem); }
            }
            if (frames == 65) {
                FrameCapture.capture();
                try {
                    java.nio.file.Files.write(java.nio.file.Paths.get("registry.bin"),
                        net.neoforged.legacy.sync.RegistrySync.encode());
                } catch (java.io.IOException err) { throw new IllegalStateException(err); }
            }
        });
        NeoForge.EVENT_BUS.addListener(TickEvent.LevelTickEvent.class, event -> {
            if (demo && event.side.isServer() && event.phase == TickEvent.Phase.END)
                WorldRoundTrip.tick(event.level);
            if (demo && event.side.isServer() && !checked && event.phase == TickEvent.Phase.END) {
                checked = true;
                try { checkBlock(event.level); }
                catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
            }
            if (event.side.isClient() && event.phase == TickEvent.Phase.END && ++levelTicks == 1)
                System.out.println("[probe] Client level tick");
        });
        NeoForge.EVENT_BUS.addListener(TickEvent.ClientTickEvent.class, e -> {
            if (e.phase != TickEvent.Phase.END || !Boolean.getBoolean("neoforge.example.probe")) return;
            try {
                Class<?> type = Class.forName("bsu");
                Object game = type.getMethod("z").invoke(null);
                if (!Boolean.TRUE.equals(type.getMethod("s").invoke(game))) return;
                if (++ticks == 50) {
                    demo = true;
                    System.out.println("[probe] Starting demo world");
                    type.getMethod("a", String.class, String.class, Class.forName("arb"))
                        .invoke(game, "Demo_World", "Demo_World", Class.forName("qj").getField("a").get(null));
                }
                if (levelTicks >= 120 || ticks > 500) {
                    System.out.println("[probe] Stopping at " + levelTicks + " client level ticks");
                    type.getMethod("m").invoke(game);
                }
            } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
        });
    }
    private int frames;
}
