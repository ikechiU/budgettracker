package com.iykeafrica.budgettracker.util;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/** Date rules for repeating expenses and the backup reminder. Dates are yyyy-MM-dd. */
public final class Schedule {

    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final int  MAX_MISSED = 60;   // five years; stops a wrong clock adding endless rows

    private Schedule() {}

    /** First monthly date after {@code after}. Day 31 becomes the last day of shorter months. */
    public static String nextMonthly(String after, int day) {
        String month = after.substring(0, 7);
        String here = inMonth(month, day);
        return here.compareTo(after) > 0 ? here : inMonth(Dates.shiftMonth(month, 1), day);
    }

    private static String inMonth(String month, int day) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(Integer.parseInt(month.substring(0, 4)), Integer.parseInt(month.substring(5, 7)) - 1, 1);
        c.set(Calendar.DAY_OF_MONTH, Math.min(day, c.getActualMaximum(Calendar.DAY_OF_MONTH)));
        return Dates.iso(c);
    }

    /** Where a new repeat starts: after both the expense and today, so the past isn't filled in. */
    public static String firstRepeat(String expenseDate, String today, int day) {
        return nextMonthly(expenseDate.compareTo(today) > 0 ? expenseDate : today, day);
    }

    /** Every date from {@code next} up to and including {@code today}. */
    public static List<String> due(String next, int day, String today) {
        List<String> out = new ArrayList<>();
        for (String d = next; d.compareTo(today) <= 0 && out.size() < MAX_MISSED; d = nextMonthly(d, day)) out.add(d);
        return Collections.unmodifiableList(out);
    }

    /** True a month after the last backup (or after first use), unless put off. */
    public static boolean backupDue(long now, long firstUse, long lastBackup, long remindAfter) {
        return now >= Math.max(firstUse, lastBackup) + 30 * DAY && now >= remindAfter;
    }

    public static long inAWeek(long now) { return now + 7 * DAY; }
}
