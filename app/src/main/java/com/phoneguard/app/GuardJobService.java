package com.phoneguard.app;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;
import android.os.Bundle;

/** Runs about every 15 minutes: a backup SIM check and the hourly Lost-mode location. */
public class GuardJobService extends JobService {

    @Override
    public boolean onStartJob(JobParameters params) {
        final Context app = getApplicationContext();
        new Thread(() -> {
            try {
                Bundle simTask = Watch.newSimTask(app);
                if (simTask != null) {
                    Guard.execute(app, simTask, Guard.FULL_WAIT_MS);
                }
                Bundle tick = Watch.lostTickIfDue(app);
                if (tick != null) {
                    Guard.execute(app, tick, Guard.FULL_WAIT_MS);
                }
            } catch (Throwable t) {
                EventLog.add(app, "Check error: " + t.getClass().getSimpleName());
            } finally {
                jobFinished(params, false);
            }
        }, "guard-job").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
