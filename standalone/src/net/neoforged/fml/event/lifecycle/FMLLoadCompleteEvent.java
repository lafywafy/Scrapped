// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml.event.lifecycle;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModContainer;

public final class FMLLoadCompleteEvent extends Event {
    private final ModContainer mod;
    public FMLLoadCompleteEvent(ModContainer mod) { this.mod = mod; }
    public ModContainer getContainer() { return mod; }
}
