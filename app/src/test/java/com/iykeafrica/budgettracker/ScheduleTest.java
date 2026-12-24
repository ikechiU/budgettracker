package com.iykeafrica.budgettracker;

import static org.junit.Assert.*;

import com.iykeafrica.budgettracker.data.local.RepeatingExpense;
import com.iykeafrica.budgettracker.util.Schedule;

import org.junit.Test;

import java.util.Arrays;

public class ScheduleTest {

    @Test public void theThirtyFirstUsesTheLastDayThenComesBack() {
        assertEquals("2027-02-28", Schedule.nextMonthly("2027-01-31", 31));
        assertEquals("2027-03-31", Schedule.nextMonthly("2027-02-28", 31));
        assertEquals("2028-02-29", Schedule.nextMonthly("2028-01-31", 31));
        assertEquals("2027-01-05", Schedule.nextMonthly("2026-12-05", 5));
    }

    @Test public void aNewRepeatNeverFillsInThePast() {
        assertEquals("2027-01-05", Schedule.firstRepeat("2026-10-05", "2026-12-24", 5));
        assertEquals("2026-12-28", Schedule.firstRepeat("2026-10-28", "2026-12-24", 28));
        assertEquals("2027-03-10", Schedule.firstRepeat("2027-02-10", "2026-12-24", 10));
        assertEquals("2027-01-24", Schedule.firstRepeat("2026-12-24", "2026-12-24", 24));
    }

    @Test public void missedMonthsAreAllDue() {
        assertEquals(Arrays.asList("2027-01-31", "2027-02-28", "2027-03-31"),
                Schedule.due("2027-01-31", 31, "2027-04-01"));
        assertEquals(1, Schedule.due("2027-01-31", 31, "2027-01-31").size());
        assertTrue(Schedule.due("2027-01-31", 31, "2027-01-30").isEmpty());
        assertEquals(60, Schedule.due("2027-01-01", 1, "2099-01-01").size());
    }

    @Test public void backupIsDueAMonthAfterTheLastOne() {
        long day = 86400000L, now = 1000 * day;
        assertFalse(Schedule.backupDue(now, now - 29 * day, 0, 0));
        assertTrue(Schedule.backupDue(now, now - 30 * day, 0, 0));
        assertFalse(Schedule.backupDue(now, now - 90 * day, now - day, 0));
        assertFalse(Schedule.backupDue(now, now - 90 * day, 0, Schedule.inAWeek(now)));
        assertTrue(Schedule.backupDue(now + 7 * day, now - 90 * day, 0, Schedule.inAWeek(now)));
    }

    @Test public void laterExpensesPointBackToTheirRepeat() {
        assertEquals("abc-1", RepeatingExpense.idFor("abc-1"));
        assertEquals("abc-1", RepeatingExpense.idFor("abc-1_2027-01-31"));
    }
}
