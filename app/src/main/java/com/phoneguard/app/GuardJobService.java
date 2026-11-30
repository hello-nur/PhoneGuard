package com.phoneguard.app;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;
import android.os.Bundle;

/**
 * Runs about every 15 minutes (backup SIM check, hourly Lost-mode location, waiting emails), and
 * once more whenever emails are waiting for an internet connection.
 */
public class GuardJobService extends JobService {

    @Override
    public boolean onStartJob(JobParameters params) {
        final Context app = getApplicationContext();
        if (params.getJobId() == Scheduler.JOB_MAIL) {
            new Thread(() -> {
                boolean allSent = true;
                try {
                    allSent = Mailer.sendPending(app);
                } catch (Throwable t) {
                    EventLog.add(app, "Email retry error: " + t.getClass().getSimpleName());
                    allSent = false;
                } finally {
                    // true = try again later (Android waits longer each time).
                    jobFinished(params, !allSent);
                }
            }, "guard-mail").start();
            return true;
        }
        new Thread(() -> {
            try {
                if (!Mailer.sendPending(app)) {
                    Scheduler.scheduleMailRetry(app);
                }
                Bundle simTask = Watch.newSimTask(app);
                if (simTask != null) {
                    Guard.execute(app, simTask, Guard.FULL_WAIT_MS);
                }
                Bundle tick = Watch.lostTickIfDue(app);
                if (tick != null) {
                    Guard.execute(app, tick, Guard.FULL_WAIT_MS);
                }
                LocationGuard.check(app);
                LostLock.ensure(app);
                // Report to the web dashboard and carry out its commands.
                Cloud.sync(app, Prefs.isLost(app));
                LostLock.ensure(app);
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
