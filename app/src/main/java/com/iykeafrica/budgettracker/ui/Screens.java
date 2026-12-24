package com.iykeafrica.budgettracker.ui;

import android.app.Activity;
import android.content.res.Configuration;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.snackbar.Snackbar;
import com.iykeafrica.budgettracker.R;

/** Window and message styling shared by the screens. */
final class Screens {

    private Screens() {}

    /** Draws {@code top} behind the status bar and keeps {@code bottom} above the nav bar and keyboard. */
    static void edgeToEdge(Activity a, View top, View bottom) {
        WindowCompat.setDecorFitsSystemWindows(a.getWindow(), false);
        boolean night = (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(a.getWindow(), a.getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(!night);
        View content = a.findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, w) -> {
            Insets i = w.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(i.left, 0, i.right, 0);
            top.setPadding(top.getPaddingLeft(), i.top, top.getPaddingRight(), top.getPaddingBottom());
            bottom.setPadding(bottom.getPaddingLeft(), bottom.getPaddingTop(), bottom.getPaddingRight(), i.bottom);
            return w;
        });
    }

    static Snackbar style(Snackbar s) {
        return s.setBackgroundTint(ContextCompat.getColor(s.getContext(), R.color.snack))
                .setTextColor(ContextCompat.getColor(s.getContext(), R.color.on_snack))
                .setActionTextColor(ContextCompat.getColor(s.getContext(), R.color.snack_action));
    }
}
