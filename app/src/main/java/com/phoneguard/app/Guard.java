package com.phoneguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;

/** Runs the protection tasks: new-SIM alert, wrong-PIN alert, Lost-mode location, test. */
final class Guard {
    static final String EXTRA_TYPE = "task_type";
    static final String EXTRA_SUB = "task_sub";
    static final String EXTRA_REPLY = "task_reply";
    static final String EXTRA_CARRIER = "task_carrier";
    static final String EXTRA_COUNT = "task_count";
    static final String EXTRA_APP_PIN = "task_app_pin";
    static final String EXTRA_CODE = "task_code";

    static final String T_SIM_ALERT = "sim_alert";
    static final String T_WRONG_PIN = "wrong_pin";
    static final String T_LOST_TICK = "lost_tick";
    static final String T_TEST = "test";
    static final String T_RESET_CODE = "reset_code";
    static final String T_LOCATION_OFF = "location_off";
    static final String T_ADMIN_OFF = "admin_off";

    /** How long to wait for a fresh GPS fix when we have time (service or job). */
    static final long FULL_WAIT_MS = 45_000L;
    /** How long to wait when Android only gives us a few seconds. */
    static final long QUICK_WAIT_MS = 5_000L;
    /** How long the alarm from the web dashboard rings. */
    static final long ALARM_MS = 60_000L;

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

        switch (type) {
            case T_SIM_ALERT: {
                String carrier = t.getString(EXTRA_CARRIER, "unknown");
                Notifs.showNewSim(c, carrier);
                LocationGuard.turnOn(c);
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, sub, Messages.simAlert(c, carrier, l), null);
                EventLog.add(c, "New-SIM alert sent to " + n + " contact(s). " + Messages.location(l));
                email(c, "PhoneGuard ALERT: new SIM (" + carrier + ") in " + ownerName(c) + "'s phone",
                        "A NEW SIM card was put into the phone. It may be stolen.\n"
                                + "ফোনে নতুন সিম ঢোকানো হয়েছে। ফোনটি চুরি হয়ে থাকতে পারে।\n\n"
                                + "New SIM: " + carrier + "\n"
                                + "SMS alert sent to " + n + " trusted contact(s)"
                                + (n == 0 ? " (failed: maybe no SMS balance)" : "") + ".\n\n",
                        sub, l);
                Cloud.event(c, "new_sim", carrier, l);
                return;
            }
            case T_WRONG_PIN: {
                int fails = t.getInt(EXTRA_COUNT, 3);
                boolean appPin = t.getBoolean(EXTRA_APP_PIN, false);
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, -1, Messages.wrongPin(c, fails, appPin, l), null);
                EventLog.add(c, "Wrong-PIN alert sent to " + n + " contact(s).");
                String what = appPin ? "PhoneGuard PIN" : "screen lock";
                email(c, "PhoneGuard ALERT: wrong " + what + " on " + ownerName(c) + "'s phone",
                        "Someone entered a wrong " + what + " " + fails + " times.\n"
                                + (appPin ? "কেউ পরপর " + fails + " বার ভুল PhoneGuard পিন দিয়েছে।\n\n"
                                : "কেউ পরপর " + fails + " বার ভুল স্ক্রিন লক দিয়েছে।\n\n"),
                        -1, l);
                Cloud.event(c, "wrong_pin", "Wrong " + what + " " + fails + " times", l);
                return;
            }
            case T_LOST_TICK: {
                LocationGuard.turnOn(c);
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, -1, Messages.lostTick(c, l), Prefs.lostRequester(c));
                EventLog.add(c, "Lost-mode update sent to " + n + " number(s). " + Messages.location(l));
                email(c, "PhoneGuard LOST MODE: " + ownerName(c) + "'s phone",
                        "Hourly Lost-mode update. / লস্ট মোডের ঘণ্টাভিত্তিক আপডেট।\n\n", -1, l);
                Cloud.event(c, "lost_mode", "Hourly Lost-mode update", l);
                return;
            }
            case T_RESET_CODE: {
                String code = t.getString(EXTRA_CODE, "");
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, -1, Messages.resetCode(c, code, l), null);
                // Never write the code itself into the log on the phone.
                EventLog.add(c, "PIN reset code sent to " + n + " contact(s).");
                email(c, "PhoneGuard PIN reset code for " + ownerName(c) + "'s phone",
                        "Someone asked to reset the PhoneGuard PIN on this phone.\n"
                                + "কেউ এই ফোনের ফোন রক্ষা পিন রিসেট করতে চেয়েছে।\n\n"
                                + "CODE / কোড: " + code + "\n\n"
                                + "Give this code ONLY to " + ownerName(c) + " in person or on a call where you"
                                + " recognize the voice. If they did not ask for it, the phone may be stolen:"
                                + " do not share the code.\n"
                                + "শুধু মালিককে সামনাসামনি বা চেনা কণ্ঠের কলে কোডটি দিন। তিনি না চাইলে ফোনটি"
                                + " চুরি হয়ে থাকতে পারে: কোড কাউকে দেবেন না।\n\n"
                                + "The code works for 15 minutes.\n\n",
                        -1, l);
                Cloud.event(c, "pin_reset", "Someone asked for a PIN reset code", l);
                return;
            }
            case T_LOCATION_OFF: {
                Location l = LocationHelper.get(c, 0L);
                String when = new java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.US).format(new java.util.Date());
                int n = SmsHelper.sendToContacts(c, -1, Messages.locationOff(c, when, l), null);
                EventLog.add(c, "Location-off alert sent to " + n + " contact(s).");
                email(c, "PhoneGuard ALERT: Location turned OFF on " + ownerName(c) + "'s phone",
                        "Someone switched Location (GPS) off at " + when + " while the phone may be stolen.\n"
                                + "ফোন চুরির সম্ভাবনার সময় কেউ " + when + " এ লোকেশন (জিপিএস) বন্ধ করেছে।\n\n"
                                + "The last known location and the IP address below help the police.\n\n",
                        -1, l);
                Cloud.event(c, "location_off", "Location was switched off at " + when, l);
                return;
            }
            case T_ADMIN_OFF: {
                LocationGuard.turnOn(c);
                Location l = LocationHelper.get(c, Math.min(waitMs, 20_000L));
                String when = new java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.US).format(new java.util.Date());
                int n = SmsHelper.sendToContacts(c, -1, Messages.adminOff(c, when, l), null);
                EventLog.add(c, "Protection-off alert sent to " + n + " contact(s).");
                email(c, "PhoneGuard ALERT: someone is removing PhoneGuard from " + ownerName(c) + "'s phone",
                        "Someone opened Settings and turned off PhoneGuard's protection at " + when + ".\n"
                                + "If this was not the owner, the phone may be stolen and PhoneGuard may be"
                                + " uninstalled soon. Keep these details for the police.\n"
                                + "কেউ " + when + " এ সেটিংস থেকে ফোন রক্ষার সুরক্ষা বন্ধ করেছে। মালিক না হলে ফোনটি"
                                + " চুরি হয়ে থাকতে পারে এবং শীঘ্রই অ্যাপটি মুছে ফেলা হতে পারে। তথ্যগুলো পুলিশের জন্য রাখুন।\n\n",
                        -1, l);
                Cloud.event(c, "admin_off", "Someone turned off PhoneGuard's protection in Settings at " + when
                        + ". PhoneGuard may be uninstalled soon.", l);
                Cloud.sync(c, false);
                return;
            }
            case T_TEST: {
                Location l = LocationHelper.get(c, waitMs);
                int n = SmsHelper.sendToContacts(c, -1, Messages.test(c, l), null);
                EventLog.add(c, "Test alert sent to " + n + " contact(s). " + Messages.location(l));
                email(c, "PhoneGuard TEST from " + ownerName(c) + "'s phone",
                        "This is a test. If the phone is stolen, you get an email like this.\n"
                                + "এটি একটি পরীক্ষা। ফোন চুরি হলে আপনি এমন একটি ইমেইল পাবেন।\n\n", -1, l);
                Cloud.event(c, "test", "Test alert", l);
                return;
            }
            default:
                EventLog.add(c, "Unknown task: " + type);
        }
    }

    private static String ownerName(Context c) {
        String o = Prefs.owner(c).trim();
        return o.isEmpty() ? "the owner" : o;
    }

    /** Email works over mobile data or Wi-Fi, so it also reaches you when the SIM has no SMS balance. */
    private static void email(Context c, String subject, String intro, int subId, Location l) {
        if (!Prefs.mailConfigured(c)) {
            return;
        }
        String body = intro + DeviceInfo.details(c, subId, l)
                + "\n-- \nSent automatically by PhoneGuard. Do not go to the location yourself;"
                + " give these details to the police with your GD.\n";
        Mailer.queueAndSend(c, subject, body);
    }
}
