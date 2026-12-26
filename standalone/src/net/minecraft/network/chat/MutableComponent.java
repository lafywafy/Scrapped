// SPDX-License-Identifier: LGPL-2.1-only
package net.minecraft.network.chat;

public final class MutableComponent implements Component {
    private final StringBuilder data;
    MutableComponent(String text) { data = new StringBuilder(text); }
    public MutableComponent append(String part) { data.append(part); return this; }
    public MutableComponent append(Component part) { return append(part.getString()); }
    public String getString() { return data.toString(); }
}
