package com.phoneguard.app;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;

/**
 * Foreground service that gives a task enough time to get a fresh GPS fix or ring the alarm.
 * It stops itself when the last task ends.
 */
public class GuardService extends Service {
    private final Object lock = new Object();
    private int running = 0;
    private int lastStartId = 0;

    /**
     * True when this service can safely become a foreground service for the task. Location tasks
     * need the location permission and location turned on, or Android would stop the app.
     */
    static boolean canRun(Context c, String type) {
        if (Guard.T_ALARM.equals(type)) {
            return true;
        }
        return LocationHelper.hasPermission(c) && LocationHelper.isEnabled(c);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final Bundle task = intent != null ? intent.getExtras() : null;
        String type = task != null ? task.getString(Guard.EXTRA_TYPE) : null;
        goForeground(type);
        synchronized (lock) {
            running++;
            lastStartId = startId;
        }
        final Context app = getApplicationContext();
        new Thread(() -> {
            try {
                if (task != null) {
                    Guard.execute(app, task, Guard.FULL_WAIT_MS);
                }
            } catch (Throwable t) {
                EventLog.add(app, "Task error: " + t.getClass().getSimpleName());
            } finally {
                finishOne();
            }
        }, "guard-task").start();
        return START_NOT_STICKY;
    }

    private void finishOne() {
        synchronized (lock) {
            running--;
            if (running <= 0) {
                running = 0;
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf(lastStartId);
            }
        }
    }

    private void goForeground(String type) {
        Notification n = Notifs.guard(this);
        if (Build.VERSION.SDK_INT >= 29) {
            int wanted = Guard.T_ALARM.equals(type)
                    ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    : ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
            try {
                startForeground(Notifs.ID_GUARD, n, wanted);
                return;
            } catch (RuntimeException e) {
                EventLog.add(this, "Foreground start (type " + wanted + ") refused: "
                        + e.getClass().getSimpleName());
            }
            try {
                startForeground(Notifs.ID_GUARD, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
                return;
            } catch (RuntimeException e) {
                EventLog.add(this, "Foreground start refused again: " + e.getClass().getSimpleName());
            }
        }
        try {
            startForeground(Notifs.ID_GUARD, n);
        } catch (RuntimeException e) {
            EventLog.add(this, "Foreground start failed: " + e.getClass().getSimpleName());
        }
    }
}
