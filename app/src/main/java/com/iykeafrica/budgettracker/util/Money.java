package com.iykeafrica.budgettracker.util;

import com.iykeafrica.budgettracker.data.local.Expense;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;

/** Currency rules, kept free of Android classes so they can be unit tested. */
public final class Money {

    private Money() {}

    /** The money columns of an expense. */
    public static final class Stored {
        public final double amount;       // in the main currency
        public final String currency;     // "" when entered in the main currency
        public final double original;     // as entered; 0 when entered in the main currency
        public final double rate;

        Stored(double amount, String currency, double original, double rate) {
            this.amount = amount; this.currency = currency;
            this.original = original; this.rate = rate;
        }

        public void applyTo(Expense e) {
            e.setAmount(amount);
            e.setBaseCurrencyCode(currency);
            e.setOriginalAmount(original);
            e.setEntryRate(rate);
        }
    }

    /** Parses "4,500", "12.50" and "12,50". Returns -1 if it isn't a number. */
    public static double parse(String text) {
        if (text == null) return -1;
        String s = text.trim().replace(" ", "").replace("\u00a0", "");
        if (s.indexOf('.') < 0 && s.matches("\\d+,\\d{1,2}")) s = s.replace(',', '.');
        s = s.replace(",", "");
        if (!s.matches("\\d+(\\.\\d*)?|\\.\\d+")) return -1;
        return Double.parseDouble(s);
    }

    /** Currency the expense was entered in. */
    public static String enteredCurrency(Expense e, String main) {
        return e.getBaseCurrencyCode().isEmpty() ? main : e.getBaseCurrencyCode();
    }

    /** Amount as the user typed it. */
    public static double enteredAmount(Expense e) {
        return !e.getBaseCurrencyCode().isEmpty() && e.getOriginalAmount() > 0
                ? e.getOriginalAmount() : e.getAmount();
    }

    /**
     * Works out what to store. Editing an expense without touching its amount or currency
     * keeps the stored values exactly; changing only the amount keeps its original rate.
     *
     * @return null when a rate is needed but isn't available
     */
    public static Stored resolve(double entered, String currency, String main,
                                 Map<String, Double> rates, Expense existing) {
        if (existing != null && currency.equals(enteredCurrency(existing, main))) {
            double before = enteredAmount(existing);
            if (Math.abs(before - entered) < 0.000001) {
                return new Stored(existing.getAmount(), existing.getBaseCurrencyCode(),
                        existing.getOriginalAmount(), existing.getEntryRate());
            }
            if (existing.getOriginalAmount() > 0 && !existing.getBaseCurrencyCode().isEmpty()) {
                return new Stored(existing.getAmount() / before * entered, currency, entered,
                        existing.getEntryRate());
            }
        }
        if (currency.equals(main)) return new Stored(entered, "", 0, 1);
        if (!hasRate(rates, currency) || !hasRate(rates, main)) return null;
        return new Stored(entered / rates.get(currency) * rates.get(main),
                currency, entered, rates.get(currency));
    }

    /**
     * Re-expresses a stored expense after the main currency changes. What the user typed is
     * kept, so switching back restores it exactly. Both currencies need a rate.
     */
    public static void changeMain(Expense e, String from, String to, Map<String, Double> rates) {
        String entered = enteredCurrency(e, from);
        double typed = enteredAmount(e);
        if (entered.equals(to)) {
            new Stored(typed, "", 0, 1).applyTo(e);
            return;
        }
        double amount = inMain(e, from, rates) / rates.get(from) * rates.get(to);
        Double rate = rates.get(entered);
        new Stored(amount, entered, typed, rate == null ? e.getEntryRate() : rate).applyTo(e);
    }

    public static boolean hasRate(Map<String, Double> rates, String code) {
        Double r = rates == null ? null : rates.get(code);
        return r != null && r > 0;
    }

    /** Main-currency value, converting early foreign rows that were stored unconverted. */
    public static double inMain(Expense e, String main, Map<String, Double> rates) {
        String cur = e.getBaseCurrencyCode();
        if (cur.isEmpty() || cur.equals(main) || e.getOriginalAmount() > 0
                || !hasRate(rates, cur) || !hasRate(rates, main)) return e.getAmount();
        return e.getAmount() / rates.get(cur) * rates.get(main);
    }

    /** "$1,250" or "$12.50": cents only when there are some. */
    public static String format(String symbol, double amount) {
        double r = BigDecimal.valueOf(Math.abs(amount)).setScale(2, RoundingMode.HALF_UP).doubleValue();
        String n = String.format(Locale.getDefault(), r == Math.rint(r) ? "%,.0f" : "%,.2f", r);
        return (amount < 0 && r > 0 ? "-" : "") + symbol + n;
    }

    /** Editable form without grouping, e.g. "1250.5". */
    public static String plain(double amount) {
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }
}
