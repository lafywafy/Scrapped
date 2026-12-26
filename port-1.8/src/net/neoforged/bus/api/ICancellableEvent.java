// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.bus.api;

public interface ICancellableEvent {
    boolean isCanceled();
    void setCanceled(boolean canceled);
}
