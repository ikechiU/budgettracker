package com.iykeafrica.budgettracker.ui;

import static org.junit.Assert.*;

import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.util.MyCategory;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class CategoriesTest {

    @Before public void setUp() {
        MyCategory old = new MyCategory("Gym", "star", "pink");
        old.hidden = true;
        Categories.setOwn(Arrays.asList(new MyCategory("Pets", "paw", "green"), old,
                new MyCategory("Odd", "no-such-icon", "no-such-colour")));
    }

    @After public void tearDown() { Categories.setOwn(Collections.emptyList()); }

    @Test public void ownCategoriesFollowTheBuiltInOnes() {
        assertEquals(10, Categories.keys().size());
        assertEquals("Pets", Categories.keys().get(8));
        assertFalse(Categories.keys().contains("Gym"));
    }

    @Test public void removedCategoriesKeepTheirLook() {
        assertEquals(R.drawable.ic_cat_star, Categories.of("Gym").icon);
        assertEquals("Gym", Categories.labelOf("Gym"));
    }

    @Test public void unknownNamesAndLooksStillWork() {
        assertSame(Categories.OTHER, Categories.of("From a Sheet"));
        assertSame(Categories.OTHER, Categories.of(null));
        assertEquals("From a Sheet", Categories.labelOf("From a Sheet"));
        assertEquals(R.drawable.ic_cat_tag, Categories.of("Odd").icon);
    }

    @Test public void incomeIsNotASpendingCategory() {
        assertFalse(Categories.keys().contains(Categories.INCOME.key));
        assertEquals("Income", Categories.labelOf(Categories.INCOME.key));
        assertNotNull(Categories.nameProblem("income", null));
    }

    @Test public void namesMustBeNew() {
        assertNotNull(Categories.nameProblem("", null));
        assertNotNull(Categories.nameProblem("food", null));
        assertNotNull(Categories.nameProblem("PETS", null));
        assertNull(Categories.nameProblem("School", null));
        assertNull("Adding a removed one brings it back", Categories.nameProblem("Gym", null));
        assertNotNull("Renaming onto a removed one would mix them", Categories.nameProblem("Gym", "Pets"));
        assertNull("Changing only the capitals", Categories.nameProblem("pets", "Pets"));
    }
}
