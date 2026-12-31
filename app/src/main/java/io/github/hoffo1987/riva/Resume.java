package io.github.hoffo1987.riva;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

/** The phone was started again, or Riva was updated, with something still in line. Off at any other time. */
public final class Resume extends BroadcastReceiver {
    /** Worker thread. */
    static synchronized void watch(Context c, Engine engine) {
        PackageManager packages = c.getPackageManager();
        ComponentName self = new ComponentName(c, Resume.class);
        int now = packages.getComponentEnabledSetting(self), next = engine.waits() ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
        if (now != next) packages.setComponentEnabledSetting(self, next, PackageManager.DONT_KILL_APP);
    }

    @Override public void onReceive(Context c, Intent intent) { Engine.get(c).resume(); }
}
