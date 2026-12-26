/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

// Modified 2026-12-25 for 1.8: use opaque game objects and omit unavailable server timing APIs.
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;

public abstract class TickEvent extends Event {
    public enum Type {
        LEVEL, PLAYER, CLIENT, SERVER, RENDER;
    }

    public enum Phase {
        START, END;
    }

    public final Type type;
    public final LogicalSide side;
    public final Phase phase;

    public TickEvent(Type type, LogicalSide side, Phase phase) {
        this.type = type;
        this.side = side;
        this.phase = phase;
    }

    public static class ServerTickEvent extends TickEvent {
        public ServerTickEvent(Phase phase) {
            super(Type.SERVER, LogicalSide.SERVER, phase);
        }
    }

    public static class ClientTickEvent extends TickEvent {
        public ClientTickEvent(Phase phase) {
            super(Type.CLIENT, LogicalSide.CLIENT, phase);
        }
    }

    public static class LevelTickEvent extends TickEvent {
        public final Object level;

        public LevelTickEvent(LogicalSide side, Phase phase, Object level) {
            super(Type.LEVEL, side, phase);
            this.level = level;
        }
    }

    public static class PlayerTickEvent extends TickEvent {
        public final Object player;

        public PlayerTickEvent(LogicalSide side, Phase phase, Object player) {
            super(Type.PLAYER, side, phase);
            this.player = player;
        }
    }

    public static class RenderTickEvent extends TickEvent {
        public final float renderTickTime;

        public RenderTickEvent(Phase phase, float renderTickTime) {
            super(Type.RENDER, LogicalSide.CLIENT, phase);
            this.renderTickTime = renderTickTime;
        }
    }
}
