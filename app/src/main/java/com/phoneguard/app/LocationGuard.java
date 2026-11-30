package com.phoneguard.app;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;

/**
 * Keeps Location (GPS) on while the phone may be stolen.
 *
 * Android does not let normal apps turn Location on. After a one-time computer setup
 * ("adb shell pm grant com.phoneguard.app android.permission.WRITE_SECURE_SETTINGS")
 * PhoneGuard can, and does so in Lost mode or after a new SIM. Without it, PhoneGuard
 * at least alerts the trusted contacts that Location was switched off.
 */
final class LocationGuard {
    static final String PERMISSION = "android.permission.WRITE_SECURE_SETTINGS";
    static final String GRANT_COMMAND =
            "adb shell pm grant com.phoneguard.app android.permission.WRITE_SECURE_SETTINGS";

    private LocationGuard() {
    }

    static boolean canTurnOn(Context c) {
        return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /** True when the phone may be stolen: Lost mode is on or an unknown SIM was found. */
    static boolean protecting(Context c) {
        return Prefs.isSetupDone(c) && (Prefs.isLost(c) || Prefs.pendingNewSim(c) != null);
    }

    /** Asks Android to turn Location on, without waiting. Returns false when not allowed. */
    @SuppressWarnings("deprecation")
    static boolean requestOn(Context c) {
        if (LocationHelper.isEnabled(c)) {
            return true;
        }
        if (!canTurnOn(c)) {
            return false;
        }
        try {
            Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.LOCATION_MODE,
                    Settings.Secure.LOCATION_MODE_HIGH_ACCURACY);
            return true;
        } catch (RuntimeException e) {
            EventLog.add(c, "Could not turn Location on: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Turns Location on and waits up to 3 seconds for it. Blocks: not on the main thread. */
    static boolean turnOn(Context c) {
        if (LocationHelper.isEnabled(c)) {
            return true;
        }
        if (!requestOn(c)) {
            return false;
        }
        for (int i = 0; i < 15; i++) {
            if (LocationHelper.isEnabled(c)) {
                EventLog.add(c, "Location was off; PhoneGuard turned it back on.");
                return true;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return LocationHelper.isEnabled(c);
    }

    /**
     * Called when Location may have changed, and by the regular check. While protecting, turns
     * Location back on; if that is not possible, alerts the contacts once per "off" period.
     * Blocks: not on the main thread.
     */
    static void check(Context c) {
        if (LocationHelper.isEnabled(c)) {
            Prefs.setLocationOffAlerted(c, false);
            return;
        }
        if (!protecting(c)) {
            return;
        }
        if (turnOn(c)) {
            Prefs.setLocationOffAlerted(c, false);
            Cloud.event(c, "info", "Location was switched off; PhoneGuard turned it back on.", null);
            return;
        }
        if (Prefs.locationOffAlerted(c)) {
            return;
        }
        Prefs.setLocationOffAlerted(c, true);
        Bundle t = Guard.task(Guard.T_LOCATION_OFF, -1, null);
        Guard.execute(c, t, 0L);
    }
}
