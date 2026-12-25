package com.iykeafrica.budgettracker.util;

import com.iykeafrica.budgettracker.data.local.Expense;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** One month's spending against the month before. Income doesn't count. */
public final class Comparison {

    public static final class Change {
        public final String category; public final double by;   // above zero: more than last month
        Change(String category, double by) { this.category = category; this.by = by; }
    }

    private static final int WHOLE_MONTH = 31, MOST_CHANGES = 3;

    public final double now, before;
    /** Set while the month is still running: both months are counted up to this day. 0 for whole months. */
    public final int upToDay;
    /** The categories that changed most, largest first. */
    public final List<Change> changes;

    private Comparison(double now, double before, int upToDay, List<Change> changes) {
        this.now = now; this.before = before; this.upToDay = upToDay; this.changes = changes;
    }

    /** Null when there's nothing to compare: a future month, or no spending the month before. */
    public static Comparison of(String month, String today, List<Expense> thisMonth, List<Expense> lastMonth,
                                ToDoubleFunction<Expense> value) {
        int running = month.compareTo(today.substring(0, 7));
        if (running > 0) return null;
        int day = running < 0 || isLastDay(today) ? WHOLE_MONTH : Integer.parseInt(today.substring(8, 10));
        Map<String, Double> diff = new HashMap<>();
        double now = add(thisMonth, day, value, 1, diff), before = add(lastMonth, day, value, -1, diff);
        if (before < 0.005) return null;
        List<Change> changes = new ArrayList<>();
        for (Map.Entry<String, Double> d : diff.entrySet())
            if (Math.abs(d.getValue()) >= 0.005) changes.add(new Change(d.getKey(), d.getValue()));
        Collections.sort(changes, (a, b) -> Double.compare(Math.abs(b.by), Math.abs(a.by)));
        return new Comparison(now, before, day == WHOLE_MONTH ? 0 : day,
                new ArrayList<>(changes.subList(0, Math.min(MOST_CHANGES, changes.size()))));
    }

    /** On the 28th of February, compare with all of January rather than leaving out its last days. */
    private static boolean isLastDay(String date) {
        return Schedule.inMonth(date.substring(0, 7), WHOLE_MONTH).equals(date);
    }

    private static double add(List<Expense> list, int upTo, ToDoubleFunction<Expense> value, int sign, Map<String, Double> diff) {
        double total = 0;
        for (Expense e : list) {
            if (e.isIncome() || dayOf(e.getDate()) > upTo) continue;
            double v = value.applyAsDouble(e);
            total += v;
            Double old = diff.get(e.getCategory());
            diff.put(e.getCategory(), (old == null ? 0 : old) + sign * v);
        }
        return total;
    }

    private static int dayOf(String date) {
        try { return Integer.parseInt(date.substring(8, 10)); }
        catch (RuntimeException e) { return 1; }   // an odd date from an edited Google Sheet
    }
}
