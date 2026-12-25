package com.iykeafrica.budgettracker.util;

import com.iykeafrica.budgettracker.data.local.RepeatingExpense;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/** Date rules for repeating expenses and the backup reminder. Dates are yyyy-MM-dd. */
public final class Schedule {

    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final int  MAX_MISSED = 60;   // at a time; stops a wrong clock adding endless rows

    private Schedule() {}

    /** First monthly date after {@code after}. Day 31 becomes the last day of shorter months. */
    public static String nextMonthly(String after, int day) {
        String month = after.substring(0, 7);
        String here = inMonth(month, day);
        return here.compareTo(after) > 0 ? here : inMonth(Dates.shiftMonth(month, 1), day);
    }

    /** That day of the month, or its last day if the month is shorter. */
    static String inMonth(String month, int day) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(Integer.parseInt(month.substring(0, 4)), Integer.parseInt(month.substring(5, 7)) - 1, 1);
        c.set(Calendar.DAY_OF_MONTH, Math.min(day, c.getActualMaximum(Calendar.DAY_OF_MONTH)));
        return Dates.iso(c);
    }

    /** The date after {@code after}, for one of {@link RepeatingExpense}'s {@code every} values. */
    public static String next(String every, String after, int day) {
        switch (every) {
            case RepeatingExpense.WEEK:      return addDays(after, 7);
            case RepeatingExpense.TWO_WEEKS: return addDays(after, 14);
            case RepeatingExpense.YEAR:      return inMonth(Dates.shiftMonth(after.substring(0, 7), 12), day);
            default:                         return nextMonthly(after, day);
        }
    }

    public static boolean isKnown(String every) {
        return every != null && every.matches("week|2weeks|month|year");
    }

    public static String label(String every) {
        switch (every) {
            case RepeatingExpense.WEEK:      return "Weekly";
            case RepeatingExpense.TWO_WEEKS: return "Every 2 weeks";
            case RepeatingExpense.YEAR:      return "Yearly";
            default:                         return "Monthly";
        }
    }

    private static String addDays(String date, int days) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(Integer.parseInt(date.substring(0, 4)), Integer.parseInt(date.substring(5, 7)) - 1,
                Integer.parseInt(date.substring(8, 10)));
        c.add(Calendar.DAY_OF_MONTH, days);
        return Dates.iso(c);
    }

    /** Where a new repeat starts: after both the first date and today, so the past isn't filled in. */
    public static String firstRepeat(String every, String date, String today, int day) {
        String d = next(every, date, day);
        while (d.compareTo(today) <= 0) d = next(every, d, day);
        return d;
    }

    /** Every date from {@code next} up to and including {@code today}. */
    public static List<String> due(String every, String next, int day, String today) {
        List<String> out = new ArrayList<>();
        for (String d = next; d.compareTo(today) <= 0 && out.size() < MAX_MISSED; d = next(every, d, day)) out.add(d);
        return Collections.unmodifiableList(out);
    }

    /** True a month after the last backup (or after first use), unless put off. */
    public static boolean backupDue(long now, long firstUse, long lastBackup, long remindAfter) {
        return now >= Math.max(firstUse, lastBackup) + 30 * DAY && now >= remindAfter;
    }

    public static long inAWeek(long now) { return now + 7 * DAY; }
}
