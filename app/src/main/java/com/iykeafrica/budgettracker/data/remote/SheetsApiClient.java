package com.iykeafrica.budgettracker.data.remote;

import com.iykeafrica.budgettracker.BuildConfig;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import java.util.concurrent.TimeUnit;

/** Singleton Retrofit instance. Call SheetsApiClient.getService() to make network calls. */
public class SheetsApiClient {

    private static SheetsApiService SERVICE;

    public static synchronized SheetsApiService getService() {
        if (SERVICE == null) {
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            // Never log bodies (they hold expenses and the access key), and log nothing in releases.
            logging.setLevel(BuildConfig.DEBUG
                    ? HttpLoggingInterceptor.Level.BASIC : HttpLoggingInterceptor.Level.NONE);

            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(logging)
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build();

            // Base URL must end with "/" — full URL passed per-call via @Url
            SERVICE = new Retrofit.Builder()
                    .baseUrl("https://script.google.com/")
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(SheetsApiService.class);
        }
        return SERVICE;
    }
}
