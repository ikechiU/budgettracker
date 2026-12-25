package com.iykeafrica.budgettracker;

import static org.junit.Assert.*;

import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.util.Comparison;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ComparisonTest {

    private static Expense e(double amount, String date, String category) {
        return new Expense(date + category, "u", "x", amount, date, category, "", true);
    }

    private static Comparison compare(String month, String today, List<Expense> now, List<Expense> before) {
        return Comparison.of(month, today, now, before, Expense::getAmount);
    }

    private final List<Expense> november = Arrays.asList(e(100, "2026-11-05", "Food"),
            e(50, "2026-11-25", "Fun"), e(900, "2026-11-28", "Rent"), e(4000, "2026-11-01", Expense.INCOME));
    private final List<Expense> december = Arrays.asList(e(160, "2026-12-05", "Food"), e(10, "2026-12-20", "Fun"),
            e(5, "2026-12-30", "Later"), e(3000, "2026-12-01", Expense.INCOME));

    @Test public void aRunningMonthIsComparedUpToTheSameDay() {
        Comparison c = compare("2026-12", "2026-12-25", december, november);
        assertEquals(25, c.upToDay);
        assertEquals(170, c.now, 0);
        assertEquals("The rent on the 28th hasn't come round yet", 150, c.before, 0);
        assertEquals(2, c.changes.size());
        assertEquals("Food", c.changes.get(0).category);
        assertEquals(60, c.changes.get(0).by, 0);
        assertEquals(-40, c.changes.get(1).by, 0);
    }

    @Test public void finishedMonthsAreComparedInFull() {
        for (String today : new String[]{"2027-02-10", "2026-12-31"}) {
            Comparison c = compare("2026-12", today, december, november);
            assertEquals(0, c.upToDay);
            assertEquals(175, c.now, 0);
            assertEquals(1050, c.before, 0);
            assertEquals("Rent", c.changes.get(0).category);
            assertEquals("Only the biggest changes", 3, c.changes.size());
        }
    }

    @Test public void theLastDayOfAShortMonthCountsAllOfTheLongerOne() {
        Comparison c = compare("2027-02", "2027-02-28", Collections.singletonList(e(1, "2027-02-02", "Food")),
                Collections.singletonList(e(30, "2027-01-31", "Food")));
        assertEquals(30, c.before, 0);
    }

    @Test public void nothingToCompare() {
        assertNull(compare("2027-01", "2026-12-25", november, december));
        assertNull(compare("2026-12", "2026-12-25", december, Collections.emptyList()));
        assertNull("Only income", compare("2026-12", "2026-12-25", december, november.subList(3, 4)));
        assertNull("Nothing by the 3rd", compare("2026-12", "2026-12-03", december, november));
    }
}
