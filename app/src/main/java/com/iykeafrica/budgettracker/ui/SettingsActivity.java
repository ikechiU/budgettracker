package com.iykeafrica.budgettracker.ui;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.data.remote.SheetsRemote;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.util.Backup;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.ExchangeRateCache;
import com.iykeafrica.budgettracker.util.Money;
import com.iykeafrica.budgettracker.util.MyCategory;
import com.iykeafrica.budgettracker.util.Schedule;
import com.iykeafrica.budgettracker.util.UserPreferences;
import com.iykeafrica.budgettracker.widget.BudgetWidget;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;


public class SettingsActivity extends AppCompatActivity {

    static final String EXTRA_BACKUP = "backup";   // opens the save-backup screen straight away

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
        showCategories();
        showRepeating();
        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_BACKUP, false))
            findViewById(R.id.btnBackup).performClick();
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
        findViewById(R.id.tvRatesCredit).setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.exchangerate-api.com"))); }
            catch (ActivityNotFoundException e) { say("This phone has no web browser"); }
        });
        MaterialSwitch remind = findViewById(R.id.swRemind);
        remind.setChecked(prefs.isBackupReminderOn());
        remind.setOnCheckedChangeListener((b, on) -> prefs.setBackupReminderOn(on));
        MaterialSwitch hide = findViewById(R.id.swWidgetHidden);
        hide.setChecked(prefs.isWidgetHidden());
        hide.setOnCheckedChangeListener((b, on) -> { prefs.setWidgetHidden(on); BudgetWidget.refresh(this); });
        showLock();
        showLastBackup();
        findViewById(R.id.btnBackup).setOnClickListener(v -> pick(saveBackup, "budget-backup-" + Dates.today() + ".json"));
        findViewById(R.id.btnExport).setOnClickListener(v -> pick(saveSheet, "expenses-" + Dates.today() + ".csv"));
        findViewById(R.id.btnRestore).setOnClickListener(v -> pick(openBackup, new String[]{"*/*"}));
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

    // ── App lock ───────────────────────────────────────────────────────────

    private void showLock() {
        MaterialSwitch lock = findViewById(R.id.swLock);
        lock.setOnCheckedChangeListener(null);
        lock.setChecked(prefs.isAppLockOn());
        lock.setOnCheckedChangeListener((b, on) -> {
            if (!on) { setLock(false); return; }
            if (!AppLock.phoneHasLock(this)) {
                showLock();
                say("Set up a screen lock in your phone’s settings first. The app uses the same one.");
                return;
            }
            // Turned on only once it has worked, so nobody gets locked out.
            AppLock.ask(this, R.string.lock_confirm, () -> setLock(true), this::showLock);
        });
    }

    private void setLock(boolean on) {
        AppLock.unlock();
        prefs.setAppLockOn(on);
        AppLock.hideFromRecents(this);
        showLock();
    }

    // ── Backup ─────────────────────────────────────────────────────────────

    private static final int MAX_BACKUP_BYTES = 20_000_000;

    private final ActivityResultLauncher<String> saveBackup = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"), uri -> writeTo(uri, false));
    private final ActivityResultLauncher<String> saveSheet = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"), uri -> writeTo(uri, true));
    private final ActivityResultLauncher<String[]> openBackup = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::readBackup);

    private <T> void pick(ActivityResultLauncher<T> launcher, T input) {
        try { launcher.launch(input); }
        catch (ActivityNotFoundException e) { say("This phone has no app for choosing files"); }
    }

    private void writeTo(Uri uri, boolean spreadsheet) {
        if (uri == null) return;
        ContentResolver files = getApplicationContext().getContentResolver();
        ExpenseRepository.get(this).writeFile(spreadsheet, text -> {
            // "wt" clears an existing file first, so no old text is left at the end.
            try (OutputStream out = files.openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("No stream");
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
        }, n -> {
            say(n < 0 ? "The file couldn't be saved. Try another folder."
                    : (spreadsheet ? "Exported " : "Backed up ") + count(n));
            showLastBackup();
        });
    }

    private void showLastBackup() {
        long last = prefs.getLastBackup();
        ((TextView) findViewById(R.id.tvLastBackup)).setText(last == 0 ? "No backup saved yet"
                : "Last backup: " + Dates.friendly(Dates.of(last)));
    }

    // ── My categories ──────────────────────────────────────────────────────

    private void showCategories() {
        LinearLayout list = findViewById(R.id.listCategories);
        list.removeAllViews();
        for (MyCategory m : Categories.own()) {
            if (m.hidden) continue;
            Categories look = Categories.of(m.name);
            View row = getLayoutInflater().inflate(R.layout.item_my_category, list, false);
            android.widget.ImageView icon = row.findViewById(R.id.ivMyCategory);
            icon.setImageResource(look.icon);
            icon.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColorCompat(look.color)));
            ((TextView) row.findViewById(R.id.tvMyCategory)).setText(m.name);
            View edit = row.findViewById(R.id.btnEditCategory), remove = row.findViewById(R.id.btnRemoveCategory);
            edit.setContentDescription("Edit " + m.name);
            edit.setOnClickListener(v -> CategoryDialog.show(this, m, name -> showCategories()));
            remove.setContentDescription("Remove " + m.name);
            remove.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle("Remove " + m.name + "?")
                    .setMessage("You won’t be able to choose it for new expenses. Expenses you already have stay in "
                            + m.name + ". To bring it back, add a category with the same name.")
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.remove, (d, w) ->
                            ExpenseRepository.get(this).removeCategory(m.name, () -> { if (!isDestroyed()) showCategories(); }))
                    .show());
            list.addView(row);
        }
        findViewById(R.id.tvNoCategories).setVisibility(list.getChildCount() == 0 ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnAddCategory).setOnClickListener(v -> CategoryDialog.show(this, null, name -> showCategories()));
    }

    // ── Repeating expenses ─────────────────────────────────────────────────

    private void showRepeating() {
        ExpenseRepository repo = ExpenseRepository.get(this);
        LinearLayout list = findViewById(R.id.listRepeating);
        repo.getRepeating().observe(this, all -> {
            findViewById(R.id.layoutRepeating).setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
            list.removeAllViews();
            for (RepeatingExpense r : all) {
                View row = getLayoutInflater().inflate(R.layout.item_repeating, list, false);
                ((TextView) row.findViewById(R.id.tvRepeatTitle)).setText(r.title);
                ((TextView) row.findViewById(R.id.tvRepeatSub)).setText(
                        Money.format(CurrencyConfig.symbol(r.currency, prefs.getCurrencyCode()), r.amount)
                                + " · " + Schedule.label(r.every) + " · Next: " + Dates.friendly(r.nextDate));
                View stop = row.findViewById(R.id.btnStopRepeat);
                stop.setContentDescription("Stop repeating " + r.title);
                stop.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setTitle("Stop repeating " + r.title + "?")
                        .setMessage("No more will be added. Ones you already have stay.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton(R.string.stop, (d, w) -> repo.stopRepeat(r.id))
                        .show());
                list.addView(row);
            }
        });
    }

    private void readBackup(Uri uri) {
        if (uri == null) return;
        ContentResolver files = getApplicationContext().getContentResolver();
        new Thread(() -> {
            Backup b = null;
            String error = null;
            try (InputStream in = files.openInputStream(uri)) {
                if (in == null) throw new IOException("No stream");
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                byte[] part = new byte[16384];
                for (int n; (n = in.read(part)) != -1; ) {
                    all.write(part, 0, n);
                    if (all.size() > MAX_BACKUP_BYTES) throw new IOException("Too large");
                }
                b = Backup.parse(all.toString("UTF-8"));
            } catch (Backup.BadFileException e) {
                error = e.getMessage();
            } catch (IOException | RuntimeException e) {
                error = "That file couldn't be opened.";
            }
            Backup backup = b;
            String problem = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (problem != null) say(problem); else confirmRestore(backup);
            });
        }).start();
    }

    private void confirmRestore(Backup b) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Restore this backup?")
                .setMessage("It has " + count(b.expenses.size()) + " in " + b.mainCurrency
                        + ". Anything missing will be added, including expenses you've deleted since. "
                        + "What's already on this phone won't change.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restore", (d, w) -> ExpenseRepository.get(this).restore(b, rates, n -> {
                    say(n < 0 ? "This backup uses " + b.mainCurrency
                            + ". Connect to the internet to get exchange rates, then try again."
                            : n == 0 ? "No expenses were missing" : "Restored " + count(n));
                    if (!isDestroyed()) refreshWatchedCurrencies();
                }))
                .show();
    }

    private static String count(int n) { return n + (n == 1 ? " entry" : " entries"); }

    private void say(String text) {
        if (isDestroyed()) return;
        Snackbar s = Screens.style(Snackbar.make(findViewById(R.id.scroll), text, Snackbar.LENGTH_LONG));
        ((TextView) s.getView().findViewById(com.google.android.material.R.id.snackbar_text)).setMaxLines(4);
        s.show();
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
