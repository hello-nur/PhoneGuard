package com.phoneguard.app;

import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Lost-mode lock: while the phone is Lost, every time someone unlocks it PhoneGuard locks it
 * again after a few seconds, so a thief who knows (or saw) the screen lock still cannot reach
 * Settings to remove PhoneGuard. The owner taps the notification and enters the PhoneGuard PIN
 * to end Lost mode on the phone (or turns it off on the website).
 */
final class LostLock {
    /** Time after an unlock to reach the PhoneGuard PIN screen. */
    static final long ENTER_PIN_MS = 10_000L;
    /** Time after leaving the PIN screen (without the right PIN) before the phone locks. */
    static final long LEAVE_MS = 3_000L;

    /** True while PhoneGuard's PIN screen or the Lost screen is in front. */
    static volatile boolean pinScreenVisible = false;

    private LostLock() {
    }

    /** Starts or stops the lock to match Lost mode. Safe to call often. */
    static void ensure(Context c) {
        if (Prefs.isLost(c) && Prefs.isSetupDone(c) && AdminHelper.isActive(c)) {
            start(c);
        } else {
            stop(c);
        }
    }

    private static void start(Context c) {
        Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        try {
            Intent i = new Intent(app, LostLockService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(i);
            } else {
                app.startService(i);
            }
        } catch (RuntimeException e) {
            // Android refused (battery saving): the next check or app start tries again.
            EventLog.add(app, "Lost-mode lock could not start now: " + e.getClass().getSimpleName());
        }
    }

    static void stop(Context c) {
        try {
            c.stopService(new Intent(c, LostLockService.class));
        } catch (RuntimeException ignored) {
            // Not running.
        }
        Notifs.cancelLost(c);
    }

    /** Locks the screen now (device admin). Returns false if Android did not allow it. */
    static boolean lockScreen(Context c) {
        try {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            if (dpm != null && AdminHelper.isActive(c)) {
                dpm.lockNow();
                return true;
            }
        } catch (RuntimeException ignored) {
            // Not allowed on this phone.
        }
        return false;
    }

    /** The owner ended Lost mode on the phone with the PhoneGuard PIN. */
    static void endByOwner(Context c) {
        final Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        Prefs.setLost(app, false, null, System.currentTimeMillis());
        stop(app);
        EventLog.add(app, "Lost mode turned off on the phone with the PhoneGuard PIN.");
        new Thread(() -> {
            Cloud.event(app, "lost_off_phone", "Lost mode was turned off on the phone with the PhoneGuard PIN.", null);
            Cloud.sync(app, false);
        }, "lost-off").start();
    }
}
