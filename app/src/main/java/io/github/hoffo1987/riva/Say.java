package io.github.hoffo1987.riva;

import android.content.Context;
import android.text.format.Formatter;

import java.text.NumberFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One wording for screens and notifications. */
final class Say {
    private Say() {}

    /** "Saving the video", "Choose what to save", "3 files saved". Never the author, the caption or the link. */
    static String title(Context c, Download d) {
        switch (d.state) {
            case QUEUED: return c.getString(R.string.engine_queued);
            case LOOKING: return c.getString(d.step == Download.Step.RETRYING ? R.string.engine_retrying : R.string.engine_looking);
            case CHOOSE: return c.getString(d.silent ? R.string.engine_silent_ask : R.string.engine_choose_title);
            case KNOWN: return c.getString(R.string.engine_known);
            case SAVING: return c.getString(saving(d), d.position + 1, d.total);
            case WAITING: return c.getString(d.problem == Download.Problem.INTERRUPTED ? R.string.engine_paused
                    : d.problem == Download.Problem.METERED ? R.string.motore_wifi_title
                    : d.problem == Download.Problem.WAIT ? R.string.motore_rest : R.string.engine_waiting);
            case DONE:
                if (d.files.size() == 1) return c.getString(d.files.get(0).video()
                        ? d.silent ? R.string.engine_silent_saved : R.string.engine_video_saved : R.string.engine_photo_saved);
                return c.getResources().getQuantityString(R.plurals.engine_files_saved, d.files.size(), d.files.size());
            case PARTIAL: return c.getResources().getQuantityString(R.plurals.engine_partial, d.files.size(), d.files.size(), d.total);
            case CANCELED: return c.getString(R.string.engine_canceled);
            default: return c.getString(cause(d));
        }
    }

    private static int saving(Download d) {
        switch (d.step) {
            case RETRYING: return R.string.engine_retrying;
            case COMPARING: return R.string.engine_comparing;
            case MERGING: return R.string.engine_merging;
            case CHECKING: return R.string.engine_checking;
            default: return d.total > 1 ? R.string.engine_saving_many : d.video ? R.string.engine_saving_video : R.string.engine_saving_photo;
        }
    }

    /** Progress figures, or the reason and the way out when something failed. Can be empty. */
    static String detail(Context c, Download d) {
        switch (d.state) {
            case QUEUED: case LOOKING: return who(d);
            case CHOOSE:
                if (d.silent) return c.getString(R.string.engine_silent_detail);
                if (d.position < d.total) return c.getResources().getQuantityString(R.plurals.engine_some, d.position, d.position, d.total);
                return c.getResources().getQuantityString(R.plurals.engine_items, d.total, d.total);
            case KNOWN: return c.getString(R.string.engine_known_detail);
            case SAVING: return progress(c, d);
            case WAITING: return c.getString(d.problem == Download.Problem.INTERRUPTED ? R.string.engine_paused_detail
                    : d.problem == Download.Problem.METERED ? R.string.motore_wifi_detail
                    : d.problem == Download.Problem.WAIT ? R.string.motore_rest_detail : R.string.engine_waiting_detail);
            case DONE:
                if (d.marked) return c.getString(R.string.engine_marked);
                if (d.fit != 0) return c.getString(d.fit > 0 ? R.string.motore_within : R.string.motore_above, Math.abs(d.fit));
                if (d.reduced) return c.getString(R.string.engine_reduced);
                long bytes = 0;
                for (Download.Saved file : d.files) bytes += file.bytes;
                if (bytes == 0) return who(d);
                return d.author.isEmpty() ? size(c, bytes) : c.getString(R.string.engine_pair, who(d), size(c, bytes));
            case CANCELED:
                return d.files.isEmpty() ? "" : c.getResources().getQuantityString(R.plurals.engine_kept, d.files.size(), d.files.size());
            default: return c.getString(remedy(d));
        }
    }

    private static String who(Download d) { return d.author.isEmpty() ? "" : who(d.author); }
    /** LinkedIn and Twitch give the name of a person or a company, and a name with spaces is not an account to write with the at sign. */
    static String who(String author) { return author.contains(" ") ? author : "@" + author; }

    /** The second line of a row inside the app: what detail says, and always where the post comes from. Two requests that wait
     * for the same thing can be told apart. Not for a notification, which stays without the site. brief: the reason is a tap away. */
    static String row(Context c, Download d, boolean brief) {
        String from = d.local() || d.origin.isEmpty() ? "" : c.getString(R.string.brief_from, d.origin), detail = detail(c, d);
        switch (d.state) {
            case CHOOSE:
                if (d.silent) break;
                return from.isEmpty() ? detail : c.getString(R.string.engine_pair, d.author.isEmpty() ? from : who(d), detail);
            case KNOWN:
                if (brief) detail = c.getString(R.string.brief_known);
                break;
            case WAITING: break;
            case FAILED:
                if (!brief) break;
                detail = c.getString(R.string.brief_more);
                if (d.local()) return c.getString(R.string.archive_phone) + ". " + detail;
                break;
            case DONE:
                // Without an author the name of the site takes its place.
                return !d.author.isEmpty() || from.isEmpty() || d.marked || d.fit != 0 || d.reduced ? detail
                        : detail.isEmpty() ? from : c.getString(R.string.engine_pair, from, detail);
            default: return detail.isEmpty() ? from : detail;
        }
        return from.isEmpty() ? detail : c.getString(R.string.brief_from_why, d.origin, detail);
    }

    /** The figures without the speed, for a row that has no room for both. */
    static String brief(Context c, Download d) {
        return d.size <= 0 ? size(c, d.bytes) : c.getString(R.string.engine_progress, (int) Math.min(100, 100 * d.bytes / d.size), size(c, d.size));
    }
    private static String progress(Context c, Download d) {
        if (d.step != Download.Step.SAVING || d.bytes <= 0) return who(d);
        String done = size(c, d.bytes), speed = d.speed > 0 ? size(c, d.speed) : null;
        if (d.size <= 0) return speed == null ? done : c.getString(R.string.engine_bytes_speed, done, speed);
        return speed == null ? brief(c, d) : c.getString(R.string.engine_progress_speed,
                (int) Math.min(100, 100 * d.bytes / d.size), size(c, d.size), speed);
    }

    private static final Pattern NUMBER = Pattern.compile("\\p{Nd}+(?:[.,\u066b]\\p{Nd}+)?");
    /** One way to write a size: "2,4 MB", "12 MB", "1 GB" and never "1,00 GB". Android chooses the unit and its name. The two never part. */
    static String size(Context c, long bytes) {
        double v = bytes;
        for (int i = 0; i < 5 && v > 900; i++) v /= 1000;
        NumberFormat n = NumberFormat.getNumberInstance(c.getResources().getConfiguration().getLocales().get(0));
        n.setMaximumFractionDigits(v < 10 ? 1 : 0);
        return NUMBER.matcher(Formatter.formatShortFileSize(c, bytes)).replaceFirst(Matcher.quoteReplacement(n.format(v))).replace(' ', '\u00a0');
    }

    private static int cause(Download d) {
        switch (d.need) {
            case SIGN_IN: return R.string.story_sign_in;
            case OFF: return R.string.story_off;
            case ENDED: return R.string.story_ended;
            case CHECK: return R.string.story_check;
            case WAIT: return R.string.story_wait;
            case PRIVATE: return R.string.story_private;
            case EXPIRED: return R.string.story_expired;
            case HIDDEN: return R.string.story_hidden;
            case UNREAD: return R.string.story_unread;
        }
        switch (d.problem) {
            case OFFLINE: return R.string.engine_offline;
            case TIMEOUT: return R.string.engine_timeout;
            case WAIT: return R.string.engine_wait;
            case LOGIN: return R.string.engine_login;
            case PRIVATE: return R.string.engine_private;
            case GONE: return R.string.engine_gone;
            case RIGHTS: return R.string.engine_rights;
            case CHANGED: return R.string.engine_changed;
            case UNSUPPORTED: return d.key != null ? R.string.engine_empty : R.string.engine_unsupported;
            case STORAGE: return R.string.engine_storage;
            case FILE: return d.local() ? R.string.engine_file_local : R.string.engine_file;
            case INTERRUPTED: return R.string.engine_interrupted;
            default: return R.string.engine_site;
        }
    }

    private static int remedy(Download d) {
        switch (d.need) {
            case SIGN_IN: return R.string.story_sign_in_detail;
            case OFF: return R.string.story_off_detail;
            case ENDED: return R.string.story_ended_detail;
            case CHECK: return R.string.story_check_detail;
            case WAIT: return R.string.story_wait_detail;
            case PRIVATE: return R.string.story_private_detail;
            case EXPIRED: return R.string.story_expired_detail;
            case HIDDEN: return R.string.story_hidden_detail;
            case UNREAD: return R.string.story_unread_detail;
        }
        switch (d.problem) {
            case OFFLINE: return R.string.engine_offline_detail;
            case TIMEOUT: return R.string.engine_timeout_detail;
            case WAIT: return R.string.engine_wait_detail;
            case LOGIN: return R.string.engine_login_detail;
            case PRIVATE: return R.string.engine_private_detail;
            case GONE: return R.string.engine_gone_detail;
            case RIGHTS: return R.string.engine_rights_detail;
            case CHANGED: return R.string.engine_changed_detail;
            case UNSUPPORTED: return d.key != null ? R.string.engine_empty_detail : R.string.engine_unsupported_detail;
            case STORAGE: return R.string.engine_storage_detail;
            case FILE: return d.local() ? R.string.engine_file_local_detail : R.string.engine_file_detail;
            case INTERRUPTED: return R.string.engine_interrupted_detail;
            default: return R.string.engine_site_detail;
        }
    }
}
