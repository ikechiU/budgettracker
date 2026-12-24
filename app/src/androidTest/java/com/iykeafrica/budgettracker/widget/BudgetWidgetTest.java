package com.iykeafrica.budgettracker.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.SizeF;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.local.BudgetDatabase;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.ui.Categories;
import com.iykeafrica.budgettracker.ui.ExpenseEditorActivity;
import com.iykeafrica.budgettracker.ui.SettingsActivity;
import com.iykeafrica.budgettracker.ui.TextCheck;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.UserPreferences;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Draws the widget at real sizes, and checks a live one follows the app. */
@SdkSuppress(minSdkVersion = 31)
public class BudgetWidgetTest {

    private static final List<String> SHORTCUTS = Arrays.asList(
            Categories.TRANSPORT.key, Categories.FUN.key, Categories.SHOPPING.key);

    private final Instrumentation device = InstrumentationRegistry.getInstrumentation();
    private final Context app = device.getTargetContext();
    private final String month = Dates.currentMonth();
    private ActivityScenario<? extends Activity> screen;
    private AppWidgetHost host;
    private AppWidgetHostView live;

    @Before public void setUp() {
        assertTrue("Only test builds may be wiped", app.getPackageName().endsWith(".debug"));
        BudgetDatabase.getInstance(app).clearAllTables();
        UserPreferences prefs = new UserPreferences(app);
        prefs.saveCurrency("CAD", "$", "Canada");
        prefs.setWidgetHidden(false);
        screen = ActivityScenario.launch(SettingsActivity.class);
    }

    @After public void tearDown() {
        if (host != null) device.runOnMainSync(() -> { host.stopListening(); host.deleteHost(); });
        screen.close();
        new UserPreferences(app).setWidgetHidden(false);
    }

    // ── Every state at every size ──────────────────────────────────────────

    @Test public void everythingCanBeRead() {
        WidgetState[] states = {
                new WidgetState(true, false, "$", "2026-12", 761.94, 1500, SHORTCUTS),
                new WidgetState(true, false, "$", "2026-12", 1562.40, 1500, SHORTCUTS),
                new WidgetState(true, false, "$", "2026-09", 214.50, 0, SHORTCUTS),
                new WidgetState(true, true, "$", "2026-12", 761.94, 1500, SHORTCUTS),
                new WidgetState(true, false, "₦", "2026-09", 12345678.91, 98765432.10, SHORTCUTS),
                new WidgetState(true, false, "SAR", "2026-09", 12345.67, 98765.43, SHORTCUTS),
                new WidgetState(false, false, "$", "2026-12", 0, 0, SHORTCUTS)};
        int[][] sizes = {{110, 110}, {150, 150}, {176, 176}, {250, 110}, {330, 150}, {392, 176}};
        List<String> found = new ArrayList<>();
        for (float font : new float[]{1, 2}) for (int[] size : sizes) for (int i = 0; i < states.length; i++) {
            WidgetState s = states[i];
            String where = "state " + i + " at " + size[0] + "x" + size[1] + ", text x" + font + ": ";
            screen.onActivity(a -> {
                Configuration c = new Configuration(a.getResources().getConfiguration());
                c.fontScale = font;
                Context sized = a.createConfigurationContext(c);
                View v = BudgetWidget.draw(a, s, size[0], size[1]).apply(sized, frame(a));
                show(a, v, size[0], size[1]);
            });
            device.waitForIdleSync();
            screen.onActivity(a -> {
                View v = ((FrameLayout) a.findViewById(R.id.scroll).getRootView().findViewWithTag("widget")).getChildAt(0);
                for (String p : TextCheck.problems(v)) found.add(where + p);
                for (TextView t : TextCheck.texts(v, null)) {
                    if (t.getLayout().getEllipsisCount(t.getLineCount() - 1) > 0) found.add(where + "shortened \"" + t.getText() + "\"");
                    int split = t.getLayout().getLineEnd(0);
                    if (t.getLineCount() > 1 && t.getText().charAt(split - 1) != ' ') found.add(where + "splits a word: " + t.getText());
                }
            });
        }
        if (!found.isEmpty()) fail(String.join("\n", found));
    }

    private static FrameLayout frame(Activity a) {
        FrameLayout f = new FrameLayout(a);
        f.setTag("widget");
        return f;
    }

    /** Puts a widget on screen at that size in dp. */
    private static void show(Activity a, View v, int w, int h) {
        FrameLayout content = a.findViewById(android.R.id.content);
        View old = content.findViewWithTag("widget");
        if (old != null) content.removeView(old);
        FrameLayout f = frame(a);
        float d = a.getResources().getDisplayMetrics().density;
        f.addView(v, new FrameLayout.LayoutParams(-1, -1));
        content.addView(f, new FrameLayout.LayoutParams(Math.round(w * d), Math.round(h * d)));
    }

    // ── A live widget ──────────────────────────────────────────────────────

    @Test public void followsExpensesBudgetAndHiding() throws Exception {
        place(BudgetWidget.Wide.class, 392);
        waitFor(R.id.widgetAmount, "$0");
        ExpenseRepository repo = ExpenseRepository.get(app);
        Expense bus = expense("a", 40, Categories.TRANSPORT);
        repo.save(bus);
        waitFor(R.id.widgetAmount, "$40");
        waitFor(R.id.widgetDetail, "No budget yet");
        repo.saveBudget(month, 100, Collections.emptyMap());
        waitFor(R.id.widgetAmount, "$60");
        waitFor(R.id.widgetDetail, "$40 of $100 spent");
        repo.save(expense("b", 90.5, Categories.FUN));
        waitFor(R.id.widgetLabel, "Over budget by");
        waitFor(R.id.widgetAmount, "$30.50");
        waitFor(R.id.tileLabel3, "Fun");
        repo.delete(bus);
        waitFor(R.id.widgetAmount, "$9.50");
        repo.undoDelete(bus);
        waitFor(R.id.widgetAmount, "$30.50");
        screen.onActivity(a -> a.findViewById(R.id.swWidgetHidden).performClick());
        waitFor(R.id.widgetAmount, "$ ••••");
        waitFor(R.id.widgetDetail, "Amounts hidden");
    }

    @Test public void smallSizeUsesTheSmallLayout() throws Exception {
        place(BudgetWidget.class, 176);
        ExpenseRepository.get(app).saveBudget(month, 1500, Collections.emptyMap());
        waitFor(R.id.widgetDetail, "of $1,500");
    }

    @Test public void buttonsOpenTheRightScreen() throws Exception {
        place(BudgetWidget.Wide.class, 392);
        waitFor(R.id.tileLabel2, "Transport");
        assertEquals(Categories.TRANSPORT.key, tap(R.id.tile2, ExpenseEditorActivity.class).getStringExtra(ExpenseEditorActivity.EXTRA_CATEGORY));
        assertEquals(null, tap(R.id.widgetAdd, ExpenseEditorActivity.class).getStringExtra(ExpenseEditorActivity.EXTRA_CATEGORY));
        tap(android.R.id.background, com.iykeafrica.budgettracker.ui.MainActivity.class);
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private Intent tap(int id, Class<? extends Activity> opens) {
        Instrumentation.ActivityMonitor m = device.addMonitor(opens.getName(), null, false);
        device.runOnMainSync(() -> live.findViewById(id).performClick());
        Activity a = m.waitForActivityWithTimeout(10000);
        device.removeMonitor(m);
        assertNotNull("Didn't open " + opens.getSimpleName(), a);
        device.waitForIdleSync();
        Intent i = a.getIntent();
        device.runOnMainSync(a::finish);
        device.waitForIdleSync();
        return i;
    }

    private Expense expense(String id, double amount, Categories c) {
        return new Expense(id, "", id, amount, Dates.today(), c.key, "", false);
    }

    private void place(Class<?> type, int width) throws Exception {
        Assume.assumeTrue(app.getPackageManager().hasSystemFeature(PackageManager.FEATURE_APP_WIDGETS));
        try (FileInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(device.getUiAutomation()
                .executeShellCommand("appwidget grantbind --package " + app.getPackageName() + " --user 0"))) {
            while (in.read() != -1) { }
        }
        AppWidgetManager manager = AppWidgetManager.getInstance(app);
        screen.onActivity(a -> {
            host = new AppWidgetHost(app, 7);
            int id = host.allocateAppWidgetId();
            assertTrue("Widget not allowed", manager.bindAppWidgetIdIfAllowed(id, new ComponentName(app, type)));
            live = host.createView(app, id, manager.getAppWidgetInfo(id));
            live.setPadding(0, 0, 0, 0);
            show(a, live, width, 176);
            live.updateAppWidgetSize(new Bundle(), Collections.singletonList(new SizeF(width, 176)));
            host.startListening();
        });
    }

    private void waitFor(int id, String text) {
        long end = SystemClock.uptimeMillis() + 10000;
        String[] now = {null};
        while (true) {
            device.runOnMainSync(() -> {
                TextView v = live.findViewById(id);
                now[0] = v == null ? null : v.getText().toString();
            });
            if (text.equals(now[0])) return;
            if (SystemClock.uptimeMillis() > end) { assertEquals(text, now[0]); return; }
            SystemClock.sleep(50);
        }
    }
}
