package com.iykeafrica.budgettracker.ui;

import android.os.Bundle;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.iykeafrica.budgettracker.R;
import com.iykeafrica.budgettracker.util.UserPreferences;

/** Covers the app until the phone's owner unlocks it. */
public class LockActivity extends AppCompatActivity {

    @Override protected void onCreate(Bundle state) {
        AppCompatDelegate.setDefaultNightMode(new UserPreferences(this).getDarkMode());
        super.onCreate(state);
        setContentView(R.layout.activity_lock);
        Screens.edgeToEdge(this, findViewById(R.id.lockRoot), findViewById(R.id.lockRoot));
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { moveTaskToBack(true); }   // leaves, never reveals
        });
        findViewById(R.id.btnUnlock).setOnClickListener(v -> ask());
        if (state == null) ask();
    }

    @Override protected void onStart() {
        super.onStart();
        if (!AppLock.isLocked(this)) finish();   // the phone's screen lock was removed meanwhile
    }

    private void ask() {
        AppLock.ask(this, R.string.unlock_title, () -> { AppLock.unlock(); finish(); }, () -> { });
    }
}
