package com.iykeafrica.budgettracker.data.repository;

import static org.junit.Assert.*;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import com.iykeafrica.budgettracker.data.local.BudgetDatabase;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.Schedule;
import com.iykeafrica.budgettracker.util.UserPreferences;
import com.iykeafrica.budgettracker.widget.WidgetState;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Income never counts as spending, and repeats at every interval are added once. */
public class IncomeTest {

    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private BudgetDatabase db;
    private ExpenseRepository repo;

    @Before public void setUp() {
        assertTrue("Only test builds may be wiped", app.getPackageName().endsWith(".debug"));
        new UserPreferences(app).saveCurrency("CAD", "$", "Canada");
        repo = ExpenseRepository.get(app);
        db = BudgetDatabase.getInstance(app);
        db.clearAllTables();
    }

    @After public void clear() { db.clearAllTables(); }

    @Test public void widgetLeavesIncomeOut() throws Exception {
        repo.save(new Expense("pay", "", "Salary", 3000, Dates.today(), Expense.INCOME, "", false));
        repo.save(new Expense("bus", "", "Bus", 40, Dates.today(), "🚗 Transport", "", false));
        WidgetState[] s = {null};
        CountDownLatch done = new CountDownLatch(1);
        repo.loadWidget(x -> { s[0] = x; done.countDown(); });
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(40, s[0].spent, 0);
        assertFalse(s[0].shortcuts.contains(Expense.INCOME));
    }

    @Test public void missedPaydaysAreAddedOnce() throws Exception {
        String today = Dates.today(), first = Dates.of(System.currentTimeMillis() - 28L * 86400000);
        RepeatingExpense r = new RepeatingExpense("pay", "Salary", 1500, "CAD", Expense.INCOME, "", 1, first);
        r.every = RepeatingExpense.TWO_WEEKS;
        repo.saveRepeat(r);
        CountDownLatch done = new CountDownLatch(1);
        repo.addDueRepeats(null, n -> { assertEquals(3, (int) n); done.countDown(); });
        repo.addDueRepeats(null, n -> fail("Added twice"));
        assertTrue(done.await(10, TimeUnit.SECONDS));
        CountDownLatch idle = new CountDownLatch(1);
        repo.hasExpenses(x -> idle.countDown());
        assertTrue(idle.await(10, TimeUnit.SECONDS));
        assertEquals(3, db.expenseDao().count());
        for (Expense e : db.expenseDao().getAllNow()) assertTrue(e.isIncome());
        assertEquals(Schedule.next(RepeatingExpense.TWO_WEEKS, today, 1), db.repeatingDao().getById("pay").nextDate);
    }
}
