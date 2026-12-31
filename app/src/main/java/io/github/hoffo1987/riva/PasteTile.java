package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick settings tile. It opens Riva with the paste button at hand and reads nothing by itself. */
public final class PasteTile extends TileService {
    @Override public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        // A button and not a switch: it never looks on.
        t.setState(Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override public void onClick() {
        if (isLocked()) unlockAndRun(this::open);
        else open();
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @SuppressWarnings("deprecation")
    private void open() {
        Intent i = new Intent(this, MainActivity.class).setAction(Doors.PASTE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        else startActivityAndCollapse(i);
    }
}
