package com.iykeafrica.budgettracker.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.remote.SheetsRemote;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.ExchangeRateCache;
import com.iykeafrica.budgettracker.util.Money;
import com.iykeafrica.budgettracker.util.UserPreferences;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;


public class SettingsActivity extends AppCompatActivity {

    private java.util.Map<String, Double> rates;
    private UserPreferences prefs;
    private int             selectedMode;

    private MaterialCardView  cardLocal, cardCustom;
    private RadioButton       rbLocal, rbCustom;
    private View              layoutCustomUrl;
    private TextInputEditText etScriptUrl;
    private TextView          tvConnectionStatus;
    private MaterialButton    btnVerifySave;
    private LinearLayout      layoutWatchedCurrencies;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(
                new UserPreferences(this).getDarkMode());
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        Screens.edgeToEdge(this, findViewById(R.id.hero), findViewById(R.id.scroll));

        prefs = new UserPreferences(this);
        selectedMode = prefs.getSyncMode();

        setupToolbar();
        bindViews();
        applySelection(selectedMode);
        refreshWatchedCurrencies();
    }

    private void setupToolbar() {
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }
        Drawable nav = toolbar.getNavigationIcon();
        if (nav != null) nav.setTint(0xFFFFFFFF);
        toolbar.setNavigationOnClickListener(v -> finish());
    }

    private void bindViews() {
        cardLocal    = findViewById(R.id.cardLocal);
        cardCustom   = findViewById(R.id.cardCustom);
        rbLocal      = findViewById(R.id.rbLocal);
        rbCustom     = findViewById(R.id.rbCustom);
        layoutCustomUrl     = findViewById(R.id.layoutCustomUrl);
        etScriptUrl         = findViewById(R.id.etScriptUrl);
        tvConnectionStatus  = findViewById(R.id.tvConnectionStatus);
        btnVerifySave       = findViewById(R.id.btnVerifySave);

        // Existing custom URL
        String savedUrl = prefs.getAppsScriptUrl();
        if (savedUrl != null && !savedUrl.isEmpty()) etScriptUrl.setText(savedUrl);

        // About
        TextView tvDeviceId  = findViewById(R.id.tvDeviceId);
        TextView tvVersion   = findViewById(R.id.tvAppVersion);
        tvDeviceId.setText(prefs.getDeviceId());
        try {
            tvVersion.setText(getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName);
        } catch (Exception e) { tvVersion.setText("—"); }

        cardLocal.setOnClickListener(v -> select(UserPreferences.SYNC_LOCAL));
        cardCustom.setOnClickListener(v -> select(UserPreferences.SYNC_CUSTOM));

        btnVerifySave.setOnClickListener(v -> verifyAndSave());
        findViewById(R.id.btnHowToSetUp).setOnClickListener(v -> showSetupGuide());
        ExpenseRepository repo = ExpenseRepository.get(this);
        findViewById(R.id.btnSyncNow).setOnClickListener(v -> repo.requestSync());
        repo.getSyncStatus().observe(this, st -> {
            findViewById(R.id.btnSyncNow).setEnabled(!st.running);
            ((TextView) findViewById(R.id.tvSyncStatus)).setText(st.running ? "Syncing…"
                    : st.error != null ? st.error : "Up to date with your Google Sheet");
        });
        refreshSyncRow();

        MaterialButtonToggleGroup theme = findViewById(R.id.themeGroup);
        int mode = prefs.getDarkMode();
        theme.check(mode == AppCompatDelegate.MODE_NIGHT_YES ? R.id.themeDark
                : mode == AppCompatDelegate.MODE_NIGHT_NO ? R.id.themeLight : R.id.themeSystem);
        theme.addOnButtonCheckedListener((g, id, on) -> {
            if (!on) return;
            int m = id == R.id.themeDark ? AppCompatDelegate.MODE_NIGHT_YES
                    : id == R.id.themeLight ? AppCompatDelegate.MODE_NIGHT_NO
                    : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            prefs.saveDarkMode(m);
            AppCompatDelegate.setDefaultNightMode(m);
        });

        layoutWatchedCurrencies = findViewById(R.id.layoutWatchedCurrencies);
        findViewById(R.id.btnAddCurrency).setOnClickListener(v -> addWatchCurrency());
        findViewById(R.id.btnChangeMain).setOnClickListener(v -> changeMainCurrency());
        ExchangeRateCache.fetchIfStale(this, r -> rates = r);
    }

    // ── My Currencies ──────────────────────────────────────────────────────

    private void refreshWatchedCurrencies() {
        layoutWatchedCurrencies.removeAllViews();
        List<String> watches = prefs.getWatchCurrencies();
        String primaryCode = prefs.getCurrencyCode();
        float dp = getResources().getDisplayMetrics().density;

        for (int i = 0; i < watches.size(); i++) {
            String code = watches.get(i);
            CurrencyConfig.Currency c = CurrencyConfig.findByCode(code);
            boolean isPrimary = code.equals(primaryCode);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = (int)(10 * dp);
            row.setLayoutParams(rowLp);

            // Currency label
            TextView tvLabel = new TextView(this);
            tvLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvLabel.setText(c.flag + "  " + CurrencyConfig.symbol(code, primaryCode).trim() + " " + code
                    + (isPrimary ? "  (main)" : ""));
            tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tvLabel.setTextColor(getColorCompat(R.color.text_primary));
            if (isPrimary) tvLabel.setTypeface(Typeface.DEFAULT_BOLD);

            // Remove button (disabled for primary)
            ImageButton btnRemove = new ImageButton(this);
            btnRemove.setImageResource(R.drawable.ic_close);
            btnRemove.setBackground(null);
            btnRemove.setContentDescription("Remove " + code);
            btnRemove.setColorFilter(getColorCompat(R.color.text_secondary));
            LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                    (int)(48*dp), (int)(48*dp));
            btnRemove.setLayoutParams(btnLp);
            if (isPrimary) {
                btnRemove.setVisibility(View.INVISIBLE);
            } else {
                final String finalCode = code;
                btnRemove.setOnClickListener(v -> {
                    List<String> updated = new ArrayList<>(prefs.getWatchCurrencies());
                    updated.remove(finalCode);
                    if (updated.isEmpty()) updated.add(prefs.getCurrencyCode());
                    prefs.saveWatchCurrencies(updated);
                    refreshWatchedCurrencies();
                    Toast.makeText(this, code + " removed", Toast.LENGTH_SHORT).show();
                });
            }

            row.addView(tvLabel);
            row.addView(btnRemove);

            if (i < watches.size() - 1) {
                LinearLayout wrapper = new LinearLayout(this);
                wrapper.setOrientation(LinearLayout.VERTICAL);
                wrapper.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
                wrapper.addView(row);
                View divider = new View(this);
                divider.setBackgroundColor(getColorCompat(R.color.divider));
                LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, (int)(1*dp));
                divLp.bottomMargin = (int)(10*dp);
                divider.setLayoutParams(divLp);
                wrapper.addView(divider);
                layoutWatchedCurrencies.addView(wrapper);
            } else {
                layoutWatchedCurrencies.addView(row);
            }
        }

        // Show/hide "Add" button based on count
        View btnAdd = findViewById(R.id.btnAddCurrency);
        btnAdd.setVisibility(watches.size() >= 3 ? View.GONE : View.VISIBLE);
    }

    private void changeMainCurrency() {
        new CurrencyPickerDialog(this, false, (code, symbol, name) -> {
            String from = prefs.getCurrencyCode();
            if (code.equals(from)) return;
            if (!Money.hasRate(rates, code) || !Money.hasRate(rates, from)) {
                Toast.makeText(this, "Connect to the internet to get exchange rates, then try again", Toast.LENGTH_LONG).show();
                return;
            }
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle("Change main currency to " + code + "?")
                    .setMessage("Your expenses and budgets will be converted from " + from + " to " + code
                            + " at today's rate. The amounts you originally entered are kept.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Convert", (d, w) -> ExpenseRepository.get(this).changeMainCurrency(
                            CurrencyConfig.findByCode(code), rates, () -> {
                                if (!isDestroyed()) refreshWatchedCurrencies();
                            }))
                    .show();
        }).show();
    }

    private void addWatchCurrency() {
        List<String> current = prefs.getWatchCurrencies();
        new CurrencyPickerDialog(this, false, (code, symbol, countryName) -> {
            if (current.contains(code)) {
                Toast.makeText(this, code + " is already in your list", Toast.LENGTH_SHORT).show();
                return;
            }
            List<String> updated = new ArrayList<>(current);
            updated.add(code);
            prefs.saveWatchCurrencies(updated);
            refreshWatchedCurrencies();
            Toast.makeText(this, symbol + " " + code + " added", Toast.LENGTH_SHORT).show();
        }).show();
    }

    private void applySelection(int mode) {
        selectedMode = mode;

        rbLocal.setChecked(mode == UserPreferences.SYNC_LOCAL);
        rbCustom.setChecked(mode == UserPreferences.SYNC_CUSTOM);

        cardLocal.setStrokeColor(mode == UserPreferences.SYNC_LOCAL
                ? getColorCompat(R.color.blue_500) : getColorCompat(R.color.divider));
        cardCustom.setStrokeColor(mode == UserPreferences.SYNC_CUSTOM
                ? getColorCompat(R.color.blue_500) : getColorCompat(R.color.divider));

        layoutCustomUrl.setVisibility(
                mode == UserPreferences.SYNC_CUSTOM ? View.VISIBLE : View.GONE);

        // Clear stale status when switching away from custom
        if (mode != UserPreferences.SYNC_CUSTOM) tvConnectionStatus.setVisibility(View.GONE);
    }

    // ── Verify custom URL ──────────────────────────────────────────────────

    private void verifyAndSave() {
        String url = enteredUrl();
        if (!url.startsWith("https://script.google.com/")) {
            showStatus("The address should start with https://script.google.com/", false);
            return;
        }
        showStatus("Connecting…", null);
        btnVerifySave.setEnabled(false);
        String key = prefs.getSheetKey(), userId = prefs.getDeviceId();
        new Thread(() -> {
            String error = null;
            try { new SheetsRemote(url, key, userId).list(); }
            catch (SheetsRemote.ScriptException e) { error = e.getMessage(); }
            catch (IOException | RuntimeException e) {
                error = "Couldn't connect. Check the address, your internet connection, and that access is set to Anyone.";
            }
            String result = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                btnVerifySave.setEnabled(true);
                if (result != null) { showStatus(result, false); return; }
                prefs.saveAppsScriptUrl(url);
                prefs.saveSyncMode(UserPreferences.SYNC_CUSTOM);
                showStatus("Connected. Copying your expenses now.", true);
                ExpenseRepository.get(this).onSheetConnected();
                refreshSyncRow();
            });
        }).start();
    }

    private String enteredUrl() {
        return etScriptUrl.getText() == null ? "" : etScriptUrl.getText().toString().trim();
    }

    /** Choosing "this phone" applies at once; a Sheet applies once it has been verified. */
    private void select(int mode) {
        applySelection(mode);
        ExpenseRepository repo = ExpenseRepository.get(this);
        boolean wasOn = repo.isSyncOn();
        if (mode == UserPreferences.SYNC_LOCAL) prefs.saveSyncMode(mode);
        else if (!prefs.getAppsScriptUrl().isEmpty()) {
            prefs.saveSyncMode(mode);
            if (!wasOn) repo.onSheetConnected();
        }
        refreshSyncRow();
    }

    private void refreshSyncRow() {
        findViewById(R.id.layoutSync).setVisibility(
                ExpenseRepository.get(this).isSyncOn() ? View.VISIBLE : View.GONE);
    }

    private int getColorCompat(int id) {
        return androidx.core.content.ContextCompat.getColor(this, id);
    }

    private void showStatus(String message, Boolean success) {
        tvConnectionStatus.setVisibility(View.VISIBLE);
        tvConnectionStatus.setText(message);
        if (success == null)       tvConnectionStatus.setTextColor(getColorCompat(R.color.text_secondary));
        else if (success)          tvConnectionStatus.setTextColor(getColorCompat(R.color.ok));
        else                       tvConnectionStatus.setTextColor(getColorCompat(R.color.danger));
    }

    // ── Setup guide dialog ─────────────────────────────────────────────────

    private void showSetupGuide() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_setup_guide, null);
        TextView tvScript = dialogView.findViewById(R.id.tvScriptCode);
        String script = script();
        tvScript.setText(script);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("How to connect your Google Sheet")
                .setView(dialogView)
                .setPositiveButton("Copy script", (d, w) -> {
                    ClipboardManager cm =
                            (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("Apps Script", script));
                    Toast.makeText(this, "Script copied to clipboard", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    /** The bundled script with this phone's private access key filled in. */
    private String script() {
        StringBuilder out = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                getResources().openRawResource(R.raw.apps_script), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) out.append(line).append('\n');
        } catch (IOException e) { throw new IllegalStateException(e); }
        return out.toString().replace("__ACCESS_KEY__", prefs.getSheetKey());
    }
}
