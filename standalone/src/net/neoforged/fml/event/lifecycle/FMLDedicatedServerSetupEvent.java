// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml.event.lifecycle;

import net.neoforged.fml.ModContainer;

public final class FMLDedicatedServerSetupEvent extends SetupEvent {
    public FMLDedicatedServerSetupEvent(ModContainer mod) { super(mod); }
}
