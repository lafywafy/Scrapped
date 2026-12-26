# Unofficial NeoForge API for Minecraft 1.8 — 0.1.0

This experimental Java 8 library runs as a Forge mod. It targets Minecraft 1.8 exactly and requires Forge 11.14.4.1577. The root Gradle build still targets NeoForge 1.20.2. This module has its own build.

## Build and test

From this directory run `./build.ps1 -Jdk 'C:\path\to\jdk8'` in PowerShell. The script downloads checksum-pinned Forge and Guava libraries to .local, compiles Java, runs tests with assertions and creates binary and source JARs under build. To rebuild from the source JAR, extract it into an empty directory and run the same command there. Keep the two archives together when distributing.

For an in-game check, use a separate licensed Minecraft 1.8 profile with the specified Forge version and Java 8. Place only the binary JAR in mods on both client and server. Check that neoforge18 appears in the mod list. Register listeners from a 1.8 Forge mod during initialization, for example

```java
NeoForge.EVENT_BUS.addListener(ServerChatEvent.class, event -> {
    if ("!quiet".equals(event.getRawText())) event.setCanceled(true);
});
```

Import net.neoforged.neoforge.common.NeoForge and net.neoforged.neoforge.event.ServerChatEvent. Check that !quiet is suppressed and normal chat still works.

## Scope

Includes Lazy, LazyOptional, NonNull helpers and TriPredicate. The synchronous event bus supports explicit event classes, registration order, cancellation and removal by listener identity. TickEvent covers server, client, render, player and level ticks. ServerChatEvent exposes the original text, username and legacy objects. Only pass 1.8 chat components to setMessage. Minecraft objects use Object to avoid compiling against game files. Server timing and modern typed game accessors are omitted.

The tests exercise utilities, three Forge tick handlers directly and local chat cancellation. Game launch, FML registration, world/player ticks and live chat still need integration testing. No standalone loader, modern mod discovery, registries, networking, rendering hooks or game patches are included. Modern mod JARs cannot run unchanged.

## License and provenance

LGPL-2.1-only. See LICENSE.txt and CREDITS.txt distributed with both archives (one directory above this module in the checkout). Based on NeoForge 1.20.2 commit 3d41619f0c11f71bfc26689e28cfc0a786445720. Modified 2026-12-25 to adapt utility and event classes for Java 8 and legacy game types. The bus and Forge integration are new. Preserve notices, mark and date further changes and supply corresponding source and build scripts with binary distributions.

Forge 1.8 remains an external dependency under Minecraft Forge Public Licence 1.0. Its section 4 permits separate terms for code calling Forge. Use requires a legally acquired copy of Minecraft. Neither archive bundles Forge, Minecraft, MCP data, Guava or a JDK. Their licenses apply separately.
