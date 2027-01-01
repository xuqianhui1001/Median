// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2027 Median Browser contributors

package com.xinyv.median;

/** Android-free eligibility rules for the explicit, system-owned autofill request. */
final class SystemAutofillPolicy {
    enum Status {
        DISABLED,
        NEED_PAGE,
        NEED_FOCUS,
        UNSUPPORTED,
        NO_SERVICE,
        READY
    }

    static Status status(boolean enabled, boolean networkPage, boolean privateWindow,
                         boolean focused, boolean managerEnabled, boolean serviceAvailable) {
        if (!enabled) return Status.DISABLED;
        if (privateWindow || !networkPage) return Status.NEED_PAGE;
        if (!focused) return Status.NEED_FOCUS;
        if (!managerEnabled) return Status.UNSUPPORTED;
        if (!serviceAvailable) return Status.NO_SERVICE;
        return Status.READY;
    }

    static boolean canRequest(Status status) {
        return status == Status.READY;
    }

    private SystemAutofillPolicy() {}
}
