package com.phoneguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Location was switched on or off. */
public class LocationStateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                LocationGuard.check(app);
            } catch (Throwable ignored) {
                // Checked again by the regular job.
            } finally {
                pr.finish();
            }
        }, "location-check").start();
    }
}
