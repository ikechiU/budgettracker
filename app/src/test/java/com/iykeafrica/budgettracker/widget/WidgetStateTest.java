package com.iykeafrica.budgettracker.widget;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class WidgetStateTest {
    private static final List<String> KNOWN = Arrays.asList("Food", "Transport", "Housing", "Fun", "Other");

    private static WidgetState state(double spent, double budget) {
        return new WidgetState(true, false, "$", "2026-12", spent, budget, KNOWN.subList(0, 3));
    }

    @Test public void showsTheLatestCategoriesInTheAppsOrder() {
        assertEquals(Arrays.asList("Food", "Housing", "Other"),
                WidgetState.pickShortcuts(KNOWN, Arrays.asList("Other", "Food", "Housing", "Fun")));
    }

    @Test public void alwaysOffersThreeKnownCategories() {
        assertEquals(Arrays.asList("Food", "Transport", "Housing"),
                WidgetState.pickShortcuts(KNOWN, Collections.emptyList()));
        assertEquals(Arrays.asList("Food", "Transport", "Fun"),
                WidgetState.pickShortcuts(KNOWN, Arrays.asList("From a Sheet", "Fun")));
    }

    @Test public void knowsWhenTheBudgetIsPassed() {
        assertFalse(state(100, 100).isOver());
        assertFalse(state(100.004, 100).isOver());   // rounding, not overspending
        assertTrue(state(100.01, 100).isOver());
        assertFalse(state(100, 0).isOver());
    }

    @Test public void progressStaysWithinTheBar() {
        assertEquals(51, state(761.94, 1500).percent());
        assertEquals(100, state(9000, 1500).percent());
        assertEquals(0, state(10, 0).percent());
    }
}
