package com.phoneguard.app;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.UserHandle;

/**
 * Device admin: warns before the app can be uninstalled, and sends an alert after 3 wrong
 * screen-lock attempts.
 */
public class AdminReceiver extends DeviceAdminReceiver {

    // Android 8.0 and newer call this one.
    @Override
    public void onPasswordFailed(Context context, Intent intent, UserHandle user) {
        handleFailed(context);
    }

    // Android 7 calls this one.
    @SuppressWarnings("deprecation")
    @Override
    public void onPasswordFailed(Context context, Intent intent) {
        handleFailed(context);
    }

    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        if (Prefs.isSetupDone(context) && !Prefs.ownerRemoving(context)) {
            // Someone is turning the protection off in Settings (the owner uses "Remove PhoneGuard"
            // in the app, with the PIN). Lock the screen and tell the owner at once.
            boolean locked = LostLock.lockScreen(context);
            EventLog.add(context, "Someone tried to turn off PhoneGuard's protection"
                    + (locked ? "; the screen was locked." : "."));
            if (Prefs.allowAdminOffAlert(context)) {
                Guard.dispatch(context, Guard.task(Guard.T_ADMIN_OFF, -1, null), null);
            }
        }
        return context.getString(R.string.admin_disable_warning);
    }

    @Override
    public void onEnabled(Context context, Intent intent) {
        EventLog.add(context, "Device admin turned on.");
    }

    @Override
    public void onDisabled(Context context, Intent intent) {
        LostLock.stop(context);
        if (Prefs.ownerRemoving(context)) {
            EventLog.add(context, "Device admin turned off by the owner.");
            return;
        }
        EventLog.add(context, "Device admin turned off.");
        if (Prefs.isSetupDone(context) && Prefs.allowAdminOffAlert(context)) {
            Guard.dispatch(context, Guard.task(Guard.T_ADMIN_OFF, -1, null), goAsync());
        }
    }

    private void handleFailed(Context context) {
        int fails = 3;
        try {
            DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);
            if (dpm != null) {
                fails = dpm.getCurrentFailedPasswordAttempts();
            }
        } catch (RuntimeException ignored) {
            // Keep the default.
        }
        EventLog.add(context, "Wrong screen lock entered (" + fails + " in a row).");
        if (fails < 3 || !Prefs.isSetupDone(context) || !Watch.allowWrongPinAlert(context)) {
            return;
        }
        Bundle task = Guard.task(Guard.T_WRONG_PIN, -1, null);
        task.putInt(Guard.EXTRA_COUNT, fails);
        Guard.dispatch(context, task, goAsync());
    }
}
