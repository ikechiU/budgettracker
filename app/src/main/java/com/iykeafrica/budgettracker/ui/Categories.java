package com.iykeafrica.budgettracker.ui;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;

import com.iykeafrica.budgettracker.R;

import java.util.ArrayList;
import java.util.List;

/** The fixed categories. {@code key} is what's stored, so labels can change without a migration. */
public enum Categories {
    FOOD("🍔 Food", "Food", R.drawable.ic_cat_food, R.color.cat_food),
    TRANSPORT("🚗 Transport", "Transport", R.drawable.ic_cat_transport, R.color.cat_transport),
    HOUSING("🏠 Housing", "Housing", R.drawable.ic_cat_housing, R.color.cat_housing),
    UTILITIES("💡 Utilities", "Utilities", R.drawable.ic_cat_utilities, R.color.cat_utilities),
    HEALTH("💊 Health", "Health", R.drawable.ic_cat_health, R.color.cat_health),
    FUN("🎮 Entertainment", "Fun", R.drawable.ic_cat_fun, R.color.cat_fun),
    SHOPPING("📦 Shopping", "Shopping", R.drawable.ic_cat_shopping, R.color.cat_shopping),
    OTHER("📝 Other", "Other", R.drawable.ic_cat_other, R.color.cat_other);

    public final String key;
    public final String label;
    @DrawableRes public final int icon;
    @ColorRes public final int color;

    Categories(String key, String label, int icon, int color) {
        this.key = key; this.label = label; this.icon = icon; this.color = color;
    }

    public static List<String> keys() {
        List<String> out = new ArrayList<>();
        for (Categories c : values()) out.add(c.key);
        return out;
    }

    public static Categories of(String key) {
        for (Categories c : values()) if (c.key.equals(key)) return c;
        return OTHER;
    }

    /** Keeps the name of a category that came from an edited Google Sheet. */
    public static String labelOf(String key) {
        for (Categories c : values()) if (c.key.equals(key)) return c.label;
        return key == null || key.isEmpty() ? OTHER.label : key;
    }
}
