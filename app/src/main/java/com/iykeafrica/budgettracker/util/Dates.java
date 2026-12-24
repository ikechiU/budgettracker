package com.iykeafrica.budgettracker.util;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Stored dates are always yyyy-MM-dd with ASCII digits, whatever the phone's language.
 * Formatting them with the default locale would write e.g. Arabic digits and hide rows
 * from month queries, so storage uses Locale.US and only display uses the user's locale.
 */
public final class Dates {

    private Dates() {}

    public static String iso(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    public static String of(long time) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        return iso(c);
    }

    public static String today()     { return iso(Calendar.getInstance()); }

    public static String yesterday() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, -1);
        return iso(c);
    }

    public static String currentMonth() { return today().substring(0, 7); }

    /** "2026-12" shifted by {@code delta} months. */
    public static String shiftMonth(String month, int delta) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(Integer.parseInt(month.substring(0, 4)), Integer.parseInt(month.substring(5, 7)) - 1, 1);
        c.add(Calendar.MONTH, delta);
        return iso(c).substring(0, 7);
    }

    public static String monthLabel(String month) {
        return reformat(month, "yyyy-MM", "MMMM yyyy");
    }

    /** "December". */
    public static String monthName(String month) { return reformat(month, "yyyy-MM", "LLLL"); }

    /** "Sun 20 Dec", with the year added when it isn't the current one. */
    public static String friendly(String iso) {
        boolean thisYear = iso != null && iso.startsWith(today().substring(0, 4));
        return reformat(iso, "yyyy-MM-dd", thisYear ? "EEE d MMM" : "d MMM yyyy");
    }

    private static String reformat(String raw, String from, String to) {
        if (raw == null) return "";
        try {
            Date d = new SimpleDateFormat(from, Locale.US).parse(raw);
            return d == null ? raw : new SimpleDateFormat(to, Locale.getDefault()).format(d);
        } catch (ParseException e) { return raw; }
    }

    /**
     * Converts a date from a Google Sheet to yyyy-MM-dd. Older scripts returned
     * JavaScript dates such as "Wed May 28 2026 00:00:00 GMT+0100".
     */
    public static String normalize(String raw) {
        if (raw == null) return "";
        raw = raw.trim();
        if (raw.matches("\\d{4}-\\d{2}-\\d{2}.*")) return raw.substring(0, 10);
        String[] p = raw.split("\\s+");
        if (p.length >= 4) {
            try {
                Date d = new SimpleDateFormat("MMM d yyyy", Locale.US)
                        .parse(p[1] + " " + p[2] + " " + p[3]);
                if (d != null) return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d);
            } catch (ParseException ignored) { }
        }
        return raw;
    }
}
