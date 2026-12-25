package com.iykeafrica.budgettracker.ui;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.iykeafrica.budgettracker.util.UserPreferences;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.FileInputStream;

/** Gives the test device a PIN, and checks the app stays covered until it's unlocked. */
@SdkSuppress(minSdkVersion = 29)
public class AppLockTest {

    private final Instrumentation device = InstrumentationRegistry.getInstrumentation();
    private final Context app = device.getTargetContext();
    private final UserPreferences prefs = new UserPreferences(app);
    private ActivityScenario<? extends Activity> screen;

    @Before public void setUp() {
        assertTrue("Only test builds may be used", app.getPackageName().endsWith(".debug"));
        prefs.saveCurrency("CAD", "$", "Canada");
    }

    @After public void tearDown() throws Exception {
        prefs.setAppLockOn(false);
        device.runOnMainSync(AppLock::unlock);
        if (screen != null) screen.close();
        shell("locksettings clear --old 1234");
    }

    @Test public void coversEveryScreenUntilUnlocked() throws Exception {
        shell("locksettings set-pin 1234");
        assertTrue(AppLock.phoneHasLock(app));
        prefs.setAppLockOn(true);
        for (Class<? extends Activity> c : java.util.Arrays.asList(MainActivity.class, ExpenseEditorActivity.class, SettingsActivity.class)) {
            device.runOnMainSync(AppLock::lock);
            Activity[] opened = {null};
            app.startActivity(new android.content.Intent(app, c).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                    | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
            waitFor(LockActivity.class, null);
            device.runOnMainSync(() -> {
                for (Stage s : new Stage[]{Stage.STARTED, Stage.PAUSED, Stage.STOPPED})
                    for (Activity a : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(s))
                        if (c.isInstance(a) && !a.isFinishing()) opened[0] = a;
            });
            assertNotNull(c.getSimpleName(), opened[0]);
            assertEquals(View.INVISIBLE, opened[0].findViewById(android.R.id.content).getVisibility());
            device.runOnMainSync(() -> { AppLock.unlock(); lockScreen().finish(); });
            waitFor(c, opened);
            assertEquals(View.VISIBLE, opened[0].findViewById(android.R.id.content).getVisibility());
        }
        device.runOnMainSync(() -> {
            for (Activity a : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) a.finish();
        });
    }

    @Test public void aPhoneWithoutAScreenLockIsNeverLockedOut() {
        assertFalse(AppLock.phoneHasLock(app));
        prefs.setAppLockOn(true);
        device.runOnMainSync(AppLock::lock);
        assertFalse(AppLock.isLocked(app));
        screen = ActivityScenario.launch(MainActivity.class);
        screen.onActivity(a -> assertEquals(View.VISIBLE, a.findViewById(android.R.id.content).getVisibility()));
    }

    private static Activity lockScreen() { return resumed(LockActivity.class); }

    private static Activity resumed(Class<?> c) {
        for (Stage s : new Stage[]{Stage.RESUMED, Stage.PAUSED})   // the system's prompt can be in front
            for (Activity a : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(s)) if (c.isInstance(a) && !a.isFinishing()) return a;
        return null;
    }

    private void waitFor(Class<?> c, Activity[] same) {
        long end = SystemClock.uptimeMillis() + 10000;
        boolean[] ok = {false};
        while (!ok[0]) {
            device.runOnMainSync(() -> { Activity a = resumed(c); ok[0] = a != null && (same == null || a == same[0]
                    && a.findViewById(android.R.id.content).getVisibility() == View.VISIBLE); });
            if (!ok[0] && SystemClock.uptimeMillis() > end) fail("Never showed " + c.getSimpleName());
            if (!ok[0]) SystemClock.sleep(50);
        }
    }

    private void shell(String command) throws Exception {
        try (FileInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(device.getUiAutomation().executeShellCommand(command))) {
            while (in.read() >= 0) { }
        }
    }
}
