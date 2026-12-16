package at.gjevat1.findemeinandroid;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

/** Speichert die Kopplung und sendet regelmäßig ein Lebenszeichen. */
final class Pairing {
    static final String PREFS = "device_identity";
    static final String KEY_TOKEN = "token";
    static final String KEY_NAME = "paired_name";
    static final String KEY_LAST_OK = "last_ok";
    private static final int JOB_ID = 1001;
    private static final long INTERVAL_MS = 15L * 60L * 1000L;

    private Pairing() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isPaired(Context context) {
        return prefs(context).getString(KEY_TOKEN, null) != null;
    }

    static void schedule(Context context) {
        JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler == null || !isPaired(context)) {
            return;
        }
        if (scheduler.getPendingJob(JOB_ID) != null) {
            return;
        }
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, HeartbeatJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVAL_MS)
                .setPersisted(true)
                .build();
        scheduler.schedule(job);
    }

    static void cancel(Context context) {
        JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler != null) {
            scheduler.cancel(JOB_ID);
        }
    }

    static void unpair(Context context) {
        prefs(context).edit().remove(KEY_TOKEN).remove(KEY_NAME).remove(KEY_LAST_OK).apply();
        cancel(context);
    }

    /**
     * Sendet ein Lebenszeichen. Gibt false zurück, wenn es später erneut versucht werden soll
     * (z. B. kein Netz). Ein abgelehntes Token (401) beendet die Kopplung auf diesem Gerät.
     */
    static boolean sendHeartbeat(Context context) {
        String token = prefs(context).getString(KEY_TOKEN, null);
        if (token == null) {
            return true;
        }
        try {
            ServerClient.Result result = ServerClient.post("/api/heartbeat", null, token);
            if (result.status == 200) {
                prefs(context).edit().putLong(KEY_LAST_OK, System.currentTimeMillis()).apply();
                return true;
            }
            if (result.status == 401) {
                unpair(context);
                return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
