package com.phoneguard.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.SmsManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class SmsHelper {
    private SmsHelper() {
    }

    static boolean hasPermissions(Context c) {
        return c.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
                && c.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Sends to the trusted contacts, plus one extra number if given. Returns how many were sent. */
    static int sendToContacts(Context c, int subId, String text, String extraNumber) {
        Set<String> numbers = new LinkedHashSet<>(Prefs.contacts(c));
        if (extraNumber != null && !extraNumber.trim().isEmpty()) {
            numbers.add(extraNumber.trim());
        }
        int sent = 0;
        for (String n : numbers) {
            if (send(c, subId, n, text)) {
                sent++;
            }
        }
        return sent;
    }

    static boolean send(Context c, int subId, String to, String text) {
        if (to == null || to.trim().isEmpty()) {
            return false;
        }
        if (c.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            EventLog.add(c, "Could not send SMS: SMS permission is off.");
            return false;
        }
        try {
            SmsManager sm = manager(c, subId);
            if (sm == null) {
                EventLog.add(c, "Could not send SMS: no SMS service.");
                return false;
            }
            ArrayList<String> parts = sm.divideMessage(text);
            if (parts.size() > 1) {
                sm.sendMultipartTextMessage(to.trim(), null, parts, null, null);
            } else {
                sm.sendTextMessage(to.trim(), null, text, null, null);
            }
            EventLog.add(c, "SMS sent to " + to.trim());
            return true;
        } catch (Exception e) {
            EventLog.add(c, "SMS to " + to.trim() + " failed: " + e.getClass().getSimpleName());
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static SmsManager manager(Context c, int subId) {
        int sub = usableSub(c, subId);
        if (Build.VERSION.SDK_INT >= 31) {
            SmsManager base = c.getSystemService(SmsManager.class);
            if (base == null) {
                return null;
            }
            return sub >= 0 ? base.createForSubscriptionId(sub) : base;
        }
        return sub >= 0 ? SmsManager.getSmsManagerForSubscriptionId(sub) : SmsManager.getDefault();
    }

    /** Uses the wanted SIM if it is in the phone, otherwise the first SIM, otherwise the default. */
    private static int usableSub(Context c, int wanted) {
        List<Watch.Sim> sims = Watch.activeSims(c);
        if (sims.isEmpty()) {
            return -1;
        }
        for (Watch.Sim s : sims) {
            if (s.subId == wanted) {
                return wanted;
            }
        }
        return sims.get(0).subId;
    }
}
