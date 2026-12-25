package com.iykeafrica.budgettracker.ui;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.test.core.app.ActivityScenario;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.local.BudgetDatabase;
import com.iykeafrica.budgettracker.data.local.CategoryBudget;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.MonthlyBudget;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.MyCategory;
import com.iykeafrica.budgettracker.util.UserPreferences;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Opens every screen and pop-up and checks that all of its text can be read. */
@RunWith(Parameterized.class)
@SdkSuppress(minSdkVersion = 29)   // needed to see pop-up windows
public class ScreenTextTest {

    @Parameterized.Parameters(name = "{0}")
    public static List<Object[]> looks() {
        return Arrays.asList(new Object[]{"light", false, 1f}, new Object[]{"dark", true, 1f},
                new Object[]{"largeText", false, 2f});
    }

    private final boolean dark;
    private final float fontScale;

    public ScreenTextTest(String name, boolean dark, float fontScale) {
        this.dark = dark;
        this.fontScale = fontScale;
    }

    private final Instrumentation device = InstrumentationRegistry.getInstrumentation();
    private final Context app = device.getTargetContext();
    private final String month = Dates.currentMonth();
    private ActivityScenario<? extends Activity> screen;
    private String oldScale;

    @Before public void setUp() throws Exception {
        assertTrue("Only test builds may be wiped", app.getPackageName().endsWith(".debug"));
        oldScale = shell("settings get system font_scale").trim();
        setFontScale(String.valueOf(fontScale));
        int mode = dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO;
        device.runOnMainSync(() -> AppCompatDelegate.setDefaultNightMode(mode));

        // Fresh data. The device id stays, because the running app has already read it.
        UserPreferences prefs = new UserPreferences(app);
        String id = prefs.getDeviceId();
        app.getSharedPreferences("budget_tracker_prefs", Context.MODE_PRIVATE).edit().clear()
                .putString("device_id", id).putLong("backup_reminder_from", 1)
                .putInt("sync_mode", UserPreferences.SYNC_LOCAL).commit();
        prefs.saveDarkMode(mode);
        prefs.saveRatesJson("{\"USD\":1,\"CAD\":1.4,\"NGN\":1500}", System.currentTimeMillis());   // no network needed
        Categories.setOwn(Collections.emptyList());
        BudgetDatabase db = BudgetDatabase.getInstance(app);
        db.clearAllTables();
    }

    @After public void tearDown() throws Exception {
        if (screen != null) screen.close();
        setFontScale(oldScale.matches("[0-9.]+") ? oldScale : "1.0");
    }

    // ── Screens ────────────────────────────────────────────────────────────

    @Test public void firstRun() {
        open(MainActivity.class);
        waitFor("Canada");
        check("currency picker");
    }

    @Test public void emptyHome() {
        setUpDone();
        open(MainActivity.class);
        waitFor("Nothing spent this month");
        check("empty home");
    }

    @Test public void homeInsightsAndPopUps() {
        addExpenses();
        open(MainActivity.class);
        waitFor("Time to back up your expenses");
        check("home");
        click(R.id.navInsights);
        waitFor("Spending Breakdown");
        check("insights");
        click(R.id.tvMonth);
        waitFor("All time");
        check("month picker");
    }

    @Test public void newMonthOffersTheLastBudget() {
        addExpenses();
        open(MainActivity.class);
        waitFor("$1,500 budget");
        click(R.id.btnNext);
        waitFor("No budget for this month yet");
        check("month without a budget");
    }

    @Test public void overBudget() {
        addExpenses();
        BudgetDatabase.getInstance(app).budgetDao().upsertMonthlyBudget(new MonthlyBudget(id() + "_" + month, id(), month, 50));
        open(MainActivity.class);
        waitFor("Over budget by");
        check("over budget");
    }

    @Test public void budgetCanBeReadAndSaved() {
        setUpDone();
        open(MainActivity.class);
        waitFor("Nothing spent this month");
        click(R.id.navBudget);
        waitFor("Save budget");
        check("budget");
        device.runOnMainSync(() -> ((EditText) top().findViewById(R.id.etTotalBudget)).setText("500"));
        click(R.id.btnSaveBudget);
        waitFor("$500 budget");
    }

    @Test public void addExpense() {
        setUpDone();
        open(ExpenseEditorActivity.class);
        waitFor("Save expense");
        click(R.id.swRepeat);
        waitForPart("Next one:");
        waitFor("2 weeks");
        check("add expense");
        click("Income");
        waitFor("Save income");
        check("add income");
    }

    @Test public void editExpense() {
        addExpenses();
        screen = ActivityScenario.launch(new Intent(app, ExpenseEditorActivity.class).putExtra(ExpenseEditorActivity.EXTRA_ID, "food"));
        waitFor("Delete");
        check("edit expense");
    }

    @Test public void ownCategoryCanBeAddedAndChosen() {
        setUpDone();
        open(ExpenseEditorActivity.class);
        waitFor("New category");
        click(R.id.btnNewCategory);
        waitFor("Colour");
        check("new category");
        click("Save");
        waitForPart("Give your category a name");
        check("new category without a name");
        device.runOnMainSync(() -> ((EditText) top().findViewById(R.id.etCategoryName)).setText("Music lessons"));
        click("Save");
        waitFor("Music lessons");
        waitFor("Save expense");
        check("add expense with an own category");
    }

    @Test public void ownCategoriesEverywhere() {
        MyCategory gym = new MyCategory("Gym", "star", "pink");
        gym.hidden = true;
        List<MyCategory> own = Arrays.asList(new MyCategory("Pets", "paw", "green"),
                new MyCategory("Childrens school", "book", "sky"), gym);
        new UserPreferences(app).saveMyCategories(own);
        Categories.setOwn(own);
        addExpenses();
        BudgetDatabase.getInstance(app).expenseDao().insertMissing(Arrays.asList(
                new Expense("p", id(), "Vet", 80, Dates.today(), "Pets", "", false),
                new Expense("s", id(), "Uniform", 60, Dates.today(), "Childrens school", "", false)));
        open(SettingsActivity.class);
        waitFor("Childrens school");
        check("settings with own categories");
        click("Remove");
        waitFor("Remove Pets?");
        check("remove a category");
        screen.close();
        open(MainActivity.class);
        waitFor("$1,500 budget");
        check("home with own categories");
        click(R.id.navInsights);
        waitFor("Spending Breakdown");
        check("insights with own categories");
        click(R.id.navBudget);
        waitFor("Childrens school");
        check("budget with own categories");
    }

    @Test public void incomeAndLastMonth() {
        addExpenses();
        String last = Dates.shiftMonth(month, -1) + "-01";
        BudgetDatabase.getInstance(app).expenseDao().insertMissing(Arrays.asList(
                new Expense("pay", id(), "Salary", 3000, Dates.today(), Expense.INCOME, "", false),
                new Expense("before", id(), "Party", 900, last, Categories.FUN.key, "", false),
                new Expense("before2", id(), "Snack", 1, last, Categories.FOOD.key, "", false)));
        open(MainActivity.class);
        waitFor("Money in and out");
        waitFor("+$3,000");
        check("home with income");
        click(R.id.navInsights);
        waitForPart("Compared with ");
        check("insights with a comparison");
    }

    @Test public void deletedMessage() {
        addExpenses();
        open(MainActivity.class);
        waitFor("$1,500 budget");
        Expense e = BudgetDatabase.getInstance(app).expenseDao().getById("food");
        screen.onActivity(a -> ((MainActivity) a).onDelete(e));
        waitFor("Undo");
        SystemClock.sleep(400);   // slides in
        // Only the message: it slides over the list, which would look like hidden text.
        List<String> found = new ArrayList<>();
        device.runOnMainSync(() -> found.addAll(TextCheck.problems((View) find("Undo", false).getParent())));
        report("deleted message", found);
    }

    @Test public void settings() {
        addExpenses();
        open(SettingsActivity.class);
        waitFor("Rent");
        check("settings");
        click("Stop");
        waitFor("Cancel");
        check("stop repeating");
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private void check(String where) {
        device.waitForIdleSync();
        List<String> found = new ArrayList<>();
        device.runOnMainSync(() -> found.addAll(TextCheck.problems(top())));
        report(where, found);
    }

    private static void report(String where, List<String> found) {
        if (!found.isEmpty()) fail("Unreadable text on " + where + ":\n" + String.join("\n", found));
    }

    private void open(Class<? extends Activity> c) { screen = ActivityScenario.launch(new Intent(app, c)); }

    /** The window in use: a pop-up if one is open. */
    private static View top() {
        List<View> all = WindowInspector.getGlobalWindowViews();
        for (View v : all) if (v.hasWindowFocus()) return v;
        for (int i = all.size() - 1; i >= 0; i--)
            if (all.get(i).isShown() && all.get(i).getWidth() > 0) return all.get(i);
        throw new AssertionError("No window");
    }

    private void click(int id) { device.runOnMainSync(() -> top().findViewById(id).performClick()); }

    private void click(String text) { device.runOnMainSync(() -> find(text, false).performClick()); }

    private void waitFor(String text)     { waitFor(text, false); }
    private void waitForPart(String text) { waitFor(text, true); }

    private void waitFor(String text, boolean part) {
        long end = SystemClock.uptimeMillis() + 10000;
        boolean[] ok = {false};
        while (!ok[0]) {
            device.runOnMainSync(() -> ok[0] = !WindowInspector.getGlobalWindowViews().isEmpty() && find(text, part) != null);
            if (!ok[0] && SystemClock.uptimeMillis() > end) fail("Never showed: " + text);
            if (!ok[0]) SystemClock.sleep(50);
        }
    }

    private static TextView find(String text, boolean part) {
        for (TextView v : TextCheck.texts(top(), null)) {
            String t = TextCheck.text(v);
            if (part ? t.contains(text) : t.equals(text)) return v;
        }
        return null;
    }

    private String id() { return new UserPreferences(app).getDeviceId(); }

    private void setUpDone() { new UserPreferences(app).saveCurrency("CAD", "$", "Canada"); }

    private void addExpenses() {
        setUpDone();
        String today = Dates.today(), u = id();
        BudgetDatabase db = BudgetDatabase.getInstance(app);
        List<Expense> rows = new ArrayList<>();
        Categories[] c = Categories.values();
        for (int i = 0; i < c.length; i++)
            rows.add(new Expense(c[i] == Categories.FOOD ? "food" : "e" + i, u, c[i] == Categories.FOOD ? "Groceries" : "Expense " + i,
                    40 + i, today, c[i].key, i == 1 ? "A note" : "", false));
        db.expenseDao().insertMissing(rows);
        db.budgetDao().upsertMonthlyBudget(new MonthlyBudget(u + "_" + month, u, month, 1500));
        db.budgetDao().upsertCategoryBudgets(Collections.singletonList(
                new CategoryBudget(u + "_" + month + "_f", u, month, Categories.FOOD.key, 45)));
        RepeatingExpense r = new RepeatingExpense("e1", "Rent", 1200, "CAD", Categories.HOUSING.key, "", 1, "2099-01-01");
        r.userId = u;
        db.repeatingDao().upsert(r);
    }

    private void setFontScale(String scale) throws Exception {
        shell("settings put system font_scale " + scale);
        long end = SystemClock.uptimeMillis() + 5000;
        while (Math.abs(app.getResources().getConfiguration().fontScale - Float.parseFloat(scale)) > 0.01
                && SystemClock.uptimeMillis() < end) SystemClock.sleep(50);
    }

    private String shell(String command) throws IOException {
        try (FileInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(device.getUiAutomation().executeShellCommand(command))) {
            StringBuilder s = new StringBuilder();
            byte[] b = new byte[256];
            for (int n; (n = in.read(b)) > 0; ) s.append(new String(b, 0, n));
            return s.toString();
        }
    }
}
