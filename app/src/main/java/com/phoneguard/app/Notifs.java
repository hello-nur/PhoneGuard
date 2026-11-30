package com.phoneguard.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

final class Notifs {
    static final String CH_GUARD = "guard";
    static final String CH_ALERT = "alerts";
    static final int ID_GUARD = 1;
    static final int ID_NEW_SIM = 2;
    static final int ID_ALARM = 3;
    static final int ID_LOST = 4;
    static final int ID_LOST_PROMPT = 5;

    private Notifs() {
    }

    static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        nm.createNotificationChannel(new NotificationChannel(CH_GUARD,
                c.getString(R.string.channel_guard), NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(CH_ALERT,
                c.getString(R.string.channel_alert), NotificationManager.IMPORTANCE_HIGH));
    }

    @SuppressWarnings("deprecation")
    private static Notification.Builder builder(Context c, String channel) {
        ensureChannels(c);
        if (Build.VERSION.SDK_INT >= 26) {
            return new Notification.Builder(c, channel);
        }
        return new Notification.Builder(c);
    }

    static Notification guard(Context c) {
        return builder(c, CH_GUARD)
                .setSmallIcon(R.drawable.ic_stat_shield)
                .setContentTitle(c.getString(R.string.app_name))
                .setContentText(c.getString(R.string.notif_working))
                .setOngoing(true)
                .build();
    }

    static void showNewSim(Context c, String carrier) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        Intent open = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 1, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat_shield)
                .setContentTitle(c.getString(R.string.notif_new_sim_title))
                .setContentText(c.getString(R.string.notif_new_sim_text, carrier))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(ID_NEW_SIM, n);
        } catch (RuntimeException ignored) {
            // Notifications are optional.
        }
    }

    /** "Alarm ringing, tap to stop": opens StopAlarmActivity, which asks for the PhoneGuard PIN. */
    static void showAlarm(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        Intent open = new Intent(c, StopAlarmActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 3, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat_shield)
                .setContentTitle(c.getString(R.string.alarm_notif_title))
                .setContentText(c.getString(R.string.alarm_notif_text))
                .setContentIntent(pi)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .build();
        try {
            nm.notify(ID_ALARM, n);
        } catch (RuntimeException ignored) {
            // Notifications are optional.
        }
    }

    static void cancelAlarm(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.cancel(ID_ALARM);
        }
    }

    /** Shown on the lock screen while the phone is Lost (the Lost-mode lock's notification). */
    static Notification lost(Context c) {
        java.util.List<String> contacts = Prefs.contacts(c);
        String text = contacts.isEmpty() ? c.getString(R.string.notif_lost_text_plain)
                : c.getString(R.string.notif_lost_text, contacts.get(0));
        Notification.Builder b = builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat_shield)
                .setContentTitle(c.getString(R.string.notif_lost_title))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC);
        return b.build();
    }

    /** "Owner? Enter your PhoneGuard PIN" right after the lost phone is unlocked. */
    @SuppressWarnings("deprecation")
    static void showLostPrompt(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        Intent open = new Intent(c, LostActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 5, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat_shield)
                .setContentTitle(c.getString(R.string.notif_lost_prompt_title))
                .setContentText(c.getString(R.string.notif_lost_prompt_text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_HIGH);
        if (Build.VERSION.SDK_INT >= 26) {
            b.setTimeoutAfter(LostLock.ENTER_PIN_MS + 2_000L);
        }
        try {
            nm.notify(ID_LOST_PROMPT, b.build());
        } catch (RuntimeException ignored) {
            // Notifications are optional.
        }
    }

    static void cancelLostPrompt(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.cancel(ID_LOST_PROMPT);
        }
    }

    static void cancelLost(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.cancel(ID_LOST_PROMPT);
            nm.cancel(ID_LOST);
        }
    }
}
