// SPDX-License-Identifier: LGPL-2.1-only
package net.minecraft.commands;

import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

public final class CommandSourceStack {
    private final Object sender;
    private final String name;
    public CommandSourceStack(Object sender, String name) { this.sender = sender; this.name = name; }
    public boolean hasPermission(int level) {
        try {
            return (boolean) Class.forName("ae").getMethod("a", int.class, String.class).invoke(sender, level, name);
        } catch (ReflectiveOperationException err) { throw new IllegalStateException(err); }
    }
    public void sendSuccess(Supplier<Component> message, boolean broadcast) {
        sendSystemMessage(message.get());
    }
    public void sendFailure(Component message) { sendSystemMessage(message); }
    public void sendSystemMessage(Component message) {
        try {
            Object text = Class.forName("hy").getConstructor(String.class).newInstance(message.getString());
            Class.forName("ae").getMethod("a", Class.forName("ho")).invoke(sender, text);
        } catch (ReflectiveOperationException err) { throw new IllegalStateException(err); }
    }
}
