// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2027 Median Browser contributors

package com.xinyv.median;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Compile-time registry for the small set of Median-owned modules.
 *
 * <p>This is a registry, not an extension loader. A manifest can describe only a module already
 * present in this source tree; it cannot add code, permissions, URL patterns, or a JavaScript
 * bridge at runtime.
 */
final class BuiltInModuleRegistry {
    static final String HOME_SOURCE = "https://median.invalid/";
    static final String CAP_HOME_RENDER = "home.render";
    static final String CAP_HOME_CONFIGURE = "home.configure";
    private static final String DEFAULT_HOME = "home.default";
    private static final String LOCAL_HTML = "home.local-html";
    private static final Set<String> KNOWN_FIELDS = immutableSet(
            "id", "name", "version", "staticResource", "urlMatch", "capabilities",
            "timing", "lifecycle", "cleanup", "enabledByDefault");
    private static final Pattern VERSION = Pattern.compile("[0-9]+\\.[0-9]+\\.[0-9]+");

    private static final List<Manifest> MODULES;

    static {
        ArrayList<Manifest> values = new ArrayList<Manifest>();
        values.add(new Manifest(DEFAULT_HOME, "Median built-in home", "1.0.0",
                "home/default-v1", HOME_SOURCE,
                Arrays.asList(CAP_HOME_RENDER), "document_ready", "per_document",
                "clear_on_navigation", true));
        values.add(new Manifest(LOCAL_HTML, "Local HTML home", "1.0.0",
                "home/custom-frame-v1", HOME_SOURCE,
                Arrays.asList(CAP_HOME_RENDER, CAP_HOME_CONFIGURE), "verified_subresource",
                "per_document", "clear_on_navigation", false));
        String error = validateRegistry(values);
        if (error != null) throw new IllegalStateException("Invalid built-in module registry: " + error);
        MODULES = Collections.unmodifiableList(values);
    }

    static final class Manifest {
        final String id;
        final String name;
        final String version;
        final String staticResource;
        final String urlMatch;
        final List<String> capabilities;
        final String timing;
        final String lifecycle;
        final String cleanup;
        final boolean enabledByDefault;

        Manifest(String id, String name, String version, String staticResource, String urlMatch,
                 List<String> capabilities, String timing, String lifecycle, String cleanup,
                 boolean enabledByDefault) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.staticResource = staticResource;
            this.urlMatch = urlMatch;
            // A set would silently hide duplicate declarations from validateRegistry.
            this.capabilities = Collections.unmodifiableList(new ArrayList<>(capabilities));
            this.timing = timing;
            this.lifecycle = lifecycle;
            this.cleanup = cleanup;
            this.enabledByDefault = enabledByDefault;
        }

        Map<String, Object> asMap() {
            Map<String, Object> value = new HashMap<String, Object>();
            value.put("id", id);
            value.put("name", name);
            value.put("version", version);
            value.put("staticResource", staticResource);
            value.put("urlMatch", urlMatch);
            value.put("capabilities", capabilities);
            value.put("timing", timing);
            value.put("lifecycle", lifecycle);
            value.put("cleanup", cleanup);
            value.put("enabledByDefault", Boolean.valueOf(enabledByDefault));
            return value;
        }
    }

    static List<Manifest> modules() {
        return MODULES;
    }

    static Manifest find(String id) {
        if (id == null) return null;
        for (Manifest module : MODULES) if (id.equals(module.id)) return module;
        return null;
    }

    /** The native home renderer selects exactly one module from validated settings. */
    static boolean mayActivateHome(boolean customHtmlEnabled, String topLevelUrl,
                                   long renderGeneration, long activeGeneration) {
        Manifest module = find(customHtmlEnabled ? LOCAL_HTML : DEFAULT_HOME);
        return module != null && mayActivate(module, topLevelUrl, true,
                module.enabledByDefault || customHtmlEnabled, renderGeneration, activeGeneration);
    }

    /** Returns null for a valid simplified manifest, otherwise a stable human-readable reason. */
    static String validateManifest(Map<String, ?> raw) {
        if (raw == null) return "manifest is null";
        for (String key : raw.keySet()) if (!KNOWN_FIELDS.contains(key)) return "unknown field: " + key;
        if (raw.size() != KNOWN_FIELDS.size()) return "missing field";
        // Review grants independently: editing a manifest cannot transfer another ID's rights.
        boolean local = LOCAL_HTML.equals(raw.get("id"));
        if (!local && !DEFAULT_HOME.equals(raw.get("id"))) return "unreviewed id";
        if (!text(raw.get("name")) || ((String) raw.get("name")).length() > 80) return "invalid name";
        if (!text(raw.get("version")) || !VERSION.matcher((String) raw.get("version")).matches()) return "invalid version";
        if (!(local ? "home/custom-frame-v1" : "home/default-v1").equals(raw.get("staticResource")))
            return "invalid static resource";
        if (!HOME_SOURCE.equals(raw.get("urlMatch"))) return "unsupported URL match";
        Object rawCapabilities = raw.get("capabilities");
        if (!(rawCapabilities instanceof List<?>)) return "capabilities must be a list";
        List<?> capabilities = (List<?>) rawCapabilities;
        if (capabilities.size() != (local ? 2 : 1) || !capabilities.contains(CAP_HOME_RENDER) ||
                (local && !capabilities.contains(CAP_HOME_CONFIGURE))) return "invalid capability grant";
        if (!(local ? "verified_subresource" : "document_ready").equals(raw.get("timing")))
            return "invalid timing";
        if (!"per_document".equals(raw.get("lifecycle"))) return "invalid lifecycle";
        if (!"clear_on_navigation".equals(raw.get("cleanup"))) return "invalid cleanup";
        if (!Boolean.valueOf(!local).equals(raw.get("enabledByDefault"))) return "invalid default state";
        return null;
    }

    /** Validates a complete registry, including duplicate stable IDs. */
    static String validateRegistry(List<Manifest> values) {
        if (values == null || values.isEmpty()) return "registry is empty";
        Set<String> ids = new HashSet<String>();
        for (Manifest value : values) {
            if (value == null) return "null module";
            if (!ids.add(value.id)) return "duplicate id: " + value.id;
            String error = validateManifest(value.asMap());
            if (error != null) return value.id + ": " + error;
        }
        return ids.contains(DEFAULT_HOME) && ids.contains(LOCAL_HTML) ? null : "missing home module";
    }

    /**
     * Native activation guard. The caller must supply the actual top-level URL and current
     * navigation generation; a page cannot grant itself module identity or a stale callback.
     */
    static boolean mayActivate(Manifest module, String actualTopLevelUrl, boolean topLevel,
                               boolean enabled, long moduleGeneration, long activeGeneration) {
        if (!isRegistered(module) || !topLevel || !enabled || moduleGeneration <= 0L ||
                moduleGeneration != activeGeneration || !HOME_SOURCE.equals(module.urlMatch)) return false;
        return sameHomeSource(actualTopLevelUrl);
    }

    static boolean isRegistered(Manifest module) {
        for (Manifest value : MODULES) if (value == module) return true;
        return false;
    }

    static boolean sameHomeSource(String value) {
        if (value == null) return false;
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) &&
                    "median.invalid".equalsIgnoreCase(uri.getHost()) &&
                    uri.getPort() == -1 && uri.getUserInfo() == null &&
                    uri.getQuery() == null && uri.getFragment() == null &&
                    (uri.getPath() == null || uri.getPath().isEmpty() || "/".equals(uri.getPath()));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static boolean text(Object value) {
        return value instanceof String && !((String) value).isEmpty();
    }

    private static Set<String> immutableSet(String... values) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(values)));
    }

    private BuiltInModuleRegistry() {}
}
