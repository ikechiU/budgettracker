package com.iykeafrica.budgettracker.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.room.InvalidationTracker;

import com.iykeafrica.budgettracker.data.local.BudgetDao;
import com.iykeafrica.budgettracker.data.local.BudgetDatabase;
import com.iykeafrica.budgettracker.data.local.CategoryBudget;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.ExpenseDao;
import com.iykeafrica.budgettracker.data.local.MonthlyBudget;
import com.iykeafrica.budgettracker.data.local.RepeatingDao;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.data.remote.SheetsRemote;
import com.iykeafrica.budgettracker.ui.Categories;
import com.iykeafrica.budgettracker.util.Backup;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.ExchangeRateCache;
import com.iykeafrica.budgettracker.util.Money;
import com.iykeafrica.budgettracker.util.MyCategory;
import com.iykeafrica.budgettracker.util.Schedule;
import com.iykeafrica.budgettracker.util.UserPreferences;
import com.iykeafrica.budgettracker.widget.BudgetWidget;
import com.iykeafrica.budgettracker.widget.WidgetState;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Single source of truth. The phone's database is authoritative; the Sheet is a copy. */
public class ExpenseRepository {

    public interface Callback<T> { void onResult(T value); }

    public static final class SyncStatus {
        public final boolean running;
        public final String  error;     // null when the last pass succeeded
        SyncStatus(boolean running, String error) { this.running = running; this.error = error; }
    }

    private static volatile ExpenseRepository instance;

    private final Context         app;
    private final BudgetDatabase  db;
    private final ExpenseDao      expenseDao;
    private final BudgetDao       budgetDao;
    private final RepeatingDao    repeatingDao;
    private final UserPreferences prefs;
    private final String          userId;
    private final ExecutorService disk    = Executors.newSingleThreadExecutor();
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Handler         main    = new Handler(Looper.getMainLooper());
    private final AtomicBoolean   queued  = new AtomicBoolean();
    private final MutableLiveData<SyncStatus> status = new MutableLiveData<>();

    public static ExpenseRepository get(Context context) {
        if (instance == null) {
            synchronized (ExpenseRepository.class) {
                if (instance == null) instance = new ExpenseRepository(context.getApplicationContext());
            }
        }
        return instance;
    }

    private ExpenseRepository(Context app) {
        this.app   = app;
        db         = BudgetDatabase.getInstance(app);
        expenseDao = db.expenseDao();
        budgetDao  = db.budgetDao();
        repeatingDao = db.repeatingDao();
        prefs      = new UserPreferences(app);
        prefs.leaveSharedSheet();
        userId     = prefs.getDeviceId();
        Categories.setOwn(prefs.getMyCategories());
        // Any change to the figures, from any screen, a restore or the Sheet, reaches the widget.
        disk.execute(() -> db.getInvalidationTracker().addObserver(
                new InvalidationTracker.Observer("expenses", "monthly_budgets") {
                    @Override public void onInvalidated(@NonNull Set<String> tables) { BudgetWidget.refresh(app); }
                }));
    }

    // ── Expenses ───────────────────────────────────────────────────────────

    public LiveData<List<Expense>> getExpenses(String month) {
        return month == null ? expenseDao.getAllExpenses(userId)
                             : expenseDao.getExpensesByMonth(userId, month);
    }

    public void loadExpense(String id, Callback<Expense> cb) {
        disk.execute(() -> { Expense e = expenseDao.getById(id); main.post(() -> cb.onResult(e)); });
    }

    public void loadMonths(Callback<List<String>> cb) {
        disk.execute(() -> {
            List<String> m = expenseDao.getAvailableMonths(userId);
            main.post(() -> cb.onResult(m));
        });
    }

    /** Adds or updates an expense. */
    public void save(Expense e) {
        e.setUserId(userId);
        e.setSynced(false);
        disk.execute(() -> { expenseDao.upsert(e); requestSync(); });
    }

    public void delete(Expense e) {
        // Recorded first, so a sync already in progress can't bring the row back.
        prefs.addDeleted(e.getId(), isSyncOn());
        disk.execute(() -> { expenseDao.deleteById(e.getId()); requestSync(); });
    }

    public void undoDelete(Expense e) {
        prefs.removeDeleted(e.getId());
        save(e);
    }

    // ── Repeating expenses ─────────────────────────────────────────────────

    public LiveData<List<RepeatingExpense>> getRepeating() { return repeatingDao.getAll(); }

    public void loadRepeat(String expenseId, Callback<RepeatingExpense> cb) {
        disk.execute(() -> {
            RepeatingExpense r = repeatingDao.getById(RepeatingExpense.idFor(expenseId));
            main.post(() -> cb.onResult(r));
        });
    }

    public void saveRepeat(RepeatingExpense r) {
        r.userId = userId;
        prefs.removeDeleted(stopped(r.id));
        disk.execute(() -> repeatingDao.upsert(r));
    }

    /** Stops future ones; expenses already added stay. */
    public void stopRepeat(String id) {
        prefs.addDeleted(stopped(id), false);
        disk.execute(() -> repeatingDao.delete(id));
    }

    /** Remembers stopped repeats, so restoring an old backup doesn't start them again. */
    private static String stopped(String id) { return "repeat:" + id; }

    /**
     * Adds every repeating expense that has come due, including any missed while the app was
     * closed. Ones in another currency wait until there's an exchange rate. Reports how many.
     */
    public void addDueRepeats(Map<String, Double> rates, Callback<Integer> cb) {
        disk.execute(() -> {
            int[] added = {0};
            String today = Dates.today();
            db.runInTransaction(() -> {
                Set<String> deleted = prefs.getDeletedExpenseIds();
                for (RepeatingExpense r : repeatingDao.getDue(today)) {
                    Money.Stored money = Money.resolve(r.amount, r.currency, prefs.getCurrencyCode(), rates, null);
                    if (money == null) continue;
                    String next = r.nextDate;
                    for (String date : Schedule.due(r.every, r.nextDate, r.dayOfMonth, today)) {
                        next = Schedule.next(r.every, date, r.dayOfMonth);
                        // The id is built from the date, so the same one can never be added twice.
                        String id = r.id + "_" + date;
                        if (deleted.contains(id)) continue;
                        Expense e = new Expense(id, userId, r.title, 0, date, r.category, r.notes, false);
                        money.applyTo(e);
                        if (expenseDao.insertMissing(Collections.singletonList(e)).get(0) != -1) added[0]++;
                    }
                    repeatingDao.setNextDate(r.id, next);
                }
            });
            if (added[0] == 0) return;
            requestSync();
            main.post(() -> cb.onResult(added[0]));
        });
    }

    // ── Budget ─────────────────────────────────────────────────────────────

    public LiveData<MonthlyBudget> getMonthlyBudget(String month) {
        return month == null ? new MutableLiveData<>(null) : budgetDao.getMonthlyBudget(userId, month);
    }

    public LiveData<List<CategoryBudget>> getCategoryBudgets(String month) {
        return month == null ? new MutableLiveData<>(null) : budgetDao.getCategoryBudgets(userId, month);
    }

    /** The budget a month without one could reuse. Past months aren't offered it. */
    public LiveData<MonthlyBudget> getPreviousBudget(String month) {
        return month == null || month.compareTo(Dates.currentMonth()) < 0
                ? new MutableLiveData<>(null) : budgetDao.getPreviousBudget(userId, month);
    }

    /** Copies the total and category limits, unless the month has a budget by now. */
    public void copyBudget(String from, String to) {
        disk.execute(() -> db.runInTransaction(() -> {
            MonthlyBudget b = budgetDao.getMonthlyBudgetSync(userId, from);
            if (b == null || budgetDao.getMonthlyBudgetSync(userId, to) != null) return;
            budgetDao.upsertMonthlyBudget(new MonthlyBudget(userId + "_" + to, userId, to, b.getTotalBudget()));
            List<CategoryBudget> rows = new ArrayList<>();
            for (CategoryBudget c : budgetDao.getCategoryBudgetsSync(userId, from))
                rows.add(new CategoryBudget(userId + "_" + to + "_" + c.getCategory(),
                        userId, to, c.getCategory(), c.getBudgetAmount()));
            budgetDao.deleteCategoryBudgetsForMonth(userId, to);
            if (!rows.isEmpty()) budgetDao.upsertCategoryBudgets(rows);
        }));
    }

    /** Loads a month's budget; the total is under the "" key. */
    public void loadBudget(String month, Callback<Map<String, Double>> cb) {
        disk.execute(() -> {
            Map<String, Double> out = new HashMap<>();
            MonthlyBudget b = budgetDao.getMonthlyBudgetSync(userId, month);
            if (b != null) out.put("", b.getTotalBudget());
            for (CategoryBudget c : budgetDao.getCategoryBudgetsSync(userId, month))
                out.put(c.getCategory(), c.getBudgetAmount());
            main.post(() -> cb.onResult(out));
        });
    }

    public void saveBudget(String month, double total, Map<String, Double> byCategory) {
        disk.execute(() -> db.runInTransaction(() -> {
            budgetDao.upsertMonthlyBudget(new MonthlyBudget(userId + "_" + month, userId, month, total));
            budgetDao.deleteCategoryBudgetsForMonth(userId, month);
            List<CategoryBudget> rows = new ArrayList<>();
            for (Map.Entry<String, Double> e : byCategory.entrySet())
                if (e.getValue() > 0)
                    rows.add(new CategoryBudget(userId + "_" + month + "_" + e.getKey(),
                            userId, month, e.getKey(), e.getValue()));
            if (!rows.isEmpty()) budgetDao.upsertCategoryBudgets(rows);
        }));
    }

    // ── My categories ──────────────────────────────────────────────────────

    /**
     * Adds a category, or replaces {@code old}. A new name is carried over to its expenses,
     * repeating expenses and limits. Adding a removed one again brings it back.
     */
    public void saveCategory(String old, MyCategory c, Runnable done) {
        changeCategories(done, all -> {
            for (int i = 0; i < all.size(); i++) {
                String was = all.get(i).name;
                if (old == null ? !was.equalsIgnoreCase(c.name) : !was.equals(old)) continue;
                if (!was.equals(c.name)) {
                    expenseDao.renameCategory(was, c.name);
                    repeatingDao.renameCategory(was, c.name);
                    budgetDao.renameCategory(was, c.name);
                }
                all.set(i, c);
                return;
            }
            all.add(c);
        });
    }

    /** Stops offering a category. Its expenses and limits stay as they are. */
    public void removeCategory(String name, Runnable done) {
        changeCategories(done, all -> {
            for (int i = 0; i < all.size(); i++) {
                MyCategory m = all.get(i);
                if (!m.name.equals(name)) continue;
                MyCategory hidden = new MyCategory(m.name, m.icon, m.color);
                hidden.hidden = true;
                all.set(i, hidden);
            }
        });
    }

    private void changeCategories(Runnable done, Callback<List<MyCategory>> change) {
        disk.execute(() -> {
            db.runInTransaction(() -> {
                List<MyCategory> all = prefs.getMyCategories();
                change.onResult(all);
                saveCategories(all);
            });
            requestSync();
            BudgetWidget.refresh(app);
            main.post(done);
        });
    }

    /** Last step of a transaction: if it can't be saved, throwing rolls the rest back. */
    private void saveCategories(List<MyCategory> all) {
        if (!prefs.saveMyCategories(all)) throw new IllegalStateException("Couldn't save the categories");
        Categories.setOwn(all);
    }

    // ── Home screen widget ─────────────────────────────────────────────────

    public void loadWidget(Callback<WidgetState> cb) {
        disk.execute(() -> {
            String month = Dates.currentMonth(), code = prefs.getCurrencyCode();
            Map<String, Double> rates = ExchangeRateCache.saved(app);
            double spent = 0;
            for (Expense e : expenseDao.getMonthNow(userId, month))
                if (!e.isIncome()) spent += Money.inMain(e, code, rates);
            MonthlyBudget b = budgetDao.getMonthlyBudgetSync(userId, month);
            WidgetState s = new WidgetState(prefs.isSetupDone(), prefs.isWidgetHidden(),
                    CurrencyConfig.symbol(code, code), month, spent, b == null ? 0 : b.getTotalBudget(),
                    WidgetState.pickShortcuts(Categories.keys(), expenseDao.getLatestCategories(userId)));
            main.post(() -> cb.onResult(s));
        });
    }

    // ── Main currency ──────────────────────────────────────────────────────

    public void hasExpenses(Callback<Boolean> cb) {
        disk.execute(() -> { boolean any = expenseDao.count() > 0; main.post(() -> cb.onResult(any)); });
    }

    /** Switches the main currency, converting every expense and budget with the given rates. */
    public void changeMainCurrency(CurrencyConfig.Currency to, Map<String, Double> rates, Runnable done) {
        disk.execute(() -> {
            db.runInTransaction(() -> {
                String from = prefs.getCurrencyCode();
                if (from.equals(to.currencyCode)) return;
                for (Expense e : expenseDao.getAllNow()) {
                    Money.changeMain(e, from, to.currencyCode, rates);
                    e.setSynced(false);
                    expenseDao.upsert(e);
                }
                double factor = rates.get(to.currencyCode) / rates.get(from);
                budgetDao.scaleMonthlyBudgets(factor);
                budgetDao.scaleCategoryBudgets(factor);
                List<String> buttons = new ArrayList<>(prefs.getWatchCurrencies());
                buttons.remove(to.currencyCode);
                buttons.add(0, to.currencyCode);
                prefs.saveWatchCurrencies(new ArrayList<>(buttons.subList(0, Math.min(3, buttons.size()))));
                // Last step: if it can't be saved, throwing rolls the amounts back.
                if (!prefs.saveCurrency(to.currencyCode, to.symbol, to.countryName))
                    throw new IllegalStateException("Couldn't save the main currency");
            });
            requestSync();
            BudgetWidget.refresh(app);   // the currency can change with no expenses to convert
            main.post(done);
        });
    }

    // ── Backup ─────────────────────────────────────────────────────────────

    public interface TextWriter { void write(String text) throws IOException; }

    /** Writes a backup (or, for {@code spreadsheet}, a CSV); reports how many expenses, or -1. */
    public void writeFile(boolean spreadsheet, TextWriter to, Callback<Integer> cb) {
        disk.execute(() -> {
            int n;
            try {
                String[] text = new String[1];
                int[] count = new int[1];
                db.runInTransaction(() -> {
                    List<Expense> all = expenseDao.getAllNow();
                    count[0] = all.size();
                    if (spreadsheet) { text[0] = Backup.csv(all, prefs.getCurrencyCode()); return; }
                    Backup b = Backup.of(prefs.getCurrencyCode(), all, budgetDao.getAllMonthlyNow(),
                            budgetDao.getAllCategoryNow(), repeatingDao.getAllNow());
                    b.categories = prefs.getMyCategories();
                    text[0] = b.toJson();
                });
                to.write(text[0]);
                n = count[0];
                if (!spreadsheet) prefs.setLastBackup(System.currentTimeMillis());
            } catch (IOException | RuntimeException e) { n = -1; }
            int result = n;
            main.post(() -> cb.onResult(result));
        });
    }

    /**
     * Adds what's missing on this phone; existing expenses and budgets are left alone.
     * Reports how many expenses were added, or -1 when exchange rates are needed first.
     */
    public void restore(Backup b, Map<String, Double> rates, Callback<Integer> cb) {
        disk.execute(() -> {
            int[] added = {0};
            List<String> restored = new ArrayList<>();
            db.runInTransaction(() -> {
                String now = prefs.getCurrencyCode();
                boolean different = !now.equals(b.mainCurrency);
                // A new phone takes on the backup's currency; otherwise amounts are converted.
                boolean adopt = different && expenseDao.count() == 0 && budgetDao.getAllMonthlyNow().isEmpty();
                if (different && !adopt && (!Money.hasRate(rates, now) || !Money.hasRate(rates, b.mainCurrency))) {
                    added[0] = -1;
                    return;
                }
                String target = adopt ? b.mainCurrency : now;
                double factor = different && !adopt ? rates.get(now) / rates.get(b.mainCurrency) : 1;

                List<Expense> rows = b.toExpenses(userId, target, rates);
                List<Long> ids = expenseDao.insertMissing(rows);
                for (int i = 0; i < rows.size(); i++)
                    if (ids.get(i) != -1) { added[0]++; restored.add(rows.get(i).getId()); }

                Set<String> gone = prefs.getDeletedExpenseIds();
                for (RepeatingExpense r : b.toRepeating(userId))
                    if (!gone.contains(stopped(r.id))) repeatingDao.insertIfMissing(r);

                Set<String> kept = new HashSet<>();
                for (MonthlyBudget m : budgetDao.getAllMonthlyNow()) kept.add(m.getMonthYear());
                for (Backup.Budget x : b.budgets) {
                    if (kept.contains(x.month)) continue;
                    String id = userId + "_" + x.month;
                    if (x.category == null)
                        budgetDao.upsertMonthlyBudget(new MonthlyBudget(id, userId, x.month, x.amount * factor));
                    else budgetDao.upsertCategoryBudgets(Collections.singletonList(new CategoryBudget(
                            id + "_" + x.category, userId, x.month, x.category, x.amount * factor)));
                }
                List<MyCategory> mine = prefs.getMyCategories();
                if (b.addMissingTo(mine)) saveCategories(mine);
                if (adopt) {
                    CurrencyConfig.Currency c = CurrencyConfig.findByCode(b.mainCurrency);
                    prefs.saveWatchCurrencies(Collections.singletonList(c.currencyCode));
                    if (!prefs.saveCurrency(c.currencyCode, c.symbol, c.countryName))
                        throw new IllegalStateException("Couldn't save the main currency");
                }
            });
            for (String id : restored) prefs.removeDeleted(id);
            requestSync();
            main.post(() -> cb.onResult(added[0]));
        });
    }

    // ── Sync ───────────────────────────────────────────────────────────────

    public boolean isSyncOn() {
        return prefs.getSyncMode() == UserPreferences.SYNC_CUSTOM && !prefs.getAppsScriptUrl().isEmpty();
    }

    public LiveData<SyncStatus> getSyncStatus() { return status; }

    /** Uploads everything again, for when a different Sheet has been connected. */
    public void onSheetConnected() {
        disk.execute(() -> { expenseDao.markAllUnsynced(userId); requestSync(); });
    }

    public void requestSync() {
        if (!isSyncOn() || !queued.compareAndSet(false, true)) return;
        network.execute(() -> {
            queued.set(false);
            if (!isSyncOn()) return;
            status.postValue(new SyncStatus(true, null));
            String error = null;
            try {
                SyncEngine.run(store, new SheetsRemote(prefs.getAppsScriptUrl(), prefs.getSheetKey(), userId));
            } catch (SheetsRemote.ScriptException e) {
                error = e.getMessage();
            } catch (IOException e) {
                error = "Couldn't reach your Google Sheet. Your changes are safe on this phone and will sync later.";
            } catch (Exception e) {
                error = "Your Google Sheet sent an unexpected reply. Check the connection in Settings.";
            }
            status.postValue(new SyncStatus(false, error));
        });
    }

    private final SyncEngine.Store store = new SyncEngine.Store() {
        @Override public Set<String> pendingDeletes()        { return prefs.getPendingDeletes(); }
        @Override public void deleteConfirmed(String id)     { prefs.removePendingDelete(id); }
        @Override public List<Expense> unsynced()            { return expenseDao.getUnsyncedExpenses(userId); }
        @Override public Set<String> deletedIds()            { return prefs.getDeletedExpenseIds(); }
        @Override public void insertMissing(List<Expense> l) { expenseDao.insertMissing(l); }
        @Override public void markSynced(Expense pushed) {
            db.runInTransaction(() -> {
                Expense now = expenseDao.getById(pushed.getId());
                if (now != null && now.sameContent(pushed)) expenseDao.markAsSynced(pushed.getId());
            });
        }
    };
}
