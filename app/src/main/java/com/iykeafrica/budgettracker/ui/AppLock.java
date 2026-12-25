package com.iykeafrica.budgettracker.ui;

import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;
import androidx.biometric.BiometricManager.Authenticators;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import com.iykeafrica.budgettracker.util.UserPreferences;

/**
 * Optional lock that uses the phone's own fingerprint, face or PIN, so there's no extra code to
 * forget. {@link LockActivity} covers the screen in use, whichever way the app was opened.
 */
public final class AppLock {

    /** Long enough to pick a backup file or answer a message without unlocking again. */
    static final long AWAY = 30_000;

    private static boolean unlocked;
    private static int  started;     // screens of this app in view
    private static long leftAt;

    /** Tests set this, because not every emulator accepts a PIN. */
    @VisibleForTesting static Boolean phoneHasLockForTest;

    private AppLock() {}

    public static void watch(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(@NonNull Activity a, @Nullable Bundle state) { hideFromRecents(a); }
            @Override public void onActivityStarted(@NonNull Activity a) {
                if (started++ == 0 && SystemClock.elapsedRealtime() - leftAt > AWAY) unlocked = false;
                if (!a.getClass().getName().startsWith(AppLock.class.getPackage().getName())
                        || a instanceof LockActivity) return;
                boolean locked = isLocked(a);
                show(a, !locked);
                if (locked) a.startActivity(new Intent(a, LockActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            }
            @Override public void onActivityStopped(@NonNull Activity a) {
                if (--started == 0) leftAt = SystemClock.elapsedRealtime();
            }
            @Override public void onActivityResumed(@NonNull Activity a) {
                if (!isLocked(a)) show(a, true);   // unlocked before this screen had fully stopped
            }
            @Override public void onActivityPaused(@NonNull Activity a) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle out) { }
            @Override public void onActivityDestroyed(@NonNull Activity a) { }
        });
    }

    /** Hidden as well as covered, so nothing shows for a moment while the lock opens. */
    private static void show(Activity a, boolean on) {
        View content = a.findViewById(android.R.id.content);
        if (content != null) content.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
    }

    /** False too when the phone has no screen lock any more: there's nothing to unlock with. */
    static boolean isLocked(Context c) {
        return !unlocked && new UserPreferences(c).isAppLockOn() && phoneHasLock(c);
    }

    static void unlock() { unlocked = true; }
    static void lock()   { unlocked = false; }

    static boolean phoneHasLock(Context c) {
        if (phoneHasLockForTest != null) return phoneHasLockForTest;
        KeyguardManager k = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        return k != null && k.isDeviceSecure();
    }

    /** Keeps amounts out of the recent apps list while the lock is on. */
    static void hideFromRecents(Activity a) {
        boolean on = new UserPreferences(a).isAppLockOn();
        if (Build.VERSION.SDK_INT >= 33) a.setRecentsScreenshotEnabled(!on);
        else if (on) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    /** Asks for the phone's fingerprint, face or PIN. */
    static void ask(FragmentActivity a, @StringRes int title, Runnable passed, Runnable stopped) {
        new BiometricPrompt(a, ContextCompat.getMainExecutor(a), new BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult r) { passed.run(); }
            @Override public void onAuthenticationError(int code, @NonNull CharSequence why) { stopped.run(); }
        }).authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle(a.getString(title))
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK | Authenticators.DEVICE_CREDENTIAL)
                .build());
    }
}
