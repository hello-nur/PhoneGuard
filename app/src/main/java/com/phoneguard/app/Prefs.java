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
    private static final String K_MAIL_TO = "mail_to";
    private static final String K_MAIL_PENDING = "mail_pending";
    private static final String K_RELAY_URL = "relay_url";
    private static final String K_RELAY_KEY = "relay_key";
    private static final String K_PIN_LEN = "pin_len";
    private static final String K_APP_FAILS = "app_pin_fails";
    private static final String K_APP_WAIT = "app_pin_wait";
    private static final String K_RESET_HASH = "reset_hash";
    private static final String K_RESET_EXPIRES = "reset_expires";
    private static final String K_RESET_TRIES = "reset_tries";
    private static final String K_RESET_SENT = "reset_sent_times";
    private static final String K_CLOUD_URL = "cloud_url";
    private static final String K_API_DEFAULT = "api_default_url";
    private static final String K_LOC_OFF_ALERTED = "location_off_alerted";
    private static final String K_CLOUD_TOKEN = "cloud_token";
    private static final String K_CLOUD_EMAIL = "cloud_email";
    private static final String K_CLOUD_DEVICE = "cloud_device";
    private static final String K_CLOUD_LAST = "cloud_last_sync";
    private static final String K_CLOUD_ERROR = "cloud_error";
    private static final String K_CLOUD_DONE = "cloud_done_cmds";
    private static final String K_CLOUD_EVENTS = "cloud_pending_events";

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
            e.putInt(K_PIN_LEN, newPin.length());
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

    // ---- Lost-mode lock and protection-off alert ----

    private static final String K_ADMIN_OFF_LAST = "admin_off_last";
    private static final String K_OWNER_REMOVING_UNTIL = "owner_removing_until";
    private static final String K_LOST_UNLOCK_LAST = "lost_unlock_last";

    /** Protection-off alerts are sent at most once every 10 minutes. */
    static synchronized boolean allowAdminOffAlert(Context c) {
        long now = System.currentTimeMillis();
        long last = sp(c).getLong(K_ADMIN_OFF_LAST, 0L);
        if (now - last < 10L * 60L * 1000L && now >= last) {
            return false;
        }
        sp(c).edit().putLong(K_ADMIN_OFF_LAST, now).commit();
        return true;
    }

    /** The owner is removing PhoneGuard from inside the app (with the PIN): no alert for that. */
    static void setOwnerRemoving(Context c, long until) {
        sp(c).edit().putLong(K_OWNER_REMOVING_UNTIL, until).commit();
    }

    static boolean ownerRemoving(Context c) {
        return System.currentTimeMillis() < sp(c).getLong(K_OWNER_REMOVING_UNTIL, 0L);
    }

    /** "Someone unlocked the lost phone" goes to the website at most once every 15 minutes. */
    static synchronized boolean allowLostUnlockReport(Context c) {
        long now = System.currentTimeMillis();
        long last = sp(c).getLong(K_LOST_UNLOCK_LAST, 0L);
        if (now - last < 15L * 60L * 1000L && now >= last) {
            return false;
        }
        sp(c).edit().putLong(K_LOST_UNLOCK_LAST, now).commit();
        return true;
    }

    // ---- Email alerts ----

    /** Email alerts are on when at least one address is set. */
    static boolean mailConfigured(Context c) {
        return !mailTo(c).isEmpty();
    }

    static List<String> mailTo(Context c) {
        return Mailer.splitAddresses(sp(c).getString(K_MAIL_TO, ""));
    }

    static String mailToRaw(Context c) {
        return sp(c).getString(K_MAIL_TO, "");
    }

    static void saveMailTo(Context c, String to) {
        sp(c).edit().putString(K_MAIL_TO, to).commit();
    }

    static String relayUrl(Context c) {
        return sp(c).getString(K_RELAY_URL, "");
    }

    static String relayKey(Context c) {
        return sp(c).getString(K_RELAY_KEY, "");
    }

    static void saveRelay(Context c, String url, String key) {
        sp(c).edit().putString(K_RELAY_URL, url).putString(K_RELAY_KEY, key).commit();
    }

    // ---- Web dashboard (PhoneGuard Admin) ----

    /** The server address published in config.json, shown as a suggestion. */
    static String defaultApiUrl(Context c) {
        return sp(c).getString(K_API_DEFAULT, "");
    }

    static void saveDefaultApiUrl(Context c, String url) {
        sp(c).edit().putString(K_API_DEFAULT, url).commit();
    }

    static String cloudUrl(Context c) {
        return sp(c).getString(K_CLOUD_URL, "");
    }

    static String cloudToken(Context c) {
        return sp(c).getString(K_CLOUD_TOKEN, "");
    }

    static String cloudEmail(Context c) {
        return sp(c).getString(K_CLOUD_EMAIL, "");
    }

    static String cloudDevice(Context c) {
        return sp(c).getString(K_CLOUD_DEVICE, "");
    }

    static boolean cloudConnected(Context c) {
        return !cloudToken(c).isEmpty() && !cloudDevice(c).isEmpty() && !cloudUrl(c).isEmpty();
    }

    static void saveCloudLogin(Context c, String url, String email, String token) {
        sp(c).edit().putString(K_CLOUD_URL, url).putString(K_CLOUD_EMAIL, email)
                .putString(K_CLOUD_TOKEN, token).commit();
    }

    static void saveCloudDevice(Context c, String id) {
        sp(c).edit().putString(K_CLOUD_DEVICE, id).commit();
    }

    static void saveCloudUrl(Context c, String url) {
        sp(c).edit().putString(K_CLOUD_URL, url).commit();
    }

    /** Forgets the login (the phone id is kept, so connecting again updates the same phone). */
    static void clearCloudLogin(Context c) {
        sp(c).edit().remove(K_CLOUD_TOKEN).remove(K_CLOUD_EVENTS).commit();
    }

    static long cloudLastSync(Context c) {
        return sp(c).getLong(K_CLOUD_LAST, 0L);
    }

    static String cloudError(Context c) {
        return sp(c).getString(K_CLOUD_ERROR, "");
    }

    static void setCloudResult(Context c, long when, String error) {
        SharedPreferences.Editor e = sp(c).edit().putString(K_CLOUD_ERROR, error == null ? "" : error);
        if (error == null) {
            e.putLong(K_CLOUD_LAST, when);
        }
        e.commit();
    }

    static String cloudDoneCommands(Context c) {
        return sp(c).getString(K_CLOUD_DONE, "");
    }

    static void setCloudDoneCommands(Context c, String csv) {
        sp(c).edit().putString(K_CLOUD_DONE, csv).commit();
    }

    static String cloudPendingEvents(Context c) {
        return sp(c).getString(K_CLOUD_EVENTS, "[]");
    }

    static void setCloudPendingEvents(Context c, String json) {
        sp(c).edit().putString(K_CLOUD_EVENTS, json).commit();
    }

    /** Applies a PIN chosen on the website (only its hash travels). */
    static void setPinHash(Context c, String pinHash, int len) {
        sp(c).edit().putString(K_PIN_HASH, pinHash).putInt(K_PIN_LEN, len)
                .putInt(K_APP_FAILS, 0).putLong(K_APP_WAIT, 0L).commit();
    }

    static boolean locationOffAlerted(Context c) {
        return sp(c).getBoolean(K_LOC_OFF_ALERTED, false);
    }

    static void setLocationOffAlerted(Context c, boolean v) {
        sp(c).edit().putBoolean(K_LOC_OFF_ALERTED, v).commit();
    }

    // ---- App lock ----

    /** Replaces the PIN (after a successful reset) and clears the wrong-PIN counters. */
    static void setPin(Context c, String pin) {
        sp(c).edit()
                .putString(K_PIN_HASH, hash(pin))
                .putInt(K_PIN_LEN, pin.length())
                .putInt(K_APP_FAILS, 0)
                .putLong(K_APP_WAIT, 0L)
                .commit();
    }

    // ---- Forgot PIN: one-time code sent to the trusted contacts ----

    /** Saves a new reset code (only its hash) valid until expiresAt, and records when it was sent. */
    static void saveResetCode(Context c, String code, long now, long expiresAt) {
        List<String> sent = new ArrayList<>();
        for (String t : sp(c).getString(K_RESET_SENT, "").split(",")) {
            try {
                long v = Long.parseLong(t.trim());
                if (now - v < 24L * 60L * 60L * 1000L) {
                    sent.add(String.valueOf(v));
                }
            } catch (NumberFormatException ignored) {
                // Skip.
            }
        }
        sent.add(String.valueOf(now));
        sp(c).edit()
                .putString(K_RESET_HASH, hash("reset:" + code))
                .putLong(K_RESET_EXPIRES, expiresAt)
                .putInt(K_RESET_TRIES, 0)
                .putString(K_RESET_SENT, TextUtils.join(",", sent))
                .commit();
    }

    /** Times (ms) at which reset codes were sent in the last 24 hours. */
    static List<Long> resetSentTimes(Context c, long now) {
        List<Long> out = new ArrayList<>();
        for (String t : sp(c).getString(K_RESET_SENT, "").split(",")) {
            try {
                long v = Long.parseLong(t.trim());
                if (now - v < 24L * 60L * 60L * 1000L) {
                    out.add(v);
                }
            } catch (NumberFormatException ignored) {
                // Skip.
            }
        }
        return out;
    }

    static boolean hasActiveResetCode(Context c, long now) {
        SharedPreferences p = sp(c);
        return p.contains(K_RESET_HASH) && now < p.getLong(K_RESET_EXPIRES, 0L)
                && p.getInt(K_RESET_TRIES, 0) < 5;
    }

    /** Returns 1 when right (the code is used up), 0 when wrong, -1 when no valid code is left. */
    static int checkResetCode(Context c, String code, long now) {
        if (!hasActiveResetCode(c, now)) {
            clearResetCode(c);
            return -1;
        }
        SharedPreferences p = sp(c);
        if (hash("reset:" + code.trim()).equals(p.getString(K_RESET_HASH, ""))) {
            clearResetCode(c);
            return 1;
        }
        int tries = p.getInt(K_RESET_TRIES, 0) + 1;
        p.edit().putInt(K_RESET_TRIES, tries).commit();
        if (tries >= 5) {
            clearResetCode(c);
            return -1;
        }
        return 0;
    }

    static void clearResetCode(Context c) {
        sp(c).edit().remove(K_RESET_HASH).remove(K_RESET_EXPIRES).remove(K_RESET_TRIES).commit();
    }

    static int pinLength(Context c) {
        return sp(c).getInt(K_PIN_LEN, 0);
    }

    static int addAppPinFail(Context c) {
        int n = sp(c).getInt(K_APP_FAILS, 0) + 1;
        sp(c).edit().putInt(K_APP_FAILS, n).commit();
        return n;
    }

    static void resetAppPinFails(Context c) {
        sp(c).edit().putInt(K_APP_FAILS, 0).putLong(K_APP_WAIT, 0L).commit();
    }

    static long appPinWaitUntil(Context c) {
        return sp(c).getLong(K_APP_WAIT, 0L);
    }

    static void setAppPinWaitUntil(Context c, long elapsedRealtime) {
        sp(c).edit().putLong(K_APP_WAIT, elapsedRealtime).commit();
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
