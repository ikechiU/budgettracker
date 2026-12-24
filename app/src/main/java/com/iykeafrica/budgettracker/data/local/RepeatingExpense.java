package com.iykeafrica.budgettracker.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * An expense that adds itself every month. The amount is kept as typed, in its own currency,
 * so changing the main currency doesn't affect it.
 */
@Entity(tableName = "repeating_expenses")
public class RepeatingExpense {

    /** Same id as the expense it was made from; later ones are {@code id_yyyy-MM-dd}. */
    @PrimaryKey @NonNull public String id = "";
    public String userId;
    public String title;
    public double amount;
    public String currency;
    public String category;
    public String notes;
    /** 1 to 31. Shorter months use their last day. */
    public int dayOfMonth;
    /** yyyy-MM-dd of the next one to add. */
    public String nextDate;

    public RepeatingExpense() { }

    @Ignore
    public RepeatingExpense(@NonNull String id, String title, double amount, String currency,
                            String category, String notes, int dayOfMonth, String nextDate) {
        this.id = id; this.title = title; this.amount = amount; this.currency = currency;
        this.category = category; this.notes = notes;
        this.dayOfMonth = dayOfMonth; this.nextDate = nextDate;
    }

    /** The repeating expense a row belongs to, if there is one. */
    public static String idFor(String expenseId) {
        int i = expenseId.indexOf('_');
        return i < 0 ? expenseId : expenseId.substring(0, i);
    }
}
