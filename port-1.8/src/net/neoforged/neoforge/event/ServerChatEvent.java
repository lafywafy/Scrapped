/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

// Modified 2026-12-25 for 1.8: use opaque game objects and omit unavailable server timing APIs.
package net.neoforged.neoforge.event;

import java.util.Objects;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
public class ServerChatEvent extends Event implements ICancellableEvent {
    private final Object player;
    private final String username;
    private final String rawText;
    private Object message;

public ServerChatEvent(Object player, String username, String rawText, Object message) {
        this.player = player;
        this.username = username;
        this.rawText = rawText;
        this.message = message;
    }

    /**
     * {@return the player who initiated the chat action}
     */
    public Object getPlayer() {
        return this.player;
    }

    /**
     * {@return the username of the player who initiated the chat action}
     */
    public String getUsername() {
        return this.username;
    }

    /**
     * {@return the original raw text of the player chat message}
     */
    public String getRawText() {
        return this.rawText;
    }

    /**
     * Set the message to be sent to the relevant clients.
     */
    public void setMessage(Object message) {
        this.message = Objects.requireNonNull(message);
    }

    /**
     * {@return the message that will be sent to the relevant clients, if the event is not cancelled}
     */
    public Object getMessage() {
        return this.message;
    }
}
