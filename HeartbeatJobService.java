package at.gjevat1.findemeinandroid;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class HeartbeatJobService extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        Pairing.installCrashLogger(getApplicationContext());
        new Thread(() -> {
            boolean done = true;
            try {
                done = Pairing.sendHeartbeat(getApplicationContext());
            } catch (Throwable error) {
                Pairing.saveError(getApplicationContext(), "Lebenszeichen", error);
            }
            try {
                jobFinished(params, !done);
            } catch (Throwable ignored) {
                // Der Job wurde vom System schon beendet.
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
