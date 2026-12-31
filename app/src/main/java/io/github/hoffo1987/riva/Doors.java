package io.github.hoffo1987.riva;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.List;

/** The ways into Riva from the system: the quick settings tile and the shortcuts of its icon. And the way back to a download. */
final class Doors {
    static final String PASTE = "io.github.hoffo1987.riva.PASTE", ARCHIVE = "io.github.hoffo1987.riva.ARCHIVE", BROWSER = "io.github.hoffo1987.riva.BROWSER";
    private static WeakReference<Sheet> open = new WeakReference<>(null);

    private Doors() {}

    static boolean enter(MainActivity a, Intent i) {
        String action = i == null ? null : i.getAction();
        if (!PASTE.equals(action) && !ARCHIVE.equals(action) && !BROWSER.equals(action)) return false;
        // Once: a screen that is built again must not do it a second time.
        i.setAction(Intent.ACTION_MAIN);
        Sheet old = open.get();
        if (old != null && old.open()) {
            if (PASTE.equals(action) && !a.covered()) return true;
            old.close();
        }
        a.clear();
        if (PASTE.equals(action)) paste(a);
        else if (ARCHIVE.equals(action)) { if (a.tab != 1) a.go(1); }
        else a.site(a.prefs().getString("lastSite", "Instagram"));
        return true;
    }

    /** The clipboard stays closed until the button here is tapped. */
    private static void paste(MainActivity a) {
        Ui u = a.ui;
        if (a.tab != 0) a.go(0);
        LinearLayout box = u.col();
        Sheet[] sheet = new Sheet[1];
        u.add(box, u.button(R.string.paste_and_save, true, () -> {
            sheet[0].close();
            a.paste();
        }));
        sheet[0] = a.sheet(a.getText(R.string.exp_paste), SharePanel.words(u, a.getText(R.string.exp_paste), a.getText(R.string.exp_paste_more),
                u.badge("paste", Forms.Kind.HELM, u.tint, u.onTint, 56), 56, 56), box, null);
        open = new WeakReference<>(sheet[0]);
    }

    /** The site the browser shortcut opens. The other sites have an app or a browser of their own. */
    static void last(MainActivity a, String origin) {
        if ("Instagram".equals(origin) || "TikTok".equals(origin)) a.prefs().edit().putString("lastSite", origin).apply();
    }

    /** Said once, to whoever refused notifications: the work goes on, and this is where it can be seen. */
    static void follow(MainActivity a, List<Download> all) {
        if (told || !a.hasWindowFocus()) return;
        boolean moving = false;
        for (Download d : all) moving |= d.state.active();
        // The question comes first, where there is one.
        if (!moving || Build.VERSION.SDK_INT >= 33 && !a.prefs().getBoolean("asked_notice", false)) return;
        if (tell(a)) a.snack(a.getText(R.string.exp_follow), a.getText(R.string.see), a::arrivals, null);
    }
    /** The same, for a share: its panel is leaving and the app it covered comes back. */
    static void follow(Activity a, Download d) {
        if (!told && d.state.active() && tell(a)) Toast.makeText(a, R.string.exp_follow, Toast.LENGTH_LONG).show();
    }
    private static boolean told;
    private static boolean tell(Activity a) {
        SharedPreferences p = a.getSharedPreferences("riva", 0);
        told = p.getBoolean("told_follow", false);
        if (told || a.getSystemService(NotificationManager.class).areNotificationsEnabled()) return false;
        told = true;
        p.edit().putBoolean("told_follow", true).apply();
        return true;
    }
}
