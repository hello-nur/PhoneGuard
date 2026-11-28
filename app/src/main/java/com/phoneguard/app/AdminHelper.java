package com.phoneguard.app;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;

final class AdminHelper {
    private AdminHelper() {
    }

    static ComponentName component(Context c) {
        return new ComponentName(c, AdminReceiver.class);
    }

    static boolean isActive(Context c) {
        try {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            return dpm != null && dpm.isAdminActive(component(c));
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean lockNow(Context c) {
        if (!isActive(c)) {
            return false;
        }
        try {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            if (dpm == null) {
                return false;
            }
            dpm.lockNow();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
