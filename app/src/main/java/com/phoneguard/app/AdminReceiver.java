package com.phoneguard.app;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.UserHandle;

/**
 * Device admin: lets the LOCK command work, warns before the app can be uninstalled, and sends
 * an alert after 3 wrong screen-lock attempts.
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
        return context.getString(R.string.admin_disable_warning);
    }

    @Override
    public void onEnabled(Context context, Intent intent) {
        EventLog.add(context, "Device admin turned on.");
    }

    @Override
    public void onDisabled(Context context, Intent intent) {
        EventLog.add(context, "Device admin turned off.");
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
