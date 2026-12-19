package at.gjevat1.findemeinandroid;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Date;

/** Speichert die Kopplung und sendet regelmäßig ein Lebenszeichen. */
final class Pairing {
    static final String PREFS = "device_identity";
    static final String KEY_TOKEN = "token";
    static final String KEY_NAME = "paired_name";
    static final String KEY_LAST_OK = "last_ok";
    static final String KEY_ERROR = "last_error";
    private static final int JOB_ID = 1001;
    private static final long INTERVAL_MS = 15L * 60L * 1000L;
    private static boolean crashLoggerInstalled = false;

    private Pairing() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Liest einen Text sicher, auch wenn unter dem Schlüssel ein anderer Typ gespeichert ist. */
    static String readString(Context context, String key, String fallback) {
        try {
            Object value = prefs(context).getAll().get(key);
            return value == null ? fallback : String.valueOf(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    static long readLong(Context context, String key) {
        try {
            Object value = prefs(context).getAll().get(key);
            return value instanceof Number ? ((Number) value).longValue() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    static boolean isPaired(Context context) {
        return readString(context, KEY_TOKEN, null) != null;
    }

    static void schedule(Context context) {
        try {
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
        } catch (Exception e) {
            saveError(context, "Lebenszeichen planen", e);
        }
    }

    static void cancel(Context context) {
        try {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler != null) {
                scheduler.cancel(JOB_ID);
            }
        } catch (Exception e) {
            saveError(context, "Lebenszeichen abbrechen", e);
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
        try {
            String token = readString(context, KEY_TOKEN, null);
            if (token == null) {
                return true;
            }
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

    /** Merkt sich Abstürze, damit sie beim nächsten Start in der App angezeigt werden. */
    static synchronized void installCrashLogger(final Context context) {
        if (crashLoggerInstalled) {
            return;
        }
        crashLoggerInstalled = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                saveError(app, "Absturz", throwable);
            } catch (Throwable ignored) {
                // Beim Speichern darf nichts mehr schiefgehen.
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        });
    }

    static void saveError(Context context, String where, Throwable error) {
        try {
            StringWriter writer = new StringWriter();
            error.printStackTrace(new PrintWriter(writer));
            String text = where + " (" + new Date() + ")\n" + writer;
            if (text.length() > 2500) {
                text = text.substring(0, 2500);
            }
            prefs(context).edit().putString(KEY_ERROR, text).commit();
        } catch (Throwable ignored) {
            // Fehlerprotokoll ist nur eine Hilfe.
        }
    }

    static String lastError(Context context) {
        return readString(context, KEY_ERROR, null);
    }

    static void clearError(Context context) {
        prefs(context).edit().remove(KEY_ERROR).apply();
    }
}
