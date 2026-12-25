package com.iykeafrica.budgettracker.ui;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;

import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.local.Expense;
import com.iykeafrica.budgettracker.util.MyCategory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The built-in categories, followed by the user's own. {@code key} is what's stored, so
 * built-in labels can change without a migration.
 */
public final class Categories {

    public static final Categories
            FOOD      = new Categories("🍔 Food", "Food", R.drawable.ic_cat_food, R.color.cat_food),
            TRANSPORT = new Categories("🚗 Transport", "Transport", R.drawable.ic_cat_transport, R.color.cat_transport),
            HOUSING   = new Categories("🏠 Housing", "Housing", R.drawable.ic_cat_housing, R.color.cat_housing),
            UTILITIES = new Categories("💡 Utilities", "Utilities", R.drawable.ic_cat_utilities, R.color.cat_utilities),
            HEALTH    = new Categories("💊 Health", "Health", R.drawable.ic_cat_health, R.color.cat_health),
            FUN       = new Categories("🎮 Entertainment", "Fun", R.drawable.ic_cat_fun, R.color.cat_fun),
            SHOPPING  = new Categories("📦 Shopping", "Shopping", R.drawable.ic_cat_shopping, R.color.cat_shopping),
            OTHER     = new Categories("📝 Other", "Other", R.drawable.ic_cat_other, R.color.cat_other);

    /** Kept apart from the rest: it isn't spending, so it can't be picked for an expense. */
    static final Categories INCOME = new Categories(Expense.INCOME, "Income", R.drawable.ic_cat_income, R.color.cat_green);

    private static final Categories[] BUILT_IN = {FOOD, TRANSPORT, HOUSING, UTILITIES, HEALTH, FUN, SHOPPING, OTHER};

    /** Icons and colours to choose from. The names are saved, so keep them. */
    static final Map<String, Integer> ICONS = new LinkedHashMap<>(), COLORS = new LinkedHashMap<>();
    static {
        ICONS.put("tag", R.drawable.ic_cat_tag);
        ICONS.put("paw", R.drawable.ic_cat_paw);
        ICONS.put("book", R.drawable.ic_cat_book);
        ICONS.put("gift", R.drawable.ic_cat_gift);
        ICONS.put("plane", R.drawable.ic_cat_plane);
        ICONS.put("phone", R.drawable.ic_cat_phone);
        ICONS.put("coffee", R.drawable.ic_cat_coffee);
        ICONS.put("briefcase", R.drawable.ic_cat_briefcase);
        ICONS.put("people", R.drawable.ic_cat_people);
        ICONS.put("shirt", R.drawable.ic_cat_shirt);
        ICONS.put("card", R.drawable.ic_cat_card);
        ICONS.put("star", R.drawable.ic_cat_star);
        COLORS.put("green", R.color.cat_green);
        COLORS.put("sky", R.color.cat_sky);
        COLORS.put("lilac", R.color.cat_lilac);
        COLORS.put("sand", R.color.cat_sand);
        COLORS.put("coral", R.color.cat_food);
        COLORS.put("teal", R.color.cat_transport);
        COLORS.put("blue", R.color.cat_housing);
        COLORS.put("yellow", R.color.cat_utilities);
        COLORS.put("pink", R.color.cat_health);
        COLORS.put("purple", R.color.cat_fun);
        COLORS.put("orange", R.color.cat_shopping);
        COLORS.put("grey", R.color.cat_other);
    }

    private static volatile List<MyCategory> own = Collections.emptyList();

    public final String key;
    public final String label;
    @DrawableRes public final int icon;
    @ColorRes public final int color;

    private Categories(String key, String label, int icon, int color) {
        this.key = key; this.label = label; this.icon = icon; this.color = color;
    }

    private static Categories from(MyCategory m) {
        Integer icon = ICONS.get(m.icon), color = COLORS.get(m.color);
        return new Categories(m.name, m.name, icon == null ? R.drawable.ic_cat_tag : icon,
                color == null ? R.color.cat_other : color);
    }

    public static Categories[] values() { return BUILT_IN.clone(); }

    /** The user's own, including removed ones. Replaced as a whole whenever one changes. */
    public static List<MyCategory> own() { return own; }

    public static void setOwn(List<MyCategory> all) { own = Collections.unmodifiableList(new ArrayList<>(all)); }

    /** Every category that can be chosen. */
    public static List<Categories> all() {
        List<Categories> out = new ArrayList<>();
        Collections.addAll(out, BUILT_IN);
        for (MyCategory m : own) if (!m.hidden) out.add(from(m));
        return out;
    }

    public static List<String> keys() {
        List<String> out = new ArrayList<>();
        for (Categories c : all()) out.add(c.key);
        return out;
    }

    public static Categories of(String key) {
        if (INCOME.key.equals(key)) return INCOME;
        for (Categories c : BUILT_IN) if (c.key.equals(key)) return c;
        for (MyCategory m : own) if (m.name.equals(key)) return from(m);
        return OTHER;
    }

    /** Keeps the name of a category that came from an edited Google Sheet. */
    public static String labelOf(String key) {
        if (INCOME.key.equals(key)) return INCOME.label;
        for (Categories c : BUILT_IN) if (c.key.equals(key)) return c.label;
        return key == null || key.isEmpty() ? OTHER.label : key;
    }

    /** Why a name can't be used, or null. {@code editing} is the category being renamed, if any. */
    static String nameProblem(String name, String editing) {
        if (name.isEmpty()) return "Give your category a name";
        if (name.equalsIgnoreCase(INCOME.label) && !name.equals(editing)) return "To add income, choose Income when you tap +";
        for (Categories c : BUILT_IN)
            if (name.equalsIgnoreCase(c.label) || name.equalsIgnoreCase(c.key)) return "There’s already a " + c.label + " category";
        for (MyCategory m : own) {
            if (!name.equalsIgnoreCase(m.name) || m.name.equals(editing)) continue;
            if (!m.hidden) return "You already have " + m.name;
            if (editing != null) return "You removed " + m.name + " earlier. Add it again instead.";
        }
        return null;
    }
}
