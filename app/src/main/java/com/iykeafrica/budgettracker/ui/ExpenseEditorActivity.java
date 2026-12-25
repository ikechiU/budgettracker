package com.iykeafrica.budgettracker.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;
import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.ExchangeRateCache;
import com.iykeafrica.budgettracker.util.Money;
import com.iykeafrica.budgettracker.util.Schedule;
import com.iykeafrica.budgettracker.util.UserPreferences;

import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;

/** Adds an expense or income, or edits the one whose id is in {@link #EXTRA_ID}. */
public class ExpenseEditorActivity extends AppCompatActivity {

    static final String EXTRA_ID      = "id";       // in: expense to edit
    public static final String EXTRA_CATEGORY = "category";   // in: category to start with
    static final String EXTRA_MONTH   = "month";    // out: month the saved expense is in
    static final String EXTRA_INCOME  = "income";   // out: what was saved is income
    static final String EXTRA_DELETED = "deleted";  // out: delete was tapped for this id

    private ExpenseRepository repo;
    private String main, currency, category, date;
    private boolean income;            // category is kept, for switching back to an expense
    private String every = RepeatingExpense.MONTH;
    private String expenseId;
    private Expense existing;
    private RepeatingExpense repeat;   // null when this expense doesn't repeat
    private MaterialSwitch swRepeat;
    private Map<String, Double> rates;
    private final LinkedHashSet<String> currencies = new LinkedHashSet<>();

    private EditText etAmount, etTitle, etNotes;
    private TextView tvSymbol, tvConverted;
    private LinearLayout pills, dates, types, repeats;
    private GridLayout grid;
    private boolean largeText;

    @Override protected void onCreate(Bundle state) {
        UserPreferences prefs = new UserPreferences(this);
        AppCompatDelegate.setDefaultNightMode(prefs.getDarkMode());   // may be the first screen, from the widget
        super.onCreate(state);
        setContentView(R.layout.activity_expense_editor);
        Screens.edgeToEdge(this, findViewById(R.id.hero), findViewById(R.id.root));

        repo = ExpenseRepository.get(this);
        main = prefs.getCurrencyCode();
        currencies.add(main);
        currencies.addAll(prefs.getWatchCurrencies());

        etAmount = findViewById(R.id.etAmount);
        etTitle = findViewById(R.id.etTitle);
        etNotes = findViewById(R.id.etNotes);
        tvSymbol = findViewById(R.id.tvSymbol);
        tvConverted = findViewById(R.id.tvConverted);
        pills = findViewById(R.id.currencies);
        dates = findViewById(R.id.dates);
        types = findViewById(R.id.types);
        repeats = findViewById(R.id.repeats);
        grid = findViewById(R.id.categories);
        swRepeat = findViewById(R.id.swRepeat);
        swRepeat.setOnCheckedChangeListener((b, on) -> renderRepeat());

        largeText = getResources().getConfiguration().fontScale >= 1.3f;
        if (largeText) {   // room for whole words
            grid.setColumnCount(2);
            dates.setOrientation(LinearLayout.VERTICAL);
            repeats.setOrientation(LinearLayout.VERTICAL);
        }

        currency = main;
        String start = getIntent().getStringExtra(EXTRA_CATEGORY);
        category = start == null ? Categories.FOOD.key : Categories.of(start).key;
        date = Dates.today();
        if (state != null) {
            currency = state.getString("currency", currency);
            category = state.getString("category", category);
            date = state.getString("date", date);
            income = state.getBoolean("income");
            every = state.getString("every", every);
            currencies.add(currency);
        }
        expenseId = getIntent().getStringExtra(EXTRA_ID);
        View save = findViewById(R.id.btnSave);
        if (expenseId != null) {
            ((MaterialButton) save).setText(R.string.save_changes);
            save.setEnabled(false);
            // Asked for first, so it's known by the time the expense arrives and Save is enabled.
            repo.loadRepeat(expenseId, r -> {
                repeat = r;
                if (state != null) return;
                if (r != null) every = r.every;
                swRepeat.setChecked(r != null);
            });
            repo.loadExpense(expenseId, e -> {
                if (isFinishing() || isDestroyed()) return;
                if (e == null) { finish(); return; }
                existing = e;
                save.setEnabled(true);
                View delete = findViewById(R.id.btnDelete);
                delete.setVisibility(View.VISIBLE);
                delete.setOnClickListener(v -> {
                    setResult(RESULT_OK, new Intent().putExtra(EXTRA_DELETED, e.getId()));
                    finish();
                });
                if (state == null) fill(e);
                render();
            });
        } else if (state == null) {
            etAmount.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        etAmount.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { renderConversion(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        findViewById(R.id.btnNewCategory).setOnClickListener(v ->
                CategoryDialog.show(this, null, name -> {
                    category = name;
                    render();
                    // Moves here from the amount, so the keyboard doesn't return and cover the new one.
                    View added = grid.getChildAt(Categories.keys().indexOf(name));
                    if (added == null) return;
                    added.setFocusableInTouchMode(true);
                    added.requestFocus();
                }));
        findViewById(R.id.btnClose).setOnClickListener(v -> finish());
        save.setOnClickListener(v -> save());
        // Restores the listener if the picker was open while the screen rotated.
        MaterialDatePicker<?> open = (MaterialDatePicker<?>) getSupportFragmentManager().findFragmentByTag("date");
        if (open != null) listen(open);

        ExchangeRateCache.fetchIfStale(this, r -> {
            if (isDestroyed()) return;
            rates = r;
            renderConversion();
        });
        render();
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("currency", currency);
        out.putString("category", category);
        out.putString("date", date);
        out.putBoolean("income", income);
        out.putString("every", every);
    }

    private void fill(Expense e) {
        currency = Money.enteredCurrency(e, main);
        currencies.add(currency);
        income = e.isIncome();
        if (!income) category = e.getCategory();
        date = e.getDate();
        etAmount.setText(Money.plain(Money.enteredAmount(e)));
        etTitle.setText(e.getTitle());
        etNotes.setText(e.getNotes());
    }

    // ── Rendering ──────────────────────────────────────────────────────────

    private void render() {
        types.removeAllViews();
        choice(types, !income, getString(R.string.expense), () -> { income = false; render(); });
        choice(types, income, getString(R.string.income), () -> { income = true; render(); });
        ((TextView) findViewById(R.id.tvEditorTitle)).setText(expenseId == null
                ? (income ? R.string.add_income : R.string.add_expense)
                : (income ? R.string.edit_income : R.string.edit_expense));
        if (expenseId == null)
            ((MaterialButton) findViewById(R.id.btnSave)).setText(income ? R.string.save_income : R.string.save_expense);
        ((TextView) findViewById(R.id.tvTitleLabel)).setText(income ? R.string.income_from : R.string.what_for);
        etTitle.setHint(income ? R.string.income_hint : R.string.what_hint);
        findViewById(R.id.categoryHeader).setVisibility(income ? View.GONE : View.VISIBLE);
        grid.setVisibility(income ? View.GONE : View.VISIBLE);

        pills.removeAllViews();
        for (String code : currencies) {
            pill(code.equals(currency), CurrencyConfig.symbol(code, main).trim() + " " + code,
                    () -> { currency = code; render(); });
        }
        pill(false, "Other…", () -> new CurrencyPickerDialog(this, false, (code, s, n) -> {
            currencies.add(code);
            currency = code;
            render();
        }).show());

        grid.removeAllViews();
        List<Categories> shown = Categories.all();
        // An old expense keeps a category that has since been removed, so show it as chosen.
        Categories now = Categories.of(category);
        if (now.key.equals(category) && !Categories.keys().contains(category)) shown.add(now);
        for (Categories c : shown) {
            MaterialButton b = (MaterialButton) getLayoutInflater().inflate(R.layout.item_category_button, grid, false);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            int m = ExpenseAdapter.px(this, 4);
            lp.setMargins(m, m, m, m);
            b.setText(c.label);
            if (c.label.length() > 10) { b.setMaxLines(2); b.setTextSize(11); }
            b.setIconResource(c.icon);
            boolean on = c.key.equals(category);
            paint(b, on, on ? c.color : R.color.soft, on ? R.color.on_category : R.color.text_primary);
            b.setOnClickListener(v -> { category = c.key; render(); });
            grid.addView(b, lp);
        }

        dates.removeAllViews();
        String today = Dates.today(), yesterday = Dates.yesterday();
        boolean other = !date.equals(today) && !date.equals(yesterday);
        choice(dates, date.equals(today), getString(R.string.today), () -> { date = Dates.today(); render(); });
        choice(dates, date.equals(yesterday), getString(R.string.yesterday), () -> { date = Dates.yesterday(); render(); });
        choice(dates, other, other ? Dates.friendly(date) : getString(R.string.pick_date), this::pickDate);

        tvSymbol.setText(CurrencyConfig.symbol(currency, main));
        renderConversion();
        renderRepeat();
    }

    private void pill(boolean on, String label, Runnable tap) {
        MaterialButton b = (MaterialButton) getLayoutInflater().inflate(R.layout.item_pill, pills, false);
        b.setText(label);
        paint(b, on, on ? R.color.accent : R.color.hero_soft, on ? R.color.on_accent : R.color.white);
        ((LinearLayout.LayoutParams) b.getLayoutParams()).setMargins(
                ExpenseAdapter.px(this, 4), 0, ExpenseAdapter.px(this, 4), 0);
        b.setOnClickListener(v -> tap.run());
        pills.addView(b);
    }

    /** One of a row of buttons; the rows stand upright when the phone's text is large. */
    private void choice(LinearLayout row, boolean on, String label, Runnable tap) {
        MaterialButton b = (MaterialButton) getLayoutInflater().inflate(R.layout.item_pill, row, false);
        b.setText(label);
        b.setCornerRadius(ExpenseAdapter.px(this, 13));
        b.setPadding(0, 0, 0, 0);
        paint(b, on, on ? R.color.blue_500 : R.color.soft, on ? R.color.on_action : R.color.text_primary);
        LinearLayout.LayoutParams lp = row.getOrientation() == LinearLayout.VERTICAL
                ? new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                : new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        int m = ExpenseAdapter.px(this, 4);
        lp.setMargins(m, m, m, m);
        b.setOnClickListener(v -> tap.run());
        row.addView(b, lp);
    }

    private void paint(MaterialButton b, boolean selected, int bg, int fg) {
        ColorStateList text = ColorStateList.valueOf(ContextCompat.getColor(this, fg));
        b.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, bg)));
        b.setTextColor(text);
        b.setIconTint(text);
        ViewCompat.setStateDescription(b, selected ? "Selected" : "Not selected");
    }

    private void renderConversion() {
        double n = Math.max(0, Money.parse(etAmount.getText().toString()));
        if (currency.equals(main)) { tvConverted.setText("Your main currency"); return; }
        Money.Stored s = Money.resolve(n, currency, main, rates, existing);
        if (s == null) { tvConverted.setText("No exchange rate yet. Connect to the internet to add this."); return; }
        boolean kept = existing != null && existing.getOriginalAmount() > 0
                && currency.equals(existing.getBaseCurrencyCode());
        tvConverted.setText("About " + Money.format(CurrencyConfig.symbol(main, main), s.amount)
                + (kept ? " at the original rate" : " at the latest rate"));
    }

    private void renderRepeat() {
        TextView next = findViewById(R.id.tvRepeat);
        next.setVisibility(swRepeat.isChecked() ? View.VISIBLE : View.GONE);
        repeats.setVisibility(next.getVisibility());
        if (!swRepeat.isChecked()) return;
        next.setText("Next one: " + Dates.friendly(nextRepeat()));
        repeats.removeAllViews();
        for (String e : new String[]{RepeatingExpense.WEEK, RepeatingExpense.TWO_WEEKS, RepeatingExpense.MONTH, RepeatingExpense.YEAR})
            choice(repeats, e.equals(every), e.equals(RepeatingExpense.TWO_WEEKS) ? "2 weeks" : Schedule.label(e),
                    () -> { every = e; renderRepeat(); });
    }

    private boolean dateChanged() { return existing == null || !date.equals(existing.getDate()); }

    /** Keeps the current schedule unless the date was changed (a 31st stays a 31st after February). */
    private int repeatDay() {
        return repeat != null && !dateChanged() ? repeat.dayOfMonth : Integer.parseInt(date.substring(8, 10));
    }

    private String nextRepeat() {
        return repeat != null && !dateChanged() && every.equals(repeat.every) ? repeat.nextDate
                : Schedule.firstRepeat(every, date, Dates.today(), repeatDay());
    }

    // ── Actions ────────────────────────────────────────────────────────────

    private void pickDate() {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        try {
            utc.set(Integer.parseInt(date.substring(0, 4)), Integer.parseInt(date.substring(5, 7)) - 1,
                    Integer.parseInt(date.substring(8, 10)));
        } catch (RuntimeException e) { utc.setTimeInMillis(MaterialDatePicker.todayInUtcMilliseconds()); }
        MaterialDatePicker<Long> p = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.pick_date).setSelection(utc.getTimeInMillis()).build();
        listen(p);
        p.show(getSupportFragmentManager(), "date");
    }

    private void listen(MaterialDatePicker<?> p) {
        p.addOnPositiveButtonClickListener(ms -> {
            Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            c.setTimeInMillis((Long) ms);
            date = Dates.iso(c);
            render();
        });
    }

    private void save() {
        double n = Money.parse(etAmount.getText().toString());
        String title = etTitle.getText().toString().trim();
        if (n <= 0) { complain("Enter an amount above zero", etAmount); return; }
        if (title.isEmpty()) { complain(income ? "Say where the income is from" : "Say what the expense was for", etTitle); return; }
        Money.Stored money = Money.resolve(n, currency, main, rates, existing);
        if (money == null) {
            complain("There's no exchange rate for " + currency + " yet. Connect to the internet and try again.", null);
            return;
        }
        Expense e = new Expense(existing != null ? existing.getId() : UUID.randomUUID().toString(),
                "", title, 0, date, income ? Expense.INCOME : category, etNotes.getText().toString().trim(), false);
        money.applyTo(e);
        if (!swRepeat.isChecked()) {
            if (repeat != null) repo.stopRepeat(repeat.id);
            finishSaving(e);
            return;
        }
        RepeatingExpense r = new RepeatingExpense(RepeatingExpense.idFor(e.getId()), title, n, currency,
                e.getCategory(), e.getNotes(), repeatDay(), nextRepeat());
        r.every = every;
        boolean differs = repeat != null && (dateChanged() || Math.abs(r.amount - repeat.amount) > 0.000001
                || !r.title.equals(repeat.title) || !r.currency.equals(repeat.currency)
                || !r.category.equals(repeat.category) || !r.notes.equals(repeat.notes));
        if (repeat == null) {
            repo.saveRepeat(r);
            finishSaving(e);
        } else if (!differs) {
            if (!every.equals(repeat.every)) repo.saveRepeat(r);   // only affects future ones
            finishSaving(e);
        } else {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Change future ones too?")
                    .setMessage(repeat.title + " repeats " + Schedule.label(repeat.every).toLowerCase(java.util.Locale.ROOT)
                            + ". Ones already added won't change.")
                    .setNegativeButton("Only this one", (d, w) -> finishSaving(e))
                    .setPositiveButton("This and future", (d, w) -> { repo.saveRepeat(r); finishSaving(e); })
                    .show();
        }
    }

    private void finishSaving(Expense e) {
        repo.save(e);
        // Opened from the widget: no app screen is waiting to show the result.
        if (getCallingActivity() == null) Toast.makeText(this, income ? R.string.income_saved : R.string.expense_saved, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_MONTH, date.substring(0, 7)).putExtra(EXTRA_INCOME, income));
        finish();
    }

    private void complain(String message, View focus) {
        if (focus != null) focus.requestFocus();
        Screens.style(Snackbar.make(findViewById(R.id.root), message, Snackbar.LENGTH_LONG))
                .setAnchorView(R.id.btnSave).show();
    }
}
