package com.iykeafrica.budgettracker.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface RepeatingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(RepeatingExpense r);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertIfMissing(RepeatingExpense r);

    @Query("SELECT * FROM repeating_expenses ORDER BY nextDate, title")
    LiveData<List<RepeatingExpense>> getAll();

    @Query("SELECT * FROM repeating_expenses ORDER BY nextDate, title")
    List<RepeatingExpense> getAllNow();

    @Query("SELECT * FROM repeating_expenses WHERE id = :id")
    RepeatingExpense getById(String id);

    @Query("SELECT * FROM repeating_expenses WHERE nextDate <= :today")
    List<RepeatingExpense> getDue(String today);

    @Query("UPDATE repeating_expenses SET category = :to WHERE category = :from")
    void renameCategory(String from, String to);

    @Query("UPDATE repeating_expenses SET nextDate = :nextDate WHERE id = :id")
    void setNextDate(String id, String nextDate);

    @Query("DELETE FROM repeating_expenses WHERE id = :id")
    void delete(String id);
}
