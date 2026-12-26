// SPDX-License-Identifier: LGPL-2.1-only
package example;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.neoforge.registries.*;
import net.neoforged.legacy.blocks.LegacyBlockRegistrationEvent;
import net.neoforged.legacy.network.Network;
import net.neoforged.legacy.render.RenderGuiEvent;
import net.neoforged.legacy.render.RenderLevelEvent;
import net.neoforged.legacy.sync.RegistrySync;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

@Mod("example")
public final class Example {
    public Example(IEventBus bus) {
        EnergyStorage battery = new EnergyStorage(10000);
        battery.receiveEnergy(7200, false);
        FluidTank tank = new FluidTank(1000);
        tank.fill(new FluidStack("minecraft:water", 625), FluidAction.EXECUTE);
        NeoForge.EVENT_BUS.addListener(LegacyBlockRegistrationEvent.class,
                event -> event.register("example:slate", 3000, 1.5f));
        Network.registerServerbound("example:ping", 4, (player, bytes) -> {
            if (java.util.Arrays.equals(bytes, probe)) Network.sendToPlayer(player, "example:pong", bytes);
        });
        Network.registerClientbound("example:pong", 4, bytes -> {
            if (java.util.Arrays.equals(bytes, probe)) {
                connected = true;
                System.out.println("[example] Payload round trip OK");
            }
        });
        NeoForge.EVENT_BUS.addListener(TickEvent.PlayerTickEvent.class, event -> {
            if (event.side.isClient() && !sent && Boolean.getBoolean("neoforge.example.probe")) {
                sent = true;
                Network.sendToServer("example:ping", probe);
            }
        });
        NeoForge.EVENT_BUS.addListener(RenderLevelEvent.class, event -> {
            if (!level) System.out.println("[example] World render callback");
            level = true;
            if (Boolean.getBoolean("neoforge.example.probe")) {
                double x = event.getCameraX(), y = event.getCameraY(), z = event.getCameraZ();
                event.drawBox(x + .35, y + 1, z + 3, x + 1.35, y + 2, z + 4, 0xFF50FFDD, 3f);
            }
        });
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.class, event -> {
            int rows = RegistrySync.serverView().size();
            event.fillGradient(6, 6, 149, 70, 0xEF14283E, 0xEC101421);
            event.fill(6, 6, 8, 70, 0xFFFF973A);
            event.drawText("NeoForge 1.8", 14, 12, 0xFFFFFFFF);
            if (connected) event.drawText("PONG", 114, 12, 0xFF68E9BD);
            event.drawText("Energy", 14, 26, 0xFFFFBD66);
            event.drawText(battery.getEnergyStored() + " FE", 98, 26, 0xFFFFFFFF);
            event.fill(14, 36, 140, 38, 0xFF3B485B);
            event.fill(14, 36, 14 + 126 * battery.getEnergyStored() / battery.getMaxEnergyStored(), 38, 0xFFFFAC41);
            event.drawText("Water", 14, 41, 0xFF7ECFFF);
            event.drawText(tank.getFluidAmount() + " mB", 98, 41, 0xFFFFFFFF);
            event.fill(14, 51, 140, 53, 0xFF3B485B);
            event.fill(14, 51, 14 + 126 * tank.getFluidAmount() / tank.getCapacity(), 53, 0xFF60BEFF);
            event.drawText(rows == 0 ? "Registry not verified" : rows + " IDs verified", 14, 57, 0xFFC1D9E7);
            if (!hud) System.out.println("[example] HUD drawn");
            hud = true;
        });
        NeoForge.EVENT_BUS.addListener(LegacyItemRegistrationEvent.class, event -> {
            event.register("example:token", 5100, 16);
            System.out.println("[example] Verified example:token at ID 5100");
        });
        Registry<String> registry = Registries.create("example:greetings");
        DeferredRegister<String> entries = DeferredRegister.create(registry, "example");
        DeferredHolder<String,String> greeting = entries.register("hello", () -> "Hello from 1.8");
        bus.addListener(FMLCommonSetupEvent.class, event -> System.out.println(greeting.get()));
        NeoForge.EVENT_BUS.addListener(TickEvent.ServerTickEvent.class, event -> {
            if (!seen && event.phase == TickEvent.Phase.START) {
                seen = true;
                System.out.println("[example] First server tick");
            }
        });
    }
    private boolean seen;
    private final byte[] probe = { 1, 8, 0, 1 };
    private boolean connected, sent, hud, level;
}
