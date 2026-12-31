package io.github.hoffo1987.riva;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The buttons under a notification that do not need a screen. */
public final class NoticeActions extends BroadcastReceiver {
    static final String CANCEL = "io.github.hoffo1987.riva.CANCEL", RETRY = "io.github.hoffo1987.riva.RETRY",
            NOW = "io.github.hoffo1987.riva.NOW";

    /** Without an id it is about everything that is running. */
    static PendingIntent intent(Context c, String action, long id) {
        return PendingIntent.getBroadcast(c, (int) id, new Intent(c, NoticeActions.class).setAction(action)
                .putExtra("download", id), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override public void onReceive(Context c, Intent intent) {
        long id = intent.getLongExtra("download", 0);
        Engine engine = Engine.get(c);
        if (RETRY.equals(intent.getAction())) engine.retry(id);
        else if (NOW.equals(intent.getAction())) engine.anyway(id);
        else if (CANCEL.equals(intent.getAction())) {
            if (id == 0) engine.cancelAll(); else engine.cancel(id);
        }
    }
}
