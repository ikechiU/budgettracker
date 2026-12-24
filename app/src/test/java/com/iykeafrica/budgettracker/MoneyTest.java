package com.iykeafrica.budgettracker;

import static org.junit.Assert.*;

import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.util.CurrencyConfig;
import com.iykeafrica.budgettracker.util.Money;

import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MoneyTest {

    private final Map<String, Double> rates = new HashMap<>();

    @Before public void setUp() {
        Locale.setDefault(Locale.CANADA);
        rates.put("USD", 1.0);
        rates.put("CAD", 1.4);
        rates.put("NGN", 1400.0);
    }

    private static Expense expense(double amount, String cur, double original, double rate) {
        Expense e = new Expense("id", "u", "t", amount, "2026-12-01", "c", "", false);
        e.setBaseCurrencyCode(cur); e.setOriginalAmount(original); e.setEntryRate(rate);
        return e;
    }

    @Test public void mainCurrencyIsStoredAsTyped() {
        Money.Stored s = Money.resolve(20, "CAD", "CAD", null, null);
        assertEquals(20, s.amount, 0);
        assertEquals("", s.currency);
        assertEquals(0, s.original, 0);
    }

    @Test public void foreignAmountIsConvertedAndOriginalKept() {
        Money.Stored s = Money.resolve(10, "USD", "CAD", rates, null);
        assertEquals(14, s.amount, 1e-9);
        assertEquals("USD", s.currency);
        assertEquals(10, s.original, 0);
        assertEquals(14, Money.resolve(14000, "NGN", "CAD", rates, null).amount, 1e-9);
    }

    @Test public void missingRateIsRefusedNotTreatedAsOne() {
        assertNull(Money.resolve(10, "EUR", "CAD", rates, null));
        assertNull(Money.resolve(10, "USD", "CAD", null, null));
    }

    @Test public void unchangedForeignExpenseKeepsItsAmountEvenWithNewRatesOrNone() {
        Expense e = expense(13989, "USD", 10, 1);
        assertEquals(13989, Money.resolve(10, "USD", "NGN", rates, e).amount, 0);
        assertEquals(13989, Money.resolve(10, "USD", "NGN", null, e).amount, 0);
    }

    @Test public void changingTheAmountKeepsTheOriginalRate() {
        Money.Stored s = Money.resolve(20, "USD", "NGN", rates, expense(13989, "USD", 10, 1));
        assertEquals(27978, s.amount, 1e-6);
        assertEquals(20, s.original, 0);
    }

    @Test public void changingTheCurrencyConvertsAgain() {
        Expense e = expense(14, "USD", 10, 1);
        assertEquals(10, Money.resolve(10, "CAD", "CAD", rates, e).amount, 0);
        assertEquals("", Money.resolve(10, "CAD", "CAD", rates, e).currency);
    }

    @Test public void earlyUnconvertedRowsAreConvertedForDisplay() {
        assertEquals(14, Money.inMain(expense(10, "USD", 0, 1), "CAD", rates), 1e-9);
        assertEquals(14.5, Money.inMain(expense(14.5, "USD", 10, 1), "CAD", rates), 0);
    }

    @Test public void changingMainCurrencyConvertsAndSwitchingBackRestores() {
        Expense naira = expense(4500, "", 0, 1);
        Money.changeMain(naira, "NGN", "CAD", rates);
        assertEquals(4.5, naira.getAmount(), 1e-9);
        assertEquals("NGN", naira.getBaseCurrencyCode());
        assertEquals(4500, naira.getOriginalAmount(), 0);
        Money.changeMain(naira, "CAD", "NGN", rates);
        assertEquals(4500, naira.getAmount(), 0);
        assertEquals("", naira.getBaseCurrencyCode());

        Expense dollars = expense(14000, "USD", 10, 1);
        Money.changeMain(dollars, "NGN", "CAD", rates);
        assertEquals(14, dollars.getAmount(), 1e-9);
        assertEquals(10, dollars.getOriginalAmount(), 0);
        Money.changeMain(dollars, "CAD", "USD", rates);
        assertEquals(10, dollars.getAmount(), 0);

        Expense unconverted = expense(10, "USD", 0, 1);
        Money.changeMain(unconverted, "NGN", "CAD", rates);
        assertEquals(14, unconverted.getAmount(), 1e-9);
        assertEquals(10, unconverted.getOriginalAmount(), 0);
    }

    @Test public void parsesWhatPeopleType() {
        assertEquals(4500, Money.parse("4,500"), 0);
        assertEquals(1234.5, Money.parse("1,234.50"), 0);
        assertEquals(12.5, Money.parse("12,50"), 0);
        assertEquals(0.5, Money.parse(".5"), 0);
        for (String bad : new String[]{"", ".", "abc", "1.2.3", "-4", null}) assertEquals(-1, Money.parse(bad), 0);
    }

    @Test public void formats() {
        assertEquals("$1,250", Money.format("$", 1250));
        assertEquals("$12.50", Money.format("$", 12.5));
        assertEquals("-$3", Money.format("$", -3));
        assertEquals("$0", Money.format("$", -0.001));
        assertEquals("1250.5", Money.plain(1250.5));
        assertEquals("100", Money.plain(100));
    }

    @Test public void canadaIsDefaultAndDollarsStayDistinct() {
        assertEquals("CAD", CurrencyConfig.getAll().get(0).currencyCode);
        assertEquals("$", CurrencyConfig.symbol("CAD", "CAD"));
        assertEquals("US$", CurrencyConfig.symbol("USD", "CAD"));
        assertEquals("CA$", CurrencyConfig.symbol("CAD", "NGN"));
        assertEquals("₦", CurrencyConfig.symbol("NGN", "NGN"));
    }
}
