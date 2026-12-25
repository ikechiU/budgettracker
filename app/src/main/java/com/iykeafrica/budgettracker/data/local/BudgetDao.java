package com.iykeafrica.budgettracker.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface BudgetDao {

    // ── Monthly budget ─────────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertMonthlyBudget(MonthlyBudget budget);

    @Query("SELECT * FROM monthly_budgets WHERE userId = :userId AND monthYear = :monthYear LIMIT 1")
    LiveData<MonthlyBudget> getMonthlyBudget(String userId, String monthYear);

    @Query("SELECT * FROM monthly_budgets WHERE userId = :userId AND monthYear = :monthYear LIMIT 1")
    MonthlyBudget getMonthlyBudgetSync(String userId, String monthYear);

    // ── Category budgets ───────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertCategoryBudgets(List<CategoryBudget> budgets);

    @Query("SELECT * FROM category_budgets WHERE userId = :userId AND monthYear = :monthYear")
    LiveData<List<CategoryBudget>> getCategoryBudgets(String userId, String monthYear);

    @Query("SELECT * FROM category_budgets WHERE userId = :userId AND monthYear = :monthYear")
    List<CategoryBudget> getCategoryBudgetsSync(String userId, String monthYear);

    @Query("DELETE FROM category_budgets WHERE userId = :userId AND monthYear = :monthYear")
    void deleteCategoryBudgetsForMonth(String userId, String monthYear);

    /** The most recent budget from before the given month. */
    @Query("SELECT * FROM monthly_budgets WHERE userId = :userId AND monthYear < :monthYear " +
           "AND totalBudget > 0 ORDER BY monthYear DESC LIMIT 1")
    LiveData<MonthlyBudget> getPreviousBudget(String userId, String monthYear);

    @Query("SELECT * FROM monthly_budgets ORDER BY monthYear")
    List<MonthlyBudget> getAllMonthlyNow();

    @Query("SELECT * FROM category_budgets ORDER BY monthYear")
    List<CategoryBudget> getAllCategoryNow();

    /** The row id contains the category, so it changes too. */
    @Query("UPDATE OR REPLACE category_budgets SET category = :to, id = userId || '_' || monthYear || '_' || :to " +
           "WHERE category = :from")
    void renameCategory(String from, String to);

    @Query("UPDATE monthly_budgets SET totalBudget = totalBudget * :factor")
    void scaleMonthlyBudgets(double factor);

    @Query("UPDATE category_budgets SET budgetAmount = budgetAmount * :factor")
    void scaleCategoryBudgets(double factor);
}
