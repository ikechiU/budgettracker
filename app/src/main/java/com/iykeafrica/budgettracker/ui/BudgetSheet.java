package com.iykeafrica.budgettracker.ui;

import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.data.repository.ExpenseRepository;
import com.iykeafrica.budgettracker.util.Dates;
import com.iykeafrica.budgettracker.util.Money;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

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
            Map<Categories, EditText> fields = new EnumMap<>(Categories.class);
            fields.put(Categories.FOOD,      sheet.findViewById(R.id.etBudgetFood));
            fields.put(Categories.TRANSPORT, sheet.findViewById(R.id.etBudgetTransport));
            fields.put(Categories.HOUSING,   sheet.findViewById(R.id.etBudgetHousing));
            fields.put(Categories.HEALTH,    sheet.findViewById(R.id.etBudgetHealth));
            fields.put(Categories.FUN,       sheet.findViewById(R.id.etBudgetEntertainment));
            fields.put(Categories.SHOPPING,  sheet.findViewById(R.id.etBudgetShopping));
            fields.put(Categories.UTILITIES, sheet.findViewById(R.id.etBudgetUtilities));
            fields.put(Categories.OTHER,     sheet.findViewById(R.id.etBudgetOther));
            for (Map.Entry<Categories, EditText> f : fields.entrySet())
                fill(f.getValue(), saved.get(f.getKey().key));

            View save = sheet.findViewById(R.id.btnSaveBudget);
            save.setOnClickListener(v -> {
                double t = Money.parse(total.getText().toString());
                if (t <= 0) { total.setError("Enter your budget for the month"); total.requestFocus(); return; }
                Map<String, Double> limits = new HashMap<>();
                for (Map.Entry<Categories, EditText> f : fields.entrySet()) {
                    String text = f.getValue().getText().toString().trim();
                    if (text.isEmpty()) continue;
                    double n = Money.parse(text);
                    if (n < 0) { f.getValue().setError("Enter a number"); f.getValue().requestFocus(); return; }
                    limits.put(f.getKey().key, n);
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
