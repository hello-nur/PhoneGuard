package com.phoneguard.app;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * Keeps PhoneGuard locked with the owner's PIN. The app locks when it starts and whenever it
 * has been in the background for more than a minute, so a person who unlocks the phone still
 * cannot open PhoneGuard, change the contacts, or turn the protection off.
 */
public class AppLock extends Application implements Application.ActivityLifecycleCallbacks {
    private static final long RELOCK_AFTER_MS = 60_000L;

    private static boolean unlocked = false;
    private static long backgroundSince = 0L;
    private int started = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
        // Notice right away when Location is switched off while the app is running.
        android.content.IntentFilter f = new android.content.IntentFilter(
                android.location.LocationManager.PROVIDERS_CHANGED_ACTION);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(new LocationStateReceiver(), f, android.content.Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(new LocationStateReceiver(), f);
            }
        } catch (RuntimeException ignored) {
            // The 15-minute check still covers it.
        }
    }

    /** True when the PIN screen must be shown before PhoneGuard can be used. */
    static boolean isLocked(Context c) {
        return Prefs.isSetupDone(c) && !unlocked;
    }

    static void unlock() {
        unlocked = true;
    }

    static void lockNow() {
        unlocked = false;
    }

    /** Call from onResume of every protected screen. */
    static void guard(Activity a) {
        if (isLocked(a)) {
            Intent i = new Intent(a, LockActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
            a.startActivity(i);
            a.overridePendingTransition(0, 0);
        }
    }

    @Override
    public void onActivityStarted(Activity activity) {
        if (started == 0 && backgroundSince > 0
                && SystemClock.elapsedRealtime() - backgroundSince > RELOCK_AFTER_MS) {
            unlocked = false;
        }
        started++;
    }

    @Override
    public void onActivityStopped(Activity activity) {
        started = Math.max(0, started - 1);
        if (started == 0) {
            backgroundSince = SystemClock.elapsedRealtime();
        }
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
    }

    @Override
    public void onActivityResumed(Activity activity) {
    }

    @Override
    public void onActivityPaused(Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
    }
}
