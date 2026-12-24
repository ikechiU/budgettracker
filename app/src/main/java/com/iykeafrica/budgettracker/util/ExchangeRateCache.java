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
     * Loads cached rates if still fresh, otherwise fetches from network.
     * Calls {@code callback} on the main thread when rates are available.
     */
    public static void fetchIfStale(Context ctx, Callback callback) {
        UserPreferences prefs = new UserPreferences(ctx);
        long ts = prefs.getRatesTimestamp();
        if (System.currentTimeMillis() - ts < TTL) {
            Map<String, Double> cached = parse(prefs.getRatesJson());
            if (cached != null && !cached.isEmpty()) {
                MAIN.post(() -> callback.onRatesReady(cached));
                return;
            }
        }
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
            } catch (IOException e) {
                Log.e(TAG, "fetch failed: " + e.getMessage());
            }
        }).start();
    }

    /** Returns 1 USD = X units of {@code code}, or 1.0 if unknown. */
    public static double getRate(Map<String, Double> rates, String code) {
        if (rates == null || code == null || code.isEmpty()) return 1.0;
        Double r = rates.get(code);
        return (r != null && r > 0) ? r : 1.0;
    }

    /**
     * Converts {@code amount} (expressed in {@code baseCode}) to {@code displayCode}.
     * Returns the original amount unchanged if rates are unavailable or codes match.
     */
    public static double convert(double amount, String baseCode,
                                  String displayCode, Map<String, Double> rates) {
        if (baseCode == null || baseCode.isEmpty() || baseCode.equals(displayCode)) return amount;
        if (rates == null || rates.isEmpty()) return amount;
        double baseRate    = getRate(rates, baseCode);
        double displayRate = getRate(rates, displayCode);
        return amount / baseRate * displayRate;
    }

    private static Map<String, Double> parse(String json) {
        if (json == null || json.isEmpty()) return null;
        try {
            Type type = new TypeToken<Map<String, Double>>() {}.getType();
            return GSON.fromJson(json, type);
        } catch (Exception e) { return null; }
    }
}
