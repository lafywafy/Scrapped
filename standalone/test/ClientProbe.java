// SPDX-License-Identifier: LGPL-2.1-only
import net.neoforged.fml.ModList;

/** Entry point for agent startup tests. Does not launch Minecraft. */
public final class ClientProbe {
    public static void main(String[] args) {
        if (!ModList.get().isLoaded("example")) throw new AssertionError("Missing example");
        System.out.println("Client bootstrap passed");
    }
}
