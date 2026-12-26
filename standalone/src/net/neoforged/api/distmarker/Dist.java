// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.api.distmarker;

/** Physical distribution. An integrated server runs in the client distribution. */
public enum Dist {
    CLIENT, DEDICATED_SERVER;

    public boolean isClient() { return this == CLIENT; }
    public boolean isDedicatedServer() { return this == DEDICATED_SERVER; }
}
