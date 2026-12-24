package com.iykeafrica.budgettracker.widget;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** What the home screen widget shows: this month's figures and the categories used last. */
public final class WidgetState {

    public final boolean ready;      // false until a main currency has been chosen
    public final boolean hidden;     // amounts are masked
    public final String  symbol;
    public final String  month;      // "2026-12"
    public final double  spent, budget;
    public final List<String> shortcuts;   // three category keys

    public WidgetState(boolean ready, boolean hidden, String symbol, String month,
                       double spent, double budget, List<String> shortcuts) {
        this.ready = ready;
        this.hidden = hidden;
        this.symbol = symbol;
        this.month = month;
        this.spent = spent;
        this.budget = budget;
        this.shortcuts = shortcuts;
    }

    boolean hasBudget() { return budget > 0; }
    boolean isOver()    { return hasBudget() && spent - budget > 0.005; }

    /** Share of the budget used, 0 to 100. */
    int percent() { return hasBudget() ? (int) Math.max(0, Math.min(100, Math.round(spent / budget * 100))) : 0; }

    /**
     * The three latest categories, topped up from the full list. They keep the app's own order,
     * so the buttons don't swap places each time an expense is added.
     *
     * @param known  every category, in the app's order
     * @param latest categories by most recent use
     */
    public static List<String> pickShortcuts(List<String> known, List<String> latest) {
        List<String> picked = new ArrayList<>();
        for (List<String> from : Arrays.asList(latest, known))
            for (String c : from)
                if (picked.size() < 3 && known.contains(c) && !picked.contains(c)) picked.add(c);
        Collections.sort(picked, (a, b) -> known.indexOf(a) - known.indexOf(b));
        return picked;
    }
}
