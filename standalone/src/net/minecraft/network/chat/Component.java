// SPDX-License-Identifier: LGPL-2.1-only
package net.minecraft.network.chat;

/** Plain text subset of the modern chat API. */
public interface Component {
    String getString();
    static MutableComponent literal(String text) { return new MutableComponent(text); }
    static MutableComponent empty() { return literal(""); }
}
