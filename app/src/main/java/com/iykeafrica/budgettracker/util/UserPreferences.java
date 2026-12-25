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
    private static final String KEY_RATES_JSON       = "rates_json";
    private static final String KEY_RATES_TS         = "rates_ts";
    private static final String KEY_DELETED_IDS      = "deleted_expense_ids";

    private static final String KEY_PENDING_DELETES  = "pending_delete_ids";
    private static final String KEY_SHEET_KEY        = "sheet_access_key";
    private static final String KEY_REMIND_BACKUP    = "backup_reminder_on";
    private static final String KEY_REMIND_FROM      = "backup_reminder_from";
    private static final String KEY_REMIND_AFTER     = "backup_reminder_after";
    private static final String KEY_LAST_BACKUP      = "last_backup";
    private static final String KEY_MY_CATEGORIES    = "my_categories";
    private static final String KEY_APP_LOCK         = "app_lock_on";
    private static final String KEY_WIDGET_HIDDEN    = "widget_amounts_hidden";
    private static final String KEY_SYNC_NOTICE      = "shared_sheet_notice";

    private static final CurrencyConfig.Currency DEFAULT = CurrencyConfig.getAll().get(0);

    private static final Gson GSON = new Gson();

    /** Sync mode constants */
    public static final int SYNC_LOCAL   = 0;  // no network sync, hide sync icon
    private static final int SYNC_SHARED = 1;  // retired: the developer's shared sheet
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

    public boolean saveCurrency(String code, String symbol, String countryName) {
        return prefs.edit()
                .putString(KEY_CURRENCY_CODE,   code)
                .putString(KEY_CURRENCY_SYMBOL, symbol)
                .putString(KEY_COUNTRY_NAME,    countryName)
                .putBoolean(KEY_SETUP_DONE,     true)
                .commit();
    }

    public String getCurrencyCode()   { return prefs.getString(KEY_CURRENCY_CODE,   DEFAULT.currencyCode); }
    public String getCurrencySymbol() { return CurrencyConfig.symbol(getCurrencyCode(), getCurrencyCode()); }
    public String getCountryName()    { return prefs.getString(KEY_COUNTRY_NAME,    DEFAULT.countryName); }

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
        return prefs.getInt(KEY_SYNC_MODE, SYNC_LOCAL);
    }

    public void saveSyncMode(int mode) {
        prefs.edit().putInt(KEY_SYNC_MODE, mode).apply();
    }

    /**
     * Older versions sent expenses to one shared Google Sheet unless told otherwise.
     * That option is gone: anyone who was on it now keeps their data on the phone.
     */
    public void leaveSharedSheet() {
        boolean chosen = prefs.contains(KEY_SYNC_MODE);
        if (chosen && getSyncMode() != SYNC_SHARED) return;
        prefs.edit().putInt(KEY_SYNC_MODE, SYNC_LOCAL)
                .putBoolean(KEY_SYNC_NOTICE, chosen || isSetupDone()).apply();
    }

    /** True once, for people moved off the shared sheet. */
    public boolean takeSharedSheetNotice() {
        boolean show = prefs.getBoolean(KEY_SYNC_NOTICE, false);
        if (show) prefs.edit().remove(KEY_SYNC_NOTICE).apply();
        return show;
    }

    // ── My categories ──────────────────────────────────────────────────────

    public List<MyCategory> getMyCategories() {
        List<MyCategory> out = new ArrayList<>();
        try {
            MyCategory[] saved = GSON.fromJson(prefs.getString(KEY_MY_CATEGORIES, "[]"), MyCategory[].class);
            if (saved != null) for (MyCategory m : saved) if (m != null && m.name != null) out.add(m);
        } catch (RuntimeException ignored) { }
        return out;
    }

    /** Written at once, so it can be the last step of a database change. */
    public boolean saveMyCategories(List<MyCategory> all) {
        return prefs.edit().putString(KEY_MY_CATEGORIES, GSON.toJson(all)).commit();
    }

    // ── Home screen widget ─────────────────────────────────────────────────

    public boolean isWidgetHidden()         { return prefs.getBoolean(KEY_WIDGET_HIDDEN, false); }
    public void setWidgetHidden(boolean on) { prefs.edit().putBoolean(KEY_WIDGET_HIDDEN, on).apply(); }

    // ── App lock ───────────────────────────────────────────────────────────

    public boolean isAppLockOn()         { return prefs.getBoolean(KEY_APP_LOCK, false); }
    public void setAppLockOn(boolean on) { prefs.edit().putBoolean(KEY_APP_LOCK, on).apply(); }

    // ── Backup reminder ────────────────────────────────────────────────────

    public boolean isBackupReminderOn()          { return prefs.getBoolean(KEY_REMIND_BACKUP, true); }
    public void setBackupReminderOn(boolean on)  { prefs.edit().putBoolean(KEY_REMIND_BACKUP, on).apply(); }
    /** 0 if there hasn't been one. */
    public long getLastBackup()                  { return prefs.getLong(KEY_LAST_BACKUP, 0); }
    public void setLastBackup(long time)         { prefs.edit().putLong(KEY_LAST_BACKUP, time).apply(); }
    public void snoozeBackupReminder(long until) { prefs.edit().putLong(KEY_REMIND_AFTER, until).apply(); }

    public boolean isBackupDue(long now) {
        if (!isBackupReminderOn()) return false;
        long first = prefs.getLong(KEY_REMIND_FROM, 0);
        if (first == 0) prefs.edit().putLong(KEY_REMIND_FROM, first = now).apply();
        return Schedule.backupDue(now, first, getLastBackup(), prefs.getLong(KEY_REMIND_AFTER, 0));
    }

    /** Secret shared only with the user's own Apps Script. */
    public synchronized String getSheetKey() {
        String k = prefs.getString(KEY_SHEET_KEY, null);
        if (k == null) {
            k = UUID.randomUUID().toString().replace("-", "");
            prefs.edit().putString(KEY_SHEET_KEY, k).apply();
        }
        return k;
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

    public Set<String> getPendingDeletes() {
        return new HashSet<>(prefs.getStringSet(KEY_PENDING_DELETES, new HashSet<>()));
    }

    /** Remembers a deleted ID so sync can't bring it back, and optionally tells the Sheet. */
    public void addDeleted(String id, boolean tellSheet) {
        synchronized (LOCK) {
            edit(KEY_DELETED_IDS, id, true);
            if (tellSheet) edit(KEY_PENDING_DELETES, id, true);
        }
    }

    public void removeDeleted(String id) {
        synchronized (LOCK) {
            edit(KEY_DELETED_IDS, id, false);
            edit(KEY_PENDING_DELETES, id, false);
        }
    }

    public void removePendingDelete(String id) {
        synchronized (LOCK) { edit(KEY_PENDING_DELETES, id, false); }
    }

    private static final Object LOCK = new Object();

    private void edit(String key, String id, boolean add) {
        Set<String> ids = new HashSet<>(prefs.getStringSet(key, new HashSet<>()));
        if (add) ids.add(id); else ids.remove(id);
        prefs.edit().putStringSet(key, ids).apply();
    }

    // ── Setup flag ─────────────────────────────────────────────────────────

    /** False on first launch — triggers the currency picker. True after user picks. */
    public boolean isSetupDone() {
        return prefs.getBoolean(KEY_SETUP_DONE, false);
    }
}
