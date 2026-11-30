package com.phoneguard.app;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Runs only while the phone is in Lost mode. Shows "This phone is lost" on the lock screen and
 * locks the phone again a few seconds after every unlock, unless the owner is on the PhoneGuard
 * PIN screen.
 */
public class LostLockService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long deadline = 0L;
    private boolean watching = false;

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String a = intent.getAction();
            if (Intent.ACTION_USER_PRESENT.equals(a)) {
                onUnlocked();
            } else if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                stopWatching();
            }
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!watching) {
                return;
            }
            Context c = LostLockService.this;
            if (!Prefs.isLost(c)) {
                stopWatching();
                stopSelf();
                return;
            }
            long now = SystemClock.elapsedRealtime();
            if (LostLock.pinScreenVisible) {
                deadline = Math.max(deadline, now + LostLock.LEAVE_MS);
            } else if (now >= deadline) {
                stopWatching();
                Notifs.cancelLostPrompt(c);
                if (LostLock.lockScreen(c)) {
                    EventLog.add(c, "Lost mode: the phone was unlocked, PhoneGuard locked it again.");
                }
                return;
            }
            handler.postDelayed(this, 500L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screen, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(screen, f);
            }
        } catch (RuntimeException e) {
            EventLog.add(this, "Lost-mode lock: could not watch unlocks.");
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        if (!Prefs.isLost(this) || !AdminHelper.isActive(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private void goForeground() {
        android.app.Notification n = Notifs.lost(this);
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startForeground(Notifs.ID_LOST, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
                return;
            } catch (RuntimeException e) {
                EventLog.add(this, "Lost-mode lock refused by Android: " + e.getClass().getSimpleName());
            }
        }
        try {
            startForeground(Notifs.ID_LOST, n);
        } catch (RuntimeException e) {
            EventLog.add(this, "Lost-mode lock failed: " + e.getClass().getSimpleName());
        }
    }

    private void onUnlocked() {
        if (!Prefs.isLost(this)) {
            stopSelf();
            return;
        }
        Notifs.showLostPrompt(this);
        deadline = SystemClock.elapsedRealtime() + LostLock.ENTER_PIN_MS;
        if (!watching) {
            watching = true;
            handler.post(tick);
        }
        if (Prefs.allowLostUnlockReport(this)) {
            final Context app = getApplicationContext();
            new Thread(() -> {
                Location l = LocationHelper.get(app, 0L);
                Cloud.event(app, "lost_unlock", "Someone unlocked the phone while it is in Lost mode."
                        + " PhoneGuard locked it again.", l);
            }, "lost-unlock").start();
        }
    }

    private void stopWatching() {
        watching = false;
        handler.removeCallbacks(tick);
    }

    @Override
    public void onDestroy() {
        stopWatching();
        try {
            unregisterReceiver(screen);
        } catch (RuntimeException ignored) {
            // Not registered.
        }
        Notifs.cancelLost(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
