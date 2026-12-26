// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** Snapshot available before the first constructor runs, in dependency order. */
public final class ModList {
    private static volatile ModList current = new ModList(Collections.emptyList());
    private final List<ModContainer> mods;

    private ModList(List<ModContainer> mods) {
        this.mods = Collections.unmodifiableList(new ArrayList<>(mods));
    }

    static void publish(List<ModContainer> mods) { current = new ModList(mods); }
    public static ModList get() { return current; }
    public List<ModContainer> getMods() { return mods; }
    public Optional<ModContainer> getModContainerById(String id) {
        return mods.stream().filter(m -> m.getModId().equals(id)).findFirst();
    }
    public boolean isLoaded(String id) { return getModContainerById(id).isPresent(); }
}
