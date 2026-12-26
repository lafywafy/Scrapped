// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.legacy;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import java.lang.ref.WeakReference;
import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TickEvent;

final class LegacyCommands {
    private static WeakReference<Object> previous = new WeakReference<>(null);

    static void install() {
        NeoForge.EVENT_BUS.addListener(TickEvent.ServerTickEvent.class, event -> {
            if (event.phase != TickEvent.Phase.START) return;
            try {
                Class<?> type = Class.forName("net.minecraft.server.MinecraftServer");
                Object server = type.getMethod("M").invoke(null);
                if (server == null || server == previous.get()) return;
                previous = new WeakReference<>(server);
                Object manager = type.getMethod("O").invoke(server);
                CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
                NeoForge.EVENT_BUS.post(new RegisterCommandsEvent(dispatcher));
                Class<?> command = Class.forName("ac");
                Map<?,?> existing = (Map<?,?>) Class.forName("ad").getMethod("a").invoke(manager);
                for (CommandNode<CommandSourceStack> root : dispatcher.getRoot().getChildren()) {
                    String name = root.getName();
                    if (existing.containsKey(name)) throw new IllegalStateException("Duplicate command " + name);
                    Object bridge = Proxy.newProxyInstance(command.getClassLoader(), new Class<?>[]{command},
                        (self, method, args) -> {
                            int count = method.getParameterCount();
                            switch (method.getName()) {
                                case "equals": return self == args[0];
                                case "hashCode": return System.identityHashCode(self);
                                case "compareTo": return name.compareTo((String) command.getMethod("c").invoke(args[0]));
                                case "toString": case "c": return count == 0 ? name : "/" + name;
                                case "b": return count == 0 ? Collections.emptyList() : Boolean.FALSE;
                                case "a":
                                    CommandSourceStack source = new CommandSourceStack(args[0],name);
                                    if (count == 1) return root.canUse(source);
                                    if (count == 3) return Collections.emptyList();
                                    String line = (name + " " + String.join(" ", (String[])args[1])).trim();
                                    try { dispatcher.execute(line, source); }
                                    catch (CommandSyntaxException err) { source.sendFailure(Component.literal(err.getMessage())); }
                                    return null;
                                default: throw new UnsupportedOperationException(method.toString());
                            }
                        });
                    Class.forName("ab").getMethod("a", command).invoke(manager, bridge);
                    System.out.println("[NeoForge18] Registered /" + name);
                }
            } catch (ReflectiveOperationException err) { throw new IllegalStateException("Command registration", err); }
        });
    }
}
