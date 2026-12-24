package com.iykeafrica.budgettracker.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Manages persistent user settings using SharedPreferences.
 *
 * Stores: deviceId, currencyCode, currencySymbol, countryName, isSetupDone.
 */
public class UserPreferences {

    private static final String PREF_FILE            = "budget_tracker_prefs";
    private static final String KEY_DEVICE_ID        = "device_id";
    private static final String KEY_CURRENCY_CODE    = "currency_code";
    private static final String KEY_CURRENCY_SYMBOL  = "currency_symbol";
    private static final String KEY_COUNTRY_NAME     = "country_name";
    private static final String KEY_SETUP_DONE       = "setup_done";
    private static final String KEY_DARK_MODE        = "dark_mode";
    private static final String KEY_APPS_SCRIPT_URL  = "apps_script_url";
    private static final String KEY_SYNC_MODE        = "sync_mode";
    private static final String KEY_WATCH_CURRENCIES = "watch_currencies";
    private static final String KEY_ACTIVE_CURRENCY  = "active_currency";
    private static final String KEY_RATES_JSON       = "rates_json";
    private static final String KEY_RATES_TS         = "rates_ts";
    private static final String KEY_DELETED_IDS      = "deleted_expense_ids";

    private static final Gson GSON = new Gson();

    /** Sync mode constants */
    public static final int SYNC_LOCAL   = 0;  // no network sync, hide sync icon
    public static final int SYNC_DEFAULT = 1;  // use developer's shared sheet
    public static final int SYNC_CUSTOM  = 2;  // user's own Apps Script URL

    private final SharedPreferences prefs;

    public UserPreferences(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
    }

    // ── Device ID ──────────────────────────────────────────────────────────

    /** Returns (or creates) the permanent device UUID. Never changes after first call. */
    public String getDeviceId() {
        String id = prefs.getString(KEY_DEVICE_ID, null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            prefs.edit().putString(KEY_DEVICE_ID, id).apply();
        }
        return id;
    }

    // ── Currency ───────────────────────────────────────────────────────────

    public void saveCurrency(String code, String symbol, String countryName) {
        prefs.edit()
                .putString(KEY_CURRENCY_CODE,   code)
                .putString(KEY_CURRENCY_SYMBOL, symbol)
                .putString(KEY_COUNTRY_NAME,    countryName)
                .putBoolean(KEY_SETUP_DONE,     true)
                .apply();
    }

    public String getCurrencyCode()   { return prefs.getString(KEY_CURRENCY_CODE,   "NGN"); }
    public String getCurrencySymbol() { return prefs.getString(KEY_CURRENCY_SYMBOL, "₦"); }
    public String getCountryName()    { return prefs.getString(KEY_COUNTRY_NAME,    "Nigeria"); }

    // ── Dark mode ──────────────────────────────────────────────────────────

    public int getDarkMode() {
        return prefs.getInt(KEY_DARK_MODE,
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public void saveDarkMode(int mode) {
        prefs.edit().putInt(KEY_DARK_MODE, mode).apply();
    }

    // ── Apps Script URL ────────────────────────────────────────────────────

    /** Returns user-set URL, or empty string if using the default. */
    public String getAppsScriptUrl() {
        return prefs.getString(KEY_APPS_SCRIPT_URL, "");
    }

    public void saveAppsScriptUrl(String url) {
        prefs.edit().putString(KEY_APPS_SCRIPT_URL, url).apply();
    }

    // ── Sync mode ──────────────────────────────────────────────────────────

    public int getSyncMode() {
        return prefs.getInt(KEY_SYNC_MODE, SYNC_DEFAULT);
    }

    public void saveSyncMode(int mode) {
        prefs.edit().putInt(KEY_SYNC_MODE, mode).apply();
    }

    // ── Watch currencies (multi-currency chip strip) ───────────────────────

    /** Returns ordered list of up to 3 watched currency codes. First = primary. */
    public List<String> getWatchCurrencies() {
        String json = prefs.getString(KEY_WATCH_CURRENCIES, null);
        if (json == null) {
            List<String> def = new ArrayList<>();
            def.add(getCurrencyCode());
            return def;
        }
        try {
            Type type = new TypeToken<List<String>>() {}.getType();
            List<String> list = GSON.fromJson(json, type);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) { return new ArrayList<>(); }
    }

    public void saveWatchCurrencies(List<String> codes) {
        prefs.edit().putString(KEY_WATCH_CURRENCIES, GSON.toJson(codes)).apply();
    }

    // ── Active display currency ────────────────────────────────────────────

    public String getActiveCurrencyCode() {
        return prefs.getString(KEY_ACTIVE_CURRENCY, getCurrencyCode());
    }

    public void saveActiveCurrencyCode(String code) {
        prefs.edit().putString(KEY_ACTIVE_CURRENCY, code).apply();
    }

    // ── Exchange rate cache ────────────────────────────────────────────────

    public String getRatesJson() { return prefs.getString(KEY_RATES_JSON, ""); }

    public void saveRatesJson(String json, long timestamp) {
        prefs.edit().putString(KEY_RATES_JSON, json).putLong(KEY_RATES_TS, timestamp).apply();
    }

    public long getRatesTimestamp() { return prefs.getLong(KEY_RATES_TS, 0); }

    // ── Deleted expense IDs ────────────────────────────────────────────────

    /** Returns the set of expense IDs that were deleted locally. */
    public Set<String> getDeletedExpenseIds() {
        return new HashSet<>(prefs.getStringSet(KEY_DELETED_IDS, new HashSet<>()));
    }

    /** Marks an expense ID as deleted so it won't be re-inserted during sync. */
    public void addDeletedExpenseId(String id) {
        Set<String> ids = getDeletedExpenseIds();
        ids.add(id);
        prefs.edit().putStringSet(KEY_DELETED_IDS, ids).apply();
    }

    // ── Setup flag ─────────────────────────────────────────────────────────

    /** False on first launch — triggers the currency picker. True after user picks. */
    public boolean isSetupDone() {
        return prefs.getBoolean(KEY_SETUP_DONE, false);
    }
}
