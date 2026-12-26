// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml.javafmlmod;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoader;

/** Construction and synchronous lifecycle callback context. */
public final class FMLJavaModLoadingContext {
    private final ModContainer mod;

    private FMLJavaModLoadingContext(ModContainer mod) { this.mod = mod; }
    public static FMLJavaModLoadingContext get() {
        return new FMLJavaModLoadingContext(ModLoader.activeMod());
    }
    public IEventBus getModEventBus() { return mod.getEventBus(); }
    public ModContainer getContainer() { return mod; }
}
