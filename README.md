# Scrapped

**An experimental standalone mod loader for Minecraft Java Edition 1.8.**

Scrapped is an unofficial fork of [NeoForge 1.20.2](https://github.com/neoforged/NeoForge/tree/1.20.2). It brings selected NeoForge APIs to the original **1.8** client and dedicated server. A Java agent applies the game hooks in memory, leaving the vanilla JAR intact. No Forge installation is required.

> **Compatibility is partial.** Use a separate instance and back up your worlds. Minecraft 1.8.9 and arbitrary modern NeoForge mods are unsupported. The two tested third-party mods require specific versions and opt-in server profiles.

## Build on Windows

Install Git, PowerShell and a Java 8 JDK. From a terminal, run the following commands with your JDK path.

```powershell
git clone --branch backport/1.8 https://github.com/lafywafy/Scrapped.git
Set-Location Scrapped
./standalone/build.ps1 -Jdk 'C:\path\to\jdk8'
```

The script downloads checksum-verified dependencies, runs the tests, and writes `standalone/build/neoforge18-standalone.zip`. Add `-Smoke` to test a clean dedicated-server startup through the EULA prompt. The root Gradle build still targets upstream Minecraft 1.20.2.

## Run in Prism Launcher

1. Create a vanilla **1.8** instance with Java 8. Launch it once, then close Minecraft.
2. Extract the standalone ZIP to a stable path such as `C:\Scrapped`. Open PowerShell in that folder and run `./prepare.ps1`. Keep the dependency JARs beside `neoforge18.jar`.
3. In Prism, edit the instance. Open **Settings → Java**, enable the instance's JVM arguments, and append `-javaagent:C:/Scrapped/neoforge18.jar`. Adjust the path if you chose another folder.
4. Put the optional `example.jar` in the instance's `minecraft/mods` folder. Keep the loader and its libraries outside `mods`.
5. Launch the instance. Look for `[NeoForge18]` in the console and the example's energy and water gauges in a new world.

To disable Scrapped, remove the Java agent argument and move the example JAR out of `mods`. Keep modded saves separate from vanilla saves.

## What works

| Area | Tested behavior |
| --- | --- |
| Loading | Mod discovery, dependency ordering, client and server setup, event subscribers |
| Content | Custom blocks and items, inventory models, resource packs, HUD overlays and world wireframes |
| Fluids and energy | Water and lava propagation, bucket recovery, fluid tanks, energy storage and per-dimension saves |
| Multiplayer | Two simultaneous loopback peers, packet replies, registry verification and mismatch rejection |
| Modern mods | EventBenchmark commands and ConsoleFilter message filtering on a Java 21 dedicated server |

The [gameplay test log](standalone/GAMEPLAY.txt) records what ran. Multiplayer used simulated local clients. Internet multiplayer and authenticated remote clients remain untested. Registry checks detect mismatches but do not migrate saved IDs.

## Project guide

- [Standalone guide](standalone/README.md) covers server setup, compatibility profiles, programming interfaces and limitations.
- [Example mod](standalone/example/Example.java) demonstrates registration, networking, rendering and storage.
- [Tests](standalone/test) include the demo-world and multiplayer fixtures.
- [Earlier Forge bridge](port-1.8/README.md) documents the prototype. The standalone build reuses its shared API sources and excludes its Forge entry point.

## License

Scrapped's standalone code is licensed under LGPL-2.1-only. See [LICENSE.txt](LICENSE.txt) for upstream terms and exceptions and [CREDITS.txt](CREDITS.txt) for attribution. Keep the notices and corresponding source with redistributed builds. The standalone ZIP includes a rebuildable source archive.

Minecraft, third-party mods and their licenses remain separate. This project is independent of Mojang, Microsoft and the NeoForged team.
