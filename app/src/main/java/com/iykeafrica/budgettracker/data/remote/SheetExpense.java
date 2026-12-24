package com.iykeafrica.budgettracker.data.remote;

import com.google.gson.annotations.SerializedName;

/** DTO for one expense row arriving from Google Sheets. */
public class SheetExpense {

    @SerializedName("id")               private String id;
    @SerializedName("userId")           private String userId;
    @SerializedName("title")            private String title;
    @SerializedName("amount")           private double amount;
    @SerializedName("date")             private String date;
    @SerializedName("category")         private String category;
    @SerializedName("baseCurrencyCode") private String baseCurrencyCode;
    @SerializedName("originalAmount")   private double originalAmount;

    @SerializedName("notes")            private String notes;
    @SerializedName("entryRate")        private double entryRate;

    public String getNotes()            { return notes != null ? notes : ""; }
    public double getEntryRate()        { return entryRate; }
    public String getId()               { return id; }
    public String getUserId()           { return userId; }
    public String getTitle()            { return title; }
    public double getAmount()           { return amount; }
    public String getDate()             { return date; }
    public String getCategory()         { return category != null ? category : "Other"; }
    public String getBaseCurrencyCode() { return baseCurrencyCode != null ? baseCurrencyCode : ""; }
    public double getOriginalAmount()   { return originalAmount; }
}
