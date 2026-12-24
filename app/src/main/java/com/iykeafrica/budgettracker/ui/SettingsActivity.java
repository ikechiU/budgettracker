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

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.iykeafrica.budgettracker.BuildConfig;
import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.remote.FetchResponse;
import com.iykeafrica.budgettracker.data.remote.SheetsApiClient;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.UserPreferences;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SettingsActivity extends AppCompatActivity {

    private UserPreferences prefs;
    private int             selectedMode;

    private MaterialCardView  cardLocal, cardDefault, cardCustom;
    private RadioButton       rbLocal, rbDefault, rbCustom;
    private View              layoutCustomUrl;
    private TextInputEditText etScriptUrl;
    private TextView          tvConnectionStatus;
    private MaterialButton    btnVerifySave;
    private LinearLayout      layoutWatchedCurrencies;

    private static final int SELECTED_STROKE   = 0xFF1B6CA8;
    private static final int UNSELECTED_STROKE = 0x00000000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(
                new UserPreferences(this).getDarkMode());
        super.onCreate(savedInstanceState);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_settings);

        boolean isNight = (getResources().getConfiguration().uiMode &
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES;
        new androidx.core.view.WindowInsetsControllerCompat(
                getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(!isNight);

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
        cardDefault  = findViewById(R.id.cardDefault);
        cardCustom   = findViewById(R.id.cardCustom);
        rbLocal      = findViewById(R.id.rbLocal);
        rbDefault    = findViewById(R.id.rbDefault);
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

        cardLocal.setOnClickListener(v -> applySelection(UserPreferences.SYNC_LOCAL));
        cardDefault.setOnClickListener(v -> applySelection(UserPreferences.SYNC_DEFAULT));
        cardCustom.setOnClickListener(v -> applySelection(UserPreferences.SYNC_CUSTOM));

        btnVerifySave.setOnClickListener(v -> verifyAndSave());
        findViewById(R.id.btnHowToSetUp).setOnClickListener(v -> showSetupGuide());
        findViewById(R.id.btnSave).setOnClickListener(v -> saveAndExit());

        layoutWatchedCurrencies = findViewById(R.id.layoutWatchedCurrencies);
        findViewById(R.id.btnAddCurrency).setOnClickListener(v -> addWatchCurrency());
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
            boolean isPrimary = code.equals(primaryCode) || i == 0;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = (int)(10 * dp);
            row.setLayoutParams(rowLp);

            // Colour dot
            View dot = new View(this);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            int[] dotColors = {0xFF1B6CA8, 0xFFE53935, 0xFF43A047, 0xFF8E24AA};
            circle.setColor(dotColors[Math.abs(code.hashCode()) % dotColors.length]);
            dot.setBackground(circle);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(
                    (int)(10*dp), (int)(10*dp));
            dotLp.rightMargin = (int)(12*dp);
            dot.setLayoutParams(dotLp);

            // Currency label
            TextView tvLabel = new TextView(this);
            tvLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvLabel.setText(c.flag + "  " + c.symbol + " " + code
                    + (isPrimary ? "  (primary)" : ""));
            tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tvLabel.setTextColor(getResources().getColor(R.color.text_primary, getTheme()));
            if (isPrimary) tvLabel.setTypeface(Typeface.DEFAULT_BOLD);

            // Remove button (disabled for primary)
            ImageButton btnRemove = new ImageButton(this);
            btnRemove.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
            btnRemove.setBackground(null);
            btnRemove.setColorFilter(getResources().getColor(R.color.text_secondary, getTheme()));
            LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                    (int)(32*dp), (int)(32*dp));
            btnRemove.setLayoutParams(btnLp);
            if (isPrimary) {
                btnRemove.setAlpha(0.3f);
                btnRemove.setEnabled(false);
            } else {
                final String finalCode = code;
                btnRemove.setOnClickListener(v -> {
                    List<String> updated = new ArrayList<>(prefs.getWatchCurrencies());
                    updated.remove(finalCode);
                    if (updated.isEmpty()) updated.add(prefs.getCurrencyCode());
                    prefs.saveWatchCurrencies(updated);
                    // If active display was the removed currency, reset to primary
                    if (finalCode.equals(prefs.getActiveCurrencyCode()))
                        prefs.saveActiveCurrencyCode(updated.get(0));
                    refreshWatchedCurrencies();
                    Toast.makeText(this, code + " removed", Toast.LENGTH_SHORT).show();
                });
            }

            row.addView(dot);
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
                divider.setBackgroundColor(getResources().getColor(R.color.divider, getTheme()));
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

    private void addWatchCurrency() {
        List<String> current = prefs.getWatchCurrencies();
        new CurrencyPickerDialog(this, (code, symbol, countryName) -> {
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
        rbDefault.setChecked(mode == UserPreferences.SYNC_DEFAULT);
        rbCustom.setChecked(mode == UserPreferences.SYNC_CUSTOM);

        cardLocal.setStrokeColor(mode == UserPreferences.SYNC_LOCAL
                ? SELECTED_STROKE : getResources().getColor(R.color.divider, getTheme()));
        cardDefault.setStrokeColor(mode == UserPreferences.SYNC_DEFAULT
                ? SELECTED_STROKE : getResources().getColor(R.color.divider, getTheme()));
        cardCustom.setStrokeColor(mode == UserPreferences.SYNC_CUSTOM
                ? SELECTED_STROKE : getResources().getColor(R.color.divider, getTheme()));

        layoutCustomUrl.setVisibility(
                mode == UserPreferences.SYNC_CUSTOM ? View.VISIBLE : View.GONE);

        // Clear stale status when switching away from custom
        if (mode != UserPreferences.SYNC_CUSTOM) tvConnectionStatus.setVisibility(View.GONE);
    }

    // ── Verify custom URL ──────────────────────────────────────────────────

    private void verifyAndSave() {
        String url = etScriptUrl.getText() != null
                ? etScriptUrl.getText().toString().trim() : "";

        if (url.isEmpty()) { showStatus("Please enter a URL", false); return; }
        if (!url.startsWith("https://")) { showStatus("URL must start with https://", false); return; }

        showStatus("Connecting…", null);
        btnVerifySave.setEnabled(false);

        SheetsApiClient.getService()
                .fetchExpenses(url, prefs.getDeviceId())
                .enqueue(new Callback<FetchResponse>() {
                    @Override
                    public void onResponse(Call<FetchResponse> call,
                                           Response<FetchResponse> response) {
                        btnVerifySave.setEnabled(true);
                        if (response.isSuccessful() && response.body() != null
                                && "ok".equals(response.body().getStatus())) {
                            prefs.saveAppsScriptUrl(url);
                            showStatus("✓ Connected successfully — URL saved", true);
                        } else {
                            showStatus("Connection failed (HTTP " + response.code()
                                    + "). Check the URL and try again.", false);
                        }
                    }

                    @Override
                    public void onFailure(Call<FetchResponse> call, Throwable t) {
                        btnVerifySave.setEnabled(true);
                        showStatus("Network error: " + t.getMessage(), false);
                    }
                });
    }

    private void saveAndExit() {
        if (selectedMode == UserPreferences.SYNC_CUSTOM) {
            String url = etScriptUrl.getText() != null
                    ? etScriptUrl.getText().toString().trim() : "";
            String saved = prefs.getAppsScriptUrl();
            if (url.isEmpty() || !url.equals(saved)) {
                Toast.makeText(this,
                        "Please verify your URL first before saving",
                        Toast.LENGTH_SHORT).show();
                return;
            }
        }
        prefs.saveSyncMode(selectedMode);
        Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void showStatus(String message, Boolean success) {
        tvConnectionStatus.setVisibility(View.VISIBLE);
        tvConnectionStatus.setText(message);
        if (success == null)       tvConnectionStatus.setTextColor(0xFF888888);
        else if (success)          tvConnectionStatus.setTextColor(0xFF2E7D32);
        else                       tvConnectionStatus.setTextColor(0xFFBA1A1A);
    }

    // ── Setup guide dialog ─────────────────────────────────────────────────

    private void showSetupGuide() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_setup_guide, null);
        TextView tvScript = dialogView.findViewById(R.id.tvScriptCode);
        tvScript.setText(APPS_SCRIPT_V2);

        new AlertDialog.Builder(this)
                .setTitle("How to connect your Google Sheet")
                .setView(dialogView)
                .setPositiveButton("Copy script", (d, w) -> {
                    ClipboardManager cm =
                            (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("Apps Script", APPS_SCRIPT_V2));
                    Toast.makeText(this, "Script copied to clipboard", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ── Apps Script V2 template ────────────────────────────────────────────

    private static final String APPS_SCRIPT_V2 =
        "/**\n" +
        " * Budget Tracker – Google Apps Script Backend\n" +
        " * Version 2\n" +
        " *\n" +
        " * SETUP STEPS:\n" +
        " * 1. Create a new Google Sheet at sheets.google.com\n" +
        " * 2. Click Extensions → Apps Script\n" +
        " * 3. Delete all existing code and paste this entire script\n" +
        " * 4. Click Save (Ctrl+S), then:\n" +
        " *      Deploy → New deployment → Type: Web app\n" +
        " *      Execute as: Me\n" +
        " *      Who has access: Anyone\n" +
        " *      Click Deploy → Authorise access\n" +
        " * 5. Copy the web-app URL and paste it in Settings → Verify & Connect\n" +
        " */\n\n" +
        "var SHEET_NAME = \"Sheet1\"; // change if your tab is named differently\n\n" +
        "var COL_USER_ID  = 0;\n" +
        "var COL_ID       = 1;\n" +
        "var COL_TITLE    = 2;\n" +
        "var COL_AMOUNT   = 3;\n" +
        "var COL_DATE     = 4;\n" +
        "var COL_CATEGORY = 5;\n\n" +
        "function doGet(e) {\n" +
        "  try {\n" +
        "    var sheet  = getSheet();\n" +
        "    var data   = sheet.getDataRange().getValues();\n" +
        "    var userId = e.parameter.userId;\n" +
        "    var expenses = [];\n" +
        "    for (var i = 1; i < data.length; i++) {\n" +
        "      var row = data[i];\n" +
        "      if (!row[COL_ID]) continue;\n" +
        "      if (userId && String(row[COL_USER_ID]) !== String(userId)) continue;\n" +
        "      expenses.push({\n" +
        "        userId:   String(row[COL_USER_ID]),\n" +
        "        id:       String(row[COL_ID]),\n" +
        "        title:    String(row[COL_TITLE]),\n" +
        "        amount:   Number(row[COL_AMOUNT]),\n" +
        "        date:     String(row[COL_DATE]),\n" +
        "        category: String(row[COL_CATEGORY])\n" +
        "      });\n" +
        "    }\n" +
        "    return jsonResponse({ status: \"ok\", expenses: expenses });\n" +
        "  } catch (err) {\n" +
        "    return jsonResponse({ status: \"error\", message: err.message });\n" +
        "  }\n" +
        "}\n\n" +
        "function doPost(e) {\n" +
        "  try {\n" +
        "    var payload = JSON.parse(e.postData.contents);\n" +
        "    if (payload.action === \"add\")    return handleAdd(payload);\n" +
        "    if (payload.action === \"delete\") return handleDelete(payload);\n" +
        "    return jsonResponse({ status: \"error\", message: \"Unknown action\" });\n" +
        "  } catch (err) {\n" +
        "    return jsonResponse({ status: \"error\", message: err.message });\n" +
        "  }\n" +
        "}\n\n" +
        "function handleAdd(payload) {\n" +
        "  var sheet = getSheet();\n" +
        "  var id    = payload.id;\n" +
        "  if (findRowById(sheet, id) !== -1)\n" +
        "    return jsonResponse({ status: \"ok\", message: \"Already exists\" });\n" +
        "  sheet.appendRow([\n" +
        "    payload.userId   || \"\",\n" +
        "    payload.id,\n" +
        "    payload.title,\n" +
        "    payload.amount,\n" +
        "    payload.date,\n" +
        "    payload.category || \"Other\"\n" +
        "  ]);\n" +
        "  return jsonResponse({ status: \"ok\" });\n" +
        "}\n\n" +
        "function handleDelete(payload) {\n" +
        "  var sheet = getSheet();\n" +
        "  var row   = findRowById(sheet, payload.id);\n" +
        "  if (row === -1) return jsonResponse({ status: \"ok\", message: \"Not found\" });\n" +
        "  sheet.deleteRow(row);\n" +
        "  return jsonResponse({ status: \"ok\" });\n" +
        "}\n\n" +
        "function getSheet() {\n" +
        "  var ss    = SpreadsheetApp.getActiveSpreadsheet();\n" +
        "  var sheet = ss.getSheetByName(SHEET_NAME);\n" +
        "  if (!sheet) {\n" +
        "    sheet = ss.insertSheet(SHEET_NAME);\n" +
        "    sheet.appendRow([\"userId\",\"id\",\"title\",\"amount\",\"date\",\"category\"]);\n" +
        "    sheet.setFrozenRows(1);\n" +
        "  }\n" +
        "  return sheet;\n" +
        "}\n\n" +
        "function findRowById(sheet, id) {\n" +
        "  var data = sheet.getDataRange().getValues();\n" +
        "  for (var i = 1; i < data.length; i++) {\n" +
        "    if (String(data[i][COL_ID]) === String(id)) return i + 1;\n" +
        "  }\n" +
        "  return -1;\n" +
        "}\n\n" +
        "function jsonResponse(obj) {\n" +
        "  return ContentService\n" +
        "    .createTextOutput(JSON.stringify(obj))\n" +
        "    .setMimeType(ContentService.MimeType.JSON);\n" +
        "}";
}
