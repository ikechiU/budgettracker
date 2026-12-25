package com.iykeafrica.budgettracker.util;

/**
 * A category the user made. Its name is what expenses store, so it stays readable in a
 * Google Sheet, a spreadsheet export or an older version of the app.
 */
public final class MyCategory {

    public static final int MAX_NAME = 16;

    public String name, icon, color;
    public boolean hidden;   // removed: not offered any more, but its expenses keep their look

    public MyCategory(String name, String icon, String color) {
        this.name = name;
        this.icon = icon;
        this.color = color;
    }
}
