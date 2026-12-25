package com.iykeafrica.budgettracker.data.local;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "expenses")
public class Expense {

    /**
     * Income is a row with this category. It needs no extra column, so a Google Sheet that is
     * already connected shows it correctly with the script it has.
     */
    public static final String INCOME = "💰 Income";

    @PrimaryKey
    @NonNull
    private String id;

    private String userId;
    private String title;
    private double amount;
    private String date;        // "YYYY-MM-DD"
    private String category;
    @NonNull
    @ColumnInfo(defaultValue = "")
    private String notes;       // optional free-text note
    private boolean isSynced;

    @ColumnInfo(defaultValue = "")
    private String baseCurrencyCode;  // original currency code when expense differs from primary
    @ColumnInfo(defaultValue = "1")
    private double entryRate;         // 1 USD = entryRate units of baseCurrencyCode at entry time
    @ColumnInfo(defaultValue = "0")
    private double originalAmount;    // amount as entered in baseCurrencyCode (0 = same as primary)

    public Expense(@NonNull String id, String userId, String title,
                   double amount, String date, String category,
                   String notes, boolean isSynced) {
        this.id               = id;
        this.userId           = userId;
        this.title            = title;
        this.amount           = amount;
        this.date             = date;
        this.category         = category;
        this.notes            = notes != null ? notes : "";
        this.isSynced         = isSynced;
        this.baseCurrencyCode = "";
        this.entryRate        = 1.0;
        this.originalAmount   = 0;
    }

    /** True when every user-entered field matches. */
    public boolean sameContent(Expense o) {
        return o != null && java.util.Objects.equals(title, o.title)
                && Double.compare(amount, o.amount) == 0
                && java.util.Objects.equals(date, o.date)
                && java.util.Objects.equals(category, o.category)
                && getNotes().equals(o.getNotes())
                && getBaseCurrencyCode().equals(o.getBaseCurrencyCode())
                && Double.compare(originalAmount, o.originalAmount) == 0;
    }

    public boolean isIncome() { return INCOME.equals(category); }

    @NonNull public String getId()        { return id; }
    public String getUserId()             { return userId; }
    public String getTitle()              { return title; }
    public double getAmount()             { return amount; }
    public String getDate()               { return date; }
    public String getCategory()           { return category; }
    public String getNotes()              { return notes != null ? notes : ""; }
    public boolean isSynced()             { return isSynced; }
    public String getBaseCurrencyCode()   { return baseCurrencyCode != null ? baseCurrencyCode : ""; }
    public double getEntryRate()          { return entryRate > 0 ? entryRate : 1.0; }
    public double getOriginalAmount()     { return originalAmount; }

    public void setId(@NonNull String id) { this.id = id; }
    public void setUserId(String userId)  { this.userId = userId; }
    public void setTitle(String title)    { this.title = title; }
    public void setAmount(double amount)  { this.amount = amount; }
    public void setDate(String date)      { this.date = date; }
    public void setCategory(String cat)   { this.category = cat; }
    public void setNotes(String notes)    { this.notes = notes != null ? notes : ""; }
    public void setSynced(boolean synced) { this.isSynced = synced; }
    public void setBaseCurrencyCode(String code) { this.baseCurrencyCode = code != null ? code : ""; }
    public void setEntryRate(double rate)         { this.entryRate = rate > 0 ? rate : 1.0; }
    public void setOriginalAmount(double amt)     { this.originalAmount = amt; }
}
