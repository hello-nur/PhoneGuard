package com.phoneguard.app;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

final class Scheduler {
    private static final int JOB_PERIODIC = 1001;
    private static final long PERIOD_MS = 15L * 60L * 1000L;

    private Scheduler() {
    }

    static void ensurePeriodic(Context c) {
        try {
            JobScheduler js = c.getSystemService(JobScheduler.class);
            if (js == null || js.getPendingJob(JOB_PERIODIC) != null) {
                return;
            }
            JobInfo job = new JobInfo.Builder(JOB_PERIODIC, new ComponentName(c, GuardJobService.class))
                    .setPeriodic(PERIOD_MS)
                    .setPersisted(true)
                    .build();
            js.schedule(job);
        } catch (RuntimeException e) {
            EventLog.add(c, "Could not schedule checks: " + e.getClass().getSimpleName());
        }
    }
}
