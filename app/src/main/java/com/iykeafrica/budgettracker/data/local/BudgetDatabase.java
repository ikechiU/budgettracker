package com.iykeafrica.budgettracker.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(
    entities = {Expense.class, MonthlyBudget.class, CategoryBudget.class, RepeatingExpense.class},
    version  = 10,
    exportSchema = false
)
public abstract class BudgetDatabase extends RoomDatabase {

    private static volatile BudgetDatabase INSTANCE;

    // No-op: only updates Room's stored identity hash after entity annotation changes
    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) { /* schema unchanged */ }
    };

    // Rewrites dates that Sheets returned as "Wed May 28 2026 00:00:00 GMT+..." to yyyy-MM-dd.
    // JavaScript always pads the day to two digits, so every part has a fixed position.
    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL(
                "UPDATE expenses SET date = substr(date, 12, 4) || '-' || " +
                "  substr('00' || ((instr('JanFebMarAprMayJunJulAugSepOctNovDec', " +
                "         substr(date, 5, 3)) + 2) / 3), -2) || '-' || substr(date, 9, 2) " +
                "WHERE date GLOB '[A-Z][a-z][a-z] [A-Z][a-z][a-z] [0-9][0-9] [0-9][0-9][0-9][0-9]*'"
            );
        }
    };

    // An earlier 4-to-5 step mangled those dates into values like "28 2-05-28". Only such
    // rows are removed; a correct date never has a space in third position.
    static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("DELETE FROM expenses WHERE substr(date, 3, 1) = ' '");
        }
    };

    static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE expenses ADD COLUMN baseCurrencyCode TEXT DEFAULT ''");
            db.execSQL("ALTER TABLE expenses ADD COLUMN entryRate REAL NOT NULL DEFAULT 1");
        }
    };

    static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            // 0 means "same as primary" (no foreign-currency original to show)
            db.execSQL("ALTER TABLE expenses ADD COLUMN originalAmount REAL NOT NULL DEFAULT 0");
        }
    };

    static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS repeating_expenses (id TEXT NOT NULL PRIMARY KEY, " +
                    "userId TEXT, title TEXT, amount REAL NOT NULL, currency TEXT, category TEXT, " +
                    "notes TEXT, dayOfMonth INTEGER NOT NULL, nextDate TEXT)");
        }
    };

    static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE repeating_expenses ADD COLUMN every TEXT NOT NULL DEFAULT 'month'");
        }
    };

    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            // Must match the entity exactly (NOT NULL), or Room refuses to open the database
            db.execSQL("ALTER TABLE expenses ADD COLUMN notes TEXT NOT NULL DEFAULT ''");

            // userId/monthYear/category are nullable Strings; totalBudget/budgetAmount are
            // primitive double (NOT NULL but no SQL DEFAULT so Room reports defaultValue=undefined)
            db.execSQL("CREATE TABLE IF NOT EXISTS monthly_budgets (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "userId TEXT, " +
                    "monthYear TEXT, " +
                    "totalBudget REAL NOT NULL)");

            db.execSQL("CREATE TABLE IF NOT EXISTS category_budgets (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "userId TEXT, " +
                    "monthYear TEXT, " +
                    "category TEXT, " +
                    "budgetAmount REAL NOT NULL)");
        }
    };

    static BudgetDatabase open(Context context, String name) {
        return Room.databaseBuilder(context.getApplicationContext(), BudgetDatabase.class, name)
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                .build();
    }

    public static BudgetDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (BudgetDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = open(context, "budget_tracker.db");
                }
            }
        }
        return INSTANCE;
    }

    public abstract ExpenseDao expenseDao();
    public abstract BudgetDao  budgetDao();
    public abstract RepeatingDao repeatingDao();
}
