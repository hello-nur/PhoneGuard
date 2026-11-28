package com.phoneguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;

/** Runs the protection tasks: alerts, location replies, alarm. */
final class Guard {
    static final String EXTRA_TYPE = "task_type";
    static final String EXTRA_SUB = "task_sub";
    static final String EXTRA_REPLY = "task_reply";
    static final String EXTRA_CARRIER = "task_carrier";
    static final String EXTRA_COUNT = "task_count";

    static final String T_SIM_ALERT = "sim_alert";
    static final String T_LOCATE = "locate";
    static final String T_ALARM = "alarm";
    static final String T_WRONG_PIN = "wrong_pin";
    static final String T_LOST_TICK = "lost_tick";
    static final String T_TEST = "test";

    /** How long to wait for a fresh GPS fix when we have time (service or job). */
    static final long FULL_WAIT_MS = 45_000L;
    /** How long to wait when Android only gives us a few seconds. */
    static final long QUICK_WAIT_MS = 5_000L;
    static final long ALARM_MS = 60_000L;
    private static final long QUICK_ALARM_MS = 8_000L;

    private Guard() {
    }

    static Bundle task(String type, int subId, String replyTo) {
        Bundle b = new Bundle();
        b.putString(EXTRA_TYPE, type);
        b.putInt(EXTRA_SUB, subId);
        if (replyTo != null) {
            b.putString(EXTRA_REPLY, replyTo);
        }
        return b;
    }

    /**
     * Starts a task from a receiver or a screen. It runs in the foreground service when Android
     * allows that (more time, fresh GPS). Otherwise it runs at once with a short wait.
     * pendingResult (from goAsync) may be null; it is always finished exactly once.
     */
    static void dispatch(Context context, Bundle task, BroadcastReceiver.PendingResult pendingResult) {
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        boolean started = false;
        if (GuardService.canRun(app, task.getString(EXTRA_TYPE))) {
            try {
                Intent i = new Intent(app, GuardService.class);
                i.putExtras(task);
                if (Build.VERSION.SDK_INT >= 26) {
                    app.startForegroundService(i);
                } else {
                    app.startService(i);
                }
                started = true;
            } catch (Exception e) {
                // Android did not allow a foreground service right now; use the quick way.
                started = false;
            }
        }
        if (started) {
            if (pendingResult != null) {
                pendingResult.finish();
            }
            return;
        }
        new Thread(() -> {
            try {
                execute(app, task, QUICK_WAIT_MS);
            } catch (Throwable t) {
                EventLog.add(app, "Task error: " + t.getClass().getSimpleName());
            } finally {
                if (pendingResult != null) {
                    pendingResult.finish();
                }
            }
        }, "guard-quick").start();
    }

    /** Does the work. Blocks, so never call it on the main thread. */
    static void execute(Context c, Bundle t, long waitMs) {
        String type = t.getString(EXTRA_TYPE, "");
        int sub = t.getInt(EXTRA_SUB, -1);
        String reply = t.getString(EXTRA_REPLY);

        switch (type) {
            case T_ALARM: {
                if (reply != null) {
                    SmsHelper.send(c, sub, reply, Messages.alarmStarted(c));
                }
                EventLog.add(c, "Alarm ringing.");
                Alarm.play(c, waitMs >= FULL_WAIT_MS ? ALARM_MS : QUICK_ALARM_MS);
                return;
            }
            case T_LOCATE: {
                Location l = LocationHelper.get(c, waitMs);
                if (reply != null) {
                    SmsHelper.send(c, sub, reply, Messages.locate(c, l));
                }
                EventLog.add(c, "Location sent. " + Messages.location(l));
                return;
            }
            case T_SIM_ALERT: {
                String carrier = t.getString(EXTRA_CARRIER, "unknown");
                Notifs.showNewSim(c, carrier);
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, sub, Messages.simAlert(c, carrier, l), null);
                EventLog.add(c, "New-SIM alert sent to " + n + " contact(s). " + Messages.location(l));
                return;
            }
            case T_WRONG_PIN: {
                int fails = t.getInt(EXTRA_COUNT, 3);
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, -1, Messages.wrongPin(c, fails, l), null);
                EventLog.add(c, "Wrong screen-lock alert sent to " + n + " contact(s).");
                return;
            }
            case T_LOST_TICK: {
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, -1, Messages.lostTick(c, l), Prefs.lostRequester(c));
                EventLog.add(c, "Lost-mode update sent to " + n + " number(s). " + Messages.location(l));
                return;
            }
            case T_TEST: {
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, -1, Messages.test(c, l), null);
                EventLog.add(c, "Test alert sent to " + n + " contact(s). " + Messages.location(l));
                return;
            }
            default:
                EventLog.add(c, "Unknown task: " + type);
        }
    }
}
