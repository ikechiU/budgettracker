package com.iykeafrica.budgettracker.data.local;

import static org.junit.Assert.*;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Opens databases left behind by each released version and checks nothing is lost. */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {

    private static final String NAME = "migration-test.db";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @After public void clean() { context.deleteDatabase(NAME); }

    private BudgetDatabase upgradeFrom(int version) {
        context.deleteDatabase(NAME);
        SQLiteDatabase db = context.openOrCreateDatabase(NAME, Context.MODE_PRIVATE, null);
        db.execSQL("CREATE TABLE expenses (id TEXT NOT NULL, userId TEXT, title TEXT, amount REAL NOT NULL, "
                + "date TEXT, category TEXT, isSynced INTEGER NOT NULL, "
                + (version >= 3 ? "notes TEXT NOT NULL DEFAULT '', " : "")
                + (version >= 7 ? "baseCurrencyCode TEXT DEFAULT '', entryRate REAL NOT NULL DEFAULT 1, " : "")
                + (version >= 8 ? "originalAmount REAL NOT NULL DEFAULT 0, " : "")
                + "PRIMARY KEY(id))");
        if (version >= 3) {
            db.execSQL("CREATE TABLE monthly_budgets (id TEXT NOT NULL PRIMARY KEY, userId TEXT, monthYear TEXT, totalBudget REAL NOT NULL)");
            db.execSQL("CREATE TABLE category_budgets (id TEXT NOT NULL PRIMARY KEY, userId TEXT, monthYear TEXT, category TEXT, budgetAmount REAL NOT NULL)");
        }
        if (version >= 9) {
            db.execSQL("CREATE TABLE repeating_expenses (id TEXT NOT NULL PRIMARY KEY, userId TEXT, title TEXT, amount REAL NOT NULL, "
                    + "currency TEXT, category TEXT, notes TEXT, dayOfMonth INTEGER NOT NULL, nextDate TEXT)");
            db.execSQL("INSERT INTO repeating_expenses VALUES ('old', 'u', 'Phone', 40, 'CAD', 'c', '', 5, '2027-06-05')");
        }
        String cols = "INSERT INTO expenses (id, userId, title, amount, date, category, isSynced) VALUES ";
        db.execSQL(cols + "('iso', 'u', 'Lunch', 12.5, '2026-05-27', 'c', 1)");
        if (version <= 4)
            db.execSQL(cols + "('js', 'u', 'Rent', 900, 'Thu May 28 2026 00:00:00 GMT+0100 (WAT)', 'c', 1)");
        db.setVersion(version);
        db.close();
        return BudgetDatabase.open(context, NAME);
    }

    @Test public void everyOldVersionUpgradesAndKeepsItsExpenses() {
        for (int v = 2; v <= 9; v++) {
            BudgetDatabase db = upgradeFrom(v);
            try {
                Expense iso = db.expenseDao().getById("iso");
                assertNotNull("from " + v, iso);
                assertEquals(12.5, iso.getAmount(), 0);
                assertEquals("2026-05-27", iso.getDate());
                assertEquals("", iso.getNotes());
                if (v <= 4) assertEquals("from " + v, "2026-05-28", db.expenseDao().getById("js").getDate());
                db.repeatingDao().upsert(new RepeatingExpense("r", "Rent", 1200, "CAD", "c", "", 31, "2027-01-31"));
                if (v >= 9) assertEquals("month", db.repeatingDao().getById("old").every);
                assertEquals(1, db.repeatingDao().getDue("2027-01-31").size());
                assertEquals(0, db.repeatingDao().getDue("2027-01-30").size());
            } finally { db.close(); }
        }
    }
}
