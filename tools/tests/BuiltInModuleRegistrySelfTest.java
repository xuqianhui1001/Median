package com.xinyv.median;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.xinyv.median.BuiltInModuleRegistry.Manifest;

public final class BuiltInModuleRegistrySelfTest {
    private static final String HOME = "https://median.invalid/";
    private static int checks;

    public static void main(String[] args) {
        List<Manifest> modules = BuiltInModuleRegistry.modules();
        require(BuiltInModuleRegistry.validateRegistry(modules) == null, "compiled registry must validate");
        require(modules.size() == 2, "only reviewed modules are registered");
        Manifest home = BuiltInModuleRegistry.find("home.default");
        Manifest local = BuiltInModuleRegistry.find("home.local-html");
        require(home != null && home.enabledByDefault, "default home is enabled");
        require(local != null && !local.enabledByDefault, "local HTML is opt-in");

        // Exercise the actual constructor used by static initialization, not just a raw map.
        Manifest duplicate = copy(home, List.of("home.render", "home.render"));
        require(BuiltInModuleRegistry.validateRegistry(List.of(duplicate, local)) != null,
                "compiled duplicate capability rejected before deduplication");
        Manifest elevated = copy(home, List.of("home.render", "home.configure"));
        require(BuiltInModuleRegistry.validateRegistry(List.of(elevated, local)) != null,
                "compiled capability outside the module grant rejected");
        List<String> supplied = new ArrayList<>(List.of("home.render"));
        Manifest clone = copy(home, supplied);
        supplied.clear();
        require(BuiltInModuleRegistry.validateRegistry(List.of(clone, local)) == null,
                "manifest must snapshot the supplied list");
        require(BuiltInModuleRegistry.validateRegistry(List.of(home, local, clone)) != null, "duplicate ID rejected");
        require(BuiltInModuleRegistry.validateRegistry(List.of(home)) != null, "incomplete registry rejected");
        require(!BuiltInModuleRegistry.isRegistered(clone), "matching ID does not register a copy");
        require(!BuiltInModuleRegistry.mayActivate(clone, HOME, true, true, 3, 3), "unregistered copy rejected");
        require(!BuiltInModuleRegistry.mayActivate(null, HOME, true, true, 3, 3), "missing module rejected");
        for (Manifest module : modules) {
            require(BuiltInModuleRegistry.mayActivate(module, HOME, true, true, 3, 3), "current home may activate");
            require(!BuiltInModuleRegistry.mayActivate(module, HOME, false, true, 3, 3), "subframe rejected");
            require(!BuiltInModuleRegistry.mayActivate(module, HOME, true, true, 2, 3), "stale navigation rejected");
            require(!BuiltInModuleRegistry.mayActivate(module, HOME, true, true, 0, 0), "missing generation rejected");
            require(!BuiltInModuleRegistry.mayActivate(module, HOME, true, false, 3, 3), "disabled module rejected");
            for (String url : new String[]{null, "http://median.invalid/", "https://example.invalid/",
                    HOME + "?id=1", HOME + "#route", HOME + "home-custom", "https://median.invalid:443/"}) {
                require(!BuiltInModuleRegistry.mayActivate(module, url, true, true, 3, 3), "wrong document rejected");
            }
            Map<String, Object> raw = module.asMap();
            raw.remove("cleanup");
            require(BuiltInModuleRegistry.validateManifest(raw) != null, "missing field rejected");
            reject(module, "unknown", true);
            reject(module, "id", "home.unreviewed");
            reject(module, "name", "");
            reject(module, "version", "1.0");
            reject(module, "urlMatch", "https://example.invalid/");
            reject(module, "capabilities", List.of());
            reject(module, "capabilities", List.of("home.render", "home.render"));
            reject(module, "capabilities", List.of("home.render", "unknown"));
            reject(module, "staticResource", "home/../other");
            reject(module, "timing", "document_start");
            reject(module, "lifecycle", "background");
            reject(module, "cleanup", "never");
            reject(module, "enabledByDefault", "true");
            Manifest other = module == home ? local : home;
            reject(module, "capabilities", other.asMap().get("capabilities"));
            reject(module, "staticResource", other.staticResource);
            reject(module, "timing", other.timing);
            reject(module, "enabledByDefault", other.enabledByDefault);
        }
        System.out.println("BuiltInModuleRegistrySelfTest passed (" + checks + " checks)");
    }

    private static Manifest copy(Manifest source, List<String> capabilities) {
        return new Manifest(source.id, source.name, source.version, source.staticResource, source.urlMatch,
                capabilities, source.timing, source.lifecycle, source.cleanup, source.enabledByDefault);
    }

    private static void reject(Manifest module, String key, Object value) {
        Map<String, Object> raw = module.asMap();
        raw.put(key, value);
        require(BuiltInModuleRegistry.validateManifest(raw) != null,
                module.id + " should reject " + key + " = " + value);
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++;
    }
}
