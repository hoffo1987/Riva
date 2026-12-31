package io.github.hoffo1987.riva;

import android.net.Uri;
import java.util.Collections;
import java.util.List;

/** Immutable snapshot of one request. The engine publishes a new one at every change. */
final class Download {
    enum State {
        QUEUED, LOOKING,
        /** Needs an answer: which slides, or whether a video without sound is still wanted. */
        CHOOSE,
        /** Already in the archive. Open it or ask for a new copy. */
        KNOWN,
        SAVING,
        /** For a network, for Wi-Fi, or for a site that asked for a pause. The engine resumes by itself. */
        WAITING,
        DONE, PARTIAL, FAILED, CANCELED;

        boolean active() { return this == QUEUED || this == LOOKING || this == SAVING || this == WAITING; }
        boolean asks() { return this == CHOOSE || this == KNOWN; }
        boolean over() { return ordinal() >= DONE.ordinal(); }
    }

    enum Step { NONE, READING, COMPARING, SAVING, MERGING, CHECKING, RETRYING }

    enum Problem {
        NONE, OFFLINE, TIMEOUT, WAIT, LOGIN, PRIVATE, GONE, RIGHTS, CHANGED, SITE,
        UNSUPPORTED, STORAGE, FILE, INTERRUPTED,
        /** Only while waiting: the network counts its data and the person wants Wi-Fi. */
        METERED
    }

    static final class Saved {
        final Uri uri;
        final String mime;
        final int width, height;
        final long bytes, duration;
        Saved(Uri uri, String mime, int width, int height, long bytes, long duration) {
            this.uri = uri; this.mime = mime; this.width = width; this.height = height;
            this.bytes = bytes; this.duration = duration;
        }
        boolean video() { return mime != null && mime.startsWith("video/"); }
    }

    long id, created, updated;
    /** "Instagram", "TikTok", another name from Sites, or "Import". */
    String origin = "";
    /** Public address of the post, null for an import. */
    String page;
    /** Links.mediaKey of the post, null while a short link is unresolved. */
    String key;
    /** Handle without @, and the beginning of the caption. Empty when the site does not say. */
    String author = "", caption = "";
    State state = State.QUEUED;
    Step step = Step.NONE;
    Problem problem = Problem.NONE;
    /** What an Instagram story still needs. It says more than problem, and only with it. */
    PublicPost.Story need = PublicPost.Story.NONE;
    /** Current file, zero based, over the files chosen for this request. */
    int position, total;
    /** Current file. size is -1 when unknown. speed is bytes per second, 0 when unknown. */
    long bytes, size = -1, speed;
    boolean video, silent;
    /** A smaller version was saved because the best one could not be reached. */
    boolean reduced;
    /** The only copy available carries the site's watermark. */
    boolean marked;
    /** The limit of the settings: above zero a larger version was left, below zero none was small enough. */
    int fit;
    /** Came from the Android share sheet. */
    boolean shared;
    List<Saved> files = Collections.emptyList();

    Download copy() {
        Download d = new Download();
        d.id = id; d.created = created; d.updated = updated;
        d.origin = origin; d.page = page; d.key = key; d.author = author; d.caption = caption;
        d.state = state; d.step = step; d.problem = problem; d.need = need;
        d.position = position; d.total = total;
        d.bytes = bytes; d.size = size; d.speed = speed;
        d.video = video; d.silent = silent; d.reduced = reduced; d.marked = marked; d.shared = shared;
        d.fit = fit;
        d.files = files;
        return d;
    }

    boolean local() { return "Import".equals(origin); }

    /** Waiting for something the person can decide to do without. */
    boolean patient() { return state == State.WAITING && (problem == Problem.METERED || problem == Problem.WAIT); }

    /** Whether asking again can change the answer. A private or deleted post stays that way. */
    boolean canRetry() {
        if (state != State.FAILED && state != State.PARTIAL && state != State.CANCELED) return false;
        return problem != Problem.PRIVATE && problem != Problem.GONE && problem != Problem.RIGHTS &&
                problem != Problem.UNSUPPORTED && problem != Problem.CHANGED;
    }

    /** 0..1 over the whole request, or -1 while there is nothing to measure. */
    float progress() {
        if (state == State.DONE) return 1;
        if (total <= 0) return -1;
        float part = size > 0 ? Math.min(1f, bytes / (float) size) : 0;
        if (total == 1 && size <= 0) return -1;
        return Math.min(1f, (position + part) / total);
    }
}
