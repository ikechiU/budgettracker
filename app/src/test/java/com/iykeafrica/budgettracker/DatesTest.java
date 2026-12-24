package com.iykeafrica.budgettracker;

import static org.junit.Assert.*;

import com.iykeafrica.budgettracker.util.Dates;

import org.junit.After;
import org.junit.Test;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;

public class DatesTest {
    private final Locale before = Locale.getDefault();
    @After public void restore() { Locale.setDefault(before); }

    @Test public void storedDatesUseAsciiDigitsInEveryLanguage() {
        Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));
        assertEquals("2026-01-05", Dates.iso(new GregorianCalendar(2026, Calendar.JANUARY, 5)));
        assertEquals("2026-05-28", Dates.normalize("Thu May 28 2026 00:00:00 GMT+0100"));
    }

    @Test public void normalizesSheetDates() {
        assertEquals("2026-05-28", Dates.normalize("2026-05-28T23:00:00.000Z"));
        assertEquals("2026-12-01", Dates.normalize("Tue Dec 01 2026 00:00:00 GMT-0500 (EST)"));
        assertEquals("", Dates.normalize(null));
    }

    @Test public void shiftsAcrossYears() {
        assertEquals("2027-01", Dates.shiftMonth("2026-12", 1));
        assertEquals("2025-12", Dates.shiftMonth("2026-01", -1));
    }
}
