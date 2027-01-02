package com.xinyv.median;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.ActivityManager;
import android.app.UiAutomation;
import android.content.ComponentCallbacks2;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.os.Parcel;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.view.WindowManager;
import android.webkit.WebBackForwardList;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.os.Handler;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public final class MainActivitySecuritySmokeTest {
    private static final String HOME = "https://median.invalid/";
    private static final long STARTUP_TIMEOUT_MS = 30_000L;
    private static final long PAGE_TIMEOUT_MS = 15_000L;
    private static final String[] TEST_PREFERENCE_KEYS = {
            "community_notice_shown_v1", "home_open_mode", "restore_tabs", "clear_data_on_exit",
            "home_custom_url", "home_custom_html", "home_custom_html_enabled", "home_custom_html_version",
            "system_autofill_enabled", ThemeMode.PREF_KEY,
            "home_appearance_undo", "home_show_search", "home_search_style", "home_show_shortcuts",
            "home_show_engines", "search_engine", "custom_search_engines_v2", "custom_search_template",
            "edge_navigation", "performance_mode", "home_shortcut_order"
    };
    private static final String[] SNAPSHOT_PREFERENCE_KEYS = {
            ThemeMode.LEGACY_PREF_KEY, "adblock", "desktop", "https_only",
            "accept_third_party_cookies", "auto_picture_in_picture",
            "clean_tracking_parameters", "password_autofill", "password_save_prompts",
            "site_exceptions", "home_title", "home_subtitle", "home_logo_style",
            "home_logo_code", "home_logo_mode", "home_logo_letter_spacing",
            "home_logo_gradient_angle", "home_logo_font_size", "home_logo_font_weight",
            "home_logo_image_width", "home_logo_image_height", "home_logo_image_radius",
            "home_accent", "home_wallpaper_dim", "home_wallpaper_blur", "home_wallpaper_fit",
            "home_layout", "home_tile_shape", "home_shortcut_columns", "home_show_corner",
            "home_show_clock", "home_custom_css"
    };
    private boolean snapshotTest;
    private final Map<String, Object> savedPreferences = new HashMap<String, Object>();
    private SharedPreferences preferences;

    @Before public void useDeterministicLocalHome() {
        Context context = ApplicationProvider.getApplicationContext();
        preferences = context.getSharedPreferences("median_browser_v2", Context.MODE_PRIVATE);
        Map<String, ?> previous = preferences.getAll();
        for (String key : TEST_PREFERENCE_KEYS) {
            if (previous.containsKey(key)) savedPreferences.put(key, previous.get(key));
        }
        assertTrue(preferences.edit()
                .putBoolean("community_notice_shown_v1", true)
                .putString("home_open_mode", "home")
                .putBoolean("restore_tabs", false)
                .putBoolean("system_autofill_enabled", false)
                .putBoolean("home_custom_html_enabled", false)
                .putBoolean("home_show_search", true).commit());
    }

    @After public void restoreTestPreferences() {
        if (preferences == null) return;
        SharedPreferences.Editor editor = preferences.edit();
        restorePreferences(editor, TEST_PREFERENCE_KEYS);
        if (snapshotTest) restorePreferences(editor, SNAPSHOT_PREFERENCE_KEYS);
        assertTrue(editor.commit());
    }

    @SuppressWarnings("unchecked")
    private void restorePreferences(SharedPreferences.Editor editor, String[] keys) {
        for (String key : keys) {
            Object value = savedPreferences.get(key);
            if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Set<?>) editor.putStringSet(key, (Set<String>) value);
            else editor.remove(key);
        }
    }

    // Only the debug settings preferences are touched; never run the full backup or import flow.
    private void useSyntheticSettings(String mode) {
        SharedPreferences.Editor editor = preferences.edit();
        Map<String, ?> previous = preferences.getAll();
        for (String key : SNAPSHOT_PREFERENCE_KEYS) {
            if (previous.containsKey(key)) savedPreferences.put(key, previous.get(key));
            editor.remove(key);
        }
        snapshotTest = true;
        assertTrue(editor.putString(ThemeMode.PREF_KEY, mode).remove("home_custom_url")
                .remove("home_custom_html").remove("home_custom_html_version").remove("home_appearance_undo")
                .remove("custom_search_engines_v2").remove("custom_search_template").putString("search_engine", "google")
                .putString("performance_mode", "standard").putBoolean("home_show_engines", true)
                .putBoolean("home_show_shortcuts", false).remove("home_search_style").commit());
    }

    private static MainActivity readyActivity(ActivityScenario<MainActivity> scenario) throws Exception {
        awaitBrowserReady(scenario);
        awaitTrustedHome(scenario);
        AtomicReference<MainActivity> current = new AtomicReference<>();
        scenario.onActivity(current::set);
        return current.get();
    }

    private static void restoreSettings(ActivityScenario<MainActivity> scenario, MainActivity target,
                                        JSONObject settings) throws Exception {
        assertNotSame(Looper.getMainLooper(), Looper.myLooper());
        invoke(target, "applySettingsSnapshot", new Class<?>[] { JSONObject.class }, settings);
        onUi(scenario, activity -> {
            assertSame(target, activity);
            invoke(activity, "refreshRestoredSettings", new Class<?>[0]);
        });
    }

    private void checkRestoredTheme(JSONObject settings, String expected, boolean dark) throws Exception {
        String scheme = "document.querySelector('meta[name=color-scheme]').content";
        String destination = dark ? ThemeMode.LIGHT : ThemeMode.DARK;
        assertTrue(preferences.edit().putString(ThemeMode.PREF_KEY, destination)
                .putBoolean(ThemeMode.LEGACY_PREF_KEY, !dark).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            MainActivity original = readyActivity(scenario);
            assertEquals(JSONObject.quote(destination), evaluate(scenario, scheme));
            restoreSettings(scenario, original, settings);
            awaitTrustedHome(scenario);
            assertEquals("immediate home", JSONObject.quote(dark ? "dark" : "light"), evaluate(scenario, scheme));
            Object immediateMode = field(original, "themeMode");
            Object immediateNight = field(original, "nightMode");
            String persisted = preferences.getString(ThemeMode.PREF_KEY, null);
            boolean legacy = preferences.getBoolean(ThemeMode.LEGACY_PREF_KEY, !dark);
            scenario.recreate();
            MainActivity recreated = readyActivity(scenario);
            assertNotSame(original, recreated);
            assertEquals("recreated home", JSONObject.quote(dark ? "dark" : "light"), evaluate(scenario, scheme));
            assertEquals(expected, immediateMode);
            assertEquals(dark, immediateNight);
            assertEquals(expected, persisted);
            assertEquals(dark, legacy);
            assertEquals(expected, field(recreated, "themeMode"));
            assertEquals(dark, field(recreated, "nightMode"));
        }
    }

    private JSONObject themeSnapshot(String mode) throws Exception {
        useSyntheticSettings(mode);
        try (ActivityScenario<MainActivity> source = ActivityScenario.launch(MainActivity.class)) {
            return (JSONObject) invoke(readyActivity(source), "settingsSnapshot", new Class<?>[0]);
        }
    }

    private static boolean systemDark() {
        Context context = ApplicationProvider.getApplicationContext();
        return (context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    @Test public void restoredDarkSettingsSurviveLightDestinationRecreation() throws Exception {
        JSONObject settings = themeSnapshot(ThemeMode.DARK);
        assertTrue(settings.getBoolean("night"));
        checkRestoredTheme(settings, ThemeMode.DARK, true);
        assertEquals(ThemeMode.DARK, settings.getString("themeMode"));
    }

    @Test public void restoredLightSettingsSurviveDarkDestinationRecreation() throws Exception {
        JSONObject settings = themeSnapshot(ThemeMode.LIGHT);
        assertEquals(ThemeMode.LIGHT, settings.getString("themeMode"));
        assertFalse(settings.getBoolean("night"));
        checkRestoredTheme(settings, ThemeMode.LIGHT, false);
    }

    @Test public void restoredSystemThemeIgnoresSourceAppearance() throws Exception {
        JSONObject settings = themeSnapshot(ThemeMode.SYSTEM);
        boolean dark = systemDark();
        assertEquals(ThemeMode.SYSTEM, settings.getString("themeMode"));
        assertEquals(dark, settings.getBoolean("night"));
        // Simulate a source with the opposite system appearance, without changing device settings.
        checkRestoredTheme(settings.put("night", !dark), ThemeMode.SYSTEM, dark);
    }

    @Test public void restoredLegacyAndUnknownThemesUseStartupMigration() throws Exception {
        useSyntheticSettings(ThemeMode.LIGHT);
        boolean dark = systemDark();
        checkRestoredTheme(new JSONObject().put("night", true), ThemeMode.DARK, true);
        checkRestoredTheme(new JSONObject().put("night", false), ThemeMode.SYSTEM, dark);
        checkRestoredTheme(new JSONObject(), ThemeMode.SYSTEM, dark);
        checkRestoredTheme(new JSONObject().put("themeMode", "unknown").put("night", true), ThemeMode.SYSTEM, dark);
    }

    @Test public void builtInModulesUseSavedHomeAndReturnToSettings() throws Exception {
        String sample = "https://example.invalid/";
        assertTrue(preferences.edit().putString("home_custom_url", sample)
                .putString("home_custom_html", "<p>Local</p>").commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "showBrowserSettings", new Class<?>[0]);
                clickSetting(activity, R.string.settings_modules_title);
                assertNotNull(panelLabel(activity, R.string.settings_modules_home_html));
                assertNotNull(panelLabel(activity, R.string.settings_modules_saved_off));
                activity.onBackPressed();
                EditText search = (EditText) findPanelText(activePanel(activity), null);
                assertNotNull(search);
                search.setText("custom html");
                assertEquals("home", preferences.getString("home_open_mode", ""));
                TextView result = panelLabel(activity, R.string.settings_modules_title);
                assertTrue("Search result, not the dashboard tile", result.isClickable());
                assertTrue(result.performClick());
                clickSetting(activity, R.string.settings_modules_home_url);
                clickSetting(activity, R.string.settings_modules_url_enable);
                assertEquals(sample, invoke(activity, "configuredHomeUrl", new Class<?>[0]));
                assertFalse(preferences.getBoolean("restore_tabs", true));
                assertNotNull(panelLabel(activity, R.string.settings_value_on));
                clickSetting(activity, R.string.settings_modules_home_url);
                clickSetting(activity, R.string.settings_modules_url_disable);
                assertEquals(HOME, invoke(activity, "configuredHomeUrl", new Class<?>[0]));
                assertEquals(sample, preferences.getString("home_custom_url", ""));
                assertNotNull(panelLabel(activity, R.string.settings_modules_saved_off));
            });
        }
    }

    @Test public void moduleSearchFindsAssistanceWithoutEnablingIt() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "showBrowserSettings", new Class<?>[0]);
                EditText search = (EditText) findPanelText(activePanel(activity), null);
                assertNotNull(search);
                for (String query : new String[] { "local HTML", "system autofill", "auto fill",
                        activity.getString(R.string.settings_modules_autofill) }) {
                    search.setText(query);
                    assertTrue(query, panelLabel(activity, R.string.settings_modules_title).isClickable());
                }
                clickSetting(activity, R.string.settings_modules_title);
                clickSetting(activity, R.string.settings_modules_autofill);
                assertRequestDisabled(activity);
                activity.onBackPressed();
                panelLabel(activity, R.string.settings_modules_home_url);
                assertFalse(preferences.getBoolean("system_autofill_enabled", true));
            });
        }
    }

    @Test public void moduleDisabledReasonAndSwitchAreAccessibleInDarkMode() throws Exception {
        assertTrue(preferences.edit().putString(ThemeMode.PREF_KEY, ThemeMode.DARK)
                .putBoolean("system_autofill_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "showBuiltInModules", new Class<?>[0]);
                clickSetting(activity, R.string.settings_modules_autofill);
                assertRequestDisabled(activity);
                TextView action = panelLabel(activity, R.string.settings_modules_autofill_request);
                TextView reason = panelLabel(activity, R.string.settings_modules_autofill_page);
                ViewGroup row = (ViewGroup) action.getParent().getParent();
                AccessibilityNodeInfo info = row.createAccessibilityNodeInfo();
                try {
                    assertFalse(info.isEnabled());
                    assertFalse(info.isClickable());
                    String description = info.getContentDescription().toString();
                    assertTrue(description.contains(action.getText()));
                    assertTrue(description.contains(reason.getText()));
                } finally {
                    info.recycle();
                }
                assertEquals(Theme.MUTED_DARK, reason.getCurrentTextColor());
                assertEquals("Do not dim the explanation", 1f, row.getAlpha() * reason.getAlpha(), 0f);
                assertFalse("Decorative icon must not take keyboard focus", row.getChildAt(0).isFocusable());
                toggleSystemAssistance(activity, true);
            });
        }
    }

    @Test public void moduleSheetsWrapLargeEnglishLabelsInCompactViewport() throws Exception {
        assertTrue(preferences.edit().putBoolean("system_autofill_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "showBuiltInModules", new Class<?>[0]);
                clickSetting(activity, R.string.settings_modules_autofill);
                // Simulate compact layout and scaled English copy on this sheet only. Never change
                // the device locale, display size or system font scale.
                android.content.res.Configuration config = new android.content.res.Configuration();
                config.setLocale(java.util.Locale.US);
                Context english = activity.createConfigurationContext(config);
                View panel = activePanel(activity);
                TextView action = panelLabel(activity, R.string.settings_modules_autofill_request);
                TextView reason = panelLabel(activity, R.string.settings_modules_autofill_page);
                TextView message = panelLabel(activity, R.string.settings_modules_autofill_message);
                action.setText(english.getString(R.string.settings_modules_autofill_request));
                reason.setText(english.getString(R.string.settings_modules_autofill_page));
                message.setText(english.getString(R.string.settings_modules_autofill_message));
                float density = activity.getResources().getDisplayMetrics().density;
                for (TextView label : new TextView[] { action, reason, message }) {
                    label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, label == action ? 29f : 24f);
                }
                int width = Math.round(300 * density), height = Math.round(214 * density);
                panel.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
                panel.layout(0, 0, width, height);
                for (TextView label : new TextView[] { action, reason, message }) {
                    assertTrue("Long copy must wrap", label.getLineCount() > 1);
                    assertTrue(label.getLayout().getHeight() <= label.getHeight());
                    assertEquals(0, label.getLayout().getEllipsisCount(label.getLineCount() - 1));
                }
                View viewport = action;
                while (!(viewport instanceof android.widget.ScrollView)) viewport = (View) viewport.getParent();
                assertTrue("Keep at least one tap target visible", viewport.getHeight() >= 48 * density);
                assertTrue(viewport.canScrollVertically(1));
            });
        }
    }

    @Test public void builtInModulesReportSystemAutofillWithoutPageData() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "showBuiltInModules", new Class<?>[0]);
                assertNotNull(panelLabel(activity, R.string.settings_modules_autofill));
                assertNotNull(panelLabel(activity, R.string.settings_value_off));
                assertFalse("Median must default the assistance switch off",
                        preferences.getBoolean("system_autofill_enabled", true));
                clickSetting(activity, R.string.settings_modules_autofill);
                assertRequestDisabled(activity);
                activity.onBackPressed();
                assertFalse(preferences.getBoolean("system_autofill_enabled", true));
                clickSetting(activity, R.string.settings_modules_autofill);
                toggleSystemAssistance(activity, false);
                assertTrue(preferences.getBoolean("system_autofill_enabled", false));
                assertNotNull(panelLabel(activity, R.string.settings_modules_autofill_page));
                clickSetting(activity, R.string.settings_modules_autofill);
                assertRequestDisabled(activity);
                toggleSystemAssistance(activity, true);
                assertFalse(preferences.getBoolean("system_autofill_enabled", true));
            });
        }
    }


    private static void toggleSystemAssistance(MainActivity activity, boolean checked) throws Exception {
        assertTrue(assistanceSwitchRow(activity, checked).performClick());
    }

    private static View assistanceSwitchRow(MainActivity activity, boolean checked) throws Exception {
        // The sheet title and switch share a label; click the switch row, not the header.
        View request = panelLabel(activity, R.string.settings_modules_autofill_request);
        ViewGroup list = (ViewGroup) request.getParent().getParent().getParent();
        ViewGroup row = (ViewGroup) list.getChildAt(list.indexOfChild((View) request.getParent().getParent()) - 1);
        assertNotNull(findPanelText(row, activity.getString(R.string.settings_modules_autofill)));
        android.widget.Switch toggle = (android.widget.Switch) row.getChildAt(row.getChildCount() - 1);
        assertEquals(checked, toggle.isChecked());
        AccessibilityNodeInfo info = row.createAccessibilityNodeInfo();
        try {
            assertEquals("android.widget.Switch", info.getClassName().toString());
            assertTrue(info.isCheckable());
            assertEquals(checked, info.isChecked());
            assertTrue(activity.getString(R.string.settings_modules_autofill).contentEquals(info.getContentDescription()));
        } finally {
            info.recycle();
        }
        assertTrue(row.isFocusable());
        return row;
    }

    private static void assertRequestDisabled(MainActivity activity) throws Exception {
        View header = panelLabel(activity, R.string.settings_modules_autofill_request);
        View row = (View) header.getParent().getParent();
        assertFalse(row.isClickable());
        assertFalse(row.performClick());
    }

    @Test public void systemAssistanceRejectsHttpUnfocusedAndStalePages() throws Exception {
        assertTrue(preferences.edit().putBoolean("system_autofill_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            // Synthetic, in-memory documents only. No network, form values or page scripts.
            for (String scheme : new String[] { "http", "https" }) {
                String url = scheme + "://fixture.invalid/";
                loadAssistanceFixture(scenario, url, "<form><input type=text placeholder=Sample></form>");
                onUi(scenario, activity -> {
                    WebView target = webView(activity);
                    assertTrue(((View) field(activity, "addressBar")).requestFocus());
                    assertFalse(target.hasFocus());
                    long sequence = (Long) field(activity, "navigationSequence");
                    Class<?>[] signature = { WebView.class, String.class, long.class };
                    assertEquals(SystemAutofillPolicy.Status.NEED_PAGE, invoke(activity, "systemAutofillStatus",
                            signature, target, url, sequence - 1));
                    assertEquals(SystemAutofillPolicy.Status.NEED_PAGE, invoke(activity, "systemAutofillStatus",
                            signature, target, url + "#changed", sequence));
                    invoke(activity, "showBuiltInModules", new Class<?>[0]);
                    clickSetting(activity, R.string.settings_modules_autofill);
                    assertNotNull(panelLabel(activity, scheme.equals("http") ? R.string.settings_modules_autofill_page
                            : R.string.settings_modules_autofill_focus));
                    assertRequestDisabled(activity);
                    activity.onBackPressed();
                    assertNotNull(panelLabel(activity, R.string.settings_modules_home_url));
                    assertTrue(preferences.getBoolean("system_autofill_enabled", false));
                    activity.onBackPressed();
                    activity.onBackPressed();
                });
            }
        }
    }

    private static void loadAssistanceFixture(ActivityScenario<MainActivity> scenario, String url, String html)
            throws Exception {
        onUi(scenario, activity -> webView(activity).loadDataWithBaseURL(url, html, "text/html", "UTF-8", url));
        awaitUi(scenario, "in-memory assistance fixture", PAGE_TIMEOUT_MS, activity ->
                url.equals(webView(activity).getUrl()) && url.equals(currentPageUrl(activity)) &&
                        webView(activity).getProgress() == 100 && Boolean.TRUE.equals(field(activity, "pageFinished")));
    }

    private static void focusEmptyAssistanceFixture(ActivityScenario<MainActivity> scenario) throws Exception {
        // A full-viewport, empty text field: tap it without reading the page or typing anything.
        loadAssistanceFixture(scenario, "https://fixture.invalid/",
                "<meta name=viewport content='width=device-width,initial-scale=1'>" +
                "<form autocomplete=off><input type=text placeholder=Sample " +
                "style='position:fixed;left:0;top:0;width:100%;height:100%'></form>");
        CountDownLatch drawn = new CountDownLatch(1);
        onUi(scenario, activity -> webView(activity).postVisualStateCallback(1, new WebView.VisualStateCallback() {
            @Override public void onComplete(long id) { drawn.countDown(); }
        }));
        assertTrue("Form rendered", drawn.await(PAGE_TIMEOUT_MS, TimeUnit.MILLISECONDS));
        onUi(scenario, activity -> {
            WebView view = webView(activity);
            long down = SystemClock.uptimeMillis();
            for (int action : new int[] { MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP }) {
                MotionEvent tap = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                        view.getWidth() / 2f, view.getHeight() / 2f, 0);
                try { view.dispatchTouchEvent(tap); } finally { tap.recycle(); }
            }
        });
        awaitUi(scenario, "active connection to the empty input", PAGE_TIMEOUT_MS, activity -> {
            android.view.inputmethod.InputMethodManager ime = activity.getSystemService(
                    android.view.inputmethod.InputMethodManager.class);
            WebView view = webView(activity);
            return view.hasFocus() && view.hasWindowFocus() && ime.isActive(view) && ime.isAcceptingText();
        });
    }

    @Test public void systemAssistanceSwitchSurvivesRelaunchAndIgnoresCancelledSheet() throws Exception {
        for (int launch = 0; launch < 3; launch++) {
            boolean enabled = launch == 1;
            boolean toggle = launch < 2;
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitDefaultHome(scenario);
                onUi(scenario, activity -> {
                    invoke(activity, "showBuiltInModules", new Class<?>[0]);
                    View entry = (View) panelLabel(activity, R.string.settings_modules_autofill).getParent().getParent();
                    clickSetting(activity, R.string.settings_modules_autofill);
                    panelLabel(activity, enabled ? R.string.settings_modules_autofill_page : R.string.settings_value_off);
                    assertRequestDisabled(activity);
                    View switchRow = assistanceSwitchRow(activity, enabled);
                    if (toggle) {
                        assertTrue(switchRow.performClick());
                    } else {
                        activity.onBackPressed();
                        panelLabel(activity, R.string.settings_modules_home_html);
                        // Late clicks must neither undo cancellation nor reopen the old sheet.
                        View modules = activePanel(activity);
                        switchRow.performClick();
                        assertSame(modules, activePanel(activity));
                        entry.performClick();
                        assertSame(modules, activePanel(activity));
                    }
                    assertEquals(toggle ? !enabled : enabled, preferences.getBoolean("system_autofill_enabled", true));
                });
            }
        }
    }

    @Test public void systemAssistanceRetiresSheetAcrossSameUrlTabs() throws Exception {
        assertTrue(preferences.edit().putBoolean("system_autofill_enabled", true)
                .putString("performance_mode", "performance").commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            String url = "https://fixture.invalid/";
            loadAssistanceFixture(scenario, url, "<p>Other tab</p>");
            onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
            awaitDefaultHome(scenario);
            focusEmptyAssistanceFixture(scenario);
            onUi(scenario, activity -> {
                WebView target = webView(activity);
                long sequence = (Long) field(activity, "navigationSequence");
                Class<?>[] signature = { WebView.class, String.class, long.class };
                invoke(activity, "showBuiltInModules", new Class<?>[0]);
                clickSetting(activity, R.string.settings_modules_autofill);
                View sheet = activePanel(activity);
                assertTrue(sheet.isAttachedToWindow());
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, target.getImportantForAccessibility());
                panelLabel(activity, R.string.settings_modules_autofill_request);
                // Force a foreground change while the sheet is open; never invoke the request.
                invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
                assertNotSame(target, webView(activity));
                assertFalse("Old assistance sheet still attached", sheet.isAttachedToWindow());
                assertEquals(url, currentPageUrl(activity));
                assertEquals(SystemAutofillPolicy.Status.NEED_PAGE, invoke(activity, "systemAutofillStatus",
                        signature, target, url, sequence));
                invoke(activity, "switchTab", new Class<?>[] { int.class }, 1);
                if (((DeviceProfile) field(activity, "deviceProfile")).hotWebViewLimit("performance") > 1) {
                    assertSame(target, webView(activity));
                    assertEquals(url, currentPageUrl(activity));
                    assertEquals(url, target.getUrl());
                }
                assertEquals(SystemAutofillPolicy.Status.NEED_PAGE, invoke(activity, "systemAutofillStatus",
                        signature, target, url, sequence));
                assertFalse(((OverlayController) field(activity, "overlays")).isShowing());
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO, webView(activity).getImportantForAccessibility());
                assertTrue(preferences.getBoolean("system_autofill_enabled", false));
            });
        }
    }

    @Test public void systemAssistanceRetiresOnSameDocumentRouteChanges() throws Exception {
        assertTrue(preferences.edit().putBoolean("system_autofill_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            focusEmptyAssistanceFixture(scenario);
            String url = "https://fixture.invalid/";
            AtomicReference<Long> sequence = new AtomicReference<>();
            onUi(scenario, activity -> sequence.set((Long) field(activity, "navigationSequence")));
            assertEquals("true", evaluate(scenario, "window.routeMarker = true"));
            // Open a fresh sheet on both legs. The provider may keep getUrl() at the base URL.
            for (boolean returning : new boolean[] { false, true }) {
                AtomicReference<View> sheet = new AtomicReference<>();
                onUi(scenario, activity -> {
                    invoke(activity, "showBuiltInModules", new Class<?>[0]);
                    clickSetting(activity, R.string.settings_modules_autofill);
                    panelLabel(activity, R.string.settings_modules_autofill_request);
                    sheet.set(activePanel(activity));
                    assertTrue(sheet.get().isAttachedToWindow());
                    assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                            webView(activity).getImportantForAccessibility());
                });
                String route = returning ? url : url + "?step=two";
                assertEquals("true", evaluate(scenario, returning
                        ? "history.replaceState(null,'','/');window.routeMarker && location.search===''"
                        : "history.pushState(null,'','?step=two');window.routeMarker && location.search==='?step=two'"));
                awaitUi(scenario, "assistance route " + route, PAGE_TIMEOUT_MS,
                        activity -> route.equals(currentPageUrl(activity)));
                onUi(scenario, activity -> {
                    assertEquals(sequence.get(), field(activity, "navigationSequence"));
                    assertFalse("Old assistance sheet survived " + route, sheet.get().isAttachedToWindow());
                    assertFalse((Boolean) field(activity, "systemAutofillSheetOpen"));
                    assertFalse(((OverlayController) field(activity, "overlays")).isShowing());
                    assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO, webView(activity).getImportantForAccessibility());
                });
            }
            onUi(scenario, activity -> {
                assertTrue(((View) field(activity, "addressBar")).requestFocus());
                invoke(activity, "showBuiltInModules", new Class<?>[0]);
                clickSetting(activity, R.string.settings_modules_autofill);
                panelLabel(activity, R.string.settings_modules_autofill_focus);
                assertFalse(((View) panelLabel(activity, R.string.settings_modules_autofill_request)
                        .getParent().getParent()).isClickable());
                activity.onBackPressed();
                panelLabel(activity, R.string.settings_modules_home_html);
                assertTrue(preferences.getBoolean("system_autofill_enabled", false));
            });
        }
    }

    @Test public void systemAssistanceRetiresAfterSameTabReload() throws Exception {
        assertTrue(preferences.edit().putBoolean("system_autofill_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            String url = "https://fixture.invalid/";
            loadAssistanceFixture(scenario, url, "<form><input type=text placeholder=Sample></form>");
            focusEmptyAssistanceFixture(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "showBuiltInModules", new Class<?>[0]);
                clickSetting(activity, R.string.settings_modules_autofill);
                assertTrue(((OverlayController) field(activity, "overlays")).isShowing());
                WebView target = webView(activity);
                invoke(activity, "reloadWebView", new Class<?>[] { WebView.class }, target);
            });
            awaitUi(scenario, "same-tab assistance reload", PAGE_TIMEOUT_MS, activity ->
                    url.equals(webView(activity).getUrl()) && webView(activity).getProgress() == 100 &&
                            Boolean.TRUE.equals(field(activity, "pageFinished")) &&
                            !((OverlayController) field(activity, "overlays")).isShowing());
            onUi(scenario, activity -> {
                assertFalse((Boolean) field(activity, "systemAutofillSheetOpen"));
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO, webView(activity).getImportantForAccessibility());
                assertEquals(SystemAutofillPolicy.Status.NEED_FOCUS, invoke(activity, "systemAutofillStatus",
                        new Class<?>[] { WebView.class, String.class, long.class }, webView(activity), url,
                        field(activity, "navigationSequence")));
            });
        }
    }

    @SdkSuppress(minSdkVersion = 29)
    @Test public void systemAssistanceRetiresWhenPageActivityLeavesForeground() throws Exception {
        assertTrue(preferences.edit().putBoolean("system_autofill_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            loadAssistanceFixture(scenario, "https://fixture.invalid/", "<form><input type=text placeholder=Sample></form>");
            focusEmptyAssistanceFixture(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "showBuiltInModules", new Class<?>[0]);
                clickSetting(activity, R.string.settings_modules_autofill);
                assertTrue(((OverlayController) field(activity, "overlays")).isShowing());
            });
            withPrivateWindow(scenario, () -> onUi(scenario, activity -> {
                assertFalse("Assistance sheet survived backgrounding", ((OverlayController) field(activity, "overlays")).isShowing());
                assertFalse((Boolean) field(activity, "systemAutofillSheetOpen"));
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO, webView(activity).getImportantForAccessibility());
            }));
            assertTrue(preferences.getBoolean("system_autofill_enabled", false));
        }
    }
    @Test public void systemAssistanceReflectsServiceOnFocusedLocalForm() throws Exception {
        assertTrue(preferences.edit().putBoolean("system_autofill_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            focusEmptyAssistanceFixture(scenario);
            onUi(scenario, activity -> invoke(activity, "showBrowserSettings", new Class<?>[0]));
            onUi(scenario, activity -> clickSetting(activity, R.string.settings_modules_title));
            onUi(scenario, activity -> clickSetting(activity, R.string.settings_modules_autofill));
            onUi(scenario, activity -> {
                android.view.autofill.AutofillManager manager = activity.getSystemService(
                        android.view.autofill.AutofillManager.class);
                int expected = manager == null || !manager.isAutofillSupported()
                        ? R.string.settings_modules_autofill_unavailable : manager.isEnabled()
                        ? R.string.settings_modules_autofill_ready : R.string.settings_modules_autofill_service;
                panelLabel(activity, expected);
                Bundle report = new Bundle();
                report.putString(android.app.Instrumentation.REPORT_KEY_STREAMRESULT,
                        "Focused form status: " + activity.getResources().getResourceEntryName(expected) + "\n");
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendStatus(2, report);
                View request = panelLabel(activity, R.string.settings_modules_autofill_request);
                View row = (View) request.getParent().getParent();
                assertEquals(expected == R.string.settings_modules_autofill_ready, row.isClickable());
                // Never click the request, even if Android has an enabled service.
                activity.onBackPressed();
                panelLabel(activity, R.string.settings_modules_home_html);
                assertTrue(preferences.getBoolean("system_autofill_enabled", false));
            });
        }
    }

    @SdkSuppress(minSdkVersion = 29)
    @Test public void systemAssistanceRejectsBackgroundPageDuringPrivateWindow() throws Exception {
        assertTrue(preferences.edit().putBoolean("system_autofill_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            String url = "https://fixture.invalid/";
            loadAssistanceFixture(scenario, url, "<p>Local page</p>");
            Class<?>[] signature = { WebView.class, String.class, long.class };
            onUi(scenario, activity -> assertEquals(SystemAutofillPolicy.Status.NEED_FOCUS,
                    invoke(activity, "systemAutofillStatus", signature, webView(activity), url,
                            field(activity, "navigationSequence"))));
            withPrivateWindow(scenario, () -> onUi(scenario, activity ->
                    assertEquals(SystemAutofillPolicy.Status.NEED_PAGE, invoke(activity, "systemAutofillStatus",
                            signature, webView(activity), url, field(activity, "navigationSequence")))));
            awaitUi(scenario, "return to ordinary page", PAGE_TIMEOUT_MS,
                    activity -> url.equals(currentPageUrl(activity)));
            onUi(scenario, activity -> assertEquals(SystemAutofillPolicy.Status.NEED_FOCUS,
                    invoke(activity, "systemAutofillStatus", signature, webView(activity), url,
                            field(activity, "navigationSequence"))));
            assertTrue(preferences.getBoolean("system_autofill_enabled", false));
        }
    }

    private interface PrivateWindowCheck { void run() throws Exception; }

    private static void withPrivateWindow(ActivityScenario<MainActivity> scenario, PrivateWindowCheck check)
            throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ComponentName privateWindow = new ComponentName(context, PrivateActivity.class);
        String process = context.getPackageManager().getActivityInfo(privateWindow, 0).processName;
        assertEquals(context.getPackageName() + ":private", process);
        ActivityManager manager = context.getSystemService(ActivityManager.class);
        assertNull(privateTask(manager, privateWindow));
        try {
            onUi(scenario, activity -> invoke(activity, "openPrivateWindow", new Class<?>[0]));
            awaitUi(scenario, "private process in foreground", STARTUP_TIMEOUT_MS, activity -> {
                if (Boolean.TRUE.equals(field(activity, "activityResumed")) ||
                        privateTask(manager, privateWindow) == null) return false;
                List<ActivityManager.RunningAppProcessInfo> processes = manager.getRunningAppProcesses();
                if (processes == null) return false;
                for (ActivityManager.RunningAppProcessInfo info : processes) {
                    if (process.equals(info.processName) && info.pid != android.os.Process.myPid() &&
                            info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return true;
                }
                return false;
            });
            check.run();
        } finally {
            ActivityManager.AppTask task = privateTask(manager, privateWindow);
            if (task != null) task.finishAndRemoveTask();
        }
        awaitUi(scenario, "return to ordinary window", PAGE_TIMEOUT_MS, activity ->
                Boolean.TRUE.equals(field(activity, "activityResumed")) && privateTask(manager, privateWindow) == null);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void privateWindowUsesDefaultHomeInsteadOfLocalHtmlOrConfiguredUrl() throws Exception {
        try (LocalPages pages = new LocalPages()) {
            String home = pages.url("/one");
            assertTrue(preferences.edit().putString("home_custom_url", home)
                    .putString("home_custom_html", LOCAL_HTML_FIXTURE).putLong("home_custom_html_version", 1L)
                    .putBoolean("home_custom_html_enabled", true).commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitCustomFrame(scenario);
                awaitHomeLabels(false);
                withPrivateWindow(scenario, () -> awaitHomeLabels(true));
                awaitCustomFrame(scenario);
                awaitHomeLabels(false);
                assertEquals(0, pages.homeRequests.get());
            }
            assertTrue(preferences.edit().putString("home_open_mode", "custom_url").commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitPage(scenario, home, "Median fixture one");
                int ordinaryRequests = pages.homeRequests.get();
                assertTrue(ordinaryRequests > 0);
                withPrivateWindow(scenario, () -> awaitHomeLabels(true));
                awaitPage(scenario, home, "Median fixture one");
                assertEquals(ordinaryRequests, pages.homeRequests.get());
                assertTrue(preferences.getBoolean("home_custom_html_enabled", false));
                assertEquals("custom_url", preferences.getString("home_open_mode", ""));
            }
            pages.assertHealthy();
        }
    }

    // The private WebView is in another process. Match only fixed accessibility labels in
    // our own window; never dump the tree or add a cross-process hook to the browser.
    private static void awaitHomeLabels(boolean privateWindow) {
        Context context = ApplicationProvider.getApplicationContext();
        UiAutomation automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        long deadline = SystemClock.elapsedRealtime() + STARTUP_TIMEOUT_MS;
        do {
            AccessibilityNodeInfo root = automation.getRootInActiveWindow();
            if (root != null) {
                try {
                    if (context.getPackageName().equals(String.valueOf(root.getPackageName()))) {
                        HomeLabels labels = new HomeLabels();
                        labels.visit(root, context.getString(R.string.private_a11y_home));
                        if (privateWindow && labels.privateHome && labels.baidu && labels.bing) {
                            assertFalse(labels.localFixture);
                            return;
                        }
                        if (!privateWindow && !labels.privateHome && labels.localFixture) return;
                    }
                } finally {
                    root.recycle();
                }
            }
            SystemClock.sleep(150L);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Missing " + (privateWindow ? "private default home" : "local fixture") + " labels");
    }

    // Some WebView providers do not support findAccessibilityNodeInfosByText on virtual nodes.
    private static final class HomeLabels {
        boolean privateHome, baidu, bing, localFixture;

        void visit(AccessibilityNodeInfo node, String homeLabel) {
            if (node.isEditable() || node.isPassword()) return;
            privateHome |= android.text.TextUtils.equals(homeLabel, node.getContentDescription());
            baidu |= matches(node, "百度");
            bing |= matches(node, "Bing");
            localFixture |= matches(node, "Local fixture");
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child == null) continue;
                try {
                    if (android.text.TextUtils.equals(node.getPackageName(), child.getPackageName()))
                        visit(child, homeLabel);
                }
                finally { child.recycle(); }
            }
        }

        private static boolean matches(AccessibilityNodeInfo node, String label) {
            return String.valueOf(node.getText()).contains(label) ||
                    String.valueOf(node.getContentDescription()).contains(label);
        }
    }

    private static ActivityManager.AppTask privateTask(ActivityManager manager, ComponentName privateWindow) {
        for (ActivityManager.AppTask task : manager.getAppTasks()) {
            if (privateWindow.equals(task.getTaskInfo().baseActivity)) return task;
        }
        return null;
    }

    @Test public void invalidSavedHomeCannotBeActivatedFromModules() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_url", "file:///invalid.html").commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "showBuiltInModules", new Class<?>[0]);
                assertNotNull(panelLabel(activity, R.string.settings_modules_invalid));
                clickSetting(activity, R.string.settings_modules_home_url);
                View row = (View) panelLabel(activity, R.string.settings_modules_url_enable).getParent();
                assertFalse(row.isClickable());
                assertFalse(row.performClick());
                assertEquals(HOME, invoke(activity, "configuredHomeUrl", new Class<?>[0]));
                activity.onBackPressed();
                assertNotNull(panelLabel(activity, R.string.settings_modules_home_html));
            });
        }
    }

    private static final String LOCAL_HTML_FIXTURE = localHtmlFixture(1);

    private static String localHtmlFixture(int version) {
        return "<p>Local fixture</p><script>window.onmessage=function(e){" +
                "if(e.source===parent && e.data==='fixture-ping')parent.postMessage('fixture-ready-" +
                version + "','*')}</script>";
    }

    private static String fullSizeLocalHtml() {
        // Keep the reply script at the end, so truncating the multibyte fixture breaks the reply.
        String tail = "-->" + localHtmlFixture(2);
        StringBuilder html = new StringBuilder("<!--");
        int remaining = 65_536 - html.length() - tail.getBytes(StandardCharsets.UTF_8).length;
        for (int i = 0; i < remaining / 3; i++) html.append('中');
        for (int i = 0; i < remaining % 3; i++) html.append('x');
        return html.append(tail).toString();
    }

    private void assertSavedHtml(String markup, boolean enabled, long version) {
        assertEquals(markup, preferences.getString("home_custom_html", ""));
        assertEquals(enabled, preferences.getBoolean("home_custom_html_enabled", !enabled));
        assertEquals(version, preferences.getLong("home_custom_html_version", 0L));
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlEditorDiscardsDraftOnBackAndRecreationBeforeSaving() throws Exception {
        String draft = localHtmlFixture(3);
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            View editor = editSavedHomeHtml(scenario, draft);
            withPrivateWindow(scenario, () -> assertSavedHtml(LOCAL_HTML_FIXTURE, true, 1L));
            dismissEditorKeyboard(scenario, editor);
            withHomeDialog(scenario, R.string.settings_home_dialog_custom_html, root -> {
                assertSame(editor, root);
                assertEquals(draft, findPanelText(root, null).getText().toString());
            });
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                    .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            leaveHtmlSettings(scenario);
            assertSavedHtml(LOCAL_HTML_FIXTURE, true, 1L);
            awaitCustomFrame(scenario);

            recreateWithOpenEditor(scenario, editSavedHomeHtml(scenario, draft));
            assertSavedHtml(LOCAL_HTML_FIXTURE, true, 1L);
            awaitCustomFrame(scenario);
            selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
            leaveHtmlSettings(scenario);
            assertSavedHtml(LOCAL_HTML_FIXTURE, false, 1L);
            awaitDefaultHome(scenario);

            editSavedHomeHtml(scenario, localHtmlFixture(2));
            withHomeDialog(scenario, R.string.settings_home_dialog_custom_html,
                    root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
            leaveHtmlSettings(scenario);
            awaitCustomFrame(scenario, 2);
            assertSavedHtml(localHtmlFixture(2), true, 2L);
        }
    }

    private static View editSavedHomeHtml(ActivityScenario<MainActivity> scenario, String draft) throws Exception {
        onUi(scenario, activity -> {
            assertTrue(activity.hasWindowFocus());
            assertFalse(((OverlayController) field(activity, "overlays")).isShowing());
            invoke(activity, "showBrowserSettings", new Class<?>[0]);
            clickSetting(activity, R.string.settings_modules_title);
            clickSetting(activity, R.string.settings_modules_home_html);
        });
        selectHomeDialogItem(scenario, R.string.settings_home_dialog_full_html, R.string.settings_home_action_edit_html);
        AtomicReference<View> editor = new AtomicReference<>();
        withHomeDialog(scenario, R.string.settings_home_dialog_custom_html, root -> {
            EditText input = (EditText) findPanelText(root, null);
            assertNotNull(input);
            assertEquals(LOCAL_HTML_FIXTURE, input.getText().toString());
            input.setText(draft);
            editor.set(root);
        });
        return editor.get();
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlEditorHonorsUtf8LimitAndCancelWithActiveUrl() throws Exception {
        String exact = fullSizeLocalHtml();
        String over = exact + "!";
        assertEquals(65_536, exact.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(65_537, over.getBytes(StandardCharsets.UTF_8).length);
        try (LocalPages pages = new LocalPages()) {
            String home = pages.url("/one");
            assertTrue(preferences.edit().putString("home_custom_url", home)
                    .putString("home_open_mode", "custom_url").putString("home_custom_html", LOCAL_HTML_FIXTURE)
                    .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", false).commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitPage(scenario, home, "Median fixture one");
                selectHtmlAction(scenario, R.string.settings_home_action_edit_html);
                withHomeDialog(scenario, R.string.settings_home_dialog_custom_html, root -> {
                    EditText input = (EditText) findPanelText(root, null);
                    input.setText(over);
                    assertTrue(root.findViewById(android.R.id.button1).performClick());
                });
                // Reacquire the focused dialog on a later UI turn rather than checking a stale View.
                withHomeDialog(scenario, R.string.settings_home_dialog_custom_html, root -> {
                    assertEquals(over, ((EditText) findPanelText(root, null)).getText().toString());
                    assertSavedHtml(LOCAL_HTML_FIXTURE, false, 1L);
                    assertTrue(root.findViewById(android.R.id.button2).performClick());
                });
                leaveHtmlSettings(scenario);
                assertSavedHtml(LOCAL_HTML_FIXTURE, false, 1L);
                assertEquals("custom_url", preferences.getString("home_open_mode", ""));
                selectHtmlAction(scenario, R.string.settings_home_action_edit_html);
                withHomeDialog(scenario, R.string.settings_home_dialog_custom_html, root -> {
                    EditText input = (EditText) findPanelText(root, null);
                    assertEquals(LOCAL_HTML_FIXTURE, input.getText().toString());
                    input.setText(exact);
                    assertTrue(root.findViewById(android.R.id.button1).performClick());
                });
                leaveHtmlSettings(scenario);
                assertSavedHtml(exact, true, 2L);
                awaitPage(scenario, home, "Median fixture one");
            }
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitPage(scenario, home, "Median fixture one");
                onUi(scenario, activity -> {
                    invoke(activity, "showBuiltInModules", new Class<?>[0]);
                    clickSetting(activity, R.string.settings_modules_home_url);
                    clickSetting(activity, R.string.settings_modules_url_disable);
                });
                leaveHtmlSettings(scenario);
                onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
                awaitCustomFrame(scenario, 2);
                assertSavedHtml(exact, true, 2L);
                assertEquals(home, preferences.getString("home_custom_url", ""));
            }
            pages.assertHealthy();
        }
    }

    private void checkNoHtmlUndo(ActivityScenario<MainActivity> scenario) throws Exception {
        assertFalse(preferences.contains("home_appearance_undo"));
        onUi(scenario, activity -> {
            invoke(activity, "showHomeCustomization", new Class<?>[0]);
            String[] labels = activity.getString(R.string.settings_home_undo_unavailable).split("\n");
            View row = findPanelText(activePanel(activity), labels[0]);
            assertNotNull(row);
            assertNotNull(findPanelText(activePanel(activity), labels[1]));
            while (!row.isClickable() && row.getParent() instanceof View) row = (View) row.getParent();
            assertTrue(row.performClick());
        });
        awaitUi(scenario, "appearance panel reopened after empty undo", PAGE_TIMEOUT_MS, activity -> {
            OverlayController overlays = (OverlayController) field(activity, "overlays");
            return overlays.isShowing() && !overlays.isDismissing() && findPanelText(activePanel(activity),
                    activity.getString(R.string.settings_home_undo_unavailable).split("\n")[1]) != null;
        });
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlEditAndDeleteInvalidateAppearanceUndo() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
            leaveHtmlSettings(scenario);
            awaitDefaultHome(scenario);
            assertTrue(preferences.contains("home_appearance_undo"));
            replaceLocalHtml(scenario);
            leaveHtmlSettings(scenario);
            checkNoHtmlUndo(scenario);
            assertSavedHtml(localHtmlFixture(2), true, 2L);
            awaitCustomFrame(scenario, 2);
        }
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario, 2);
            selectHtmlAction(scenario, R.string.settings_home_action_delete_html);
            withHomeDialog(scenario, R.string.settings_home_dialog_delete_custom_home,
                    root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
            leaveHtmlSettings(scenario);
            checkNoHtmlUndo(scenario);
            assertFalse(preferences.contains("home_custom_html"));
            assertFalse(preferences.contains("home_custom_html_enabled"));
            assertFalse(preferences.contains("home_custom_html_version"));
            awaitDefaultHome(scenario);
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void restoredHtmlAtSameVersionReplacesBothLiveHomesAndClearsUndo() throws Exception {
        useSyntheticSettings(ThemeMode.LIGHT);
        assertTrue(preferences.edit().putString("performance_mode", "performance")
                .putString("home_custom_html", LOCAL_HTML_FIXTURE).putLong("home_custom_html_version", 1L).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            MainActivity target = readyActivity(scenario);
            // Enabling through Modules creates a real undo that would disable another v1 document.
            selectHtmlAction(scenario, R.string.settings_home_action_enable_html);
            leaveHtmlSettings(scenario);
            awaitCustomFrame(scenario);
            AtomicReference<WebView> background = new AtomicReference<>();
            AtomicReference<WebView> foreground = new AtomicReference<>();
            onUi(scenario, activity -> {
                background.set(webView(activity));
                invoke(activity, "newTab", new Class<?>[0]);
            });
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> {
                foreground.set(webView(activity));
                assertEquals(2, tabs(activity).size());
                assertNotSame(background.get(), foreground.get());
                DeviceProfile profile = (DeviceProfile) field(activity, "deviceProfile");
                if (profile.hotWebViewLimit("performance") > 1) {
                    assertSame(background.get(), tabField(tabs(activity).get(0), "liveView"));
                    assertTrue(((Set<?>) field(activity, "customHomeViews")).contains(background.get()));
                }
            });
            assertFalse(preferences.getString("home_appearance_undo", "").isEmpty());
            JSONObject settings = (JSONObject) invoke(target, "settingsSnapshot", new Class<?>[0]);
            assertTrue(settings.getBoolean("homeCustomHtmlEnabled"));
            assertEquals(1L, settings.getLong("homeCustomHtmlVersion"));
            assertTrue(LOCAL_HTML_FIXTURE.equals(settings.getString("homeCustomHtml")));
            // Only the body changes. The wrapper and /home-custom?v=1 cannot identify which HTML ran.
            String replacement = localHtmlFixture(2);
            restoreSettings(scenario, target, settings.put("homeCustomHtml", replacement));
            assertFalse(preferences.contains("home_appearance_undo"));
            assertSavedHtml(replacement, true, 1L);
            awaitCustomFrame(scenario, 1, 2);
            AtomicReference<WebView> restored = new AtomicReference<>();
            onUi(scenario, activity -> {
                assertEquals(1, tabs(activity).size());
                restored.set(webView(activity));
                for (WebView old : new WebView[] { background.get(), foreground.get() }) {
                    assertNotSame(old, restored.get());
                    assertNull(old.getParent());
                    assertHomeReleased(activity, old);
                }
                invoke(activity, "newTab", new Class<?>[0]);
                assertEquals(2, tabs(activity).size());
                assertNotSame(restored.get(), webView(activity));
            });
            awaitCustomFrame(scenario, 1, 2);
            selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
            leaveHtmlSettings(scenario);
            awaitDefaultHome(scenario);
            assertSavedHtml(replacement, false, 1L);
            onUi(scenario, activity -> {
                assertRetiredHome(activity, restored.get());
                invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
            });
            awaitDefaultHome(scenario);
            awaitTrustedHome(scenario);
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlSurvivesRelaunchAndRetiresOnEveryTab() throws Exception {
        String markup = LOCAL_HTML_FIXTURE;
        assertTrue(preferences.edit().remove("home_custom_url").remove("home_custom_html")
                .remove("home_custom_html_version").putString("performance_mode", "performance").commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            openHtmlModule(scenario);
            withHomeDialog(scenario, R.string.settings_home_dialog_custom_html, root -> {
                EditText input = (EditText) findPanelText(root, null);
                assertNotNull(input);
                input.setText(markup);
                assertTrue(root.findViewById(android.R.id.button1).performClick());
            });
            awaitCustomFrame(scenario);
            assertEquals(1L, preferences.getLong("home_custom_html_version", 0));
        }
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> {
                invoke(activity, "verifyTrustedHome", new Class<?>[] { WebView.class }, webView(activity));
                invoke(activity, "verifyTrustedHome", new Class<?>[] { WebView.class }, webView(activity));
            });
            awaitCustomFrame(scenario);
            assertEquals("true", evaluate(scenario, "document.querySelectorAll('iframe.custom-home').length===1 && " +
                    "!document.querySelector('template#custom-home-frame')"));
            AtomicReference<WebView> original = new AtomicReference<>();
            onUi(scenario, activity -> {
                original.set(webView(activity));
                invoke(activity, "newTab", new Class<?>[0]);
            });
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> {
                DeviceProfile profile = (DeviceProfile) field(activity, "deviceProfile");
                if (profile.hotWebViewLimit("performance") > 1) {
                    assertSame(original.get(), tabField(tabs(activity).get(0), "liveView"));
                    assertTrue(((Set<?>) field(activity, "customHomeViews")).contains(original.get()));
                }
            });
            selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
            awaitDefaultHome(scenario);
            leaveHtmlSettings(scenario);
            assertEquals(markup, preferences.getString("home_custom_html", ""));
            assertFalse(preferences.getBoolean("home_custom_html_enabled", true));
            onUi(scenario, activity -> {
                assertRetiredHome(activity, original.get());
                invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
            });
            awaitDefaultHome(scenario);
            awaitTrustedHome(scenario);
            awaitUi(scenario, "no earlier page behind restored home", PAGE_TIMEOUT_MS,
                    activity -> !((View) field(activity, "backButton")).isEnabled());
            pressBrowserBack(scenario);
            awaitUi(scenario, "closing tab instead of restoring retired home", PAGE_TIMEOUT_MS,
                    activity -> tabs(activity).size() == 1);
            awaitDefaultHome(scenario);
        }
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            selectHtmlAction(scenario, R.string.settings_home_action_enable_html);
            awaitCustomFrame(scenario);
            selectHtmlAction(scenario, R.string.settings_home_action_delete_html);
            withHomeDialog(scenario, R.string.settings_home_dialog_delete_custom_home,
                    root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
            awaitDefaultHome(scenario);
            assertFalse(preferences.contains("home_custom_html"));
            assertFalse(preferences.contains("home_custom_html_version"));
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlReplacementRetiresBackgroundFrameButKeepsNetworkTab() throws Exception {
        assertTrue(preferences.edit().putString("performance_mode", "performance")
                .putString("home_custom_html", LOCAL_HTML_FIXTURE).putLong("home_custom_html_version", 1L)
                .putBoolean("home_custom_html_enabled", true).commit());
        AtomicReference<WebView> original = new AtomicReference<>();
        AtomicReference<WebView> network = new AtomicReference<>();
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> {
                original.set(webView(activity));
                invoke(activity, "newTab", new Class<?>[0]);
            });
            awaitCustomFrame(scenario);
            String page = pages.url("/two");
            onUi(scenario, activity -> {
                network.set(webView(activity));
                invoke(activity, "loadInput", new Class<?>[] { String.class }, page);
            });
            awaitPage(scenario, page, "Median fixture two");
            replaceLocalHtml(scenario);
            onUi(scenario, activity -> {
                assertRetiredHome(activity, original.get());
                assertSame(network.get(), webView(activity));
                assertEquals(page, currentPageUrl(activity));
                invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
            });
            awaitCustomFrame(scenario, 2);
            selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
            awaitDefaultHome(scenario);
            onUi(scenario, activity -> {
                DeviceProfile profile = (DeviceProfile) field(activity, "deviceProfile");
                if (profile.hotWebViewLimit("performance") > 1) {
                    assertSame(network.get(), tabField(tabs(activity).get(1), "liveView"));
                }
                invoke(activity, "switchTab", new Class<?>[] { int.class }, 1);
            });
            awaitPage(scenario, page, "Median fixture two");
            pages.assertHealthy();
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void coldHomeUsesEditedHtmlAfterCompleteTrim() throws Exception {
        configureTrimFixture("standard");
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            WebView original = backgroundHomeWithHistory(scenario, pages);
            String page = pages.url("/two");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, page));
            awaitPage(scenario, page, "Median fixture two");
            evaluate(scenario, "window.trimMarker=true");
            AtomicReference<WebView> network = new AtomicReference<>();
            onUi(scenario, activity -> {
                network.set(webView(activity));
                // Moderate pressure freezes the tab but keeps its history. Complete pressure
                // must discard that existing Bundle even though the renderer is already gone.
                activity.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_MODERATE);
                assertRetiredHome(activity, original);
                assertNotNull(tabField(tabs(activity).get(0), "state"));
                activity.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE);
                assertTrimmedHome(activity, original, network.get());
            });
            replaceLocalHtml(scenario);
            leaveHtmlSettings(scenario);
            awaitPage(scenario, page, "Median fixture two");
            assertEquals("true", evaluate(scenario, "window.trimMarker===true"));
            onUi(scenario, activity -> {
                assertTrimmedHome(activity, original, network.get());
                invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
            });
            awaitCustomFrame(scenario, 2);
            onUi(scenario, activity -> {
                assertNotSame(original, webView(activity));
                assertFalse(webView(activity).canGoBack());
            });
            // The old /one entry was discarded. Back must close this tab, not replay it.
            pressBrowserBack(scenario);
            awaitPage(scenario, page, "Median fixture two");
            onUi(scenario, activity -> assertEquals(1, tabs(activity).size()));
            pressBrowserBack(scenario);
            awaitCustomFrame(scenario, 2);
            pages.assertHealthy();
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void backgroundHomeUsesDefaultShortcutsAfterCriticalTrimAndDisable() throws Exception {
        configureTrimFixture("performance");
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            WebView original = backgroundHomeWithHistory(scenario, pages);
            String bookmark = pages.url("/two");
            onUi(scenario, activity -> {
                WebView foreground = webView(activity);
                DeviceProfile profile = (DeviceProfile) field(activity, "deviceProfile");
                if (profile.hotWebViewLimit("performance") > 1) {
                    assertSame(original, tabField(tabs(activity).get(0), "liveView"));
                }
                activity.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL);
                assertTrimmedHome(activity, original, foreground);
                assertNotNull(((BrowserDataStore) field(activity, "dataStore")).addBookmark("Local fixture", bookmark));
            });
            try {
                awaitCustomFrame(scenario);
                selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
                awaitDefaultHome(scenario);
                leaveHtmlSettings(scenario);
                onUi(scenario, activity -> invoke(activity, "switchTab", new Class<?>[] { int.class }, 0));
                awaitDefaultHome(scenario);
                awaitTrustedHome(scenario);
                onUi(scenario, activity -> {
                    assertEquals(0, field(activity, "currentTabIndex"));
                    assertNotSame(original, webView(activity));
                    assertFalse(webView(activity).canGoBack());
                });
                String shortcut = shortcutSelector(bookmark);
                assertEquals("true", evaluate(scenario, "!!" + shortcut));
                evaluate(scenario, shortcut + ".click()");
                awaitPage(scenario, bookmark, "Median fixture two");
                pressBrowserBack(scenario);
                awaitDefaultHome(scenario);
                awaitTrustedHome(scenario);
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(bookmark));
            }
        }
    }

    private void configureTrimFixture(String mode) {
        assertTrue(preferences.edit().putString("performance_mode", mode).putBoolean("home_show_shortcuts", true)
                .putString("home_custom_html", LOCAL_HTML_FIXTURE).putLong("home_custom_html_version", 1L)
                .putBoolean("home_custom_html_enabled", true).commit());
    }

    private static WebView backgroundHomeWithHistory(ActivityScenario<MainActivity> scenario, LocalPages pages)
            throws Exception {
        awaitBrowserReady(scenario);
        awaitCustomFrame(scenario);
        String earlier = pages.url("/one");
        onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier));
        awaitPage(scenario, earlier, "Median fixture one");
        onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
        awaitCustomFrame(scenario);
        AtomicReference<WebView> original = new AtomicReference<>();
        onUi(scenario, activity -> {
            original.set(webView(activity));
            assertTrue(original.get().canGoBack());
            invoke(activity, "newTab", new Class<?>[0]);
        });
        awaitCustomFrame(scenario);
        return original.get();
    }

    private static void assertTrimmedHome(MainActivity activity, WebView original, WebView foreground) throws Exception {
        assertRetiredHome(activity, original);
        assertNull("Cold history retained", tabField(tabs(activity).get(0), "state"));
        assertEquals(1, field(activity, "currentTabIndex"));
        assertSame(foreground, webView(activity));
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlDisablePreservesEarlierNetworkHistory() throws Exception {
        assertTrue(preferences.edit().putBoolean("home_show_shortcuts", true)
                .putString("performance_mode", "performance")
                .putString("home_custom_html", LOCAL_HTML_FIXTURE).putLong("home_custom_html_version", 1L)
                .putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            String page = pages.url("/one");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, page));
            awaitPage(scenario, page, "Median fixture one");
            onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
            awaitCustomFrame(scenario);
            String bookmark = pages.url("/two");
            onUi(scenario, activity -> assertNotNull(((BrowserDataStore) field(activity, "dataStore"))
                    .addBookmark("Local fixture", bookmark)));
            try {
                selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
                awaitDefaultHome(scenario);
                leaveHtmlSettings(scenario);
                onUi(scenario, activity -> invoke(activity, "switchTab", new Class<?>[] { int.class }, 0));
                awaitDefaultHome(scenario);
                awaitTrustedHome(scenario);
                onUi(scenario, activity -> {
                    assertTrue(webView(activity).canGoBack());
                    assertTrue(((View) field(activity, "backButton")).performClick());
                });
                awaitPage(scenario, page, "Median fixture one");
                onUi(scenario, activity -> {
                    assertTrue(webView(activity).canGoForward());
                    assertTrue(((View) field(activity, "forwardButton")).performClick());
                });
                awaitDefaultHome(scenario);
                awaitTrustedHome(scenario);
                String shortcut = shortcutSelector(bookmark);
                assertEquals("true", evaluate(scenario, "!!" + shortcut));
                evaluate(scenario, shortcut + ".click()");
                awaitPage(scenario, bookmark, "Median fixture two");
                pressBrowserBack(scenario);
                awaitDefaultHome(scenario);
                awaitTrustedHome(scenario);
                pressBrowserBack(scenario);
                awaitPage(scenario, page, "Median fixture one");
                // Branch instead of going forward. The old home slots no longer exist.
                onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, bookmark));
                awaitPage(scenario, bookmark, "Median fixture two");
                onUi(scenario, activity -> {
                    assertFalse(webView(activity).canGoForward());
                    assertEquals(-1, tabField(tabs(activity).get(0), "firstHomeSlot"));
                });
                pressBrowserBack(scenario);
                awaitPage(scenario, page, "Median fixture one");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(bookmark));
            }
        }
    }

    private void replaceLocalHtml(ActivityScenario<MainActivity> scenario) throws Exception {
        selectHtmlAction(scenario, R.string.settings_home_action_edit_html);
        withHomeDialog(scenario, R.string.settings_home_dialog_custom_html, root -> {
            ((EditText) findPanelText(root, null)).setText(localHtmlFixture(2));
            assertTrue(root.findViewById(android.R.id.button1).performClick());
        });
        awaitUi(scenario, "updated HTML", PAGE_TIMEOUT_MS, activity ->
                preferences.getLong("home_custom_html_version", 0L) == 2L);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlChangesWhileOnNetworkPageRefreshHistory() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            String earlier = pages.url("/two");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier));
            awaitPage(scenario, earlier, "Median fixture two");
            onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
            awaitCustomFrame(scenario);
            String page = pages.url("/one");
            for (boolean disable : new boolean[] { false, true }) {
                onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, page));
                awaitPage(scenario, page, "Median fixture one");
                if (disable) selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
                else replaceLocalHtml(scenario);
                leaveHtmlSettings(scenario);
                awaitPage(scenario, page, "Median fixture one");
                onUi(scenario, activity -> assertFalse(((Set<?>) field(activity, "trustedHomeViews"))
                        .contains(webView(activity))));
                pressBrowserBack(scenario);
                if (disable) {
                    awaitDefaultHome(scenario);
                    awaitTrustedHome(scenario);
                } else {
                    awaitCustomFrame(scenario, 2);
                }
            }
            pressBrowserBack(scenario);
            awaitPage(scenario, earlier, "Median fixture two");
            pages.assertHealthy();
        }
    }

    private static void visitTwoLocalHomes(ActivityScenario<MainActivity> scenario, String first, String second)
            throws Exception {
        awaitBrowserReady(scenario);
        awaitCustomFrame(scenario);
        onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, first));
        awaitPage(scenario, first, "Median fixture one");
        onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
        awaitCustomFrame(scenario);
        onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, second));
        awaitPage(scenario, second, "Median fixture two");
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlRecreatedAtSameVersionServesNewContentInBothOlderHomes() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            String first = pages.url("/one"), second = pages.url("/two");
            visitTwoLocalHomes(scenario, first, second);
            assertEquals("true", evaluate(scenario, "window.readdMarker=true"));
            selectHtmlAction(scenario, R.string.settings_home_action_delete_html);
            withHomeDialog(scenario, R.string.settings_home_dialog_delete_custom_home,
                    root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
            leaveHtmlSettings(scenario);
            assertFalse(preferences.contains("home_custom_html"));
            assertFalse(preferences.contains("home_custom_html_enabled"));
            assertFalse(preferences.contains("home_custom_html_version"));
            awaitPage(scenario, second, "Median fixture two");
            assertEquals("true", evaluate(scenario, "window.readdMarker"));

            // Deletion restarts the version counter. Only the sandbox reply distinguishes
            // the two documents: both old history entries and the new frame use ?v=1.
            String replacement = localHtmlFixture(2);
            openHtmlModule(scenario);
            withHomeDialog(scenario, R.string.settings_home_dialog_custom_html, root -> {
                ((EditText) findPanelText(root, null)).setText(replacement);
                assertTrue(root.findViewById(android.R.id.button1).performClick());
            });
            leaveHtmlSettings(scenario);
            assertSavedHtml(replacement, true, 1L);
            awaitPage(scenario, second, "Median fixture two");
            assertEquals("true", evaluate(scenario, "window.readdMarker"));
            pressBrowserBack(scenario);
            awaitCustomFrame(scenario, 1, 2);
            pressBrowserBack(scenario);
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> {
                assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                assertFalse(((Set<?>) field(activity, "customHomeViews")).contains(webView(activity)));
            });
            pressBrowserBack(scenario);
            awaitCustomFrame(scenario, 1, 2);
            assertSavedHtml(replacement, true, 1L);
            pages.assertHealthy();
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void recreatedTabLoadsEditedHtmlInBothOlderHomes() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            String first = pages.url("/one"), second = pages.url("/two");
            visitTwoLocalHomes(scenario, first, second);
            replaceLocalHtml(scenario);
            leaveHtmlSettings(scenario);
            scenario.recreate();
            awaitBrowserReady(scenario);
            awaitPage(scenario, second, "Median fixture two");
            pressBrowserBack(scenario);
            awaitCustomFrame(scenario, 2);
            pressBrowserBack(scenario);
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> {
                assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                assertFalse(((Set<?>) field(activity, "customHomeViews")).contains(webView(activity)));
            });
            pressBrowserBack(scenario);
            awaitCustomFrame(scenario, 2);
            pages.assertHealthy();
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void clearingHistoryForgetsRecreatedHomePositions() throws Exception {
        checkClearedHomeHistory(true, false);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void clearingHistoryKeepsEditedHomeAfterRecreation() throws Exception {
        checkClearedHomeHistory(true, true);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void clearingHistoryOnFreshHomePreservesForward() throws Exception {
        checkClearedHomeHistory(false, false);
    }

    private void checkClearedHomeHistory(boolean recreate, boolean editHtml) throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            String first = pages.url("/one"), second = pages.url("/two");
            visitTwoLocalHomes(scenario, first, second);
            if (editHtml) {
                replaceLocalHtml(scenario);
                leaveHtmlSettings(scenario);
            }
            if (recreate) {
                scenario.recreate();
                awaitBrowserReady(scenario);
                awaitPage(scenario, second, "Median fixture two");
            }
            int version = editHtml ? 2 : 1;
            pressBrowserBack(scenario);
            awaitCustomFrame(scenario, version);
            onUi(scenario, activity -> {
                assertTrue(webView(activity).canGoBack());
                Object tab = tabs(activity).get(0);
                if (recreate) assertTrue((int) tabField(tab, "restoredHistorySize") > 0);
                invoke(activity, "confirmClearHistory", new Class<?>[0]);
            });
            withHomeDialog(scenario, R.string.menu_history_clear_title,
                    root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
            awaitUi(scenario, "cleared WebView history", PAGE_TIMEOUT_MS, activity ->
                    !webView(activity).canGoBack() && !webView(activity).canGoForward());
            awaitCustomFrame(scenario, version);
            awaitUi(scenario, "cleared toolbar history", PAGE_TIMEOUT_MS, activity ->
                    !((View) field(activity, "backButton")).isEnabled() &&
                    !((View) field(activity, "forwardButton")).isEnabled());
            onUi(scenario, activity -> {
                Object tab = tabs(activity).get(0);
                // A provider may append the redraw or retain the old entry in place.
                int remaining = (int) tabField(tab, "restoredHistorySize");
                assertTrue(remaining == 0 || (recreate && remaining == 1));
                assertEquals(-1, tabField(tab, "firstHomeSlot"));
                assertEquals(-1, tabField(tab, "latestHomeSlot"));
                invoke(activity, "loadInput", new Class<?>[] { String.class }, first);
            });
            awaitPage(scenario, first, "Median fixture one");
            pressBrowserBack(scenario);
            awaitCustomFrame(scenario, version);
            onUi(scenario, activity -> {
                assertFalse("Cleared home grew a duplicate", webView(activity).canGoBack());
                assertTrue(webView(activity).canGoForward());
                assertTrue(((View) field(activity, "forwardButton")).performClick());
            });
            awaitPage(scenario, first, "Median fixture one");
            pages.assertHealthy();
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void recreatedTabRebuildsOlderHomesAndKeepsShortcutsWorking() throws Exception {
        assertTrue(preferences.edit().putBoolean("home_show_shortcuts", true)
                .putString("home_custom_html", LOCAL_HTML_FIXTURE).putLong("home_custom_html_version", 1L)
                .putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            String first = pages.url("/one"), second = pages.url("/two");
            visitTwoLocalHomes(scenario, first, second);
            selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
            leaveHtmlSettings(scenario);
            scenario.recreate();
            awaitBrowserReady(scenario);
            awaitPage(scenario, second, "Median fixture two");
            onUi(scenario, activity -> {
                assertTrue(webView(activity).canGoBack());
                assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                assertNotNull(((BrowserDataStore) field(activity, "dataStore")).addBookmark("Local fixture", second));
            });
            try {
                pressBrowserBack(scenario);
                awaitDefaultHome(scenario);
                pressBrowserBack(scenario);
                awaitPage(scenario, first, "Median fixture one");
                // The tab now has a current render key, but this older entry predates recreation.
                pressBrowserBack(scenario);
                awaitDefaultHome(scenario);
                String shortcut = shortcutSelector(second);
                assertEquals("true", evaluate(scenario, "!!" + shortcut));
                evaluate(scenario, shortcut + ".click()");
                awaitPage(scenario, second, "Median fixture two");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(second));
            }
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlBackToOlderRenderUsesLatestConfiguration() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            String page = pages.url("/one");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, page));
            awaitPage(scenario, page, "Median fixture one");
            onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
            awaitCustomFrame(scenario);
            selectHtmlAction(scenario, R.string.settings_home_action_disable_html);
            awaitDefaultHome(scenario);
            leaveHtmlSettings(scenario);
            pressBrowserBack(scenario);
            awaitPage(scenario, page, "Median fixture one");
            // The older home predates the disable, but this WebView already rendered the default.
            pressBrowserBack(scenario);
            awaitDefaultHome(scenario);
            awaitTrustedHome(scenario);
            pages.assertHealthy();
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void moduleHtmlRemovalRetiresSameDocumentRoute() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            assertEquals("true", evaluate(scenario,
                    "history.pushState(null,'','?route=one');location.search==='?route=one'"));
            awaitUi(scenario, "same-document route", PAGE_TIMEOUT_MS, activity ->
                    (HOME + "?route=one").equals(currentPageUrl(activity)));
            selectHtmlAction(scenario, R.string.settings_home_action_delete_html);
            withHomeDialog(scenario, R.string.settings_home_dialog_delete_custom_home,
                    root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
            awaitDefaultHome(scenario);
            assertFalse(preferences.contains("home_custom_html"));
        }
    }

    private static void assertHomeReleased(MainActivity activity, WebView previous) throws Exception {
        assertFalse("Old home still trusted", ((Set<?>) field(activity, "trustedHomeViews")).contains(previous));
        assertFalse(((Set<?>) field(activity, "customHomeViews")).contains(previous));
        assertFalse(((Map<?, ?>) field(activity, "homeDocGens")).containsKey(previous));
        assertFalse(((Map<?, ?>) field(activity, "renderedHomeKeys")).containsKey(previous));
    }

    private static void assertRetiredHome(MainActivity activity, WebView previous) throws Exception {
        assertHomeReleased(activity, previous);
        Object tab = tabs(activity).get(0);
        assertNull("Old sandbox still has a live renderer", tabField(tab, "liveView"));
        assertEquals(HOME, tabField(tab, "url"));
    }

    @Test public void moduleHomeRetiresGrantsOnSpaRouteAndDestroy() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        AtomicReference<MainActivity> owner = new AtomicReference<>();
        AtomicReference<Long> initialGeneration = new AtomicReference<>();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> {
                owner.set(activity);
                WebView view = webView(activity);
                assertTrue(((Set<?>) field(activity, "trustedHomeViews")).contains(view));
                assertTrue(((Map<?, ?>) field(activity, "renderedHomeKeys")).containsKey(view));
                initialGeneration.set((Long) ((Map<?, ?>) field(activity, "homeDocGens")).get(view));
                assertNotNull(initialGeneration.get());
            });
            assertEquals("true", evaluate(scenario,
                    "history.pushState(null,'','?route=one');location.search==='?route=one'"));
            // Some providers keep getUrl() pinned to the original loadDataWithBaseURL history URL.
            awaitUi(scenario, "same-document route", PAGE_TIMEOUT_MS, activity ->
                    (HOME + "?route=one").equals(currentPageUrl(activity)));
            onUi(scenario, activity -> {
                WebView view = webView(activity);
                assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(view));
                assertFalse(((Set<?>) field(activity, "customHomeViews")).contains(view));
                assertFalse(((Map<?, ?>) field(activity, "homeDocGens")).containsKey(view));
            });
            assertEquals("true", evaluate(scenario,
                    "history.replaceState(null,'','/');location.search===''"));
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> {
                WebView view = webView(activity);
                assertTrue(((Set<?>) field(activity, "trustedHomeViews")).contains(view));
                assertTrue((Long) ((Map<?, ?>) field(activity, "homeDocGens")).get(view) > initialGeneration.get());
                invoke(activity, "verifyTrustedHome", new Class<?>[] { WebView.class }, view);
            });
        }
        MainActivity destroyed = owner.get();
        assertEquals(Boolean.TRUE, field(destroyed, "activityDestroyed"));
        assertTrue(((Set<?>) field(destroyed, "trustedHomeViews")).isEmpty());
        assertTrue(((Set<?>) field(destroyed, "customHomeViews")).isEmpty());
        assertTrue(((Map<?, ?>) field(destroyed, "homeDocGens")).isEmpty());
        assertTrue(((Map<?, ?>) field(destroyed, "renderedHomeKeys")).isEmpty());
    }

    @Test public void restoredUrlOverridesHtmlAndLegacySession() throws Exception {
        checkRestoredOpening("custom_url", true, true, "custom_url");
    }

    @Test public void restoredInvalidUrlFallsBackToHtmlNotLegacySession() throws Exception {
        checkRestoredOpening("custom_url", true, false, "home");
    }

    @Test public void restoredHomeOverridesSavedUrlAndLegacySession() throws Exception {
        checkRestoredOpening("home", true, true, "home");
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void restoredSessionSurvivesClearingInactiveUrl() throws Exception {
        checkRestoredOpening("last", false, true, "last");
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void restoredLegacySessionUsesSelectedTabWithoutOpenMode() throws Exception {
        checkRestoredOpening(null, true, true, "last");
    }

    @Test public void restoredLegacyHomeIgnoresSavedUrlWithoutOpenMode() throws Exception {
        checkRestoredOpening(null, false, true, "home");
    }

    @Test public void restoredMissingOpeningFieldsDefaultToHome() throws Exception {
        checkRestoredOpening(null, null, true, "home");
    }

    private void checkRestoredOpening(String mode, Boolean legacy, boolean validUrl, String expected)
            throws Exception {
        useSyntheticSettings(ThemeMode.LIGHT);
        assertTrue(preferences.edit().putBoolean("clear_data_on_exit", false).commit());
        boolean keepLast = "last".equals(expected);
        Handler writer = LocalDataIo.acquire();
        try (LocalPages pages = new LocalPages()) {
            String url = validUrl ? pages.url("/one") : "";
            try {
                try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                    MainActivity target = readyActivity(scenario);
                    JSONObject settings = (JSONObject) invoke(target, "settingsSnapshot", new Class<?>[0]);
                    settings.put("homeOpenMode", mode).put("restoreTabs", legacy)
                            .put("homeCustomUrl", validUrl ? "  " + url + "  " : "content://invalid/fixture")
                            .put("homeCustomHtml", LOCAL_HTML_FIXTURE).put("homeCustomHtmlEnabled", true)
                            .put("homeCustomHtmlVersion", 1L);
                    assertEquals(mode != null, settings.has("homeOpenMode"));
                    assertEquals(legacy != null, settings.has("restoreTabs"));
                    seedOpeningSession(scenario, pages);
                    WebView before = webView(target);
                    restoreSettings(scenario, target, settings);
                    onUi(scenario, activity -> assertNotSame(before, webView(activity)));
                    checkOpening(scenario, pages, expected, url, keepLast ? 2 : 1);
                    if (keepLast) {
                        clearModuleHomeUrl(scenario);
                        leaveHtmlSettings(scenario);
                        checkOpening(scenario, pages, expected, "", 2);
                    }
                    onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
                    if ("custom_url".equals(expected)) awaitPage(scenario, url, "Median fixture one");
                    else awaitCustomFrame(scenario);
                    onUi(scenario, activity -> {
                        assertEquals(keepLast ? 3 : 2, tabs(activity).size());
                        assertEquals(keepLast ? 2 : 1, field(activity, "currentTabIndex"));
                        if (keepLast) invoke(activity, "switchTab", new Class<?>[] { int.class }, 1);
                    });
                    if (keepLast) awaitPage(scenario, pages.url("/two"), "Median fixture two");
                    // Recreation keeps the selected middle tab (last) or second tab (home / URL).
                    scenario.recreate();
                    awaitBrowserReady(scenario);
                    checkOpening(scenario, pages, expected, keepLast ? "" : url, keepLast ? 3 : 2);
                }
                awaitSessionWrite(writer);
                try (ActivityScenario<MainActivity> fresh = ActivityScenario.launch(MainActivity.class)) {
                    awaitBrowserReady(fresh);
                    checkOpening(fresh, pages, expected, keepLast ? "" : url, keepLast ? 3 : 1);
                    if (keepLast) {
                        onUi(fresh, activity -> invoke(activity, "switchTab", new Class<?>[] { int.class }, 2));
                        awaitCustomFrame(fresh);
                    }
                }
                if (!"custom_url".equals(expected)) assertEquals(0, pages.homeRequests.get());
                pages.assertHealthy();
            } finally {
                cleanOpeningSession(writer, pages);
            }
        } finally {
            LocalDataIo.release();
        }
    }

    private static void cleanOpeningSession(Handler writer, LocalPages pages) throws Exception {
        awaitSessionWrite(writer);
        BrowserDataStore store = new BrowserDataStore(ApplicationProvider.getApplicationContext());
        try {
            for (String path : new String[] { "/earlier", "/two", "/one" }) store.removeHistory(pages.url(path));
            for (BrowserDataStore.SessionTab tab : store.restoreSession()) {
                if (!HOME.equals(tab.url) && !tab.url.startsWith(pages.url("/"))) return;
            }
            store.clearSession();
        } finally {
            store.close();
            awaitSessionWrite(writer);
        }
    }

    private static void seedOpeningSession(ActivityScenario<MainActivity> scenario, LocalPages pages) throws Exception {
        String first = pages.url("/earlier"), selected = pages.url("/two");
        onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, first));
        awaitPage(scenario, first, "Median fixture one");
        onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
        awaitDefaultHome(scenario);
        onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, selected));
        awaitPage(scenario, selected, "Median fixture two");
        onUi(scenario, activity -> {
            invoke(activity, "persistSession", new Class<?>[0]);
            BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
            List<BrowserDataStore.SessionTab> saved = store.restoreSession();
            assertEquals(2, saved.size());
            assertEquals(first, saved.get(0).url);
            assertEquals(selected, saved.get(1).url);
            assertEquals(1, store.restoredSessionIndex());
        });
    }

    private void checkOpening(ActivityScenario<MainActivity> scenario, LocalPages pages, String mode,
                              String savedUrl, int count) throws Exception {
        boolean keepLast = "last".equals(mode), useUrl = "custom_url".equals(mode);
        if (keepLast) awaitPage(scenario, pages.url("/two"), "Median fixture two");
        else if (useUrl) awaitPage(scenario, savedUrl, "Median fixture one");
        else awaitCustomFrame(scenario);
        assertEquals(mode, preferences.getString("home_open_mode", null));
        assertEquals(keepLast, preferences.getBoolean("restore_tabs", !keepLast));
        assertTrue(preferences.getBoolean("home_custom_html_enabled", false));
        onUi(scenario, activity -> {
            assertEquals(count, tabs(activity).size());
            assertEquals(keepLast ? 1 : count - 1, field(activity, "currentTabIndex"));
            if (keepLast) assertEquals(pages.url("/earlier"), tabField(tabs(activity).get(0), "url"));
            if (keepLast || useUrl) {
                assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                assertFalse(((Set<?>) field(activity, "customHomeViews")).contains(webView(activity)));
            }
            JSONObject roundTrip = (JSONObject) invoke(activity, "settingsSnapshot", new Class<?>[0]);
            assertEquals(mode, roundTrip.getString("homeOpenMode"));
            assertEquals(keepLast, roundTrip.getBoolean("restoreTabs"));
            assertEquals(savedUrl, roundTrip.getString("homeCustomUrl"));
            invoke(activity, "showBuiltInModules", new Class<?>[0]);
            assertModuleStatus(activity, R.string.settings_modules_home_url, useUrl ? R.string.settings_value_on
                    : savedUrl.isEmpty() ? R.string.settings_modules_not_set : R.string.settings_modules_saved_off);
            assertModuleStatus(activity, R.string.settings_modules_home_html,
                    useUrl ? R.string.settings_modules_html_overridden : R.string.settings_value_on);
        });
        leaveHtmlSettings(scenario);
    }

    private static void assertModuleStatus(MainActivity activity, int title, int status) throws Exception {
        View labels = (View) panelLabel(activity, title).getParent();
        assertNotNull(activity.getString(title), findPanelText(labels, activity.getString(status)));
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void savedSessionRestoresSelectedPageAndRebuildsLocalHome() throws Exception {
        // Keep the serial writer alive across Activity destruction. A barrier after close waits
        // for the real onPause/onDestroy writes, without using a saved-instance-state Bundle.
        Handler writer = LocalDataIo.acquire();
        try (LocalPages pages = new LocalPages()) {
            String savedPage = pages.url("/two");
            assertTrue(preferences.edit().putBoolean("clear_data_on_exit", false)
                    .putString("home_custom_url", pages.url("/one"))
                    .putString("home_custom_html", LOCAL_HTML_FIXTURE)
                    .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitCustomFrame(scenario);
                onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
                awaitCustomFrame(scenario);
                onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, savedPage));
                awaitPage(scenario, savedPage, "Median fixture two");
                onUi(scenario, activity -> {
                    invoke(activity, "showHomeOpenBehaviorChoice", new Class<?>[] { Runnable.class }, (Object) null);
                    clickSetting(activity, R.string.settings_home_open_restore);
                    assertEquals("last", preferences.getString("home_open_mode", ""));
                    assertTrue(preferences.getBoolean("restore_tabs", false));
                });
            }
            awaitSessionWrite(writer);
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitPage(scenario, savedPage, "Median fixture two");
                onUi(scenario, activity -> {
                    assertEquals(2, tabs(activity).size());
                    assertEquals(1, field(activity, "currentTabIndex"));
                    assertEquals(HOME, tabField(tabs(activity).get(0), "url"));
                    assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                    assertFalse(((Set<?>) field(activity, "customHomeViews")).contains(webView(activity)));
                    invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
                });
                awaitCustomFrame(scenario);
                clearModuleHomeUrl(scenario);
                assertEquals("last", preferences.getString("home_open_mode", ""));
                assertTrue(preferences.getBoolean("restore_tabs", false));
                assertTrue(preferences.getBoolean("home_custom_html_enabled", false));
            }
            awaitSessionWrite(writer);
            // A persisted home tab represents a destination, not permission to replay old HTML.
            assertTrue(preferences.edit().putBoolean("home_custom_html_enabled", false).commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitDefaultHome(scenario);
                onUi(scenario, activity -> {
                    assertEquals(2, tabs(activity).size());
                    assertEquals(0, field(activity, "currentTabIndex"));
                    assertEquals(savedPage, tabField(tabs(activity).get(1), "url"));
                });
            }
            pages.assertHealthy();
        } finally {
            LocalDataIo.release();
        }
    }

    private static void awaitSessionWrite(Handler writer) throws InterruptedException {
        CountDownLatch barrier = new CountDownLatch(1);
        assertTrue(writer.post(barrier::countDown));
        assertTrue("Session writer did not drain", barrier.await(10, TimeUnit.SECONDS));
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void homeUrlEditorRejectsInvalidInputAndClearsActiveSelection() throws Exception {
        try (LocalPages pages = new LocalPages()) {
            String home = pages.url("/one");
            assertTrue(preferences.edit().remove("home_custom_url").commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitDefaultHome(scenario);
                onUi(scenario, activity -> {
                    invoke(activity, "showBuiltInModules", new Class<?>[0]);
                    // With no saved URL the module opens the editor directly.
                    clickSetting(activity, R.string.settings_modules_home_url);
                });
                withHomeDialog(scenario, R.string.settings_home_custom_url_title, root -> {
                    EditText input = (EditText) findPanelText(root, null);
                    assertNotNull(input);
                    View save = root.findViewById(android.R.id.button1);
                    input.setText("content://invalid/fixture");
                    assertTrue(save.performClick());
                    assertFalse(preferences.contains("home_custom_url"));
                    assertEquals("home", preferences.getString("home_open_mode", ""));
                    input.setText("  " + home + "  ");
                    assertTrue(save.performClick());
                });
                assertEquals(home, preferences.getString("home_custom_url", ""));
                assertEquals("custom_url", preferences.getString("home_open_mode", ""));
            }
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitPage(scenario, home, "Median fixture one");
                clearModuleHomeUrl(scenario);
                assertEquals("home", preferences.getString("home_open_mode", ""));
                assertFalse(preferences.getBoolean("restore_tabs", true));
            }
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitDefaultHome(scenario);
            }
            pages.assertHealthy();
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void homeUrlEditorDiscardsDraftOnBackAndRecreationBeforeSaving() throws Exception {
        Handler writer = LocalDataIo.acquire();
        try (LocalPages pages = new LocalPages()) {
            String original = pages.url("/one"), draft = pages.url("/earlier"), replacement = pages.url("/two");
            assertTrue(preferences.edit().putString("home_open_mode", "custom_url")
                    .putString("home_custom_url", original).commit());
            try {
                try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                    awaitBrowserReady(scenario);
                    awaitPage(scenario, original, "Median fixture one");
                    View editor = editSavedHomeUrl(scenario, original, draft);
                    withPrivateWindow(scenario, () -> assertSelectedHomeUrl(original));
                    dismissEditorKeyboard(scenario, editor);
                    withHomeDialog(scenario, R.string.settings_home_custom_url_title, root -> {
                        assertSame(editor, root);
                        assertEquals(draft, findPanelText(root, null).getText().toString());
                    });
                    androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                    leaveHtmlSettings(scenario);
                    assertSelectedHomeUrl(original);
                    awaitPage(scenario, original, "Median fixture one");

                    View pending = editSavedHomeUrl(scenario, original, draft);
                    recreateWithOpenEditor(scenario, pending);
                    assertSelectedHomeUrl(original);
                    awaitPage(scenario, original, "Median fixture one");
                    editSavedHomeUrl(scenario, original, replacement);
                    withHomeDialog(scenario, R.string.settings_home_custom_url_title,
                            root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
                    leaveHtmlSettings(scenario);
                    assertSelectedHomeUrl(replacement);
                }
                try (ActivityScenario<MainActivity> fresh = ActivityScenario.launch(MainActivity.class)) {
                    awaitBrowserReady(fresh);
                    awaitPage(fresh, replacement, "Median fixture two");
                }
                pages.assertHealthy();
            } finally {
                cleanOpeningSession(writer, pages);
            }
        } finally {
            LocalDataIo.release();
        }
    }

    private void assertSelectedHomeUrl(String url) {
        assertEquals(url, preferences.getString("home_custom_url", ""));
        assertEquals("custom_url", preferences.getString("home_open_mode", ""));
        assertFalse(preferences.getBoolean("restore_tabs", true));
    }

    private static View editSavedHomeUrl(ActivityScenario<MainActivity> scenario, String original, String draft)
            throws Exception {
        onUi(scenario, activity -> {
            assertTrue(activity.hasWindowFocus());
            assertFalse(((OverlayController) field(activity, "overlays")).isShowing());
            invoke(activity, "showBrowserSettings", new Class<?>[0]);
            clickSetting(activity, R.string.settings_modules_title);
            assertModuleStatus(activity, R.string.settings_modules_home_url, R.string.settings_value_on);
            clickSetting(activity, R.string.settings_modules_home_url);
            clickSetting(activity, R.string.settings_modules_url_edit);
        });
        AtomicReference<View> editor = new AtomicReference<>();
        withHomeDialog(scenario, R.string.settings_home_custom_url_title, root -> {
            EditText input = (EditText) findPanelText(root, null);
            assertNotNull(input);
            assertEquals(original, input.getText().toString());
            input.setText(draft);
            editor.set(root);
        });
        return editor.get();
    }

    private static void dismissEditorKeyboard(ActivityScenario<MainActivity> scenario, View editor) throws Exception {
        // A floating dialog need not resize with the IME. Verify the IME's response instead.
        AtomicInteger result = new AtomicInteger(-1);
        android.os.ResultReceiver receiver = new android.os.ResultReceiver(new Handler(Looper.getMainLooper())) {
            @Override protected void onReceiveResult(int code, Bundle data) { result.set(code); }
        };
        awaitUi(scenario, "resumed editor input", PAGE_TIMEOUT_MS, activity -> {
            if (!editor.hasWindowFocus()) return false;
            View input = findPanelText(editor, null);
            return input.requestFocus() && activity.getSystemService(InputMethodManager.class)
                    .showSoftInput(input, 0, receiver);
        });
        awaitUi(scenario, "editor keyboard response", PAGE_TIMEOUT_MS, activity -> result.get() != -1);
        assertTrue("IME did not show: " + result.get(), result.get() == InputMethodManager.RESULT_SHOWN ||
                result.get() == InputMethodManager.RESULT_UNCHANGED_SHOWN);
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        // The caller must find this same focused editor and close it with exactly one more Back.
        onUi(scenario, activity -> assertTrue(editor.hasWindowFocus()));
    }

    private static void recreateWithOpenEditor(ActivityScenario<MainActivity> scenario, View editor) throws Exception {
        AtomicReference<MainActivity> owner = new AtomicReference<>();
        scenario.onActivity(owner::set);
        // Inspect at the end of onDestroy, before WindowManager forcibly removes any leaked windows.
        AtomicReference<Boolean> attachedAtDestroy = new AtomicReference<>();
        ActivityLifecycleCallback callback = (activity, stage) -> {
            if (activity == owner.get() && stage == Stage.DESTROYED) attachedAtDestroy.set(editor.isAttachedToWindow());
        };
        ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
        try {
            scenario.recreate();
        } finally {
            ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(callback);
        }
        assertEquals("Editor window survived onDestroy", Boolean.FALSE, attachedAtDestroy.get());
        awaitBrowserReady(scenario);
        onUi(scenario, activity -> {
            assertNotSame(owner.get(), activity);
            assertFalse(editor.isAttachedToWindow());
            assertTrue(activity.hasWindowFocus());
            assertFalse(((OverlayController) field(activity, "overlays")).isShowing());
        });
    }

    private void clearModuleHomeUrl(ActivityScenario<MainActivity> scenario) throws Exception {
        assertTrue(preferences.contains("home_custom_url"));
        onUi(scenario, activity -> {
            invoke(activity, "showBuiltInModules", new Class<?>[0]);
            clickSetting(activity, R.string.settings_modules_home_url);
            clickSetting(activity, R.string.settings_modules_url_clear);
        });
        withHomeDialog(scenario, R.string.settings_modules_url_clear,
                root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
        // AlertDialog dispatches its positive action on a subsequent main-loop turn.
        awaitUi(scenario, "home URL removal", PAGE_TIMEOUT_MS, activity -> !preferences.contains("home_custom_url"));
    }

    private static void clickOnlyTabAction(ActivityScenario<MainActivity> scenario, int action) throws Exception {
        onUi(scenario, activity -> {
            assertEquals(1, tabs(activity).size());
            assertTrue(((View) field(activity, "tabButton")).performClick());
        });
        awaitUi(scenario, "single tab row action", PAGE_TIMEOUT_MS, activity -> {
            ArrayList<View> buttons = new ArrayList<>();
            activePanel(activity).findViewsWithText(buttons, activity.getString(action),
                    View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            if (buttons.isEmpty()) return false; // ListView binds its rows during layout.
            assertEquals(1, buttons.size());
            View button = buttons.get(0);
            assertTrue(button.isShown() && button.isEnabled());
            assertTrue(button.performClick());
            return true;
        });
        if (action == R.string.menu_tabs_action_close) {
            awaitUi(scenario, "tab panel exit", PAGE_TIMEOUT_MS, activity -> {
                OverlayController overlays = (OverlayController) field(activity, "overlays");
                return !overlays.isShowing() && !overlays.isDismissing();
            });
        }
    }

    @Test public void tabPanelReopensClosedPageWithoutReplacingFreshHome() throws Exception {
        assertTrue(preferences.edit().putBoolean("home_show_shortcuts", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitDefaultHome(scenario);
            String page = pages.url("/one"), bookmark = pages.url("/two");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, page));
            awaitPage(scenario, page, "Median fixture one");
            onUi(scenario, activity -> assertNotNull(((BrowserDataStore) field(activity, "dataStore"))
                    .addBookmark("Local fixture", bookmark)));
            try {
                clickOnlyTabAction(scenario, R.string.menu_tabs_action_close);
                awaitDefaultHome(scenario);
                awaitTrustedHome(scenario);
                // Closing the generated page must not displace the reopenable ordinary URL.
                clickOnlyTabAction(scenario, R.string.menu_tabs_action_close);
                awaitDefaultHome(scenario);
                awaitTrustedHome(scenario);
                AtomicReference<String> freshId = new AtomicReference<>();
                onUi(scenario, activity -> {
                    assertFalse(webView(activity).canGoBack());
                    freshId.set(activeScriptTabId(activity));
                });
                clickOnlyTabAction(scenario, R.string.menu_item_tab_tools);
                onUi(scenario, activity -> {
                    TextView reopen = findPanelText(activePanel(activity),
                            activity.getString(R.string.menu_tab_tools_reopen) + " · 1");
                    assertNotNull(reopen);
                    assertTrue(((View) reopen.getParent()).performClick());
                });
                awaitPage(scenario, page, "Median fixture one");
                onUi(scenario, activity -> {
                    assertEquals(2, tabs(activity).size());
                    assertFalse(freshId.get().equals(activeScriptTabId(activity)));
                    assertFalse(webView(activity).canGoBack());
                    assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                });
                pressBrowserBack(scenario);
                awaitDefaultHome(scenario);
                awaitTrustedHome(scenario);
                onUi(scenario, activity -> {
                    assertEquals(1, tabs(activity).size());
                    assertEquals(freshId.get(), activeScriptTabId(activity));
                });
                String shortcut = shortcutSelector(bookmark);
                assertEquals("true", evaluate(scenario, "!!" + shortcut));
                evaluate(scenario, shortcut + ".click()");
                awaitPage(scenario, bookmark, "Median fixture two");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(bookmark));
            }
        }
    }

    @Test public void tabPanelClosesPendingNavigationAndKeepsNewSandbox() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            AtomicReference<WebView> old = new AtomicReference<>();
            AtomicReference<WebView> fresh = new AtomicReference<>();
            pages.gate("/one");
            try {
                onUi(scenario, activity -> {
                    old.set(webView(activity));
                    invoke(activity, "loadInput", new Class<?>[] { String.class }, pages.url("/one"));
                });
                pages.awaitGatedRequest();
                clickOnlyTabAction(scenario, R.string.menu_tabs_action_close);
                onUi(scenario, activity -> {
                    fresh.set(webView(activity));
                    assertNotSame(old.get(), fresh.get());
                    assertHomeReleased(activity, old.get());
                });
                awaitCustomFrame(scenario);
            } finally {
                pages.releaseGatedResponse();
            }
            pages.awaitGatedCompletion();
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> {
                assertEquals(1, tabs(activity).size());
                assertSame(fresh.get(), webView(activity));
                assertHomeReleased(activity, old.get());
                assertFalse(webView(activity).canGoBack());
                assertFalse(webView(activity).canGoForward());
            });
            pages.assertHealthy();
        }
    }

    @Test public void lastTabResetDoesNotRestoreClosedPageAfterSlowHome() throws Exception {
        try (LocalPages pages = new LocalPages()) {
            String home = pages.url("/one"), other = pages.url("/two");
            assertTrue(preferences.edit().putString("home_custom_url", home)
                    .putString("home_open_mode", "custom_url").commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitPage(scenario, home, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, other));
                awaitPage(scenario, other, "Median fixture two");
                pages.gate("/one");
                CountDownLatch resetWindow = new CountDownLatch(1);
                try {
                    onUi(scenario, activity -> {
                        invoke(activity, "closeCurrentTab", new Class<?>[0]);
                        ((Handler) field(activity, "uiHandler")).postDelayed(resetWindow::countDown, 350L);
                    });
                    pages.awaitGatedRequest();
                    assertTrue(resetWindow.await(5L, TimeUnit.SECONDS));
                } finally {
                    pages.releaseGatedResponse();
                }
                awaitPage(scenario, home, "Median fixture one");
                onUi(scenario, activity -> {
                    assertFalse("Closed page remains behind slow home", webView(activity).canGoBack());
                    assertFalse(webView(activity).canGoForward());
                    assertEquals(1, tabs(activity).size());
                    invoke(activity, "reopenClosedTab", new Class<?>[0]);
                });
                awaitPage(scenario, other, "Median fixture two");
            }
            pages.assertHealthy();
        }
    }

    @Test public void lastTabResetKeepsHistoryOnNewTabWithSameHomeUrl() throws Exception {
        try (LocalPages pages = new LocalPages()) {
            String home = pages.url("/one");
            assertTrue(preferences.edit().putString("home_custom_url", home)
                    .putString("home_open_mode", "custom_url").commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitPage(scenario, home, "Median fixture one");
                CountDownLatch resetWindow = new CountDownLatch(1);
                onUi(scenario, activity -> {
                    invoke(activity, "closeCurrentTab", new Class<?>[0]);
                    invoke(activity, "openUrlInNewTab", new Class<?>[] { String.class, boolean.class },
                            pages.url("/two"), true);
                    ((Handler) field(activity, "uiHandler")).postDelayed(resetWindow::countDown, 350L);
                });
                awaitPage(scenario, pages.url("/two"), "Median fixture two");
                onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, home));
                awaitPage(scenario, home, "Median fixture one");
                assertTrue(resetWindow.await(5L, TimeUnit.SECONDS));
                onUi(scenario, activity -> {
                    assertEquals(2, tabs(activity).size());
                    assertTrue("New tab history cleared by old reset", webView(activity).canGoBack());
                });
                pressBrowserBack(scenario);
                awaitPage(scenario, pages.url("/two"), "Median fixture two");
            }
            pages.assertHealthy();
        }
    }

    @Test public void closingAllTabsStartsFreshLocalHome() throws Exception {
        assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> {
                WebView previous = webView(activity);
                String previousId = activeScriptTabId(activity);
                invoke(activity, "closeAllTabs", new Class<?>[0]);
                assertEquals(1, tabs(activity).size());
                assertHomeReleased(activity, previous);
                assertFalse(previousId.equals(activeScriptTabId(activity)));
            });
            awaitCustomFrame(scenario);
            onUi(scenario, activity -> assertFalse(webView(activity).canGoBack()));
        }
    }

    @Test public void configuredUrlWinsAtLaunchButNotOnWarmReturn() throws Exception {
        try (LocalPages pages = new LocalPages()) {
            String home = pages.url("/one");
            String other = pages.url("/two");
            assertTrue(preferences.edit().putString("home_custom_url", home)
                    .putString("home_open_mode", "custom_url").putString("home_custom_html", LOCAL_HTML_FIXTURE)
                    .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
            Context context = ApplicationProvider.getApplicationContext();
            Intent launcher = Intent.makeMainActivity(new ComponentName(context, MainActivity.class))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // ActivityScenario adds CLEAR_TASK to its input. Keep that flag off the warm launch.
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(new Intent(launcher))) {
                awaitBrowserReady(scenario);
                awaitPage(scenario, home, "Median fixture one");
                onUi(scenario, activity -> {
                    assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                    invoke(activity, "newTab", new Class<?>[0]);
                });
                awaitPage(scenario, home, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, other));
                awaitPage(scenario, other, "Median fixture two");
                evaluate(scenario, "window.warmReturnMarker=true");

                // Ask Android to deliver MAIN/LAUNCHER, without a desktop tap or a SINGLE_TOP override.
                // Only the second Intent carries the extra; an unchanged page alone cannot prove delivery.
                String extra = "com.xinyv.median.test.WARM_RETURN";
                AtomicReference<MainActivity> launched = new AtomicReference<>();
                AtomicReference<String> selected = new AtomicReference<>();
                onUi(scenario, activity -> {
                    assertFalse(activity.getIntent().hasExtra(extra));
                    assertEquals(1, field(activity, "currentTabIndex"));
                    launched.set(activity);
                    selected.set(activeScriptTabId(activity));
                    activity.startActivity(new Intent(launcher).putExtra(extra, true));
                });
                awaitUi(scenario, "singleTask launcher delivery", PAGE_TIMEOUT_MS, activity ->
                        activity.getIntent().getBooleanExtra(extra, false));
                onUi(scenario, activity -> {
                    assertSame(launched.get(), activity);
                    assertEquals(Intent.ACTION_MAIN, activity.getIntent().getAction());
                    assertTrue(activity.getIntent().hasCategory(Intent.CATEGORY_LAUNCHER));
                    assertEquals(0, activity.getIntent().getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    assertEquals(2, tabs(activity).size());
                    assertEquals(1, field(activity, "currentTabIndex"));
                    assertEquals(selected.get(), activeScriptTabId(activity));
                });
                awaitPage(scenario, other, "Median fixture two");
                assertEquals("true", evaluate(scenario, "window.warmReturnMarker===true"));
                scenario.recreate();
                awaitBrowserReady(scenario);
                awaitPage(scenario, other, "Median fixture two");
                onUi(scenario, activity -> {
                    assertEquals(1, field(activity, "currentTabIndex"));
                    invoke(activity, "newTab", new Class<?>[0]);
                });
                awaitPage(scenario, home, "Median fixture one");
                onUi(scenario, activity -> {
                    assertEquals(3, tabs(activity).size());
                    invoke(activity, "showBuiltInModules", new Class<?>[0]);
                    clickSetting(activity, R.string.settings_modules_home_url);
                    clickSetting(activity, R.string.settings_modules_url_disable);
                    assertEquals(home, preferences.getString("home_custom_url", ""));
                });
                leaveHtmlSettings(scenario);
                onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
                awaitCustomFrame(scenario);
            }
            pages.assertHealthy();
        }
    }

    private static void openHtmlModule(ActivityScenario<MainActivity> scenario) throws Exception {
        onUi(scenario, activity -> {
            invoke(activity, "showBuiltInModules", new Class<?>[0]);
            clickSetting(activity, R.string.settings_modules_home_html);
        });
    }

    private interface DialogAction { void run(View root); }

    // WindowInspector lets us exercise the real app dialogs without adding a UI test dependency.
    @android.annotation.TargetApi(29)
    private static void withHomeDialog(ActivityScenario<MainActivity> scenario, int title, DialogAction action)
            throws Exception {
        awaitUi(scenario, "homepage dialog", PAGE_TIMEOUT_MS, activity -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activity.getWindow().getDecorView() || !root.hasWindowFocus() ||
                        findPanelText(root, activity.getString(title)) == null) continue;
                action.run(root);
                return true;
            }
            return false;
        });
    }

    private static void selectHtmlAction(ActivityScenario<MainActivity> scenario, int label) throws Exception {
        openHtmlModule(scenario);
        selectHomeDialogItem(scenario, R.string.settings_home_dialog_full_html, label);
    }

    private static void selectHomeDialogItem(ActivityScenario<MainActivity> scenario, int title, int label)
            throws Exception {
        withHomeDialog(scenario, title, root -> {
            View row = findPanelText(root, root.getResources().getString(label));
            assertNotNull(row);
            while (!(row.getParent() instanceof ListView)) row = (View) row.getParent();
            ListView list = (ListView) row.getParent();
            int position = list.getPositionForView(row);
            assertTrue(list.performItemClick(row, position, list.getItemIdAtPosition(position)));
        });
    }

    private static void leaveHtmlSettings(ActivityScenario<MainActivity> scenario) throws Exception {
        // The dialog posts a return to Modules after the page has already started rendering.
        awaitUi(scenario, "return to Modules", PAGE_TIMEOUT_MS, activity -> {
            OverlayController overlays = (OverlayController) field(activity, "overlays");
            return overlays.isShowing() && !overlays.isDismissing() && findPanelText(activePanel(activity),
                    activity.getString(R.string.settings_modules_home_html)) != null;
        });
        onUi(scenario, activity -> {
            activity.onBackPressed();
            assertNotNull(findPanelText(activePanel(activity), null));
            activity.onBackPressed(); // Settings → main menu
            assertNotNull(activePanel(activity));
            activity.onBackPressed(); // close main menu
        });
        awaitUi(scenario, "settings exit", PAGE_TIMEOUT_MS, activity -> {
            OverlayController overlays = (OverlayController) field(activity, "overlays");
            return !overlays.isShowing() && !overlays.isDismissing();
        });
    }

    private static void pressBrowserBack(ActivityScenario<MainActivity> scenario) throws Exception {
        onUi(scenario, activity -> {
            assertTrue(activity.hasWindowFocus());
            assertFalse(((View) field(activity, "addressBar")).hasFocus());
        });
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
    }

    private static void awaitDefaultHome(ActivityScenario<MainActivity> scenario) throws Exception {
        awaitUiValue(scenario, "built-in search without a custom frame",
                "!!document.querySelector('form#form') && !document.querySelector('iframe.custom-home')", "true");
        awaitUi(scenario, "default home state", PAGE_TIMEOUT_MS, activity -> HOME.equals(currentPageUrl(activity))
                && !((Set<?>) field(activity, "customHomeViews")).contains(webView(activity)));
    }

    private static void awaitCustomFrame(ActivityScenario<MainActivity> scenario) throws Exception {
        awaitCustomFrame(scenario, 1);
    }

    private static void awaitCustomFrame(ActivityScenario<MainActivity> scenario, int version) throws Exception {
        awaitCustomFrame(scenario, version, version);
    }

    private static void awaitCustomFrame(ActivityScenario<MainActivity> scenario, int version, int replyId)
            throws Exception {
        awaitUi(scenario, "custom home render", PAGE_TIMEOUT_MS, activity ->
                HOME.equals(webView(activity).getUrl()) && webView(activity).getProgress() == 100 &&
                ((Set<?>) field(activity, "customHomeViews")).contains(webView(activity)));
        awaitUiValue(scenario, "single custom frame v" + version,
                "document.querySelectorAll('iframe.custom-home').length===1 && " +
                "document.querySelector('iframe.custom-home').getAttribute('src')==='/home-custom?v=" + version + "'",
                "true");
        evaluate(scenario, "window.fixtureFrame=null;window.fixtureReady=false;");
        // A loaded iframe element alone can be an error page. Require a reply from our actual
        // synthetic document with an opaque origin, without reading any parent or frame content.
        awaitUiValue(scenario, "sandboxed HTML fixture reply " + replyId,
                "(function(){var f=document.querySelector('iframe.custom-home');" +
                "if(!f || !f.sandbox || f.sandbox.contains('allow-same-origin'))return false;" +
                "if(window.fixtureFrame!==f){window.fixtureFrame=f;window.fixtureReady=false;" +
                "window.onmessage=function(e){if(e.source===f.contentWindow && e.origin==='null' && " +
                "e.data==='fixture-ready-" + replyId + "')window.fixtureReady=true;};}" +
                "f.contentWindow.postMessage('fixture-ping','*');return window.fixtureReady;})()", "true");
        onUi(scenario, activity -> {
            assertEquals(HOME, currentPageUrl(activity));
            WebView view = webView(activity);
            assertTrue(((Set<?>) field(activity, "customHomeViews")).contains(view));
            assertFalse(view.getSettings().getAllowFileAccess());
            assertFalse(view.getSettings().getAllowContentAccess());
        });
    }

    private static View activePanel(MainActivity activity) throws Exception {
        Object overlays = field(activity, "overlays");
        Field panel = overlays.getClass().getDeclaredField("activeOverlayPanel");
        panel.setAccessible(true);
        View view = (View) panel.get(overlays);
        assertNotNull(view);
        return view;
    }

    private static TextView findPanelText(View view, String label) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (label == null && view instanceof EditText) return (EditText) view;
        if (label != null && view instanceof TextView && label.contentEquals(((TextView) view).getText()))
            return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView hit = findPanelText(group.getChildAt(i), label);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static TextView panelLabel(MainActivity activity, int id) throws Exception {
        TextView hit = findPanelText(activePanel(activity), activity.getString(id));
        assertNotNull(activity.getResources().getResourceEntryName(id), hit);
        return hit;
    }

    private static void clickSetting(MainActivity activity, int id) throws Exception {
        View row = panelLabel(activity, id);
        while (!row.isClickable() && row.getParent() instanceof View) row = (View) row.getParent();
        assertTrue(row.isFocusable());
        assertTrue(row.performClick());
    }

    // Capability comparison only. The independent hardening test below still requires true.
    @Test public void safeBrowsingMatchesExplicitlyEnabledBlankWebView() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                WebView control = new WebView(activity);
                try {
                    WebSettings settings = control.getSettings();
                    boolean initial = settings.getSafeBrowsingEnabled();
                    settings.setSafeBrowsingEnabled(true);
                    boolean enabled = settings.getSafeBrowsingEnabled();
                    boolean actual = webView(activity).getSettings().getSafeBrowsingEnabled();
                    Bundle report = new Bundle();
                    report.putString(android.app.Instrumentation.REPORT_KEY_STREAMRESULT,
                            "Safe Browsing: blank=" + initial + ", explicit=" + enabled + ", Median=" + actual + "\n");
                    androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendStatus(2, report);
                    assertEquals(enabled, actual);
                } finally {
                    control.destroy();
                }
            });
        }
    }

    @Test public void webViewSecurityDefaultsRemainHardened() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                WebSettings settings = webView(activity).getSettings();
                assertFalse(settings.getAllowFileAccess());
                assertFalse(settings.getAllowContentAccess());
                assertFalse(settings.getSaveFormData());
                assertTrue(settings.getMediaPlaybackRequiresUserGesture());
                assertFalse(settings.getJavaScriptCanOpenWindowsAutomatically());
                assertTrue(settings.getSafeBrowsingEnabled());
                assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, settings.getMixedContentMode());
            });
        }
    }

    @Test public void credentialAutofillScriptsRunAgainstRealWebViewForms() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String markup = "document.body.innerHTML=" + JSONObject.quote(
                    "<form id='subscribe'><input type='email' name='newsletter_email'></form>" +
                    "<form id='login'><input type='text' name='login_name' autocomplete='username'>" +
                    "<input type='password' name='password' autocomplete='current-password'>" +
                    "<input type='password' name='otp' autocomplete='one-time-code'>" +
                    "<input type='password' name='new_password' autocomplete='new-password'></form>");
            assertEquals("true", evaluate(scenario, "(function(){" + markup + ";return true;})()"));

            JSONObject detected = new JSONObject(decodeWebViewString(evaluate(scenario,
                    CredentialAutofill.detectScript())));
            assertTrue("Real WebView should identify the login form", detected.optBoolean("login"));
            assertTrue("Username in the password form should be selected", detected.optBoolean("username"));
            assertEquals("OTP and new-password fields must be excluded", 1, detected.optInt("passwords"));

            JSONObject filled = new JSONObject(decodeWebViewString(evaluate(scenario,
                    CredentialAutofill.fillScript("person@example.com", "test-secret"))));
            assertTrue(filled.optBoolean("filled"));
            assertTrue(filled.optBoolean("username"));
            assertEquals("person@example.com", decodeWebViewString(evaluate(scenario,
                    "document.querySelector('#login [autocomplete=username]').value")));
            assertEquals("test-secret", decodeWebViewString(evaluate(scenario,
                    "document.querySelector('#login [autocomplete=current-password]').value")));
            assertEquals("", decodeWebViewString(evaluate(scenario,
                    "document.querySelector('#subscribe input').value")));
            assertEquals("", decodeWebViewString(evaluate(scenario,
                    "document.querySelector('[autocomplete=one-time-code]').value")));
            assertEquals("", decodeWebViewString(evaluate(scenario,
                    "document.querySelector('[autocomplete=new-password]').value")));

            JSONArray captured = new JSONArray(decodeWebViewString(evaluate(scenario,
                    CredentialAutofill.captureFieldsScript())));
            assertEquals("person@example.com", captured.getString(0));
            assertEquals("test-secret", captured.getString(1));

            assertEquals("true", evaluate(scenario, "(function(){document.body.innerHTML=" +
                    JSONObject.quote("<input type='email' name='email'><input type='password' " +
                            "name='otp' autocomplete='one-time-code'>") + ";return true;})()"));
            JSONArray otpProbe = new JSONArray(decodeWebViewString(evaluate(scenario,
                    CredentialAutofill.captureFieldsScript())));
            assertEquals("OTP-only pages must not supply save-password credentials", "", otpProbe.getString(0));
            assertEquals("", otpProbe.getString(1));
        }
    }

    @Test public void adblockSeparatorCaretUsesAbpBoundaryOnAndroidRuntime() {
        AdBlockEngine engine = new AdBlockEngine();
        assertEquals(2, engine.updateCustomRules("||ads.example^\nfoo^bar"));
        assertTrue(engine.shouldBlock("https://ads.example/banner.js", "news.example"));
        assertFalse("Domain anchors must stop at a host boundary",
                engine.shouldBlock("https://ads.example.evil/banner.js", "news.example"));
        assertTrue("ABP ^ accepts a URL delimiter", engine.shouldBlock("https://cdn.example/foo/bar", "news.example"));
        assertTrue("ABP ^ accepts a query delimiter", engine.shouldBlock("https://cdn.example/foo?bar", "news.example"));
        assertFalse("ABP ^ must not match between adjacent alphanumeric characters",
                engine.shouldBlock("https://cdn.example/foobar", "news.example"));
        assertFalse("ABP ^ must consume exactly one separator",
                engine.shouldBlock("https://cdn.example/foo//bar", "news.example"));
    }

    @Test public void userscriptRequestCompletesAfterSpaRouteAndIsSuppressedAfterNavigation() throws Exception {
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String page = pages.url("/one");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, page));
            awaitPage(scenario, page, "Median fixture one");

            AtomicReference<WebView> viewRef = new AtomicReference<WebView>();
            onUi(scenario, activity -> viewRef.set(webView(activity)));
            WebView view = viewRef.get();
            String token = "instrumentation-token";
            String scriptId = "instrumentation-spa-xhr";
            String objectName = UserScriptStore.dispatchObjectName(token, scriptId);
            String dispatcher = "window.events=[];window[" + JSONObject.quote(objectName) +
                    "]={dispatch:function(t,i,e,p){if(t===" + JSONObject.quote(token) +
                    ")window.events.push({id:i,event:e,payload:p});}};true";
            assertEquals("true", evaluate(scenario, dispatcher));

            NetworkProbeHost host = new NetworkProbeHost(view, token, scriptId);
            UserScriptNetwork network = new UserScriptNetwork(new Handler(Looper.getMainLooper()), host);
            try {
                pages.gate("/xhr");
                assertTrue(new JSONObject(network.request(view, token, scriptId,
                        new JSONObject().put("u", pages.url("/xhr")).put("i", "spa-callback"),
                        page, host.generation)).optBoolean("ok"));
                pages.awaitGatedRequest();

                assertEquals("SPA route should stay in the same document",
                        pages.url("/spa-route"),
                        decodeWebViewString(evaluate(scenario,
                                "(function(){history.pushState({},'', '/spa-route');return location.href;})()")));
                pages.releaseGatedResponse();
                awaitUiValue(scenario, "SPA callback", "window.events.some(function(e){return e.id==='spa-callback'&&e.event==='load';})", "true");
                JSONObject spaEvent = new JSONObject(decodeWebViewString(evaluate(scenario,
                        "JSON.stringify(window.events.filter(function(e){return e.id==='spa-callback';})[0])")));
                assertEquals("load", spaEvent.getString("event"));
                assertEquals("spa-response", spaEvent.getJSONObject("payload").getString("responseText"));

                pages.gate("/xhr-stale");
                assertTrue(new JSONObject(network.request(view, token, scriptId,
                        new JSONObject().put("u", pages.url("/xhr-stale")).put("i", "stale-callback"),
                        pages.url("/spa-route"), host.generation)).optBoolean("ok"));
                pages.awaitGatedRequest();
                onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, pages.url("/two")));
                awaitPage(scenario, pages.url("/two"), "Median fixture two");
                host.invalidateDocument();
                assertEquals("true", evaluate(scenario, "window.events=[];" +
                        "window[" + JSONObject.quote(objectName) + "]={dispatch:function(t,i,e,p){window.events.push({id:i,event:e});}};true"));
                pages.releaseGatedResponse();
                assertTrue("The request worker should finish", host.awaitWorker(10, TimeUnit.SECONDS));
                SystemClock.sleep(250L);
                assertEquals("A response from the previous document must not dispatch",
                        "false", evaluate(scenario,
                                "window.events.some(function(e){return e.id==='stale-callback';})"));
            } finally {
                network.close();
                host.close();
            }
            pages.assertHealthy();
        }
    }

    private static String decodeWebViewString(String raw) throws Exception {
        return new JSONArray("[" + (raw == null ? "null" : raw) + "]").getString(0);
    }

    private static void awaitUiValue(ActivityScenario<MainActivity> scenario, String label,
                                     String expression, String expected) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + PAGE_TIMEOUT_MS;
        do {
            if (expected.equals(evaluate(scenario, expression))) return;
            SystemClock.sleep(50L);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Timed out waiting for " + label);
    }

    private static final class NetworkProbeHost implements UserScriptNetwork.Host, AutoCloseable {
        private final WebView source;
        private final String token;
        private final String scriptId;
        private final ExecutorService executor = Executors.newSingleThreadExecutor();
        private volatile long generation = 1L;
        private volatile boolean documentCurrent = true;
        private volatile CountDownLatch workerFinished = new CountDownLatch(0);

        NetworkProbeHost(WebView source, String token, String scriptId) {
            this.source = source;
            this.token = token;
            this.scriptId = scriptId;
        }

        @Override public boolean executeNetworkTask(Runnable task) {
            CountDownLatch finished = new CountDownLatch(1);
            workerFinished = finished;
            executor.execute(() -> {
                try { task.run(); } finally { finished.countDown(); }
            });
            return true;
        }

        @Override public boolean canConnect(String candidateScriptId, String url, String pageUrl) {
            return scriptId.equals(candidateScriptId);
        }

        @Override public boolean isCurrentRequestDocument(WebView candidate, String candidateToken,
                                                           String candidateScriptId, long requestGeneration) {
            return documentCurrent && candidate == source && token.equals(candidateToken) &&
                    scriptId.equals(candidateScriptId) && requestGeneration == generation;
        }

        @Override public void scheduleCookieFlush() {}

        void invalidateDocument() {
            documentCurrent = false;
            generation++;
        }

        boolean awaitWorker(long timeout, TimeUnit unit) throws InterruptedException {
            return workerFinished.await(timeout, unit);
        }

        @Override public void close() throws Exception {
            executor.shutdownNow();
            assertTrue("Network probe executor did not stop", executor.awaitTermination(5L, TimeUnit.SECONDS));
        }
    }

    @Test public void generatedHomeKeepsItsTrustedOriginAndDocumentToken() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            onUi(scenario, activity -> {
                assertEquals(HOME, currentPageUrl(activity));
                assertEquals(HOME, webView(activity).getUrl());
                Set<?> trusted = (Set<?>) field(activity, "trustedHomeViews");
                assertTrue(trusted.contains(webView(activity)));
            });
            assertEquals("true", evaluate(scenario,
                    "document.querySelector('#form') !== null && document.querySelector('#q') !== null"));
        }
    }

    private static String shortcutSelector(String url) {
        return "document.querySelector('a.shortcut[href=\"median://open?url=" + Uri.encode(url) + "\"]')";
    }

    // Require one visual selection, with matching accessibility state on every button.
    private static final String SELECTED_ENGINE =
            "(function(){var a=document.querySelectorAll('.chip.active');" +
            "if(a.length!==1||a[0].getAttribute('aria-pressed')!=='true'||" +
            "document.querySelector('.chip:not(.active):not([aria-pressed=false])'))return null;" +
            "return a[0].getAttribute('data-e')})()";

    @Test @SdkSuppress(minSdkVersion = 29)
    public void deletedCustomEngineStaysAbsentAfterShortcutBack() throws Exception {
        checkCustomEngineAfterShortcutBack(null);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void renamedCustomEngineKeepsNewLabelAfterShortcutBack() throws Exception {
        checkCustomEngineAfterShortcutBack("Renamed fixture");
    }

    private static void assertCustomEngine(SearchEngineStore store, SearchEngineStore.Engine original,
                                           String newName) {
        SearchEngineStore.Engine current = store.get(original.id);
        if (newName == null) {
            assertNull(current);
        } else {
            assertNotNull(current);
            assertEquals(newName, current.name);
            assertEquals(original.template, current.template);
        }
    }

    private void checkCustomEngineAfterShortcutBack(String newName) throws Exception {
        assertTrue(preferences.edit().remove("custom_search_engines_v2").remove("custom_search_template")
                .putString("search_engine", "google").putBoolean("home_show_engines", true)
                .putBoolean("home_show_shortcuts", true).commit());
        SearchEngineStore.Engine engine = new SearchEngineStore(preferences)
                .add("Original fixture", "https://example.invalid/search?q=%s");
        // Compare all labels for this ID so a duplicate or stale chip cannot pass.
        String labels = "Array.prototype.map.call(document.querySelectorAll('.chip[data-e=\"" + engine.id +
                "\"]'),function(c){return c.textContent})";
        String expected = newName == null ? "[]" : new JSONArray().put(newName).toString();
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String earlier = pages.url("/earlier");
            String shortcut = pages.url("/two");
            String link = shortcutSelector(shortcut);
            try {
                onUi(scenario, activity -> {
                    BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                    assertNotNull(store.addBookmark("Custom engine fixture", shortcut));
                    invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier);
                });
                awaitPage(scenario, earlier, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
                awaitTrustedHome(scenario);
                assertEquals(new JSONArray().put(engine.name).toString(), evaluate(scenario, labels));
                assertEquals("\"google\"", evaluate(scenario, SELECTED_ENGINE));
                boolean delete = newName == null;
                onUi(scenario, activity -> invoke(activity, delete ? "confirmDeleteSearchEngine" : "showCustomSearchEditor",
                        new Class<?>[] { SearchEngineStore.Engine.class, Runnable.class }, engine, null));
                int title = delete ? R.string.settings_search_delete_title : R.string.settings_search_edit_title;
                withHomeDialog(scenario, title, root -> {
                    TextView name = findPanelText(root, engine.name);
                    assertNotNull(name);
                    if (!delete) {
                        assertTrue(name instanceof EditText);
                        assertNotNull(findPanelText(root, engine.template));
                        name.setText(newName);
                    }
                    assertTrue(root.findViewById(android.R.id.button1).performClick());
                });
                awaitUi(scenario, "custom engine list after change", PAGE_TIMEOUT_MS, activity -> {
                    OverlayController overlays = (OverlayController) field(activity, "overlays");
                    if (!overlays.isShowing() || overlays.isDismissing()) return false;
                    assertCustomEngine((SearchEngineStore) field(activity, "searchEngines"), engine, newName);
                    overlays.dismiss();
                    return true;
                });
                awaitUi(scenario, "close custom engine list", PAGE_TIMEOUT_MS, activity -> {
                    OverlayController overlays = (OverlayController) field(activity, "overlays");
                    return !overlays.isShowing() && !overlays.isDismissing();
                });
                assertCustomEngine(new SearchEngineStore(preferences), engine, newName);
                awaitUiValue(scenario, "foreground custom engine labels", "!!" + link + " && " + labels, expected);
                awaitTrustedHome(scenario);
                assertEquals("\"google\"", evaluate(scenario, SELECTED_ENGINE));
                for (int trip = 0; trip < 2; trip++) {
                    evaluate(scenario, link + ".click()");
                    awaitPage(scenario, shortcut, "Median fixture two");
                    pressBrowserBack(scenario);
                    awaitTrustedHome(scenario);
                    assertEquals("google", preferences.getString("search_engine", ""));
                    assertEquals("custom engine labels after Back", expected, evaluate(scenario, labels));
                    assertEquals("\"google\"", evaluate(scenario, SELECTED_ENGINE));
                }
                pressBrowserBack(scenario);
                awaitPage(scenario, earlier, "Median fixture one");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(shortcut));
            }
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void engineSelectionSurvivesShortcutBack() throws Exception {
        assertTrue(preferences.edit().putString("search_engine", "google")
                .putBoolean("home_show_engines", true).putBoolean("home_show_shortcuts", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String earlier = pages.url("/earlier");
            String shortcut = pages.url("/two");
            String link = shortcutSelector(shortcut);
            try {
                onUi(scenario, activity -> {
                    BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                    assertNotNull(store.addBookmark("Engine fixture", shortcut));
                    invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier);
                });
                awaitPage(scenario, earlier, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
                awaitTrustedHome(scenario);
                assertEquals("\"google\"", evaluate(scenario, SELECTED_ENGINE));
                onUi(scenario, activity -> {
                    invoke(activity, "showSearchEngineDialog", new Class<?>[] { Runnable.class }, (Object) null);
                    View row = findPanelText(activePanel(activity), "Bing");
                    assertNotNull(row);
                    while (!row.isClickable() && row.getParent() instanceof View) row = (View) row.getParent();
                    assertTrue(row.performClick());
                });
                awaitUi(scenario, "close engine picker", PAGE_TIMEOUT_MS, activity -> {
                    OverlayController overlays = (OverlayController) field(activity, "overlays");
                    return !overlays.isShowing() && !overlays.isDismissing();
                });
                assertEquals("bing", preferences.getString("search_engine", ""));
                awaitUiValue(scenario, "Bing selected", SELECTED_ENGINE, "\"bing\"");
                awaitTrustedHome(scenario);
                evaluate(scenario, link + ".click()");
                awaitPage(scenario, shortcut, "Median fixture two");
                pressBrowserBack(scenario);
                awaitTrustedHome(scenario);
                assertEquals("bing", preferences.getString("search_engine", ""));
                assertEquals("engine after Back", "\"bing\"", evaluate(scenario, SELECTED_ENGINE));

                // The in-page picker updates in place, without a reload or a search.
                evaluate(scenario, "window.engineFixture=true;document.querySelector('.chip[data-e=google]').click()");
                awaitUi(scenario, "Google preference", PAGE_TIMEOUT_MS,
                        activity -> "google".equals(preferences.getString("search_engine", "")));
                // Cross the delayed Back repair callbacks as well as the initial click.
                awaitBackRepairWindow(scenario);
                awaitTrustedHome(scenario);
                assertEquals("true", evaluate(scenario, "window.engineFixture===true"));
                assertEquals("\"google\"", evaluate(scenario, SELECTED_ENGINE));
                evaluate(scenario, link + ".click()");
                awaitPage(scenario, shortcut, "Median fixture two");
                pressBrowserBack(scenario);
                awaitTrustedHome(scenario);
                assertEquals("\"google\"", evaluate(scenario, SELECTED_ENGINE));
                pressBrowserBack(scenario);
                awaitPage(scenario, earlier, "Median fixture one");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(shortcut));
            }
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void hiddenSearchStaysHiddenAfterShortcutBack() throws Exception {
        assertTrue(preferences.edit().putString("home_search_style", "solid")
                .putBoolean("home_show_shortcuts", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String earlier = pages.url("/earlier");
            String shortcut = pages.url("/two");
            String link = shortcutSelector(shortcut);
            String hidden = "!document.querySelector('#form,#q') && !!" + link;
            try {
                onUi(scenario, activity -> {
                    BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                    assertNotNull(store.addBookmark("Layout fixture", shortcut));
                    invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier);
                });
                awaitPage(scenario, earlier, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
                awaitTrustedHome(scenario);
                assertEquals("true", evaluate(scenario, "!!document.querySelector('#form #q') && !!" + link));
                onUi(scenario, activity -> {
                    invoke(activity, "showHomeCustomization", new Class<?>[0]);
                    clickSetting(activity, R.string.settings_home_sheet_search);
                });
                awaitUi(scenario, "search appearance", PAGE_TIMEOUT_MS, activity -> {
                    OverlayController overlays = (OverlayController) field(activity, "overlays");
                    if (!overlays.isShowing() || overlays.isDismissing()) return false;
                    View row = findPanelText(activePanel(activity), activity.getString(R.string.settings_home_row_search_short,
                            activity.getString(R.string.settings_home_value_solid)));
                    if (row == null) return false;
                    while (!row.isClickable() && row.getParent() instanceof View) row = (View) row.getParent();
                    assertTrue(row.performClick());
                    return true;
                });
                selectHomeDialogItem(scenario, R.string.settings_home_sheet_search, R.string.settings_home_value_hidden);
                awaitUi(scenario, "hidden search setting", PAGE_TIMEOUT_MS, activity -> {
                    OverlayController overlays = (OverlayController) field(activity, "overlays");
                    return overlays.isShowing() && !overlays.isDismissing() && findPanelText(activePanel(activity),
                            activity.getString(R.string.settings_home_row_search_short,
                                    activity.getString(R.string.settings_home_value_hidden))) != null;
                });
                onUi(scenario, activity -> ((OverlayController) field(activity, "overlays")).dismiss());
                awaitUi(scenario, "close appearance", PAGE_TIMEOUT_MS, activity -> {
                    OverlayController overlays = (OverlayController) field(activity, "overlays");
                    return !overlays.isShowing() && !overlays.isDismissing();
                });
                assertFalse(preferences.getBoolean("home_show_search", true));
                awaitUiValue(scenario, "hidden search with shortcut", hidden, "true");
                awaitTrustedHome(scenario);
                for (int trip = 0; trip < 2; trip++) {
                    evaluate(scenario, link + ".click()");
                    awaitPage(scenario, shortcut, "Median fixture two");
                    pressBrowserBack(scenario);
                    awaitTrustedHome(scenario);
                    assertFalse(preferences.getBoolean("home_show_search", true));
                    assertEquals("shortcut after Back", "true", evaluate(scenario, "!!" + link));
                    assertEquals("search elements after Back", "false",
                            evaluate(scenario, "!!document.querySelector('#form,#q')"));
                }
                pressBrowserBack(scenario);
                awaitPage(scenario, earlier, "Median fixture one");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(shortcut));
            }
        }
    }

    private static void awaitBackRepairWindow(ActivityScenario<MainActivity> scenario) throws Exception {
        // Post on the same queue, past both delayed Back repairs (180 and 520 ms).
        CountDownLatch settled = new CountDownLatch(1);
        onUi(scenario, activity -> webView(activity).postDelayed(settled::countDown, 650L));
        assertTrue(settled.await(PAGE_TIMEOUT_MS, TimeUnit.MILLISECONDS));
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void directThemeSwitchPreservesEarlierPageAndForwardHome() throws Exception {
        checkDirectThemeSwitch(false);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void directThemeSwitchPreservesEarlierPageAndSandbox() throws Exception {
        checkDirectThemeSwitch(true);
    }

    private void checkDirectThemeSwitch(boolean html) throws Exception {
        useSyntheticSettings(ThemeMode.LIGHT);
        if (html) assertTrue(preferences.edit().putString("home_custom_html", LOCAL_HTML_FIXTURE)
                .putLong("home_custom_html_version", 1L).putBoolean("home_custom_html_enabled", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitThemedHome(scenario, ThemeMode.LIGHT, html);
            String earlier = pages.url("/earlier");
            try {
                onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier));
                awaitPage(scenario, earlier, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
                awaitThemedHome(scenario, ThemeMode.LIGHT, html);
                switchHomeTheme(scenario, ThemeMode.DARK, html);
                onUi(scenario, activity -> {
                    WebView view = webView(activity);
                    WebBackForwardList history = view.copyBackForwardList();
                    int previous = history.getCurrentIndex() + (int) invoke(activity, "homeHistoryOffset",
                            new Class<?>[] { WebView.class, int.class }, view, -1);
                    assertTrue("Theme switch discarded the page before home", previous >= 0);
                    assertEquals(earlier, history.getItemAtIndex(previous).getUrl());
                    View back = (View) field(activity, "backButton");
                    assertTrue(back.isEnabled());
                    assertTrue(back.performClick());
                });
                awaitPage(scenario, earlier, "Median fixture one");
                awaitBackRepairWindow(scenario);
                onUi(scenario, activity -> {
                    assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                    assertFalse(((Set<?>) field(activity, "customHomeViews")).contains(webView(activity)));
                    WebView view = webView(activity);
                    WebBackForwardList history = view.copyBackForwardList();
                    // Forward must skip obsolete colors, not visit one and repair it afterwards.
                    assertEquals(history.getSize() - 1, history.getCurrentIndex() + (int) invoke(activity,
                            "homeHistoryOffset", new Class<?>[] { WebView.class, int.class }, view, 1));
                    View forward = (View) field(activity, "forwardButton");
                    assertTrue(forward.isEnabled());
                    assertTrue(forward.performClick());
                });
                awaitThemedHome(scenario, ThemeMode.DARK, html);
                onUi(scenario, activity -> assertFalse(webView(activity).canGoForward()));
                switchHomeTheme(scenario, ThemeMode.LIGHT, html);
                switchHomeTheme(scenario, ThemeMode.DARK, html);
                pressBrowserBack(scenario);
                awaitPage(scenario, earlier, "Median fixture one");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeHistory(earlier));
            }
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void directThemeSwitchLeavesNoBackTargetOnFirstHome() throws Exception {
        useSyntheticSettings(ThemeMode.LIGHT);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitThemedHome(scenario, ThemeMode.LIGHT, false);
            for (String mode : new String[] { ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.DARK }) {
                switchHomeTheme(scenario, mode, false);
                onUi(scenario, activity -> {
                    assertEquals(false, invoke(activity, "canNavigateBack", new Class<?>[] { WebView.class },
                            webView(activity)));
                    assertFalse(((View) field(activity, "backButton")).isEnabled());
                    assertFalse(webView(activity).canGoForward());
                });
            }
        }
    }

    private static void switchHomeTheme(ActivityScenario<MainActivity> scenario, String mode, boolean html)
            throws Exception {
        onUi(scenario, activity -> invoke(activity, "applyThemeMode",
                new Class<?>[] { String.class, boolean.class }, mode, true));
        awaitThemedHome(scenario, mode, html);
    }

    private static void awaitThemedHome(ActivityScenario<MainActivity> scenario, String mode, boolean html)
            throws Exception {
        awaitUiValue(scenario, mode + " home", "document.querySelector('meta[name=color-scheme]').content",
                JSONObject.quote(mode));
        awaitTrustedHome(scenario);
        if (html) awaitCustomFrame(scenario);
        else awaitDefaultHome(scenario);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void themeSwitchOnShortcutPreservesEarlierHistory() throws Exception {
        checkDeferredThemeSwitch(false);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void themeSwitchBeforeForwardRestoresDarkHomeAndEarlierHistory() throws Exception {
        checkDeferredThemeSwitch(true);
    }

    private void checkDeferredThemeSwitch(boolean returnViaForward) throws Exception {
        assertTrue(preferences.edit().putString(ThemeMode.PREF_KEY, ThemeMode.LIGHT)
                .putBoolean("home_show_shortcuts", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String earlier = pages.url("/earlier");
            String shortcut = pages.url("/two");
            String scheme = "document.querySelector('meta[name=color-scheme]').content";
            try {
                onUi(scenario, activity -> {
                    BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                    assertNotNull(store.addBookmark("Theme return fixture", shortcut));
                    invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier);
                });
                awaitPage(scenario, earlier, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
                awaitTrustedHome(scenario);
                assertEquals("\"light\"", evaluate(scenario, scheme));
                if (returnViaForward) {
                    pressBrowserBack(scenario);
                    awaitPage(scenario, earlier, "Median fixture one");
                    // A pending Back retry must not repair the home on Forward for us.
                    awaitBackRepairWindow(scenario);
                } else {
                    evaluate(scenario, shortcutSelector(shortcut) + ".click()");
                    awaitPage(scenario, shortcut, "Median fixture two");
                }
                assertEquals("true", evaluate(scenario, "window.themeMarker=true"));
                onUi(scenario, activity -> invoke(activity, "applyThemeMode",
                        new Class<?>[] { String.class, boolean.class }, ThemeMode.DARK, false));
                awaitPage(scenario, returnViaForward ? earlier : shortcut,
                        returnViaForward ? "Median fixture one" : "Median fixture two");
                assertEquals("true", evaluate(scenario, "window.themeMarker===true"));
                if (returnViaForward) {
                    onUi(scenario, activity -> {
                        assertFalse(((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                        assertTrue(webView(activity).canGoForward());
                        View forward = (View) field(activity, "forwardButton");
                        assertTrue(forward.isEnabled());
                        assertTrue(forward.performClick());
                    });
                } else {
                    pressBrowserBack(scenario);
                }
                awaitTrustedHome(scenario);
                assertEquals("\"dark\"", evaluate(scenario, scheme));
                evaluate(scenario, shortcutSelector(shortcut) + ".click()");
                awaitPage(scenario, shortcut, "Median fixture two");
                pressBrowserBack(scenario);
                awaitTrustedHome(scenario);
                assertEquals("\"dark\"", evaluate(scenario, scheme));
                onUi(scenario, activity -> {
                    WebBackForwardList history = webView(activity).copyBackForwardList();
                    for (int i = history.getCurrentIndex() - 1; i >= 0; i--) {
                        if (earlier.equals(history.getItemAtIndex(i).getUrl())) return;
                    }
                    throw new AssertionError("Deferred theme repair discarded the page before home");
                });
                pressBrowserBack(scenario);
                awaitPage(scenario, earlier, "Median fixture one");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(shortcut));
            }
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void themeSwitchRefreshesLiveHomeAndRestoredDocument() throws Exception {
        org.junit.Assume.assumeTrue(DeviceProfile.detect(ApplicationProvider.getApplicationContext())
                .hotWebViewLimit("performance") > 1);
        assertTrue(preferences.edit().putString(ThemeMode.PREF_KEY, ThemeMode.LIGHT)
                .putBoolean("home_show_shortcuts", true).putString("performance_mode", "performance").commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String earlier = pages.url("/earlier");
            String shortcut = pages.url("/two");
            String scheme = "document.querySelector('meta[name=color-scheme]').content";
            AtomicReference<WebView> original = new AtomicReference<>();
            try {
                onUi(scenario, activity -> {
                    BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                    assertNotNull(store.addBookmark("Theme fixture", shortcut));
                    invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier);
                });
                awaitPage(scenario, earlier, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
                awaitTrustedHome(scenario);
                assertEquals("\"light\"", evaluate(scenario, scheme));
                onUi(scenario, activity -> {
                    original.set(webView(activity));
                    invoke(activity, "newTab", new Class<?>[0]);
                });
                awaitTrustedHome(scenario);
                assertEquals("\"light\"", evaluate(scenario, scheme));
                onUi(scenario, activity -> {
                    assertNotSame(original.get(), webView(activity));
                    assertSame(original.get(), tabField(tabs(activity).get(0), "liveView"));
                    invoke(activity, "applyThemeMode", new Class<?>[] { String.class, boolean.class },
                            ThemeMode.DARK, false);
                });
                awaitUiValue(scenario, "dark foreground home", scheme, "\"dark\"");
                awaitTrustedHome(scenario);
                onUi(scenario, activity -> {
                    assertSame(original.get(), tabField(tabs(activity).get(0), "liveView"));
                    invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
                    assertSame(original.get(), webView(activity));
                });
                awaitUiValue(scenario, "dark reactivated live home", scheme, "\"dark\"");
                awaitTrustedHome(scenario);
                evaluate(scenario, shortcutSelector(shortcut) + ".click()");
                awaitPage(scenario, shortcut, "Median fixture two");
                pressBrowserBack(scenario);
                awaitTrustedHome(scenario);
                assertEquals("\"dark\"", evaluate(scenario, scheme));
                pressBrowserBack(scenario);
                awaitPage(scenario, earlier, "Median fixture one");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(shortcut));
            }
        }
    }

    private static void awaitShortcutOrder(ActivityScenario<MainActivity> scenario, String first, String second)
            throws Exception {
        awaitUiValue(scenario, "first two shortcut targets in order",
                "(function(){var a=document.querySelectorAll('.shortcuts a.shortcut');" +
                "return a.length>=2 && a[0]===" + shortcutSelector(first) + " && a[1]===" +
                shortcutSelector(second) + ";})()", "true");
        awaitTrustedHome(scenario);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void pinnedShortcutOrderSurvivesLiveTabSwitchAndRepeatedBack() throws Exception {
        org.junit.Assume.assumeTrue(DeviceProfile.detect(ApplicationProvider.getApplicationContext())
                .hotWebViewLimit("performance") > 1);
        try (LocalPages pages = new LocalPages()) {
            String earlier = pages.url("/earlier"), one = pages.url("/one"), two = pages.url("/two");
            // Fix the starting positions independently of bookmark timestamps and existing order.
            assertTrue(preferences.edit().putBoolean("home_show_shortcuts", true)
                    .putString("performance_mode", "performance")
                    .putString("home_shortcut_order", new JSONArray().put(one).put(two).toString()).commit());
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                awaitBrowserReady(scenario);
                awaitTrustedHome(scenario);
                AtomicReference<WebView> original = new AtomicReference<>();
                onUi(scenario, activity -> {
                    BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                    // Require spare capacity in the debug library so the fixtures cannot evict old rows.
                    assertTrue(store.bookmarks().size() + 2 <= 1500 && store.historyCount() + 3 <= 1200);
                    assertNull(store.bookmark(one));
                    assertNull(store.bookmark(two));
                    assertTrue(store.recentHistory(1, pages.url("/")).isEmpty());
                });
                try {
                    onUi(scenario, activity -> {
                        BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                        // Newest first would also put one first; a lost pin must not pass by chance.
                        assertNotNull(store.addBookmark("Order two", two));
                        assertNotNull(store.addBookmark("Order one", one));
                        invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier);
                    });
                    awaitPage(scenario, earlier, "Median fixture one");
                    onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
                    awaitShortcutOrder(scenario, one, two);
                    onUi(scenario, activity -> {
                        original.set(webView(activity));
                        invoke(activity, "newTab", new Class<?>[0]);
                    });
                    awaitShortcutOrder(scenario, one, two);
                    // Use the rendered link's context-menu handler and the native sheet, not a direct save.
                    assertEquals("false", evaluate(scenario, shortcutSelector(two) +
                            ".dispatchEvent(new MouseEvent('contextmenu',{bubbles:true,cancelable:true}))"));
                    awaitUi(scenario, "second shortcut menu", PAGE_TIMEOUT_MS, activity -> {
                        OverlayController overlays = (OverlayController) field(activity, "overlays");
                        return overlays.isShowing() && !overlays.isDismissing() &&
                                findPanelText(activePanel(activity), two) != null;
                    });
                    onUi(scenario, activity -> {
                        assertNotSame(original.get(), webView(activity));
                        assertSame(original.get(), tabField(tabs(activity).get(0), "liveView"));
                        String[] labels = activity.getString(R.string.menu_shortcut_pin_top).split("\n", 2);
                        View row = findPanelText(activePanel(activity), labels[0]);
                        assertNotNull(row);
                        while (!row.isClickable() && row.getParent() instanceof View) row = (View) row.getParent();
                        assertNotNull(findPanelText(row, labels[1]));
                        assertTrue(row.isEnabled() && row.isFocusable() && row.performClick());
                    });
                    awaitShortcutOrder(scenario, two, one);
                    JSONArray order = new JSONArray(preferences.getString("home_shortcut_order", ""));
                    assertEquals(two, order.getString(0));
                    assertEquals(one, order.getString(1));
                    onUi(scenario, activity -> {
                        assertSame(original.get(), tabField(tabs(activity).get(0), "liveView"));
                        invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
                        assertSame(original.get(), webView(activity));
                    });
                    awaitShortcutOrder(scenario, two, one);
                    for (String url : new String[] { two, one }) {
                        evaluate(scenario, shortcutSelector(url) + ".click()");
                        awaitPage(scenario, url, two.equals(url) ? "Median fixture two" : "Median fixture one");
                        pressBrowserBack(scenario);
                        awaitShortcutOrder(scenario, two, one);
                    }
                    pressBrowserBack(scenario);
                    awaitPage(scenario, earlier, "Median fixture one");
                    pages.assertHealthy();
                } finally {
                    onUi(scenario, activity -> {
                        BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                        store.removeBookmark(one);
                        store.removeBookmark(two);
                        for (String url : new String[] { earlier, one, two }) store.removeHistory(url);
                    });
                }
            }
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void removedShortcutDisappearsWhenReturningToLiveHome() throws Exception {
        org.junit.Assume.assumeTrue(DeviceProfile.detect(ApplicationProvider.getApplicationContext())
                .hotWebViewLimit("performance") > 1);
        assertTrue(preferences.edit().putBoolean("home_show_shortcuts", true)
                .putString("performance_mode", "performance").commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String earlier = pages.url("/earlier");
            String removed = pages.url("/one");
            String kept = pages.url("/two");
            String both = "!!" + shortcutSelector(removed) + " && !!" + shortcutSelector(kept);
            String updated = "!" + shortcutSelector(removed) + " && !!" + shortcutSelector(kept);
            AtomicReference<WebView> original = new AtomicReference<>();
            try {
                onUi(scenario, activity -> {
                    BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                    assertNotNull(store.addBookmark("Remove fixture", removed));
                    assertNotNull(store.addBookmark("Keep fixture", kept));
                    invoke(activity, "loadInput", new Class<?>[] { String.class }, earlier);
                });
                awaitPage(scenario, earlier, "Median fixture one");
                onUi(scenario, activity -> invoke(activity, "showHome", new Class<?>[0]));
                awaitTrustedHome(scenario);
                assertEquals("true", evaluate(scenario, both));
                onUi(scenario, activity -> {
                    original.set(webView(activity));
                    invoke(activity, "newTab", new Class<?>[0]);
                });
                awaitTrustedHome(scenario);
                assertEquals("true", evaluate(scenario, both));
                onUi(scenario, activity -> {
                    assertNotSame(original.get(), webView(activity));
                    assertSame(original.get(), tabField(tabs(activity).get(0), "liveView"));
                    Object item = invoke(activity, "homeShortcutFor", new Class<?>[] { String.class }, removed);
                    assertNotNull(item);
                    invoke(activity, "removeHomeShortcut", new Class<?>[] { HomePage.Shortcut.class }, item);
                });
                withHomeDialog(scenario, R.string.menu_shortcut_remove_title,
                        root -> assertTrue(root.findViewById(android.R.id.button1).performClick()));
                awaitUiValue(scenario, "foreground shortcut removal", updated, "true");
                awaitTrustedHome(scenario);
                onUi(scenario, activity -> {
                    assertSame(original.get(), tabField(tabs(activity).get(0), "liveView"));
                    invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
                    assertSame(original.get(), webView(activity));
                });
                awaitUiValue(scenario, "shortcut removal on reactivated live home", updated, "true");
                awaitTrustedHome(scenario);
                evaluate(scenario, shortcutSelector(kept) + ".click()");
                awaitPage(scenario, kept, "Median fixture two");
                pressBrowserBack(scenario);
                awaitTrustedHome(scenario);
                assertEquals("true", evaluate(scenario, updated));
                pressBrowserBack(scenario);
                awaitPage(scenario, earlier, "Median fixture one");
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> {
                    BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                    store.removeBookmark(removed);
                    store.removeBookmark(kept);
                });
            }
        }
    }

    @Test public void homeShortcutOpensAgainAfterEdgeBack() throws Exception {
        assertTrue(preferences.edit().putBoolean("home_show_shortcuts", true)
                .putBoolean("edge_navigation", true).commit());
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String url = pages.url("/one");
            String shortcut = shortcutSelector(url);
            onUi(scenario, activity -> {
                BrowserDataStore store = (BrowserDataStore) field(activity, "dataStore");
                assertNotNull(store.addBookmark("Local fixture", url));
            });
            try {
                // Start with the saved bookmark in the tab's first history entry.
                onUi(scenario, activity -> invoke(activity, "newTab", new Class<?>[0]));
                awaitTrustedHome(scenario);
                for (int i = 0; i < 2; i++) {
                    assertEquals("true", evaluate(scenario, "!!" + shortcut));
                    evaluate(scenario, shortcut + ".click()");
                    awaitPage(scenario, url, "Median fixture one");
                    onUi(scenario, activity -> {
                        WebView view = webView(activity);
                        assertTrue(view.canGoBack());
                        long down = SystemClock.uptimeMillis();
                        int[] swipe = { MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP };
                        for (int action : swipe) {
                            float x = action == MotionEvent.ACTION_DOWN ? 1f : view.getWidth() / 2f;
                            MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                                    x, view.getHeight() / 2f, 0);
                            try { view.dispatchTouchEvent(event); } finally { event.recycle(); }
                        }
                    });
                    awaitTrustedHome(scenario);
                    onUi(scenario, activity -> assertTrue(webView(activity).canGoForward()));
                }
                pages.assertHealthy();
            } finally {
                onUi(scenario, activity -> ((BrowserDataStore) field(activity, "dataStore")).removeBookmark(url));
            }
        }
    }

    @Test public void exportedActivityRejectsNonHttpExplicitIntent() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        String[] blocked = {
                "file:///sdcard/private.txt",
                "content://com.example.untrusted/private",
                "data:text/html,<title>unsafe-intent</title>",
                "javascript:document.documentElement.setAttribute('data-unsafe-intent','executed')"
        };
        Intent malicious = new Intent(Intent.ACTION_VIEW, Uri.parse(blocked[0]));
        malicious.setClass(context, MainActivity.class);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(malicious)) {
            AtomicReference<MainActivity> launched = new AtomicReference<MainActivity>();
            AtomicReference<Intent> launchIntent = new AtomicReference<Intent>();
            onUi(scenario, activity -> {
                launched.set(activity);
                launchIntent.set(new Intent(activity.getIntent()));
            });
            try {
                awaitBrowserReady(scenario);
                awaitTrustedHome(scenario);
                assertEquals("false", evaluate(scenario,
                        "document.documentElement.hasAttribute('data-unsafe-intent')"));

                for (String url : blocked) {
                    // Dispatch through Android from the existing Activity, retaining its task.
                    // The manifest's singleTask path must deliver onNewIntent to this same instance.
                    Intent repeated = new Intent(Intent.ACTION_VIEW,
                            Uri.parse(url + (url.startsWith("javascript:") ? ";void(0)" : "#repeated")));
                    repeated.setClass(context, MainActivity.class);
                    repeated.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    onUi(scenario, activity -> activity.startActivity(repeated));
                    awaitUi(scenario, "onNewIntent delivery for " + url, PAGE_TIMEOUT_MS,
                            activity -> repeated.getDataString().equals(activity.getIntent().getDataString()));
                    onUi(scenario, activity -> assertSame("Intent must reuse the launched Activity", launched.get(), activity));
                    awaitTrustedHome(scenario);
                    assertEquals("false", evaluate(scenario,
                            "document.documentElement.hasAttribute('data-unsafe-intent')"));
                }
            } finally {
                // Production deliberately stores the latest Intent. Restore the launch identity
                // only for ActivityScenario cleanup so its lifecycle matcher can observe destroy.
                onUi(scenario, activity -> activity.setIntent(launchIntent.get()));
            }
        }
    }

    @Test public void localNavigationAndProductionStateCaptureSurviveActivityRecreation() throws Exception {
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String first = pages.url("/one");
            String second = pages.url("/two");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, first));
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, second));
            awaitPage(scenario, second, "Median fixture two");
            onUi(scenario, activity -> {
                assertTrue(webView(activity).canGoBack());
                webView(activity).goBack();
            });
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> {
                assertTrue(webView(activity).canGoForward());
                webView(activity).goForward();
            });
            awaitPage(scenario, second, "Median fixture two");

            onUi(scenario, activity -> {
                Bundle captured = (Bundle) invoke(null, "captureWebViewState",
                        new Class<?>[] { WebView.class }, webView(activity));
                assertNotNull("Production state capture must preserve a small real history", captured);
                assertFalse(captured.isEmpty());
            });
            // This also runs the real onSaveInstanceState -> captureWebViewState -> restoreState path.
            scenario.recreate();
            awaitBrowserReady(scenario);
            awaitPage(scenario, second, "Median fixture two");
            onUi(scenario, activity -> {
                WebBackForwardList history = webView(activity).copyBackForwardList();
                assertEquals(second, history.getCurrentItem().getUrl());
                assertTrue(history.getCurrentIndex() > 0);
                assertEquals(first, history.getItemAtIndex(history.getCurrentIndex() - 1).getUrl());
                webView(activity).goBack();
            });
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> {
                assertTrue(webView(activity).canGoForward());
                webView(activity).goForward();
            });
            awaitPage(scenario, second, "Median fixture two");
            pages.assertHealthy();
        }
    }

    @Test public void frozenTabsRestoreHistoryAndClosingCleansOnlyTheirScriptState() throws Exception {
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String first = pages.url("/one");
            String second = pages.url("/two");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, first));
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, second));
            awaitPage(scenario, second, "Median fixture two");

            AtomicReference<String> firstId = new AtomicReference<String>();
            AtomicReference<String> secondId = new AtomicReference<String>();
            onUi(scenario, activity -> {
                firstId.set(activeScriptTabId(activity));
                // Seed the real GM tab backing store; switching, freezing and cleanup below
                // exercise production lifecycle paths rather than a replacement WebViewClient.
                ScriptTabStateStore values = (ScriptTabStateStore) field(activity, "scriptTabValues");
                assertTrue(values.put("instrumentation|" + firstId.get(), "{\"tab\":\"first\"}"));
                invoke(activity, "openUrlInNewTab", new Class<?>[] { String.class, boolean.class }, first, true);
            });
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> {
                assertEquals(2, tabs(activity).size());
                assertEquals(1, ((Integer) field(activity, "currentTabIndex")).intValue());
                secondId.set(activeScriptTabId(activity));
                assertFalse("Distinct tabs need distinct GM tab identities", firstId.get().equals(secondId.get()));
                ScriptTabStateStore values = (ScriptTabStateStore) field(activity, "scriptTabValues");
                assertTrue(values.put("instrumentation|" + secondId.get(), "{\"tab\":\"second\"}"));

                // This is the production memory-pressure freeze path. It also covers devices
                // whose one-renderer policy already froze the previous tab during activation.
                invoke(activity, "releaseInactiveTabStates", new Class<?>[0]);
                Object frozen = tabs(activity).get(0);
                assertNull("Background renderer must be released", tabField(frozen, "liveView"));
                assertNotNull("Small frozen history must remain restorable", tabField(frozen, "state"));
                assertEquals("{\"tab\":\"first\"}", values.get("instrumentation|" + firstId.get()));
                invoke(activity, "switchTab", new Class<?>[] { int.class }, 0);
            });
            awaitPage(scenario, second, "Median fixture two");
            onUi(scenario, activity -> {
                assertEquals(firstId.get(), activeScriptTabId(activity));
                WebBackForwardList history = webView(activity).copyBackForwardList();
                assertTrue(history.getCurrentIndex() > 0);
                assertEquals(first, history.getItemAtIndex(history.getCurrentIndex() - 1).getUrl());
                webView(activity).goBack();
            });
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> webView(activity).goForward());
            awaitPage(scenario, second, "Median fixture two");
            onUi(scenario, activity -> invoke(activity, "closeCurrentTab", new Class<?>[0]));
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> {
                assertEquals(1, tabs(activity).size());
                assertEquals(0, ((Integer) field(activity, "currentTabIndex")).intValue());
                assertEquals(secondId.get(), activeScriptTabId(activity));
                ScriptTabStateStore values = (ScriptTabStateStore) field(activity, "scriptTabValues");
                assertNull("Closing a tab must remove its GM tab state", values.get("instrumentation|" + firstId.get()));
                assertEquals("{\"tab\":\"second\"}", values.get("instrumentation|" + secondId.get()));
            });
            pages.assertHealthy();
        }
    }

    @Test public void multipleTabsAndSelectionSurviveActivityRecreation() throws Exception {
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            awaitTrustedHome(scenario);
            String first = pages.url("/one");
            String second = pages.url("/two");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, first));
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> {
                // Pinning is session metadata and must follow the tab through recreation.
                Field pinned = tabs(activity).get(0).getClass().getDeclaredField("pinned");
                pinned.setAccessible(true);
                pinned.setBoolean(tabs(activity).get(0), true);
                invoke(activity, "openUrlInNewTab", new Class<?>[] { String.class, boolean.class }, second, true);
            });
            awaitPage(scenario, second, "Median fixture two");
            onUi(scenario, activity -> {
                assertEquals(2, tabs(activity).size());
                assertEquals(1, ((Integer) field(activity, "currentTabIndex")).intValue());
            });

            // ActivityScenario invokes Android's actual save/destroy/create/restore sequence.
            // No preference change is needed: configuration recreation must retain open tabs
            // even when a fresh launcher start is configured to open the homepage.
            scenario.recreate();
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                assertEquals("Activity recreation must preserve every open tab", 2, tabs(activity).size());
                assertEquals("Activity recreation must retain the selected tab", 1,
                        ((Integer) field(activity, "currentTabIndex")).intValue());
                assertEquals(first, tabField(tabs(activity).get(0), "url"));
                assertEquals(second, tabField(tabs(activity).get(1), "url"));
                assertEquals(Boolean.TRUE, tabField(tabs(activity).get(0), "pinned"));
            });
            awaitPage(scenario, second, "Median fixture two");
            onUi(scenario, activity -> invoke(activity, "switchTab", new Class<?>[] { int.class }, 0));
            awaitPage(scenario, first, "Median fixture one");
            pages.assertHealthy();
        }
    }

    @Test public void metadataOnlyStateRestoresSelectedUrlWithoutLaunchRestorePreference() throws Exception {
        try (LocalPages pages = new LocalPages();
             ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            String first = pages.url("/one");
            String second = pages.url("/two");
            onUi(scenario, activity -> invoke(activity, "loadInput", new Class<?>[] { String.class }, first));
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> invoke(activity, "openUrlInNewTab",
                    new Class<?>[] { String.class, boolean.class }, second, true));
            awaitPage(scenario, second, "Median fixture two");
            Bundle saved = new Bundle();
            onUi(scenario, activity -> {
                activity.onSaveInstanceState(saved);
                assertNotNull(saved.getBundle("median.tabs.state"));
                // Model a Chromium history capture that returned null or exceeded its bound.
                saved.remove("median.webview.state");
                invoke(activity, "loadInput", new Class<?>[] { String.class }, first);
            });
            awaitPage(scenario, first, "Median fixture one");
            onUi(scenario, activity -> invoke(activity, "completeStartup",
                    new Class<?>[] { Bundle.class, String.class }, saved, ""));
            awaitPage(scenario, second, "Median fixture two");
            onUi(scenario, activity -> {
                assertEquals(2, tabs(activity).size());
                assertEquals(1, ((Integer) field(activity, "currentTabIndex")).intValue());
                assertEquals(first, tabField(tabs(activity).get(0), "url"));
                assertEquals(second, tabField(tabs(activity).get(1), "url"));
            });
            pages.assertHealthy();
        }
    }

    @Test public void tabMetadataKeeps64OrdinaryUrlsAndRejectsMalformedStateWithinParcelBound() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            awaitBrowserReady(scenario);
            onUi(scenario, activity -> {
                List<?> actualTabs = tabs(activity);
                Class<?> tabType = actualTabs.get(0).getClass();
                java.lang.reflect.Constructor<?> constructor = tabType.getDeclaredConstructor();
                constructor.setAccessible(true);
                @SuppressWarnings("unchecked") List<Object> mutableTabs = (List<Object>) actualTabs;
                mutableTabs.clear();
                String padding = new String(new char[2048]).replace('\0', 'a');
                String selectedUrl = "https://example.com/63?" + padding;
                for (int i = 0; i < 64; i++) {
                    Object tab = constructor.newInstance();
                    setTabField(tab, "url", "https://example.com/" + i + "?" + padding);
                    setTabField(tab, "title", "标签 " + i);
                    setTabField(tab, "pinned", i % 2 == 0);
                    mutableTabs.add(tab);
                }
                Field selected = MainActivity.class.getDeclaredField("currentTabIndex");
                selected.setAccessible(true);
                selected.setInt(activity, 63);
                Bundle metadata = (Bundle) invoke(activity, "captureTabMetadata", new Class<?>[0]);
                assertNotNull(metadata);
                Parcel parcel = Parcel.obtain();
                try {
                    metadata.writeToParcel(parcel, 0);
                    assertTrue("Metadata has an independent 256 KiB bound", parcel.dataSize() <= 262144);
                } finally { parcel.recycle(); }
                Bundle saved = new Bundle();
                saved.putBundle("median.tabs.state", metadata);
                assertEquals(Boolean.TRUE, invoke(activity, "restoreTabMetadata", new Class<?>[] { Bundle.class }, saved));
                assertEquals(64, tabs(activity).size());
                assertEquals(63, selected.getInt(activity));
                for (int i = 0; i < 64; i++) {
                    assertEquals("https://example.com/" + i + "?" + padding, tabField(tabs(activity).get(i), "url"));
                    assertEquals(i % 2 == 0, tabField(tabs(activity).get(i), "pinned"));
                }

                byte[] corrupted = metadata.getByteArray("data").clone();
                ByteBuffer.wrap(corrupted).putInt(8, 64); // Index equals tab count: out of range.
                Bundle invalid = new Bundle();
                invalid.putByteArray("data", corrupted);
                saved.putBundle("median.tabs.state", invalid);
                assertEquals(Boolean.FALSE, invoke(activity, "restoreTabMetadata", new Class<?>[] { Bundle.class }, saved));
                ByteBuffer.wrap(corrupted).putInt(8, 63).putInt(4, 65);
                assertEquals(Boolean.FALSE, invoke(activity, "restoreTabMetadata", new Class<?>[] { Bundle.class }, saved));
                invalid.putByteArray("data", new byte[262144]);
                assertEquals(Boolean.FALSE, invoke(activity, "restoreTabMetadata", new Class<?>[] { Bundle.class }, saved));
                assertEquals("Rejected input must leave the current session intact", selectedUrl,
                        tabField(tabs(activity).get(63), "url"));

                // Exceed the aggregate budget with long but valid URLs. Every tab position and
                // the selected URL must survive, and the encoded state must remain bounded.
                String longPadding = new String(new char[15000]).replace('\0', 'b');
                for (int i = 0; i < 64; i++) setTabField(tabs(activity).get(i), "url",
                        "https://example.com/" + i + "?" + longPadding);
                metadata = (Bundle) invoke(activity, "captureTabMetadata", new Class<?>[0]);
                assertNotNull(metadata);
                assertTrue(metadata.getByteArray("data").length <= 262144 - 1024);
                saved.putBundle("median.tabs.state", metadata);
                assertEquals(Boolean.TRUE, invoke(activity, "restoreTabMetadata", new Class<?>[] { Bundle.class }, saved));
                assertEquals(64, tabs(activity).size());
                assertEquals(63, selected.getInt(activity));
                assertEquals("https://example.com/63?" + longPadding, tabField(tabs(activity).get(63), "url"));
            });
        }
    }

    private static void setTabField(Object tab, String name, Object value) throws Exception {
        Field target = tab.getClass().getDeclaredField(name);
        target.setAccessible(true);
        target.set(tab, value);
    }

    private interface UiAction { void run(MainActivity activity) throws Exception; }
    private interface UiCheck { boolean test(MainActivity activity) throws Exception; }

    private static void onUi(ActivityScenario<MainActivity> scenario, UiAction action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        scenario.onActivity(activity -> {
            try { action.run(activity); }
            catch (Throwable error) { failure.set(error); }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void awaitUi(ActivityScenario<MainActivity> scenario, String description,
                                long timeoutMs, UiCheck check) throws Exception {
        assertFalse("Waiting must run off the UI thread", Looper.myLooper() == Looper.getMainLooper());
        long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        do {
            AtomicBoolean ready = new AtomicBoolean();
            onUi(scenario, activity -> ready.set(check.test(activity)));
            if (ready.get()) return;
            SystemClock.sleep(50L);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Timed out waiting for " + description + " after " + timeoutMs + " ms");
    }

    private static void awaitBrowserReady(ActivityScenario<MainActivity> scenario) throws Exception {
        onUi(scenario, activity -> activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
        awaitUi(scenario, "asynchronous WebView and local startup data", STARTUP_TIMEOUT_MS,
                activity -> field(activity, "webView") != null &&
                        Boolean.TRUE.equals(field(activity, "startupReady")) &&
                        Boolean.TRUE.equals(field(activity, "startupDataReady")));
    }

    private static void awaitTrustedHome(ActivityScenario<MainActivity> scenario) throws Exception {
        awaitUi(scenario, "local homepage navigation", PAGE_TIMEOUT_MS,
                activity -> HOME.equals(currentPageUrl(activity)) &&
                        HOME.equals(webView(activity).getUrl()) && webView(activity).getProgress() == 100);
        AtomicReference<String> token = new AtomicReference<String>();
        onUi(scenario, activity -> token.set((String) invoke(activity, "homeToken", new Class<?>[0])));
        long deadline = SystemClock.elapsedRealtime() + PAGE_TIMEOUT_MS;
        String probe = "(function(){var m=document.querySelector('meta[name=median-home-token]');" +
                "return location.href===" + JSONObject.quote(HOME) + "&&!!m&&m.content===" +
                JSONObject.quote(token.get()) + ";})()";
        do {
            if ("true".equals(evaluate(scenario, probe))) {
                awaitUi(scenario, "native homepage trust verification", PAGE_TIMEOUT_MS,
                        activity -> ((Set<?>) field(activity, "trustedHomeViews")).contains(webView(activity)));
                return;
            }
            SystemClock.sleep(50L);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Generated home document did not retain its origin and native token");
    }

    private static void awaitPage(ActivityScenario<MainActivity> scenario, String url, String title)
            throws Exception {
        awaitUi(scenario, title + " at " + url, PAGE_TIMEOUT_MS,
                activity -> url.equals(webView(activity).getUrl()) &&
                        title.equals(webView(activity).getTitle()) && webView(activity).getProgress() == 100 &&
                        url.equals(currentPageUrl(activity)));
        assertEquals("true", evaluate(scenario,
                "document.readyState === 'complete' && document.title === " + JSONObject.quote(title)));
    }

    private static String evaluate(ActivityScenario<MainActivity> scenario, String script) throws Exception {
        assertFalse("JavaScript callback wait must run off the UI thread",
                Looper.myLooper() == Looper.getMainLooper());
        AtomicReference<String> result = new AtomicReference<String>();
        CountDownLatch complete = new CountDownLatch(1);
        onUi(scenario, activity -> webView(activity).evaluateJavascript(script, value -> {
            result.set(value);
            complete.countDown();
        }));
        assertTrue("WebView JavaScript callback timed out", complete.await(10L, TimeUnit.SECONDS));
        return result.get();
    }

    private static Object field(MainActivity activity, String name) throws Exception {
        Field field = MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(activity);
    }

    private static List<?> tabs(MainActivity activity) throws Exception {
        return (List<?>) field(activity, "tabs");
    }

    private static Object tabField(Object tab, String name) throws Exception {
        Field field = tab.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(tab);
    }

    private static String activeScriptTabId(MainActivity activity) throws Exception {
        Map<?, ?> identities = (Map<?, ?>) field(activity, "scriptTabIds");
        String id = (String) identities.get(webView(activity));
        assertNotNull("Active renderer must retain its browser tab identity", id);
        return id;
    }

    private static Object invoke(MainActivity activity, String name, Class<?>[] parameterTypes, Object... args)
            throws Exception {
        Method method = MainActivity.class.getDeclaredMethod(name, parameterTypes);
        method.setAccessible(true);
        return method.invoke(activity, args);
    }

    private static String currentPageUrl(MainActivity activity) throws Exception {
        return (String) field(activity, "currentPageUrl");
    }

    private static WebView webView(MainActivity activity) throws Exception {
        WebView value = (WebView) field(activity, "webView");
        assertNotNull(value);
        return value;
    }

    /** An HTTP fixture served inside the instrumented process; no external host or WebViewClient. */
    private static final class LocalPages implements AutoCloseable {
        private final ServerSocket server;
        private final Thread worker;
        private final ExecutorService requests = Executors.newCachedThreadPool();
        private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        private final AtomicInteger homeRequests = new AtomicInteger();
        private volatile String gatedPath;
        private volatile CountDownLatch gatedRequest = new CountDownLatch(0);
        private volatile CountDownLatch gatedRelease = new CountDownLatch(0);
        private volatile CountDownLatch gatedCompletion = new CountDownLatch(0);
        private volatile boolean running = true;

        LocalPages() throws Exception {
            server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            worker = new Thread(() -> {
                while (running) {
                    try {
                        Socket socket = server.accept();
                        requests.execute(() -> serve(socket));
                    } catch (java.io.IOException ignored) {
                        // Closing the listening socket ends this accept loop.
                        if (running) failure.compareAndSet(null, ignored);
                    } catch (RuntimeException error) {
                        if (running) failure.compareAndSet(null, error);
                    }
                }
            }, "median-instrumentation-local-pages");
            worker.setDaemon(true);
            worker.start();
        }

        private void serve(Socket socket) {
            CountDownLatch completion = null;
            try (Socket owned = socket) {
                owned.setSoTimeout(5000);
                BufferedReader input = new BufferedReader(new InputStreamReader(
                        owned.getInputStream(), StandardCharsets.US_ASCII));
                String request = input.readLine();
                if (request == null) return;
                String line;
                int headerBytes = request.length();
                while ((line = input.readLine()) != null && !line.isEmpty()) {
                    headerBytes += line.length();
                    if (headerBytes > 8192) throw new IllegalStateException("Unexpected large fixture request");
                }
                String path = request.startsWith("GET ") ? request.substring(4, request.indexOf(' ', 5)) : "/";
                if (path.equals("/one")) homeRequests.incrementAndGet();
                if (path.equals(gatedPath)) {
                    completion = gatedCompletion;
                    gatedRequest.countDown();
                    if (!gatedRelease.await(10L, TimeUnit.SECONDS))
                        throw new IllegalStateException("Timed out waiting to release " + path);
                }
                boolean xhr = path.startsWith("/xhr");
                String name = path.startsWith("/two") ? "two" : "one";
                byte[] body = (xhr ? (path.equals("/xhr") ? "spa-response" : "stale-response") :
                        "<!doctype html><html><head><meta charset='utf-8'><title>Median fixture " + name +
                                "</title></head><body><h1 id='marker'>" + name + "</h1></body></html>")
                        .getBytes(StandardCharsets.UTF_8);
                String contentType = xhr ? "text/plain; charset=utf-8" : "text/html; charset=utf-8";
                OutputStream output = owned.getOutputStream();
                output.write(("HTTP/1.1 200 OK\r\nContent-Type: " + contentType + "\r\n" +
                        "Cache-Control: no-store\r\nConnection: close\r\nContent-Length: " +
                        body.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                output.write(body);
                output.flush();
            } catch (java.io.IOException ignored) {
                // Chromium may abandon speculative connections or cancel a favicon request.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException error) {
                if (running) failure.compareAndSet(null, error);
            } finally {
                if (completion != null) completion.countDown(); // Includes cancellation by WebView.
            }
        }

        String url(String path) { return "http://127.0.0.1:" + server.getLocalPort() + path; }

        void gate(String path) {
            gatedRequest = new CountDownLatch(1);
            gatedRelease = new CountDownLatch(1);
            gatedCompletion = new CountDownLatch(1);
            gatedPath = path;
        }

        void awaitGatedCompletion() throws InterruptedException {
            assertTrue("Local response did not finish", gatedCompletion.await(10L, TimeUnit.SECONDS));
        }

        void awaitGatedRequest() throws InterruptedException {
            assertTrue("Request did not reach local fixture", gatedRequest.await(10L, TimeUnit.SECONDS));
        }

        void releaseGatedResponse() {
            gatedRelease.countDown();
            gatedPath = null;
        }

        void assertHealthy() {
            if (failure.get() != null) throw new AssertionError("Local HTTP fixture failed", failure.get());
        }

        @Override public void close() throws Exception {
            running = false;
            server.close();
            worker.join(3000L);
            assertFalse("Local fixture worker did not stop", worker.isAlive());
            requests.shutdownNow();
            assertTrue("Local request handlers did not stop", requests.awaitTermination(3L, TimeUnit.SECONDS));
        }
    }
}
