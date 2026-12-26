// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml;

public enum LogicalSide {
    CLIENT, SERVER;
    public boolean isClient() { return this == CLIENT; }
    public boolean isServer() { return this == SERVER; }
}
