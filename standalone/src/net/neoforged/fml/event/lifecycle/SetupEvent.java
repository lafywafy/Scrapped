// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml.event.lifecycle;

import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModContainer;

/** Work runs synchronously after every mod has received this phase of setup. */
public abstract class SetupEvent extends Event {
    private final ModContainer mod;
    private final Queue<Runnable> work = new ArrayDeque<>();
    private boolean drained;

    protected SetupEvent(ModContainer mod) { this.mod = mod; }
    public ModContainer getContainer() { return mod; }

    public CompletableFuture<Void> enqueueWork(Runnable task) {
        Objects.requireNonNull(task);
        return enqueueWork(() -> { task.run(); return null; });
    }

    public <T> CompletableFuture<T> enqueueWork(Supplier<T> task) {
        Objects.requireNonNull(task);
        if (drained) throw new IllegalStateException("Setup work already finished");
        CompletableFuture<T> result = new CompletableFuture<>();
        work.add(() -> {
            try {
                result.complete(task.get());
            } catch (RuntimeException | Error failure) {
                result.completeExceptionally(failure);
                throw failure;
            }
        });
        return result;
    }

    public void runDeferredWork() {
        while (!work.isEmpty()) work.remove().run();
        drained = true;
    }
}
