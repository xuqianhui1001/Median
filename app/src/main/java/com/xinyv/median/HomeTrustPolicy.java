// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Median Browser contributors

package com.xinyv.median;

/**
 * Trust rules for Median's local homepage documents, keyed by document generation.
 *
 * <p>Each render or return to a current cached home gets a new monotonic generation. A probe
 * can only change trust for the generation it was issued for. A generation alone grants no
 * trust, and generation {@code 0} (no known local render) never authorizes a probe result.
 */
final class HomeTrustPolicy {
    private HomeTrustPolicy() {}

    /** Ignore late probes and clicks after a shortcut has navigated away or returned. */
    static boolean isCurrent(long generation, long active) {
        return generation > 0L && generation == active;
    }

    static boolean allowCommand(boolean trusted, boolean customHome, boolean isHomeUrl, boolean sameGen) {
        return trusted && !customHome && isHomeUrl && sameGen;
    }
}
