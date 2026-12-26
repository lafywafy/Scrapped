/*
 * Copyright (c) Forge Development LLC and contributors
 * Modified 2026-12-25 for the dependency-free Java 8 backport.
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.util;

import java.util.function.Predicate;

/**
 * Equivalent to {@link Predicate}, except with nonnull contract.
 *
 * @see Predicate
 */
@FunctionalInterface
public interface NonNullPredicate<T> {
    boolean test(T t);
}
