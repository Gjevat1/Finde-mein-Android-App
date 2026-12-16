package at.gjevat1.findemeinandroid;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class HeartbeatJobService extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(() -> {
            boolean done = Pairing.sendHeartbeat(getApplicationContext());
            jobFinished(params, !done);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
