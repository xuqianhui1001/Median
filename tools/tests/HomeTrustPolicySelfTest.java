package com.xinyv.median;

/** A restored home can open its shortcuts, but an old click cannot act on a different page. */
public final class HomeTrustPolicySelfTest {
    public static void main(String[] args) {
        check(HomeTrustPolicy.isCurrent(1, 1), "current home");
        check(!HomeTrustPolicy.isCurrent(1, 2), "late result from previous page");
        check(!HomeTrustPolicy.isCurrent(2, 1), "different document");
        check(!HomeTrustPolicy.isCurrent(0, 0), "unverified document");
        check(!HomeTrustPolicy.isCurrent(-1, -1), "invalid document");
        check(HomeTrustPolicy.allowCommand(true, false, true, true), "default home shortcut");
        check(!HomeTrustPolicy.allowCommand(false, false, true, true), "unverified home");
        check(!HomeTrustPolicy.allowCommand(true, true, true, true), "custom HTML");
        check(!HomeTrustPolicy.allowCommand(true, false, false, true), "other page");
        check(!HomeTrustPolicy.allowCommand(true, false, true, false), "old click");
        System.out.println("HomeTrustPolicySelfTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
