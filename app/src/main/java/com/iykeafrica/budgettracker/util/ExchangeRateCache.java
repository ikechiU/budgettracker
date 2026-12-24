package com.iykeafrica.budgettracker.util;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.Collections;
import java.util.Map;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Fetches USD-base exchange rates from open.er-api.com and caches them for 1 hour. */
public class ExchangeRateCache {

    private static final String TAG   = "ExchangeRateCache";
    private static final String URL   = "https://open.er-api.com/v6/latest/USD";
    private static final long   TTL   = 60 * 60 * 1000L;  // 1 hour

    private static final OkHttpClient CLIENT = new OkHttpClient();
    private static final Gson         GSON   = new Gson();
    private static final Handler      MAIN   = new Handler(Looper.getMainLooper());

    public interface Callback {
        void onRatesReady(Map<String, Double> rates);
    }

    /**
     * Delivers saved rates at once, then fresh ones if the saved copy is over an hour old.
     * Calls {@code callback} on the main thread when rates are available.
     */
    public static void fetchIfStale(Context ctx, Callback callback) {
        UserPreferences prefs = new UserPreferences(ctx);
        Map<String, Double> cached = parse(prefs.getRatesJson());
        boolean usable = cached != null && !cached.isEmpty();
        // Saved rates are used straight away, so foreign expenses can be added offline.
        if (usable) MAIN.post(() -> callback.onRatesReady(cached));
        if (usable && System.currentTimeMillis() - prefs.getRatesTimestamp() < TTL) return;
        new Thread(() -> {
            Request req = new Request.Builder().url(URL).get().build();
            try (Response resp = CLIENT.newCall(req).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) return;
                String body = resp.body().string();
                Type outerType = new TypeToken<Map<String, Object>>() {}.getType();
                Map<String, Object> outer = GSON.fromJson(body, outerType);
                if (outer == null || !outer.containsKey("rates")) return;
                String ratesJson = GSON.toJson(outer.get("rates"));
                prefs.saveRatesJson(ratesJson, System.currentTimeMillis());
                Map<String, Double> rates = parse(ratesJson);
                if (rates != null) MAIN.post(() -> callback.onRatesReady(rates));
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Exchange rates not refreshed");
            }
        }).start();
    }

    /** The rates saved on this phone, however old, or null. */
    public static Map<String, Double> saved(Context ctx) { return parse(new UserPreferences(ctx).getRatesJson()); }

    private static Map<String, Double> parse(String json) {
        if (json == null || json.isEmpty()) return null;
        try {
            Type type = new TypeToken<Map<String, Double>>() {}.getType();
            return GSON.fromJson(json, type);
        } catch (Exception e) { return null; }
    }
}
