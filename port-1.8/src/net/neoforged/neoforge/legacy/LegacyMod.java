// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.neoforge.legacy;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.event.TickEvent.*;
import net.neoforged.neoforge.event.ServerChatEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mod(modid="neoforge18", name="Unofficial NeoForge 1.8 API", version="0.1.0",
     acceptedMinecraftVersions="[1.8]", dependencies="required-after:Forge@[11.14.4.1577]")
public final class LegacyMod {
    @Mod.EventHandler
    public void init(FMLPreInitializationEvent event) {
        FMLCommonHandler.instance().bus().register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent e) {
        EVENT_BUS.post(new ServerTickEvent(Phase.valueOf(e.phase.name())));
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent e) {
        EVENT_BUS.post(new ClientTickEvent(Phase.valueOf(e.phase.name())));
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent e) {
        EVENT_BUS.post(new RenderTickEvent(Phase.valueOf(e.phase.name()), e.renderTickTime));
    }

    @SubscribeEvent
    public void world(TickEvent.WorldTickEvent e) {
        EVENT_BUS.post(new LevelTickEvent(LogicalSide.valueOf(e.side.name()),
                Phase.valueOf(e.phase.name()), read(e, "world")));
    }

    @SubscribeEvent
    public void player(TickEvent.PlayerTickEvent e) {
        EVENT_BUS.post(new PlayerTickEvent(LogicalSide.valueOf(e.side.name()),
                Phase.valueOf(e.phase.name()), read(e, "player")));
    }

    @SubscribeEvent
    public void chat(net.minecraftforge.event.ServerChatEvent e) throws ReflectiveOperationException {
        Object original = e.getClass().getMethod("getComponent").invoke(e);
        ServerChatEvent event = EVENT_BUS.post(new ServerChatEvent(
                read(e, "player"), e.username, e.message, original));
        if (event.isCanceled()) e.setCanceled(true);
        else if (original != event.getMessage()) {
            java.lang.reflect.Method getter = e.getClass().getMethod("getComponent");
            e.getClass().getMethod("setComponent", getter.getReturnType()).invoke(e, event.getMessage());
        }
    }

    // Avoid embedding obfuscated Minecraft descriptors in the mod.
    private static Object read(Object event, String field) {
        try {
            return event.getClass().getField(field).get(event);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
