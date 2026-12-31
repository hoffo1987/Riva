package io.github.hoffo1987.riva;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;

/** Android 10 to 13: keeps the process and the processor awake while there is something to save. */
public final class EngineService extends Service implements Engine.Keeper {
    private static final long LIMIT = 10 * 60_000L;
    private PowerManager.WakeLock awake;
    private int last;
    private long renewed;

    static boolean start(Context c) {
        try { return c.startForegroundService(new Intent(c, EngineService.class)) != null; }
        catch (RuntimeException background) { return false; }
    }

    @Override public void onCreate() {
        awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Riva:save");
        awake.setReferenceCounted(false);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        last = id;
        Engine engine = Engine.get(this);
        try { startForeground(Notices.ONGOING, engine.notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); }
        catch (RuntimeException background) {
            // Restarted by the system with nobody in front. The engine goes on without it.
            stopSelf(id);
            return START_NOT_STICKY;
        }
        if (engine.keep(this, false)) return START_STICKY;
        done();
        return START_NOT_STICKY;
    }

    @Override public void working(boolean on) {
        if (!on) {
            if (awake.isHeld()) awake.release();
            return;
        }
        // The limit is a safety net. Every step of a longer download renews it, long before it ends.
        long now = SystemClock.elapsedRealtime();
        if (awake.isHeld() && now - renewed < LIMIT / 2) return;
        renewed = now;
        awake.acquire(LIMIT);
    }

    /** Never stops a start that is still on its way: Android would punish it with a crash. */
    @Override public void done() {
        working(false);
        stopSelfResult(last);
    }

    @Override public void onDestroy() {
        working(false);
        Engine.get(this).stopped(this, false, false);
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
