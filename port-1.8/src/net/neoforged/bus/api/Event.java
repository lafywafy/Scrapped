// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.bus.api;

public abstract class Event {
    private boolean canceled;
    public final boolean isCanceled() { return canceled; }
    public final void setCanceled(boolean value) {
        if (!(this instanceof ICancellableEvent)) throw new UnsupportedOperationException();
        canceled = value;
    }
}
