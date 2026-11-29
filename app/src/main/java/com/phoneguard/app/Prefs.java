package com.phoneguard.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * All saved settings. They live in device-protected storage, so the app can still
 * read them right after a restart, before anyone unlocks the phone.
 */
final class Prefs {
    private static final String FILE = "guard_settings";

    private static final String K_SETUP = "setup_done";
    private static final String K_OWNER = "owner_name";
    private static final String K_CONTACTS = "contacts";
    private static final String K_PIN_HASH = "pin_hash";
    private static final String K_IMEI1 = "imei1";
    private static final String K_IMEI2 = "imei2";
    private static final String K_KNOWN_SIMS = "known_sims";
    private static final String K_ALERTED_SIMS = "alerted_sims";
    private static final String K_PENDING_SIM = "pending_new_sim";
    private static final String K_LOST = "lost_mode";
    private static final String K_LOST_REQUESTER = "lost_requester";
    private static final String K_LOST_LAST = "lost_last_sent";
    private static final String K_LOST_TICKS = "lost_ticks";
    private static final String K_WRONG_PIN_LAST = "wrong_pin_last";
    private static final String K_MAIL_USER = "mail_user";
    private static final String K_MAIL_PASS = "mail_pass";
    private static final String K_MAIL_TO = "mail_to";
    private static final String K_MAIL_PENDING = "mail_pending";

    private Prefs() {
    }

    static Context deviceContext(Context c) {
        Context app = c.getApplicationContext();
        if (app == null) {
            app = c;
        }
        return app.createDeviceProtectedStorageContext();
    }

    private static SharedPreferences sp(Context c) {
        return deviceContext(c).getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ---- Setup ----

    static boolean isSetupDone(Context c) {
        SharedPreferences p = sp(c);
        return p.getBoolean(K_SETUP, false) && p.contains(K_PIN_HASH) && !contacts(c).isEmpty();
    }

    static String owner(Context c) {
        return sp(c).getString(K_OWNER, "");
    }

    static String imei1(Context c) {
        return sp(c).getString(K_IMEI1, "");
    }

    static String imei2(Context c) {
        return sp(c).getString(K_IMEI2, "");
    }

    static List<String> contacts(Context c) {
        List<String> out = new ArrayList<>();
        String raw = sp(c).getString(K_CONTACTS, "");
        if (raw == null) {
            return out;
        }
        for (String s : raw.split("\n")) {
            String t = s.trim();
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    /** newPin may be null to keep the PIN that is already saved. */
    static void saveSetup(Context c, String owner, List<String> contacts, String newPin,
                          String imei1, String imei2) {
        SharedPreferences.Editor e = sp(c).edit();
        e.putString(K_OWNER, owner);
        e.putString(K_CONTACTS, TextUtils.join("\n", contacts));
        e.putString(K_IMEI1, imei1);
        e.putString(K_IMEI2, imei2);
        if (newPin != null) {
            e.putString(K_PIN_HASH, hash(newPin));
        }
        e.putBoolean(K_SETUP, true);
        e.commit();
    }

    static boolean checkPin(Context c, String pin) {
        if (pin == null) {
            return false;
        }
        String saved = sp(c).getString(K_PIN_HASH, null);
        return saved != null && saved.equals(hash(pin.trim()));
    }

    private static String hash(String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(("phoneguard:" + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- SIM cards ----

    static Set<String> knownSims(Context c) {
        return splitSet(sp(c).getString(K_KNOWN_SIMS, ""));
    }

    static Set<String> alertedSims(Context c) {
        return splitSet(sp(c).getString(K_ALERTED_SIMS, ""));
    }

    /** Remembers the given SIMs as the owner's own and clears any alert state. */
    static void trustSims(Context c, Collection<String> ids) {
        sp(c).edit()
                .putString(K_KNOWN_SIMS, TextUtils.join(",", ids))
                .putString(K_ALERTED_SIMS, "")
                .remove(K_PENDING_SIM)
                .putBoolean(K_LOST, false)
                .remove(K_LOST_REQUESTER)
                .putInt(K_LOST_TICKS, 0)
                .commit();
    }

    /** Called when a new SIM is found: remembers it was alerted and turns on Lost mode. */
    static void markNewSim(Context c, String subId, String carrier, long now) {
        Set<String> alerted = alertedSims(c);
        alerted.add(subId);
        sp(c).edit()
                .putString(K_ALERTED_SIMS, TextUtils.join(",", alerted))
                .putString(K_PENDING_SIM, carrier)
                .putBoolean(K_LOST, true)
                .putLong(K_LOST_LAST, now)
                .putInt(K_LOST_TICKS, 0)
                .commit();
    }

    static String pendingNewSim(Context c) {
        return sp(c).getString(K_PENDING_SIM, null);
    }

    // ---- Lost mode ----

    static boolean isLost(Context c) {
        return sp(c).getBoolean(K_LOST, false);
    }

    static String lostRequester(Context c) {
        return sp(c).getString(K_LOST_REQUESTER, null);
    }

    static long lostLastSent(Context c) {
        return sp(c).getLong(K_LOST_LAST, 0L);
    }

    static int lostTicks(Context c) {
        return sp(c).getInt(K_LOST_TICKS, 0);
    }

    static void setLost(Context c, boolean on, String requester, long now) {
        SharedPreferences.Editor e = sp(c).edit();
        e.putBoolean(K_LOST, on);
        e.putInt(K_LOST_TICKS, 0);
        e.putLong(K_LOST_LAST, now);
        if (on && requester != null) {
            e.putString(K_LOST_REQUESTER, requester);
        }
        if (!on) {
            e.remove(K_LOST_REQUESTER);
        }
        e.commit();
    }

    static void recordLostTick(Context c, long now) {
        sp(c).edit()
                .putLong(K_LOST_LAST, now)
                .putInt(K_LOST_TICKS, lostTicks(c) + 1)
                .commit();
    }

    // ---- Email alerts ----

    static boolean mailConfigured(Context c) {
        return !mailUser(c).isEmpty() && !mailPass(c).isEmpty();
    }

    static String mailUser(Context c) {
        return sp(c).getString(K_MAIL_USER, "");
    }

    static String mailPass(Context c) {
        return sp(c).getString(K_MAIL_PASS, "");
    }

    /** Who gets the alert emails. If nobody is set, the Gmail account itself. */
    static List<String> mailTo(Context c) {
        List<String> to = Mailer.splitAddresses(sp(c).getString(K_MAIL_TO, ""));
        if (to.isEmpty() && !mailUser(c).isEmpty()) {
            to.add(mailUser(c));
        }
        return to;
    }

    static String mailToRaw(Context c) {
        return sp(c).getString(K_MAIL_TO, "");
    }

    /** Empty user turns email alerts off. */
    static void saveMail(Context c, String user, String pass, String to) {
        sp(c).edit()
                .putString(K_MAIL_USER, user)
                .putString(K_MAIL_PASS, pass)
                .putString(K_MAIL_TO, to)
                .commit();
    }

    static String pendingMail(Context c) {
        return sp(c).getString(K_MAIL_PENDING, "[]");
    }

    static void setPendingMail(Context c, String json) {
        sp(c).edit().putString(K_MAIL_PENDING, json).commit();
    }

    // ---- Rate limits ----

    static long wrongPinLast(Context c) {
        return sp(c).getLong(K_WRONG_PIN_LAST, 0L);
    }

    static void setWrongPinLast(Context c, long now) {
        sp(c).edit().putLong(K_WRONG_PIN_LAST, now).commit();
    }


    private static Set<String> splitSet(String raw) {
        Set<String> out = new LinkedHashSet<>();
        if (raw == null) {
            return out;
        }
        for (String s : raw.split(",")) {
            String t = s.trim();
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }
}
