package com.iykeafrica.budgettracker.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ExpenseDao {

    // ── Write ──────────────────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(Expense expense);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    List<Long> insertMissing(List<Expense> expenses);

    @Query("DELETE FROM expenses WHERE id = :id")
    void deleteById(String id);

    @Query("UPDATE expenses SET category = :to, isSynced = 0 WHERE category = :from")
    void renameCategory(String from, String to);

    @Query("UPDATE expenses SET isSynced = 1 WHERE id = :id")
    void markAsSynced(String id);

    // ── Read ───────────────────────────────────────────────────────────────

    @Query("SELECT * FROM expenses WHERE userId = :userId ORDER BY date DESC")
    LiveData<List<Expense>> getAllExpenses(String userId);

    @Query("SELECT * FROM expenses WHERE userId = :userId AND isSynced = 0")
    List<Expense> getUnsyncedExpenses(String userId);

    @Query("SELECT * FROM expenses WHERE userId = :userId " +
            "AND substr(date, 1, 7) = :monthPrefix ORDER BY date DESC")
    LiveData<List<Expense>> getExpensesByMonth(String userId, String monthPrefix);

    @Query("SELECT * FROM expenses WHERE userId = :userId AND substr(date, 1, 7) = :monthPrefix")
    List<Expense> getMonthNow(String userId, String monthPrefix);

    /** Categories by latest use. Repeating bills the app added itself (ids with "_") don't count. */
    @Query("SELECT category FROM expenses WHERE userId = :userId AND instr(id, '_') = 0 " +
            "GROUP BY category ORDER BY MAX(date) DESC, MAX(rowid) DESC")
    List<String> getLatestCategories(String userId);

    @Query("SELECT DISTINCT substr(date, 1, 7) FROM expenses " +
            "WHERE userId = :userId ORDER BY date DESC")
    List<String> getAvailableMonths(String userId);

    @Query("SELECT * FROM expenses WHERE id = :id")
    Expense getById(String id);

    @Query("SELECT * FROM expenses ORDER BY date DESC")
    List<Expense> getAllNow();

    @Query("SELECT COUNT(*) FROM expenses")
    int count();

    @Query("UPDATE expenses SET isSynced = 0 WHERE userId = :userId")
    void markAllUnsynced(String userId);
}
