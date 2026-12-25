package com.iykeafrica.budgettracker;

import static org.junit.Assert.*;

import com.iykeafrica.budgettracker.data.local.CategoryBudget;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.data.local.MonthlyBudget;
import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.util.Backup;
import com.iykeafrica.budgettracker.util.MyCategory;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class BackupTest {

    private static Expense expense(String title, String notes) {
        Expense e = new Expense("1", "private-device-id", title, 14, "2026-12-01", "🍔 Food", notes, true);
        e.setBaseCurrencyCode("USD"); e.setOriginalAmount(10); e.setEntryRate(1);
        return e;
    }

    private static String json() {
        return Backup.of("CAD", Collections.singletonList(expense("Crêpes \"<3\"", "a\nb")),
                Collections.singletonList(new MonthlyBudget("x", "private-device-id", "2026-12", 200)),
                Collections.singletonList(new CategoryBudget("y", "private-device-id", "2026-12", "🍔 Food", 50)),
                Collections.singletonList(new RepeatingExpense("r", "Rent", 1200, "CAD", "c", "", 31, "2027-01-31"))).toJson();
    }

    @Test public void roundTripKeepsEverything() throws Exception {
        Backup b = Backup.parse(json());
        Expense e = b.toExpenses("new-phone", "CAD", null).get(0);
        assertTrue(e.sameContent(expense("Crêpes \"<3\"", "a\nb")));
        assertEquals("new-phone", e.getUserId());
        assertFalse(e.isSynced());
        assertEquals(1, e.getEntryRate(), 0);
        assertEquals(2, b.budgets.size());
        assertNull(b.budgets.get(0).category);
        assertEquals(50, b.budgets.get(1).amount, 0);
    }

    @Test public void repeatingExpensesAreIncluded() throws Exception {
        RepeatingExpense r = Backup.parse(json()).toRepeating("new-phone").get(0);
        assertEquals("Rent", r.title);
        assertEquals(1200, r.amount, 0);
        assertEquals(31, r.dayOfMonth);
        assertEquals("2027-01-31", r.nextDate);
        assertEquals("new-phone", r.userId);
    }

    @Test public void filesFromBeforeRepeatingExpensesStillOpen() throws Exception {
        Backup b = Backup.parse("{\"app\":\"budget-tracker\",\"version\":1,\"mainCurrency\":\"CAD\",\"expenses\":[],\"budgets\":[]}");
        assertTrue(b.toRepeating("u").isEmpty());
        assertTrue(Backup.parse(json().replaceAll("(?s)\"repeating\": \\[.*?\\]", "\"repeating\": null")).toRepeating("u").isEmpty());
    }

    @Test public void ownCategoriesAreIncludedOnce() throws Exception {
        Backup b = Backup.parse(json());
        b.categories.add(new MyCategory("Pets", "paw", "green"));
        b.categories.add(new MyCategory("School", "book", "sky"));
        List<MyCategory> mine = new ArrayList<>(Collections.singletonList(new MyCategory("Pets", "star", "pink")));
        Backup again = Backup.parse(b.toJson());
        assertTrue(again.addMissingTo(mine));
        assertEquals(2, mine.size());
        assertEquals("star", mine.get(0).icon);   // this phone's own look wins
        assertEquals("book", mine.get(1).icon);
        assertFalse(again.addMissingTo(mine));
        assertThrows(Backup.BadFileException.class, () -> Backup.parse(b.toJson().replace("\"Pets\"", "\"\"")));
    }

    @Test public void filesFromBeforeOwnCategoriesStillOpen() throws Exception {
        String old = json().replaceAll("(?s),\\s*\"categories\": \\[.*?\\]", "");
        assertFalse(old.contains("categories"));
        assertFalse(Backup.parse(old).addMissingTo(new ArrayList<>()));
    }

    @Test public void deviceIdIsNotInTheFile() { assertFalse(json().contains("private-device-id")); }

    @Test public void convertsToThisPhonesCurrency() throws Exception {
        Expense e = Backup.parse(json()).toExpenses("u", "NGN",
                Map.of("USD", 1.0, "CAD", 1.4, "NGN", 1400.0)).get(0);
        assertEquals(14000, e.getAmount(), 1e-6);
        assertEquals(10, e.getOriginalAmount(), 0);
    }

    @Test public void wrongOrDamagedFilesAreRefused() {
        List<String> bad = Arrays.asList("", "hello", "{}", "[]", "null", "{\"expenses\":[]}",
                json().substring(0, 200), json().replace("2026-12-01", "yesterday"),
                json().replace("\"CAD\"", "null"), json().replace("\"id\": \"1\"", "\"id\": \"\""),
                json().replace("\"amount\": 14.0", "\"amount\": -14.0"),
                json().replace("\"day\": 31", "\"day\": 0"), json().replace("2027-01-31", "2027-13-31"),
                json().replace("\"version\": 1", "\"version\": 2"));
        for (String s : bad) assertThrows(s, Backup.BadFileException.class, () -> Backup.parse(s));
    }

    @Test public void spreadsheetIsQuotedAndCannotRunFormulas() {
        String csv = Backup.csv(Arrays.asList(expense("=HYPERLINK(1)", "say \"hi\", ok"), expense("Bus", "")), "CAD");
        String[] lines = csv.split("\r\n");
        assertEquals("\uFEFFDate,Description,Category,Amount (CAD),Entered amount,Entered currency,Note", lines[0]);
        assertEquals("2026-12-01,'=HYPERLINK(1),Food,14.00,10.00,USD,\"say \"\"hi\"\", ok\"", lines[1]);
        assertEquals("2026-12-01,Bus,Food,14.00,10.00,USD,", lines[2]);
    }
}
