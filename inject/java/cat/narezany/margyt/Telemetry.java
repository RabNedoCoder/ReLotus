package cat.narezany.margyt;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Blocks TikTok's own analytics, behavioral event logging (AppLog / IESAppLogger),
 * APM performance/SLA reporting (MonitorTool / ApmAgentServiceImpl),
 * AppLog broadcast collection, and screenshot/screen-recording listeners
 * without touching device registration, login, feeds, or direct messages.
 */
public final class Telemetry {

    private Telemetry() {}

    static final String KEY = "block_telemetry";
    private static final AtomicLong BLOCKED = new AtomicLong(0L);
    private static volatile Boolean cached;

    public static boolean isEnabled() {
        Boolean hit = cached;
        if (hit != null) return hit.booleanValue();
        try {
            Context context = Margy.context();
            if (context == null) return true;
            SharedPreferences prefs = context.getSharedPreferences(Margy.PREFS, Context.MODE_PRIVATE);
            boolean on = prefs.getBoolean(KEY, true);
            cached = Boolean.valueOf(on);
            return on;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(boolean on) {
        cached = Boolean.valueOf(on);
        try {
            Context context = Margy.context();
            if (context != null) {
                context.getSharedPreferences(Margy.PREFS, Context.MODE_PRIVATE)
                        .edit().putBoolean(KEY, on).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Called directly from bytecode hooks on TikTok's AppLog / APM / Collector / Screenshot methods. */
    public static boolean block() {
        if (!isEnabled()) return false;
        BLOCKED.incrementAndGet();
        return true;
    }

    public static void onRegisterScreenCaptureCallback(Activity activity, Executor executor, Object callback) {
        if (block() || activity == null || executor == null || callback == null) return;
        if (Build.VERSION.SDK_INT >= 34 && callback instanceof Activity.ScreenCaptureCallback) {
            activity.registerScreenCaptureCallback(executor, (Activity.ScreenCaptureCallback) callback);
        }
    }

    public static void onUnregisterScreenCaptureCallback(Activity activity, Object callback) {
        if (isEnabled() || activity == null || callback == null) return;
        if (Build.VERSION.SDK_INT >= 34 && callback instanceof Activity.ScreenCaptureCallback) {
            try {
                activity.unregisterScreenCaptureCallback((Activity.ScreenCaptureCallback) callback);
            } catch (Throwable ignored) {
            }
        }
    }

    public static long blockedCount() {
        return BLOCKED.get();
    }
}
