// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml.loading;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;

/** Common paths relative to the game's working directory unless explicitly configured. */
public enum FMLPaths {
    GAMEDIR("."), MODSDIR("mods"), CONFIGDIR("config"), DEFAULTCONFIGDIR("defaultconfigs");
    private final String folder;
    FMLPaths(String folder) { this.folder = folder; }
    public Path get() {
        Path base = Paths.get(System.getProperty("neoforge.gameDir", ".")).toAbsolutePath().normalize();
        Path path = this == MODSDIR && System.getProperty("neoforge.mods") != null
                ? Paths.get(System.getProperty("neoforge.mods")).toAbsolutePath() : base.resolve(folder);
        try { return Files.createDirectories(path.normalize()); }
        catch (IOException error) { throw new UncheckedIOException(error); }
    }
}
