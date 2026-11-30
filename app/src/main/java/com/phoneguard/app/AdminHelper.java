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

    /** True when the owner has allowed "Erase phone" (needs the newer device-admin permission). */
    static boolean canWipe(Context c) {
        try {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            return dpm != null && dpm.isAdminActive(component(c))
                    && dpm.hasGrantedPolicy(component(c), android.app.admin.DeviceAdminInfo.USES_POLICY_WIPE_DATA);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Factory-resets the phone. Google's account lock (Factory Reset Protection) stays on, so a
     * thief still cannot set the phone up without the owner's Google password.
     */
    @SuppressWarnings("deprecation")
    static void wipe(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        if (dpm == null) {
            throw new IllegalStateException("no device policy service");
        }
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            dpm.wipeDevice(0);
        } else {
            dpm.wipeData(0);
        }
    }

    static boolean isActive(Context c) {
        try {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            return dpm != null && dpm.isAdminActive(component(c));
        } catch (RuntimeException e) {
            return false;
        }
    }
}
