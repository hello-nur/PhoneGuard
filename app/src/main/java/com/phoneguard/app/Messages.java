package com.phoneguard.app;

import android.content.Context;
import android.location.Location;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Text of the SMS messages. They are in plain English letters on purpose: Bangla letters make
 * an SMS three times as long, which costs more and may not arrive on old phones.
 */
final class Messages {
    private Messages() {
    }

    static String location(Location l) {
        if (l == null) {
            return "Location: not available (GPS off or no permission).";
        }
        String time = new SimpleDateFormat("dd MMM HH:mm", Locale.US).format(new Date(l.getTime()));
        long acc = l.hasAccuracy() ? Math.round(l.getAccuracy()) : 0L;
        return String.format(Locale.US, "Location: https://maps.google.com/?q=%.6f,%.6f (about %dm, %s)",
                l.getLatitude(), l.getLongitude(), acc, time);
    }

    private static String owner(Context c) {
        String o = Prefs.owner(c).trim();
        return o.isEmpty() ? "the owner" : o;
    }

    private static String device() {
        return Build.MANUFACTURER + " " + Build.MODEL;
    }

    private static String imei(Context c) {
        String a = Prefs.imei1(c).trim();
        String b = Prefs.imei2(c).trim();
        if (a.isEmpty() && b.isEmpty()) {
            return "";
        }
        if (b.isEmpty()) {
            return " IMEI: " + a + ".";
        }
        if (a.isEmpty()) {
            return " IMEI: " + b + ".";
        }
        return " IMEI: " + a + " / " + b + ".";
    }

    static String simAlert(Context c, String carrier, Location l) {
        return "PhoneGuard ALERT: a NEW SIM (" + carrier + ") is in " + owner(c) + "'s phone ("
                + device() + "). This SMS was sent from that new SIM, so the sender number is the"
                + " SIM now in the phone. " + location(l) + imei(c);
    }


    static String lostTick(Context c, Location l) {
        return "PhoneGuard LOST MODE: " + owner(c) + "'s phone. " + location(l) + imei(c);
    }

    static String wrongPin(Context c, int fails, boolean appPin, Location l) {
        String what = appPin ? "PhoneGuard PIN" : "screen lock";
        return "PhoneGuard ALERT: someone entered a wrong " + what + " " + fails + " times on "
                + owner(c) + "'s phone. " + location(l);
    }

    static String test(Context c, Location l) {
        return "PhoneGuard TEST from " + owner(c) + "'s phone. You are a trusted contact."
                + " If the phone is stolen you will get alerts like this. " + location(l);
    }

    static String resetCode(Context c, String code, Location l) {
        return "PhoneGuard: someone asked to reset the PIN on " + owner(c) + "'s phone. Code: " + code
                + " (15 min). Give it ONLY to " + owner(c) + " in person or on a call you trust."
                + " If they did not ask, the phone may be stolen. " + location(l);
    }

    static String adminOff(Context c, String when, Location l) {
        return "PhoneGuard ALERT: someone turned off PhoneGuard's protection on " + owner(c)
                + "'s phone at " + when + ". It may be stolen and PhoneGuard removed soon. "
                + location(l) + imei(c);
    }

    static String locationOff(Context c, String when, Location l) {
        return "PhoneGuard ALERT: Location (GPS) was turned OFF on " + owner(c) + "'s phone at " + when
                + ". Last known " + location(l) + imei(c);
    }
}
