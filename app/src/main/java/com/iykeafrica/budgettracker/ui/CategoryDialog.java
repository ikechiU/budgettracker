package com.iykeafrica.budgettracker.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageButton;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.util.MyCategory;

import java.util.Map;

/** Adds one of the user's own categories, or changes it. */
final class CategoryDialog {

    interface Saved { void onSaved(String name); }

    private String icon, color;
    private final AppCompatActivity a;
    private final GridLayout icons, colors;

    private CategoryDialog(AppCompatActivity a, View v, MyCategory start) {
        this.a = a;
        icon = start.icon;
        color = start.color;
        icons = v.findViewById(R.id.gridIcons);
        colors = v.findViewById(R.id.gridColors);
        render();
    }

    /** @param editing the category to change, or null for a new one */
    static void show(AppCompatActivity a, MyCategory editing, Saved saved) {
        View v = a.getLayoutInflater().inflate(R.layout.dialog_category, null);
        MyCategory start = editing != null ? editing : new MyCategory("", "tag", unusedColor());
        CategoryDialog d = new CategoryDialog(a, v, start);
        TextInputLayout box = v.findViewById(R.id.boxCategoryName);
        EditText name = v.findViewById(R.id.etCategoryName);
        name.setText(start.name);
        name.setSelection(name.length());
        AlertDialog dialog = new MaterialAlertDialogBuilder(a)
                .setTitle(editing == null ? R.string.new_category : R.string.edit_category)
                .setView(v)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();
        // Set here so a problem with the name keeps the dialog open.
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
            String text = name.getText().toString().trim().replaceAll("\\s+", " ");
            String problem = Categories.nameProblem(text, editing == null ? null : editing.name);
            box.setError(problem);
            if (problem != null) return;
            b.setEnabled(false);
            ExpenseRepository.get(a).saveCategory(editing == null ? null : editing.name,
                    new MyCategory(text, d.icon, d.color), () -> {
                        if (a.isDestroyed()) return;
                        dialog.dismiss();
                        saved.onSaved(text);
                    });
        }));
        dialog.show();
        // Keeps Save above the keyboard: pop-ups don't make room for it themselves.
        Window w = dialog.getWindow();
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        WindowCompat.setDecorFitsSystemWindows(w, false);
        View content = w.findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (c, insets) -> {
            c.setPadding(0, 0, 0, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            return insets;
        });
    }

    private static String unusedColor() {
        for (String c : Categories.COLORS.keySet()) {
            boolean used = false;
            for (MyCategory m : Categories.own()) used |= !m.hidden && c.equals(m.color);
            if (!used) return c;
        }
        return "green";
    }

    private void render() {
        icons.removeAllViews();
        for (Map.Entry<String, Integer> i : Categories.ICONS.entrySet()) {
            boolean on = i.getKey().equals(icon);
            tile(icons, i.getValue(), on ? Categories.COLORS.get(color) : R.color.soft,
                    on ? R.color.on_category : R.color.text_primary, i.getKey() + " icon", on,
                    () -> icon = i.getKey());
        }
        colors.removeAllViews();
        for (Map.Entry<String, Integer> c : Categories.COLORS.entrySet()) {
            boolean on = c.getKey().equals(color);
            tile(colors, on ? R.drawable.ic_check : 0, c.getValue(), R.color.on_category, c.getKey(), on,
                    () -> color = c.getKey());
        }
    }

    private void tile(GridLayout grid, int image, int back, int tint, String name, boolean on, Runnable tap) {
        ImageButton b = new ImageButton(a);
        b.setImageResource(image);
        b.setImageTintList(tint(a, tint));
        b.setBackgroundResource(R.drawable.bg_soft);
        b.setBackgroundTintList(tint(a, back));
        b.setContentDescription(name);
        ViewCompat.setStateDescription(b, on ? "Selected" : "Not selected");
        b.setOnClickListener(v -> {
            tap.run();
            render();
            ((InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(grid.getWindowToken(), 0);
            // The buttons were rebuilt, so put a screen reader back on the one just used.
            grid.getChildAt((int) b.getTag()).sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
        });
        b.setTag(grid.getChildCount());
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.height = ExpenseAdapter.px(a, 48);
        int m = ExpenseAdapter.px(a, 3);
        lp.setMargins(m, m, m, m);
        grid.addView(b, lp);
    }

    private static ColorStateList tint(Context c, int color) {
        return ColorStateList.valueOf(ContextCompat.getColor(c, color));
    }
}
