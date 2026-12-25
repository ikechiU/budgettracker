package com.iykeafrica.budgettracker.data.repository;

import static org.junit.Assert.*;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import com.iykeafrica.budgettracker.data.local.BudgetDatabase;
import com.iykeafrica.budgettracker.data.local.CategoryBudget;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.ui.Categories;
import com.iykeafrica.budgettracker.util.Backup;
import com.iykeafrica.budgettracker.util.MyCategory;
import com.iykeafrica.budgettracker.util.UserPreferences;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The user's own categories, saved with real data. */
public class MyCategoryTest {

    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private BudgetDatabase db;
    private ExpenseRepository repo;
    private UserPreferences prefs;
    private String user;

    @Before public void setUp() throws Exception {
        assertTrue("Only test builds may be wiped", app.getPackageName().endsWith(".debug"));
        prefs = new UserPreferences(app);
        prefs.saveCurrency("CAD", "$", "Canada");
        repo = ExpenseRepository.get(app);
        db = BudgetDatabase.getInstance(app);
        clear();
        user = prefs.getDeviceId();
        save(null, new MyCategory("Pets", "paw", "green"));
        db.expenseDao().insertMissing(Collections.singletonList(new Expense("1", user, "Vet", 80, "2026-12-01", "Pets", "", true)));
        db.budgetDao().upsertCategoryBudgets(Collections.singletonList(
                new CategoryBudget(user + "_2026-12_Pets", user, "2026-12", "Pets", 100)));
        RepeatingExpense r = new RepeatingExpense("1", "Vet", 80, "CAD", "Pets", "", 1, "2099-01-01");
        r.userId = user;
        db.repeatingDao().upsert(r);
    }

    @After public void clear() {
        db.clearAllTables();
        prefs.saveMyCategories(Collections.emptyList());
        Categories.setOwn(Collections.emptyList());
    }

    @Test public void renamingCarriesEverythingOver() throws Exception {
        save("Pets", new MyCategory("Animals", "star", "sky"));
        assertEquals("Animals", db.expenseDao().getById("1").getCategory());
        assertFalse("Sent to the Sheet again", db.expenseDao().getById("1").isSynced());
        assertEquals("Animals", db.repeatingDao().getAllNow().get(0).category);
        List<CategoryBudget> limits = db.budgetDao().getAllCategoryNow();
        assertEquals(1, limits.size());
        assertEquals("Animals", limits.get(0).getCategory());
        assertEquals(user + "_2026-12_Animals", limits.get(0).getId());
        assertEquals(1, new UserPreferences(app).getMyCategories().size());
        assertFalse(Categories.keys().contains("Pets"));
    }

    @Test public void newLookLeavesExpensesAlone() throws Exception {
        save("Pets", new MyCategory("Pets", "star", "sky"));
        assertTrue(db.expenseDao().getById("1").isSynced());
        assertEquals("star", prefs.getMyCategories().get(0).icon);
    }

    @Test public void removedCategoryKeepsItsExpensesAndCanComeBack() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        repo.removeCategory("Pets", done::countDown);
        await(done);
        assertFalse(Categories.keys().contains("Pets"));
        assertEquals("Pets", db.expenseDao().getById("1").getCategory());
        assertEquals("Pets", Categories.of("Pets").label);
        save(null, new MyCategory("pets", "paw", "green"));
        assertEquals("pets", db.expenseDao().getById("1").getCategory());
        assertEquals(1, prefs.getMyCategories().size());
        assertTrue(Categories.keys().contains("pets"));
    }

    @Test public void backupBringsCategoriesToANewPhone() throws Exception {
        String[] file = {null};
        CountDownLatch written = new CountDownLatch(1);
        repo.writeFile(false, text -> file[0] = text, n -> written.countDown());
        await(written);
        clear();
        CountDownLatch restored = new CountDownLatch(1);
        repo.restore(Backup.parse(file[0]), null, n -> restored.countDown());
        await(restored);
        assertTrue(Categories.keys().contains("Pets"));
        assertEquals("paw", prefs.getMyCategories().get(0).icon);
        assertEquals("Pets", db.expenseDao().getById("1").getCategory());
        assertEquals("Pets", db.budgetDao().getAllCategoryNow().get(0).getCategory());
    }

    private void save(String old, MyCategory c) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        repo.saveCategory(old, c, done::countDown);
        await(done);
    }

    private static void await(CountDownLatch l) throws Exception { assertTrue("Never finished", l.await(10, TimeUnit.SECONDS)); }
}
