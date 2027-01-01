package com.xinyv.median;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BuiltInModuleRegistrySelfTest {
    public static void main(String[] args) {
        require(BuiltInModuleRegistry.validateRegistry(BuiltInModuleRegistry.modules()) == null,
                "compiled registry must validate");
        require(BuiltInModuleRegistry.modules().size() == 2, "only reviewed modules are registered");
        BuiltInModuleRegistry.Manifest home = BuiltInModuleRegistry.find("home.default");
        require(home != null && BuiltInModuleRegistry.isRegistered(home), "stable module id lookup");
        require(BuiltInModuleRegistry.mayActivate(home, "https://median.invalid/", true,
                true, 3L, 3L), "current trusted top-level home may activate");
        require(!BuiltInModuleRegistry.mayActivate(home, "https://median.invalid/", false,
                true, 3L, 3L), "subframe cannot activate a module");
        require(!BuiltInModuleRegistry.mayActivate(home, "https://median.invalid/", true,
                true, 2L, 3L), "stale navigation cannot activate a module");
        require(!BuiltInModuleRegistry.mayActivate(home, "https://evil.example/", true,
                true, 3L, 3L), "page-reported identity is not trusted");
        require(!BuiltInModuleRegistry.mayActivate(home, "https://median.invalid/", true,
                false, 3L, 3L), "disabled module cannot activate");
        require(!BuiltInModuleRegistry.sameHomeSource("https://median.invalid/?id=1"),
                "query-bearing source is not the owned home document");
        require(!BuiltInModuleRegistry.sameHomeSource("http://median.invalid/"),
                "cleartext source is not the owned home document");

        Map<String, Object> raw = new HashMap<String, Object>(home.asMap());
        raw.put("unknown", "rejected");
        require(BuiltInModuleRegistry.validateManifest(raw) != null, "unknown field rejected");
        raw = new HashMap<String, Object>(home.asMap());
        raw.put("capabilities", new ArrayList<String>());
        require(BuiltInModuleRegistry.validateManifest(raw) != null, "empty capabilities rejected");
        raw = new HashMap<String, Object>(home.asMap());
        List<String> duplicate = new ArrayList<String>();
        duplicate.add("home.render");
        duplicate.add("home.render");
        raw.put("capabilities", duplicate);
        require(BuiltInModuleRegistry.validateManifest(raw) != null, "duplicate capability rejected");
        raw = new HashMap<String, Object>(home.asMap());
        raw.put("urlMatch", "https://example.invalid/");
        require(BuiltInModuleRegistry.validateManifest(raw) != null, "unowned URL match rejected");
        System.out.println("BuiltInModuleRegistrySelfTest passed (12 scenarios)");
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
