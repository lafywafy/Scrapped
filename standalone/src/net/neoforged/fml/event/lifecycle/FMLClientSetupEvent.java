// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml.event.lifecycle;

import net.neoforged.fml.ModContainer;

public final class FMLClientSetupEvent extends SetupEvent {
    public FMLClientSetupEvent(ModContainer mod) { super(mod); }
}
