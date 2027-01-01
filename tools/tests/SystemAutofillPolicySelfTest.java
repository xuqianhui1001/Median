package com.xinyv.median;

public final class SystemAutofillPolicySelfTest {
    public static void main(String[] args) {
        require(SystemAutofillPolicy.status(false, true, false, true, true, true) ==
                SystemAutofillPolicy.Status.DISABLED, "feature default is off");
        require(SystemAutofillPolicy.status(true, false, false, true, true, true) ==
                SystemAutofillPolicy.Status.NEED_PAGE, "non-page request is unavailable");
        require(SystemAutofillPolicy.status(true, true, true, true, true, true) ==
                SystemAutofillPolicy.Status.NEED_PAGE, "private window is isolated");
        require(SystemAutofillPolicy.status(true, true, false, false, true, true) ==
                SystemAutofillPolicy.Status.NEED_FOCUS, "unfocused page cannot request");
        require(SystemAutofillPolicy.status(true, true, false, true, false, true) ==
                SystemAutofillPolicy.Status.UNSUPPORTED, "disabled system manager is not faked");
        require(SystemAutofillPolicy.status(true, true, false, true, true, false) ==
                SystemAutofillPolicy.Status.NO_SERVICE, "missing service is explicit");
        require(SystemAutofillPolicy.status(true, true, false, true, true, true) ==
                SystemAutofillPolicy.Status.READY, "only explicit supported request is ready");
        require(SystemAutofillPolicy.canRequest(SystemAutofillPolicy.Status.READY), "ready can request");
        require(!SystemAutofillPolicy.canRequest(SystemAutofillPolicy.Status.NO_SERVICE), "no service cannot request");
        System.out.println("SystemAutofillPolicySelfTest passed (9 scenarios)");
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
