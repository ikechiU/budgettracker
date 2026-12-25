package com.iykeafrica.budgettracker.ui;

import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.Money;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Sets one month's total and optional category limits. */
final class BudgetSheet {

    private BudgetSheet() {}

    static void show(AppCompatActivity a, String month, String symbol, Runnable onSaved) {
        ExpenseRepository repo = ExpenseRepository.get(a);
        repo.loadBudget(month, saved -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            BottomSheetDialog sheet = new BottomSheetDialog(a);
            sheet.setContentView(R.layout.bottom_sheet_set_budget);
            sheet.getBehavior().setSkipCollapsed(true);
            sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
            ((TextView) sheet.findViewById(R.id.tvBudgetMonth))
                    .setText(Dates.monthLabel(month) + " (" + symbol.trim() + ")");

            EditText total = sheet.findViewById(R.id.etTotalBudget);
            fill(total, saved.get(""));
            // Limits for a removed category stay visible, so saving doesn't quietly drop them.
            Set<String> keys = new LinkedHashSet<>(Categories.keys());
            for (String key : saved.keySet()) if (!key.isEmpty()) keys.add(key);
            LinearLayout rows = sheet.findViewById(R.id.budgetRows);
            Map<String, EditText> fields = new LinkedHashMap<>();
            for (String key : keys) {
                View row = a.getLayoutInflater().inflate(R.layout.item_budget_row, rows, false);
                ((TextView) row.findViewById(R.id.tvBudgetCategory)).setText(Categories.labelOf(key));
                EditText field = row.findViewById(R.id.etBudgetAmount);
                field.setId(View.generateViewId());   // each row needs its own, for the keyboard's Next
                fill(field, saved.get(key));
                fields.put(key, field);
                rows.addView(row);
            }

            View save = sheet.findViewById(R.id.btnSaveBudget);
            save.setOnClickListener(v -> {
                double t = Money.parse(total.getText().toString());
                if (t <= 0) { total.setError("Enter your budget for the month"); total.requestFocus(); return; }
                Map<String, Double> limits = new HashMap<>();
                for (Map.Entry<String, EditText> f : fields.entrySet()) {
                    String text = f.getValue().getText().toString().trim();
                    if (text.isEmpty()) continue;
                    double n = Money.parse(text);
                    if (n < 0) { f.getValue().setError("Enter a number"); f.getValue().requestFocus(); return; }
                    limits.put(f.getKey(), n);
                }
                repo.saveBudget(month, t, limits);
                sheet.dismiss();
                onSaved.run();
            });
            sheet.show();
        });
    }

    private static void fill(EditText field, Double value) {
        if (value != null && value > 0) field.setText(Money.plain(value));
    }
}
