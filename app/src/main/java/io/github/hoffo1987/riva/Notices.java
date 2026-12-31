package io.github.hoffo1987.riva;

import android.annotation.TargetApi;
import android.app.LocaleManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.LocaleList;
import android.util.Size;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** What Riva says when no screen of its own is in front. It never asks for the permission. */
final class Notices {
    static final int ONGOING = 1;
    private static final int RESULT = 2, REST = 3;
    private static final String PROGRESS = "progress", RESULTS = "results";
    private final Context base;
    private final NotificationManager manager;
    /** In the language chosen for Riva, which can differ from that of the phone. */
    private volatile Context app;

    Notices(Context base) {
        this.base = base;
        app = spoken(base);
        manager = app.getSystemService(NotificationManager.class);
        NotificationChannel progress = new NotificationChannel(PROGRESS, app.getString(R.string.engine_channel_progress),
                NotificationManager.IMPORTANCE_LOW);
        progress.setShowBadge(false);
        NotificationChannel results = new NotificationChannel(RESULTS, app.getString(R.string.engine_channel_results),
                NotificationManager.IMPORTANCE_DEFAULT);
        // Silent by default: the person was doing something else.
        results.setSound(null, null);
        results.enableVibration(false);
        manager.createNotificationChannels(List.of(progress, results));
    }

    /** A process that starts for a job, without a screen, does not know the language chosen for the app. */
    private static Context spoken(Context c) {
        if (Build.VERSION.SDK_INT < 33) return c;
        LocaleList chosen = c.getSystemService(LocaleManager.class).getApplicationLocales();
        if (chosen.isEmpty()) return c;
        Configuration words = new Configuration(c.getResources().getConfiguration());
        words.setLocales(chosen);
        return c.createConfigurationContext(words);
    }

    private Notification.Builder builder(String channel, String title) {
        return new Notification.Builder(app, channel).setSmallIcon(R.drawable.sail_notice)
                .setColor(app.getColor(R.color.accent)).setContentTitle(title).setLocalOnly(true).setShowWhen(channel.equals(RESULTS))
                .setVisibility(Notification.VISIBILITY_PRIVATE);
    }

    /** kept: a job or a service owns this notification and takes it away. Otherwise it expires by itself. */
    Notification ongoing(List<Download> active, boolean kept) {
        app = spoken(base);
        Download d = active.size() == 1 ? active.get(0) : null;
        String title = d != null ? Say.title(app, d) : active.isEmpty() ? app.getString(R.string.engine_working)
                : app.getResources().getQuantityString(R.plurals.engine_downloads, active.size(), active.size());
        float progress = 0;
        boolean known = !active.isEmpty(), wifi = known;
        for (Download one : active) {
            float part = one.progress();
            known &= part >= 0;
            wifi &= one.problem == Download.Problem.METERED;
            progress += Math.max(0, part) / active.size();
        }
        int percent = Math.max(0, Math.min(100, Math.round(100 * progress)));
        Notification.Builder b = builder(PROGRESS, title).setCategory(Notification.CATEGORY_PROGRESS)
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open(d == null ? 0 : d.id))
                .setPublicVersion(builder(PROGRESS, title).build());
        String detail = d == null ? "" : Say.detail(app, d);
        if (!detail.isEmpty()) b.setContentText(detail);
        if (Build.VERSION.SDK_INT >= 36) b.setStyle(Live.style(percent, known));
        else b.setProgress(100, percent, !known);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if (!kept) b.setTimeoutAfter(20_000);
        if (wifi) b.addAction(action(R.string.motore_now, NoticeActions.intent(app, NoticeActions.NOW, d == null ? 0 : d.id)));
        if (!active.isEmpty()) b.addAction(action(d == null ? R.string.engine_cancel_all : R.string.engine_cancel,
                NoticeActions.intent(app, NoticeActions.CANCEL, d == null ? 0 : d.id)));
        return b.build();
    }

    @TargetApi(36)
    private static final class Live {
        static Notification.Style style(int percent, boolean known) {
            return new Notification.ProgressStyle().addProgressSegment(new Notification.ProgressStyle.Segment(100))
                    .setProgress(percent).setProgressIndeterminate(!known);
        }
    }

    /** Quiet, and still true if this process ends. Above zero, how many wait for Wi-Fi. Below, how many wait for Riva to be opened. */
    void rest(int n) {
        if (n == 0) { manager.cancel(REST); return; }
        app = spoken(base);
        int count = Math.abs(n);
        String title = app.getResources().getQuantityString(n > 0 ? R.plurals.motore_wifi : R.plurals.motore_unfinished, count, count);
        Notification.Builder b = builder(PROGRESS, title).setContentText(app.getString(n > 0 ? R.string.motore_wifi_detail : R.string.motore_unfinished_detail))
                .setOnlyAlertOnce(true).setAutoCancel(n < 0).setContentIntent(open(0)).setPublicVersion(builder(PROGRESS, title).build());
        if (n > 0) b.addAction(action(R.string.motore_now, NoticeActions.intent(app, NoticeActions.NOW, 0)))
                .addAction(action(count == 1 ? R.string.engine_cancel : R.string.engine_cancel_all, NoticeActions.intent(app, NoticeActions.CANCEL, 0)));
        post(null, REST, b.build());
    }

    void show(Notification n) { post(null, ONGOING, n); }
    void gone() { manager.cancel(ONGOING); }
    void clear(long id) { manager.cancel(String.valueOf(id), RESULT); }

    private void post(String tag, int id, Notification n) {
        if (!manager.areNotificationsEnabled()) return;
        try { manager.notify(tag, id, n); }
        catch (RuntimeException refused) { /* A picture too large for the system, or a revoked permission. */ }
    }

    /** Worker thread: it may have to decode a picture. */
    void result(Download d) {
        if (d.state == Download.State.CANCELED || !manager.areNotificationsEnabled()) return;
        app = spoken(base);
        String title = Say.title(app, d), detail = Say.detail(app, d);
        Notification.Builder b = builder(RESULTS, title).setAutoCancel(true).setContentIntent(open(d.id))
                .setCategory(d.state == Download.State.FAILED ? Notification.CATEGORY_ERROR : Notification.CATEGORY_STATUS)
                // On the lock screen only what happened. Not the author, the words, the picture or the link.
                .setPublicVersion(builder(RESULTS, title).build());
        if (!detail.isEmpty()) b.setContentText(detail);
        Bitmap picture = d.files.isEmpty() ? null : picture(d.files.get(0));
        if (picture != null) b.setLargeIcon(picture).setStyle(new Notification.BigPictureStyle().bigPicture(picture)
                .bigLargeIcon((Bitmap) null).setSummaryText(detail.isEmpty() ? null : detail));
        else if (!detail.isEmpty()) b.setStyle(new Notification.BigTextStyle().bigText(detail));
        if (d.state == Download.State.CHOOSE) b.addAction(action(R.string.engine_choose, open(d.id)));
        if (!d.files.isEmpty()) {
            b.addAction(action(R.string.engine_open, open(d.id)));
            b.addAction(action(R.string.engine_share, share(d)));
        }
        if (d.canRetry()) b.addAction(action(R.string.engine_retry, NoticeActions.intent(app, NoticeActions.RETRY, d.id)));
        post(String.valueOf(d.id), RESULT, b.build());
    }

    private Bitmap picture(Download.Saved file) {
        try { return app.getContentResolver().loadThumbnail(file.uri, new Size(720, 480), null); }
        catch (IOException | RuntimeException | OutOfMemoryError unsupported) {
            try { return file.video() ? null : Library.decode(app, file.uri, 720, 720 * 480); }
            catch (IOException | RuntimeException | OutOfMemoryError unreadable) { return null; }
        }
    }

    private Notification.Action action(int label, PendingIntent intent) {
        return new Notification.Action.Builder((Icon) null, app.getText(label), intent).build();
    }

    private PendingIntent open(long id) {
        Intent show = new Intent(app, MainActivity.class).setAction("io.github.hoffo1987.riva.SHOW").putExtra("download", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(app, (int) id, show, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent share(Download d) {
        ArrayList<Uri> uris = new ArrayList<>();
        boolean videos = false, photos = false;
        for (Download.Saved file : d.files) {
            uris.add(file.uri);
            if (file.video()) videos = true; else photos = true;
        }
        String type = videos && photos ? "*/*" : d.files.size() == 1 ? d.files.get(0).mime : videos ? "video/*" : "image/*";
        Intent send = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE).setType(type)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (uris.size() == 1) send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        ClipData clip = ClipData.newRawUri(null, uris.get(0));
        for (int i = 1; i < uris.size(); i++) clip.addItem(new ClipData.Item(uris.get(i)));
        send.setClipData(clip);
        Intent chooser = Intent.createChooser(send, null)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // The same request can end again with more files, so its old intent must not be reused.
        return PendingIntent.getActivity(app, (int) d.id, chooser, PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
