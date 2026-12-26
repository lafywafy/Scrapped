/*
 * Copyright (c) Forge Development LLC and contributors
 * Modified 2026-12-25 for the dependency-free Java 8 backport.
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.util;

import java.util.function.Consumer;

/**
 * Equivalent to {@link Consumer}, except with nonnull contract.
 *
 * @see Consumer
 */
@FunctionalInterface
public interface NonNullConsumer<T> {
    void accept(T t);
}
