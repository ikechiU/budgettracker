package com.iykeafrica.budgettracker.ui;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.MonthlyBudget;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.util.Comparison;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.Money;
import com.iykeafrica.budgettracker.util.MyCategory;
import com.iykeafrica.budgettracker.util.Schedule;
import com.iykeafrica.budgettracker.util.UserPreferences;
import com.iykeafrica.budgettracker.viewmodel.BudgetSummary;
import com.iykeafrica.budgettracker.viewmodel.BudgetViewModel;
import com.iykeafrica.budgettracker.widget.BudgetWidget;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Home and Insights tabs. Budget opens a sheet; Settings and the editor are separate screens. */
public class MainActivity extends AppCompatActivity implements ExpenseAdapter.Host {

    private BudgetViewModel viewModel;
    private UserPreferences prefs;
    private ExpenseAdapter  adapter;
    private RecyclerView    list;
    private EditText        etSearch;
    private View            searchBar;
    private String          query = "";
    private String          mainCode;
    private boolean         alertAfterSave;
    private List<MyCategory> shownCategories;
    private final Set<String> collapsed = new HashSet<>();
    private final Map<String, String> repeating = new HashMap<>();   // id to how often

    private final ActivityResultLauncher<Intent> editor = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() != RESULT_OK || r.getData() == null) return;
                String deleted = r.getData().getStringExtra(ExpenseEditorActivity.EXTRA_DELETED);
                if (deleted != null) {
                    viewModel.repository.loadExpense(deleted, e -> { if (e != null) onDelete(e); });
                    return;
                }
                // Show the month the expense landed in, so it never seems to vanish.
                String m = r.getData().getStringExtra(ExpenseEditorActivity.EXTRA_MONTH);
                if (viewModel.getMonth().getValue() != null && !viewModel.getMonth().getValue().equals(m))
                    viewModel.setMonth(m);
                alertAfterSave = !r.getData().getBooleanExtra(ExpenseEditorActivity.EXTRA_INCOME, false);
            });

    @Override protected void onCreate(Bundle state) {
        prefs = new UserPreferences(this);
        AppCompatDelegate.setDefaultNightMode(prefs.getDarkMode());
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        Screens.edgeToEdge(this, findViewById(R.id.hero), findViewById(R.id.bottomNav));
        mainCode = prefs.getCurrencyCode();
        if (state != null) {
            query = state.getString("query", "");
            ArrayList<String> c = state.getStringArrayList("collapsed");
            if (c != null) collapsed.addAll(c);
        }

        viewModel = new ViewModelProvider(this).get(BudgetViewModel.class);
        adapter = new ExpenseAdapter(this);
        list = findViewById(R.id.recyclerView);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        swipe.attachToRecyclerView(list);

        findViewById(R.id.btnPrev).setOnClickListener(v -> viewModel.shiftMonth(-1));
        findViewById(R.id.btnNext).setOnClickListener(v -> viewModel.shiftMonth(1));
        View title = findViewById(R.id.tvMonth);
        title.setOnClickListener(v -> pickMonth());
        androidx.core.view.ViewCompat.replaceAccessibilityAction(title,
                androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                getString(R.string.choose_month), null);
        findViewById(R.id.btnAdd).setOnClickListener(v -> editor.launch(new Intent(this, ExpenseEditorActivity.class)));
        findViewById(R.id.navHome).setOnClickListener(v -> viewModel.setInsights(false));
        findViewById(R.id.navInsights).setOnClickListener(v -> viewModel.setInsights(true));
        findViewById(R.id.navBudget).setOnClickListener(v -> openBudget());
        findViewById(R.id.navSettings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        setUpSearch();

        viewModel.getMonth().observe(this, m -> renderMonth());
        viewModel.getInsights().observe(this, on -> {
            findViewById(R.id.navHome).setSelected(!on);
            findViewById(R.id.navInsights).setSelected(on);
            if (on) closeSearch();
            rebuild(true);
        });
        viewModel.getSummary().observe(this, s -> { renderHero(s); rebuild(false); warnIfClose(s); });
        viewModel.repository.getSyncStatus().observe(this, s -> {
            if (s.error != null && lastSyncError != s) {
                lastSyncError = s;
                message(s.error).show();
            }
        });

        viewModel.getMonthBefore().observe(this, x -> rebuild(false));
        viewModel.getPreviousBudget().observe(this, b -> renderReuse());
        viewModel.getLiveRates().observe(this, r -> addDueRepeats());
        viewModel.repository.getRepeating().observe(this, all -> {
            repeating.clear();
            for (RepeatingExpense r : all) repeating.put(r.id, Schedule.label(r.every));
            adapter.notifyDataSetChanged();
        });

        if (!prefs.isSetupDone()) chooseMainCurrency();
        else if (prefs.takeSharedSheetNotice()) {
            Snackbar b = message("Your expenses now stay on this phone. To keep a copy online, connect your own Google Sheet.");
            b.setDuration(10000).setAction(R.string.nav_settings,
                    v -> startActivity(new Intent(this, SettingsActivity.class))).show();
        }
    }

    private static Object lastSyncError;

    @Override protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("query", query);
        out.putStringArrayList("collapsed", new ArrayList<>(collapsed));
    }

    // ── Header ─────────────────────────────────────────────────────────────

    private void renderMonth() {
        String m = viewModel.getMonth().getValue();
        ((TextView) findViewById(R.id.tvMonth)).setText(m == null ? "All time" : Dates.monthLabel(m));
        int arrows = m == null ? View.INVISIBLE : View.VISIBLE;
        findViewById(R.id.btnPrev).setVisibility(arrows);
        findViewById(R.id.btnNext).setVisibility(arrows);
    }

    private void renderHero(BudgetSummary s) {
        TextView label = findViewById(R.id.tvHeroLabel), amount = findViewById(R.id.tvHeroAmount);
        TextView spent = findViewById(R.id.tvSpent), budget = findViewById(R.id.tvBudget);
        LinearProgressIndicator bar = findViewById(R.id.progressBudget);
        boolean has = s.hasBudget(), over = s.remaining < -0.005;
        label.setText(!has ? "Total spent" : over ? "Over budget by" : "Left to spend");
        amount.setText(money(!has ? s.totalSpent : Math.abs(s.remaining)));
        bar.setVisibility(has ? View.VISIBLE : View.GONE);
        budget.setVisibility(has ? View.VISIBLE : View.GONE);
        if (has) {
            bar.setProgressCompat(Math.min(s.percentUsed, 100), false);
            bar.setIndicatorColor(ContextCompat.getColor(this, over ? R.color.cat_food : R.color.accent));
            spent.setText(money(s.totalSpent) + " spent");
            budget.setText(money(s.totalBudget) + " budget");
        } else {
            spent.setText(viewModel.getMonth().getValue() == null
                    ? "Across every month" : "Tap Budget to set a limit for this month");
        }
        renderReuse();
    }

    /** Offers an earlier month's budget when this month has none. */
    private void renderReuse() {
        MonthlyBudget b = viewModel.getPreviousBudget().getValue();
        BudgetSummary s = viewModel.getSummary().getValue();
        String month = viewModel.getMonth().getValue();
        boolean offer = b != null && s != null && !s.hasBudget() && month != null;
        MaterialButton reuse = findViewById(R.id.btnReuseBudget);
        reuse.setVisibility(offer ? View.VISIBLE : View.GONE);
        if (!offer) return;
        ((TextView) findViewById(R.id.tvSpent)).setText("No budget for this month yet");
        reuse.setText("Use " + Dates.monthLabel(b.getMonthYear()) + "’s " + money(b.getTotalBudget()) + " budget");
        reuse.setOnClickListener(v -> {
            viewModel.repository.copyBudget(b.getMonthYear(), month);
            message("Budget and category limits copied").show();
        });
    }

    // ── Repeating expenses and backup reminder ─────────────────────────────

    private void addDueRepeats() {
        if (!prefs.isSetupDone()) return;
        viewModel.repository.addDueRepeats(viewModel.getRates(), n -> {
            if (!isDestroyed()) message(n == 1 ? "1 repeating item added" : n + " repeating items added").show();
        });
    }

    @Override public String repeats(Expense e) { return repeating.get(RepeatingExpense.idFor(e.getId())); }

    @Override public void onBackup() {
        startActivity(new Intent(this, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_BACKUP, true));
    }

    @Override public void onBackupLater() {
        prefs.snoozeBackupReminder(Schedule.inAWeek(System.currentTimeMillis()));
        rebuild(false);
        message("We'll remind you in a week").show();
    }

    private String money(double v) { return Money.format(CurrencyConfig.symbol(mainCode, mainCode), v); }

    /** After an expense is saved, says so once if it pushed the month near or past its budget. */
    private void warnIfClose(BudgetSummary s) {
        if (!alertAfterSave || !s.hasBudget() || s.percentUsed < 80) return;
        alertAfterSave = false;
        message(s.remaining < -0.005 ? "You're over budget by " + money(-s.remaining)
                : s.percentUsed + "% of this month's budget is used").show();
    }

    private Snackbar message(String text) {
        Snackbar b = Snackbar.make(findViewById(R.id.content), text, Snackbar.LENGTH_LONG);
        ((TextView) b.getView().findViewById(com.google.android.material.R.id.snackbar_text)).setMaxLines(4);
        return Screens.style(b).setAnchorView(R.id.bottomNav);
    }

    // ── List ───────────────────────────────────────────────────────────────

    private void rebuild(boolean toTop) {
        List<Expense> all = viewModel.getExpenses().getValue();
        BudgetSummary s = viewModel.getSummary().getValue();
        if (all == null || s == null) return;
        boolean insights = Boolean.TRUE.equals(viewModel.getInsights().getValue());

        List<Object> rows = new ArrayList<>();
        if (!all.isEmpty() && insights) {
            if (s.income > 0) rows.add(new ExpenseAdapter.Flow(s.income, s.totalSpent));
            String shown = viewModel.getMonth().getValue();
            List<Expense> earlier = viewModel.getMonthBefore().getValue();
            // Until the right month has loaded, its rows could still be from the one shown before.
            Comparison c = shown == null || earlier == null || !isMonth(earlier, Dates.shiftMonth(shown, -1)) ? null
                    : Comparison.of(shown, Dates.today(), all, earlier, this::inMain);
            if (c != null) rows.add(new ExpenseAdapter.Compared(c, Dates.shiftMonth(shown, -1)));
            if (s.totalSpent > 0) rows.add(new ExpenseAdapter.Breakdown(slices(s), s.totalSpent, true));
            Map<String, List<Expense>> groups = new LinkedHashMap<>();
            for (String key : sortedCategories(s)) groups.put(key, new ArrayList<>());
            if (s.income > 0) groups.put(Expense.INCOME, new ArrayList<>());
            for (Expense e : all) if (groups.containsKey(e.getCategory())) groups.get(e.getCategory()).add(e);
            for (Map.Entry<String, List<Expense>> g : groups.entrySet()) {
                boolean shut = collapsed.contains(g.getKey());
                Double limit = s.budgetByCategory.get(g.getKey());
                rows.add(new ExpenseAdapter.CategoryHeader(g.getKey(),
                        g.getKey().equals(Expense.INCOME) ? s.income : s.spentByCategory.get(g.getKey()),
                        limit == null ? 0 : limit, shut));
                if (!shut) rows.addAll(g.getValue());
            }
        } else if (!all.isEmpty()) {
            boolean searching = !query.isEmpty();
            if (searchBar.getVisibility() != View.VISIBLE && prefs.isBackupDue(System.currentTimeMillis())) {
                long last = prefs.getLastBackup();
                rows.add(new ExpenseAdapter.BackupReminder(last == 0 ? "You haven't saved a backup yet. It protects your expenses if you lose this phone."
                        : "Your last backup was on " + Dates.friendly(Dates.of(last)) + "."));
            }
            if (!searching && s.income > 0) rows.add(new ExpenseAdapter.Flow(s.income, s.totalSpent));
            if (!searching && s.totalSpent > 0) rows.add(new ExpenseAdapter.Breakdown(slices(s), s.totalSpent, false));
            if (searchBar.getVisibility() != View.VISIBLE) rows.add(new ExpenseAdapter.ListHeader(s.income > 0));
            String month = null;
            boolean allTime = viewModel.getMonth().getValue() == null;
            for (Expense e : all) {
                if (searching && !matches(e)) continue;
                String m = e.getDate() != null && e.getDate().length() >= 7 ? e.getDate().substring(0, 7) : "";
                if (allTime && !m.equals(month)) { rows.add(Dates.monthLabel(m)); month = m; }
                rows.add(e);
            }
        }
        adapter.submitList(rows, () -> { if (toTop) list.scrollToPosition(0); });

        boolean empty = rows.isEmpty();
        findViewById(R.id.layoutEmpty).setVisibility(empty ? View.VISIBLE : View.GONE);
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            boolean noMatch = !all.isEmpty();
            ((TextView) findViewById(R.id.tvEmpty)).setText(noMatch ? "No matches"
                    : viewModel.getMonth().getValue() == null ? "No expenses yet" : "Nothing spent this month");
            ((TextView) findViewById(R.id.tvEmptySub)).setText(noMatch
                    ? "Try a different word" : "Tap + to add an expense");
        }
    }

    private static boolean isMonth(List<Expense> list, String month) {
        return list.isEmpty() || (list.get(0).getDate() != null && list.get(0).getDate().startsWith(month));
    }

    private static List<String> sortedCategories(BudgetSummary s) {
        List<String> keys = new ArrayList<>(s.spentByCategory.keySet());
        Collections.sort(keys, (a, b) -> Double.compare(s.spentByCategory.get(b), s.spentByCategory.get(a)));
        return keys;
    }

    private List<DonutChartView.Slice> slices(BudgetSummary s) {
        List<DonutChartView.Slice> out = new ArrayList<>();
        for (String key : sortedCategories(s))
            out.add(new DonutChartView.Slice(Categories.labelOf(key), s.spentByCategory.get(key).floatValue(),
                    ContextCompat.getColor(this, Categories.of(key).color)));
        return out;
    }

    private boolean matches(Expense e) {
        String text = e.getTitle() + "\n" + e.getNotes() + "\n" + Categories.labelOf(e.getCategory());
        return text.toLowerCase(Locale.getDefault()).contains(query.toLowerCase(Locale.getDefault()));
    }

    @Override public void onOpen(Expense e) {
        editor.launch(new Intent(this, ExpenseEditorActivity.class).putExtra(ExpenseEditorActivity.EXTRA_ID, e.getId()));
    }

    @Override public void onDelete(Expense e) {
        viewModel.repository.delete(e);
        message(e.getTitle() + (repeats(e) != null ? " deleted. It still repeats; you can stop it in Settings." : " deleted")).setDuration(6000)
                .setAction("Undo", v -> viewModel.repository.undoDelete(e)).show();
    }

    @Override public void onToggleCategory(String key) {
        if (!collapsed.remove(key)) collapsed.add(key);
        rebuild(false);
    }

    @Override public double inMain(Expense e) { return viewModel.inMain(e); }
    @Override public String mainCode()        { return mainCode; }
    @Override public boolean syncOn()         { return viewModel.repository.isSyncOn(); }

    private final ItemTouchHelper swipe = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override public int getSwipeDirs(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder h) {
            return h instanceof ExpenseAdapter.ExpenseHolder ? super.getSwipeDirs(r, h) : 0;
        }
        @Override public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder a,
                                        @NonNull RecyclerView.ViewHolder b) { return false; }
        @Override public void onSwiped(@NonNull RecyclerView.ViewHolder h, int d) {
            onDelete(((ExpenseAdapter.ExpenseHolder) h).expense);
        }
        @Override public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder h,
                                          float dx, float dy, int state, boolean active) {
            if (dx < 0) {
                View v = h.itemView;
                paint.setColor(ContextCompat.getColor(MainActivity.this, R.color.danger));
                c.drawRect(v.getRight() + dx, v.getTop(), v.getRight(), v.getBottom(), paint);
                paint.setColor(ContextCompat.getColor(MainActivity.this, R.color.on_danger));
                paint.setTextSize(15 * getResources().getDisplayMetrics().scaledDensity);
                paint.setTextAlign(Paint.Align.RIGHT);
                c.save();
                c.clipRect(v.getRight() + dx, v.getTop(), v.getRight(), v.getBottom());
                c.drawText(getString(R.string.delete), v.getRight() - ExpenseAdapter.px(MainActivity.this, 24),
                        (v.getTop() + v.getBottom() - paint.ascent() - paint.descent()) / 2f, paint);
                c.restore();
            }
            super.onChildDraw(c, r, h, dx, dy, state, active);
        }
    });

    // ── Search ─────────────────────────────────────────────────────────────

    private void setUpSearch() {
        searchBar = findViewById(R.id.searchBar);
        etSearch = findViewById(R.id.etSearch);
        if (!query.isEmpty()) searchBar.setVisibility(View.VISIBLE);
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { query = s.toString().trim(); rebuild(true); }
        });
        findViewById(R.id.btnCloseSearch).setOnClickListener(v -> closeSearch());
    }

    @Override public void onSearch() {
        searchBar.setVisibility(View.VISIBLE);
        etSearch.requestFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(etSearch, 0);
        rebuild(true);
    }

    private void closeSearch() {
        if (searchBar.getVisibility() != View.VISIBLE) return;
        searchBar.setVisibility(View.GONE);
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
        etSearch.setText("");
    }

    // ── Dialogs ────────────────────────────────────────────────────────────

    private void openBudget() {
        // All time has no budget of its own, so go to this month instead of saving nothing.
        if (viewModel.getMonth().getValue() == null) viewModel.setMonth(Dates.currentMonth());
        BudgetSheet.show(this, viewModel.getMonth().getValue(), CurrencyConfig.symbol(mainCode, mainCode),
                () -> message("Budget saved").show());
    }

    private void chooseMainCurrency() {
        new CurrencyPickerDialog(this, true, (code, symbol, country) -> {
            CurrencyConfig.Currency chosen = CurrencyConfig.findByCode(code);
            viewModel.repository.hasExpenses(any -> {
                if (!any || code.equals("NGN")) {
                    prefs.saveCurrency(code, symbol, country);
                    prefs.saveWatchCurrencies(Collections.singletonList(code));
                    BudgetWidget.refresh(this);
                    showMainCurrency();
                    return;
                }
                // Versions without this question recorded everything in naira, so convert it.
                CurrencyConfig.Currency naira = CurrencyConfig.findByCode("NGN");
                prefs.saveCurrency(naira.currencyCode, naira.symbol, naira.countryName);
                Map<String, Double> rates = viewModel.getRates();
                if (Money.hasRate(rates, "NGN") && Money.hasRate(rates, code)) {
                    viewModel.repository.changeMainCurrency(chosen, rates, this::showMainCurrency);
                } else {
                    showMainCurrency();
                    message("Your expenses are still in naira. When you're online, change the main currency in Settings.").show();
                }
            });
        }).show();
    }

    private void showMainCurrency() {
        if (mainCode.equals(prefs.getCurrencyCode())) return;
        mainCode = prefs.getCurrencyCode();
        BudgetSummary s = viewModel.getSummary().getValue();
        if (s != null) { renderHero(s); rebuild(false); }
        adapter.notifyDataSetChanged();
    }

    /** The main currency may have been changed in Settings. */
    @Override protected void onResume() {
        super.onResume();
        showMainCurrency();
        addDueRepeats();
        if (shownCategories != Categories.own()) {   // changed in Settings or while adding an expense
            shownCategories = Categories.own();
            adapter.notifyDataSetChanged();
        }
        rebuild(false);   // the backup card may have become due, or been dealt with
    }

    private void pickMonth() {
        viewModel.repository.loadMonths(months -> {
            if (isFinishing() || isDestroyed()) return;
            List<String> options = new ArrayList<>(months);
            String now = Dates.currentMonth();
            if (!options.contains(now)) { options.add(now); Collections.sort(options, Collections.reverseOrder()); }
            options.add(null);
            BottomSheetDialog sheet = new BottomSheetDialog(this);
            sheet.setContentView(R.layout.bottom_sheet_month_picker);
            RecyclerView rv = sheet.findViewById(R.id.rvMonths);
            rv.setLayoutManager(new LinearLayoutManager(this));
            rv.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int t) {
                    return new RecyclerView.ViewHolder(getLayoutInflater().inflate(R.layout.item_month_selection, p, false)) { };
                }
                @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int i) {
                    String m = options.get(i);
                    ((TextView) h.itemView).setText(m == null ? "All time" : Dates.monthLabel(m));
                    h.itemView.setOnClickListener(v -> { viewModel.setMonth(m); sheet.dismiss(); });
                }
                @Override public int getItemCount() { return options.size(); }
            });
            sheet.show();
        });
    }
}
