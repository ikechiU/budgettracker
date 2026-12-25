package com.iykeafrica.budgettracker.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.iykeafrica.budgettracker.data.local.CategoryBudget;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.MonthlyBudget;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Contents of a backup file. Holds expenses, budgets and the main currency only: never the
 * device id, the Google Sheet address or its access key.
 */
public final class Backup {

    /** The file isn't a usable backup. The message can be shown to the user. */
    public static final class BadFileException extends Exception {
        BadFileException(String message) { super(message); }
    }

    public static final class Item {
        public String id, title, date, category, notes, currency;
        public double amount, original, rate;
    }

    public static final class Budget {
        public String month, category;   // category is null for the month's total
        public double amount;
    }

    public static final class Repeat {
        public String id, title, currency, category, notes, nextDate, every;   // every is absent before 1.7
        public double amount;
        public int day;
    }

    private static final String APP = "budget-tracker";
    /**
     * 2 is used only for files with income or repeats that aren't monthly. Versions before 1.7
     * would count that income as spending, so they ask for an update instead of opening it.
     */
    private static final int VERSION = 2;

    String app = APP;
    int version = 1;
    public String mainCurrency;
    public List<Item> expenses = new ArrayList<>();
    public List<Budget> budgets = new ArrayList<>();
    public List<Repeat> repeating = new ArrayList<>();   // absent in files from 1.3
    public List<MyCategory> categories = new ArrayList<>();   // absent in files before 1.6

    public static Backup of(String mainCurrency, List<Expense> expenses,
                            List<MonthlyBudget> totals, List<CategoryBudget> limits,
                            List<RepeatingExpense> repeating) {
        Backup b = new Backup();
        b.mainCurrency = mainCurrency;
        for (Expense e : expenses) {
            Item i = new Item();
            i.id = e.getId(); i.title = e.getTitle(); i.date = e.getDate();
            i.category = e.getCategory(); i.notes = e.getNotes();
            i.currency = e.getBaseCurrencyCode();
            i.amount = e.getAmount(); i.original = e.getOriginalAmount(); i.rate = e.getEntryRate();
            b.expenses.add(i);
            if (e.isIncome()) b.version = VERSION;
        }
        for (RepeatingExpense r : repeating) {
            Repeat x = new Repeat();
            x.id = r.id; x.title = r.title; x.amount = r.amount; x.currency = r.currency;
            x.category = r.category; x.notes = r.notes; x.day = r.dayOfMonth; x.nextDate = r.nextDate; x.every = r.every;
            if (!RepeatingExpense.MONTH.equals(r.every) || Expense.INCOME.equals(r.category)) b.version = VERSION;
            b.repeating.add(x);
        }
        for (MonthlyBudget m : totals) b.budgets.add(budget(m.getMonthYear(), null, m.getTotalBudget()));
        for (CategoryBudget c : limits) b.budgets.add(budget(c.getMonthYear(), c.getCategory(), c.getBudgetAmount()));
        return b;
    }

    private static Budget budget(String month, String category, double amount) {
        Budget b = new Budget();
        b.month = month; b.category = category; b.amount = amount;
        return b;
    }

    public String toJson() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(this);
    }

    /** Checks the whole file before anything is restored, so a bad one changes nothing. */
    public static Backup parse(String json) throws BadFileException {
        Backup b;
        try { b = new Gson().fromJson(json, Backup.class); }
        catch (JsonParseException e) { b = null; }
        // Gson leaves the defaults in place for missing fields, so look for the marker itself.
        if (b == null || !APP.equals(b.app) || !json.contains("\"" + APP + "\""))
            throw new BadFileException("That isn't a Budget Tracker backup file.");
        if (b.version > VERSION)
            throw new BadFileException("This backup was made by a newer version. Update the app, then try again.");
        boolean ok = b.mainCurrency != null && b.mainCurrency.matches("[A-Z]{3}")
                && b.expenses != null && b.budgets != null;
        if (ok) for (Item i : b.expenses)
            ok &= i != null && i.id != null && !i.id.isEmpty()
                    && i.date != null && i.date.matches("\\d{4}-\\d{2}-\\d{2}.*") && good(i.amount) && good(i.original);
        if (ok) for (Budget x : b.budgets)
            ok &= x != null && x.month != null && x.month.matches("\\d{4}-\\d{2}") && good(x.amount);
        if (b.repeating == null) b.repeating = new ArrayList<>();
        if (ok) for (Repeat r : b.repeating)
            ok &= r != null && r.id != null && !r.id.isEmpty() && good(r.amount)
                    && r.currency != null && r.currency.matches("[A-Z]{3}") && r.day >= 1 && r.day <= 31
                    && (r.every == null || Schedule.isKnown(r.every))
                    && r.nextDate != null && r.nextDate.matches("\\d{4}-(0[1-9]|1[0-2])-\\d{2}");
        if (b.categories == null) b.categories = new ArrayList<>();
        if (ok) for (MyCategory c : b.categories) ok &= c != null && c.name != null && !c.name.trim().isEmpty();
        if (!ok) throw new BadFileException("This backup file is damaged, so nothing was restored.");
        return b;
    }

    private static boolean good(double n) { return n >= 0 && n < 1e15; }

    /**
     * The expenses as rows for this phone, in {@code main}.
     * Needs rates only when the backup used a different main currency.
     */
    public List<Expense> toExpenses(String userId, String main, Map<String, Double> rates) {
        List<Expense> out = new ArrayList<>();
        for (Item i : expenses) {
            Expense e = new Expense(i.id, userId, i.title == null ? "" : i.title, i.amount, i.date,
                    i.category == null ? "" : i.category, i.notes, false);
            e.setBaseCurrencyCode(i.currency == null ? "" : i.currency);
            e.setOriginalAmount(i.original);
            e.setEntryRate(i.rate);
            if (!main.equals(mainCurrency)) Money.changeMain(e, mainCurrency, main, rates);
            out.add(e);
        }
        return out;
    }

    /** Adds the backup's categories that aren't in {@code mine} yet. True if there were any. */
    public boolean addMissingTo(List<MyCategory> mine) {
        int before = mine.size();
        for (MyCategory c : categories) {
            boolean have = false;
            for (MyCategory m : mine) have |= m.name.equals(c.name);
            if (!have) mine.add(c);
        }
        return mine.size() > before;
    }

    public List<RepeatingExpense> toRepeating(String userId) {
        List<RepeatingExpense> out = new ArrayList<>();
        for (Repeat r : repeating) {
            RepeatingExpense x = new RepeatingExpense(r.id, r.title == null ? "" : r.title, r.amount, r.currency,
                    r.category == null ? "" : r.category, r.notes == null ? "" : r.notes, r.day, r.nextDate);
            if (r.every != null) x.every = r.every;
            x.userId = userId;
            out.add(x);
        }
        return out;
    }

    // ── Spreadsheet ────────────────────────────────────────────────────────

    /** A CSV that Google Sheets and Excel open directly. */
    public static String csv(List<Expense> expenses, String main) {
        // The first character tells Excel the file is UTF-8.
        StringBuilder s = new StringBuilder("\uFEFFDate,Description,Category,Amount (").append(main)
                .append("),Entered amount,Entered currency,Note,Type\r\n");
        for (Expense e : expenses) {
            String category = e.getCategory() == null ? "" : e.getCategory().replaceFirst("^[^\\p{L}\\p{N}=+@-]+", "");
            s.append(cell(e.getDate())).append(',').append(cell(e.getTitle())).append(',')
                    .append(cell(category)).append(',').append(number(e.getAmount())).append(',')
                    .append(number(Money.enteredAmount(e))).append(',')
                    .append(cell(Money.enteredCurrency(e, main))).append(',')
                    .append(cell(e.getNotes())).append(',')
                    .append(e.isIncome() ? "Income" : "Expense").append("\r\n");
        }
        return s.toString();
    }

    private static String number(double n) {
        return BigDecimal.valueOf(n).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String cell(String v) {
        if (v == null) return "";
        // Text starting like this would run as a formula when the file is opened.
        if (v.matches("(?s)\\s*[=+\\-@].*")) v = "'" + v;
        return v.matches("(?s).*[\",\\r\\n].*") ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }
}
