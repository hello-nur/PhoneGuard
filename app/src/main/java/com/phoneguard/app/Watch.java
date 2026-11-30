package com.phoneguard.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Watches the SIM cards and decides when Lost-mode updates are due. */
final class Watch {
    private static final Object LOCK = new Object();
    private static final long LOST_INTERVAL_MS = 55L * 60L * 1000L;
    private static final int LOST_MAX_TICKS = 72;
    private static final long WRONG_PIN_GAP_MS = 10L * 60L * 1000L;

    static final class Sim {
        int subId;
        int slot;
        String carrier;
    }

    private Watch() {
    }

    static boolean hasPhonePermission(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                == PackageManager.PERMISSION_GRANTED;
    }

    static List<Sim> activeSims(Context c) {
        List<Sim> out = new ArrayList<>();
        if (!hasPhonePermission(c)) {
            return out;
        }
        try {
            SubscriptionManager sm = c.getSystemService(SubscriptionManager.class);
            if (sm == null) {
                return out;
            }
            List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list == null) {
                return out;
            }
            for (SubscriptionInfo i : list) {
                Sim s = new Sim();
                s.subId = i.getSubscriptionId();
                s.slot = i.getSimSlotIndex();
                CharSequence name = i.getCarrierName();
                if (name == null || name.length() == 0) {
                    name = i.getDisplayName();
                }
                s.carrier = name == null ? "unknown" : name.toString();
                out.add(s);
            }
        } catch (RuntimeException e) {
            // SecurityException or a phone-maker bug: treat as no SIM information.
        }
        return out;
    }

    /** Saves the SIMs in the phone right now as the owner's own. Returns how many were saved. */
    static int trustCurrentSims(Context c) {
        synchronized (LOCK) {
            Set<String> ids = new LinkedHashSet<>();
            for (Sim s : activeSims(c)) {
                ids.add(String.valueOf(s.subId));
            }
            if (ids.isEmpty()) {
                return 0;
            }
            Prefs.trustSims(c, ids);
            EventLog.add(c, "Saved current SIM(s) as the owner's own: " + ids.size());
            return ids.size();
        }
    }

    /** After setup, if no SIM has been saved yet (for example permission came later), save them now. */
    static void trustSimsIfMissing(Context c) {
        if (Prefs.isSetupDone(c) && Prefs.knownSims(c).isEmpty() && hasPhonePermission(c)) {
            trustCurrentSims(c);
        }
    }

    /**
     * Looks for a SIM that the owner never saved. If one is found for the first time, marks it
     * and returns the alert task to run. Otherwise returns null.
     */
    static Bundle newSimTask(Context c) {
        synchronized (LOCK) {
            if (!Prefs.isSetupDone(c)) {
                return null;
            }
            Set<String> known = Prefs.knownSims(c);
            if (known.isEmpty()) {
                return null;
            }
            Set<String> alerted = Prefs.alertedSims(c);
            for (Sim s : activeSims(c)) {
                String id = String.valueOf(s.subId);
                if (!known.contains(id) && !alerted.contains(id)) {
                    Prefs.markNewSim(c, id, s.carrier, System.currentTimeMillis());
                    LocationGuard.requestOn(c);
                    EventLog.add(c, "NEW SIM detected: " + s.carrier + " (slot " + (s.slot + 1) + ")");
                    Bundle t = Guard.task(Guard.T_SIM_ALERT, s.subId, null);
                    t.putString(Guard.EXTRA_CARRIER, s.carrier);
                    return t;
                }
            }
            return null;
        }
    }

    /** Returns a Lost-mode location task if one is due now, else null. */
    static Bundle lostTickIfDue(Context c) {
        synchronized (LOCK) {
            if (!Prefs.isLost(c)) {
                return null;
            }
            long now = System.currentTimeMillis();
            if (Prefs.lostTicks(c) >= LOST_MAX_TICKS) {
                Prefs.setLost(c, false, null, now);
                EventLog.add(c, "Lost mode stopped after " + LOST_MAX_TICKS + " hourly updates.");
                return null;
            }
            if (now - Prefs.lostLastSent(c) < LOST_INTERVAL_MS) {
                return null;
            }
            Prefs.recordLostTick(c, now);
            return Guard.task(Guard.T_LOST_TICK, -1, null);
        }
    }

    /** Wrong screen-PIN alerts are sent at most once every 10 minutes. */
    static boolean allowWrongPinAlert(Context c) {
        synchronized (LOCK) {
            long now = System.currentTimeMillis();
            if (now - Prefs.wrongPinLast(c) < WRONG_PIN_GAP_MS) {
                return false;
            }
            Prefs.setWrongPinLast(c, now);
            return true;
        }
    }
}
