# Unofficial NeoForge 1.8 standalone preview

This Java 8 loader starts with the unmodified Minecraft Java Edition 1.8 client or dedicated server. Forge, ForgeGradle, LaunchWrapper and the previous compatibility bridge are not used. Only install trusted mods. They execute with the permissions of your game process. Use a fresh game directory and keep test worlds separate.

## Quick start on Windows

Extract neoforge18-standalone.zip to a new directory. Use a current Java 8 runtime. The example is optional. Move example.jar into a mods subdirectory to see "Hello from 1.8" during initialization. Do not put neoforge18.jar or dependency JARs in mods.

* Server — from the extracted directory run `./server.ps1 -Java 'C:\path\to\java.exe'`. The script retrieves hash-checked ASM 9.7.1 and NightConfig 3.6.7 from Maven Central, plus Brigadier 1.3.10, the 1.8 server and log4j2_17-111.xml from Mojang. Review the Minecraft EULA yourself before proceeding past vanilla's first-run prompt. Use a private test environment. See https://www.minecraft.net/en-us/article/important-message--security-vulnerability-java-edition for Mojang's legacy server guidance.
* Client — run `./prepare.ps1` in the extracted folder to install the six dependency JARs alongside neoforge18.jar. In the official launcher create a vanilla release 1.8 installation with a fresh game directory and Java 8. Keep the existing JVM arguments and append `"-javaagent:C:\Neo18\neoforge18.jar" "-Dneoforge.mods=C:\Neo18\mods"`, substituting your actual paths. The launcher handles login, libraries and assets. Use the launcher’s current logging configuration. A local vanilla demo world was exercised with a separate Java 8 test harness. The launcher installation procedure has not been tested.
* To uninstall, remove the extra client arguments or launch vanilla without the agent. Back up saves before switching runtimes. No game archive is rewritten.

## Developer workflow

Extract neoforge18-sources.zip. Run `./build.ps1 -Jdk 'C:\path\to\jdk8' -Smoke` to compile, test, package and start the dedicated server in a fresh directory up to its EULA prompt. Omit -Smoke for unit tests without downloading the server. An optional vanilla .local/client.jar enables client hook checks. The checkout uses shared API sources from ../port-1.8 excluding the Forge adapter. The source ZIP is self-contained apart from the JDK and dependencies fetched by prepare.ps1. The root Gradle project still targets 1.20.2.

Compile mods for Java 8 against neoforge18.jar. See example/Example.java in the source ZIP. Public @Mod classes have a public constructor with no parameters, IEventBus, ModContainer, or both in either order. The requires attribute lists mandatory mod IDs. Construction precedes custom registry freezing, common setup, deferred work and load completion. Use @Mod(value="example", dist=Dist.CLIENT) for client-only entry points. Physical client or dedicated server setup follows common setup. Setup runs before vanilla main, so defer access to game state until gameplay events. All mods share a class loader. Use the constructor bus for lifecycle events and NeoForge.EVENT_BUS for gameplay events.

## Supported APIs and limitations

* Use LegacyBlockRegistrationEvent to register stone cubes with hardness, a block item and a stable ID from 2300 through 4095. LegacyItemRegistrationEvent supports basic items with IDs 5000 through 31999. The example uses example:slate at 3000 and example:token at 5100. Use identical content mods and IDs on all peers and across saves. The registry check rejects mismatched modded peers after join. It does not remap saves or require vanilla peers to participate. Use disposable worlds.
* Mod JARs with pack.mcmeta can ship 1.8 assets. The example includes blockstates, models and language entries referencing vanilla materials. Inventory binding covers metadata zero. RenderGuiEvent supplies scaled dimensions, text measurement, text and rectangles. RenderLevelEvent exposes the render pass, partial tick, camera position and depth-tested world wireframes via drawBox. RenderGuiEvent.fillGradient draws vertical gradients.
* Network.registerServerbound and registerClientbound accept namespaced channels up to 20 characters and explicit byte limits. The limits are 32767 bytes toward the server and 1048576 toward the client. Call sendToServer or sendToPlayer from an active connection. Check sender permissions and validate content in your handlers. The example sends one test ping only with -Dneoforge.example.probe=true.
* The event bus supports explicit types, method references, automatic @EventBusSubscriber discovery, public @SubscribeEvent methods, priority, cancellation and removal. Some erased wrappers need explicit event types. Custom registries support deferred registration. Gameplay hooks cover ticks and server chat. Capability providers use explicit item, entity and level lookups without persistence or synchronization. ModConfigSpec supports explicit load/save of UTF-8 properties with typed defaults and validation.
* EnergyStorage implements bounded reception, extraction and simulated transfers. FluidTank accepts one fluid type at a time with an optional filter. FluidUtil.tryFluidTransfer supports simulated or executed moves in millibuckets. Handlers expose capability keys. Use WorldData to opt into persistence. Automatic inventory integration, general NBT serialization and automatic client replication are absent.
* RegistrySync.serverView() returns the last verified block and item name-to-ID table. A participating client sends a digest on join, and the server replies with its table on a match. Mismatches disconnect. This is a compatibility check, not authentication or a substitute for validating gameplay packets.

## World fluids and saved data

Use WorldFluidHandler.at(level, x, y, z) on the server thread in loaded chunks. It represents one world cell with 1000 mB capacity. It places water or lava in air and drains source blocks. Flowing cells are read-only. Water cannot be placed in vaporizing dimensions. Validate permissions before changing blocks. Minecraft performs propagation and mixing. If the scheduled update is late, the bridge ticks a still-unsettled source at the normal fluid interval. Custom fluid physics are not implemented.

WorldData.of(level) supplies per-dimension state. Call energy(key, capacity, initial) or tank(key, capacity, initialStack) for persistent stores. Use put/get for strings. Reuse the same namespaced identifiers, types and capacities on restart. The server loads data at level construction and writes it automatically after successful vanilla saves to data/neoforge18-<dimension>.dat with checksum validation and atomic replacement. Transient objects created with new are not automatically attached. Keep backups. Corrupt data fails load instead of being silently reset.

## Tested third-party mods

Use Java 21 and a separate test directory. Obtain the exact JARs yourself from their authors. Put them in mods and run the following command from the extracted release, omitting switches for mods you do not have.

```powershell
./server.ps1 -Java 'C:\path\to\jdk21\bin\java.exe' -EventBenchmark -ConsoleFilter
```

* [EventBenchmark MJQiFpzr](https://modrinth.com/mod/eventbenchmark/version/MJQiFpzr) registered /neoeventbenchmark. The dedicated server executed test1, test2 and reset. The listing and embedded license differ. No mod code or JAR is included.
* [ConsoleFilter 1.5.0](https://modrinth.com/mod/consolefilter/version/9DkdTeZH) generated config/consolefilter/filter_config.txt and filtered a test message. Its switch installs external Log4j 2.25.2 for this launch and uses one shared logging context. The default 1.8 Log4j API lacks a method required by this mod.

These optional profiles accept the declared Minecraft and NeoForge ranges only for the exact SHA-256 digests in ModDescriptor.java. The on-disk JARs are unchanged. ListenerInference instruments event method references in memory. The command adapter exposes Brigadier literals and arguments, basic vanilla permissions and plain-text replies to the sender. Suggestions, broadcast-to-operators and styled components are incomplete. The two profiles are dedicated-server tests and do not imply compatibility with other builds or client mods.

## Modern entry points

The loader reads a subset of META-INF/neoforge.mods.toml and META-INF/mods.toml. It supports javafml, mod IDs and versions, required dependencies and simple numeric ranges. It does not implement all loader constraints, ordering rules or optional dependency semantics. A Java 8 VM cannot run Java 17 bytecode. The modern/ fixture uses a Java 17 record, a two-argument constructor and TOML metadata. It was compiled with JDK 21 using --release 17 against neoforge18.jar and loaded by a Java 21 dedicated server. Its source is in the source ZIP.

Arbitrary current NeoForge JARs remain incompatible. A required upstream Forge or NeoForge runtime, missing typed Minecraft APIs, newer game versions, mixins, data generation, custom entity renderers and advanced model loaders still require porting. Test in disposable worlds.

## Verification

See GAMEPLAY.txt for the 1.8 demo client and dedicated-server results. DemoProbe and FrameCapture are test-only sources, excluded from the runtime and example JARs. They exercise server block placement and restoration, a temporary client-side model preview, rendering, packet exchange and framebuffer capture. The example alone does not open a world or place blocks.

MultiplayerTest uses two concurrent protocol-47 clients and a third intentionally incompatible peer against a disposable server bound only to 127.0.0.1. It checks ping replies, the complete table from the demo client, and mismatch rejection. Account authentication and packet compression were off for these synthetic local clients. The release does not change server.properties or accept an EULA. Remote and authenticated multiplayer remain untested. The Java 21 server logged a Netty heap-buffer fallback. A first shutdown reported a logging appender error which did not recur on the final run.

## License and origin

LGPL-2.1-only. See LICENSE.txt and CREDITS.txt. This independent project uses portions of NeoForge 1.20.2 commit 3d41619f0c11f71bfc26689e28cfc0a786445720, adapted on 2026-12-25 for Java 8 and legacy events. Original notices and dated modifications are in the source files. The 2026-12-26 update adds world simulation, persistence, command adapters and subscriber support. The standalone loader, instrumentation, custom registries, scripts and example are provided under the same license. Keep notices, mark and date changes and provide matching source and build scripts with binary distributions. The included sources ZIP covers the loader and example.

No Mojang game code, third-party mod JARs, MCP datasets, Forge code from the historical checkout, ASM or NightConfig binaries, game screenshots or a JDK are distributed in this package. The hook sites were identified directly from vanilla 1.8. Minecraft is supplied separately under Mojang's terms. ASM is a separate BSD-licensed dependency from https://asm.ow2.io/. NightConfig and optional Log4j are resolved separately from Maven Central. Brigadier is fetched from Mojang. The small command and chat classes in net.minecraft are independent API adapters. Energy storage was implemented independently. This is an unofficial project, unaffiliated with Mojang or the NeoForged team.
