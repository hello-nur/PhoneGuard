package com.phoneguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/** Phone restarted, app updated, or SIM changed: check the SIM cards at once. */
public class SystemEventReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Scheduler.ensurePeriodic(context);
        LostLock.ensure(context);
        Bundle task = Watch.newSimTask(context);
        if (task != null) {
            Guard.dispatch(context, task, goAsync());
        }
    }
}
