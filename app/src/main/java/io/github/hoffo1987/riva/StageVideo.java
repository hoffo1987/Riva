package io.github.hoffo1987.riva;

import android.net.Uri;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** The one player of the viewer. It moves from page to page and remembers where each video was. */
@OptIn(markerClass = UnstableApi.class)
final class StageVideo implements Player.Listener {
    interface Host {
        /** Playing, sound, length or loop have changed. */
        void video();
        void failed(StagePage p, boolean gone);
    }

    static final long SKIP = 10_000;
    /** Up to a minute a clip starts again by itself, as it did where it was posted. */
    private static final long SHORT = 60_000;
    private static final AudioAttributes MOVIE = new AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build();
    /** Kept while the app lives: who silences one clip does not want the next one to shout. */
    static boolean muted;

    private final MainActivity a;
    private final Host host;
    private final Map<Uri, Long> places = new HashMap<>();
    private ExoPlayer player;
    private StagePage page;
    private boolean wanted, scrubbing;
    /** Known once the file has been opened. */
    boolean known, sound;
    float speed = 1;
    private Boolean loop;

    StageVideo(MainActivity a, Host host) {
        this.a = a;
        this.host = host;
    }

    /** Shows this page. Playback starts as soon as the tracks are known, so silent clips never stop the music. */
    void open(StagePage p, boolean play) {
        if (page != null && page != p) leave();
        page = p;
        wanted = play;
        known = sound = false;
        if (player == null) {
            player = new ExoPlayer.Builder(a).setHandleAudioBecomingNoisy(true).build();
            player.addListener(this);
        }
        player.setVideoTextureView(p.screen());
        Long at = places.get(p.item.uri);
        player.setPlayWhenReady(false);
        player.setMediaItem(MediaItem.fromUri(p.item.uri), at == null ? 0 : at);
        player.setPlaybackSpeed(speed);
        player.setVolume(muted ? 0 : 1);
        player.setRepeatMode(loops() ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        player.prepare();
        host.video();
    }

    /** Stops here. The page keeps its last frame. */
    void leave() {
        if (page == null) return;
        remember();
        page = null;
        known = scrubbing = false;
        if (player == null) return;
        player.setScrubbingModeEnabled(false);
        player.stop();
        player.clearVideoSurface();
        player.clearMediaItems();
    }
    /** Frees the decoder while nobody is looking. keep leaves the current frame on the page, and open() goes on from there. */
    void release(boolean keep) {
        if (page != null && keep) {
            remember();
            page.hold();
        }
        ExoPlayer old = player;
        player = null;
        page = null;
        known = scrubbing = false;
        if (old == null) return;
        old.removeListener(this);
        old.release();
    }
    private void remember() {
        if (player == null || !known) return;
        long at = position(), all = duration();
        // The last instant is the end, not a place to come back to.
        places.put(page.item.uri, ended() || all - at < 300 ? 0 : at);
    }

    boolean open() { return page != null && player != null; }
    boolean ended() { return player != null && player.getPlaybackState() == Player.STATE_ENDED; }
    /** What the button shows. It does not flicker while a seek is loading. */
    boolean playing() { return open() && (known ? player.getPlayWhenReady() && !ended() : wanted); }
    boolean moving() { return open() && player.isPlaying(); }
    long position() { return player == null ? 0 : Math.max(0, player.getCurrentPosition()); }
    long duration() {
        long d = player == null || !known ? C.TIME_UNSET : player.getDuration();
        return d == C.TIME_UNSET ? page == null ? 0 : Math.max(0, page.item.duration) : d;
    }

    void play() {
        if (!open()) return;
        wanted = true;
        if (!known) { host.video(); return; }
        if (ended()) player.seekTo(0);
        player.play();
    }
    void pause() {
        wanted = false;
        if (open()) player.pause();
        host.video();
    }
    void toggle() { if (playing()) pause(); else play(); }

    void seek(long ms) {
        if (open()) player.seekTo(Math.max(0, Math.min(Math.max(0, duration() - 1), ms)));
    }
    /** While the finger is on the wave the player shows every frame it passes over, without sound. */
    void scrub(boolean value) {
        if (scrubbing == value || !open()) return;
        scrubbing = value;
        player.setScrubbingModeEnabled(value);
    }

    boolean loops() {
        if (loop != null) return loop;
        long d = duration();
        return d > 0 && d <= SHORT;
    }
    void loop(boolean value) {
        loop = value;
        if (open()) player.setRepeatMode(value ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
    }
    void speed(float value) {
        speed = value;
        if (open()) player.setPlaybackSpeed(value);
    }
    void mute(boolean value) {
        muted = value;
        if (!open()) return;
        player.setVolume(value ? 0 : 1);
        focus();
        host.video();
    }
    /** Without a voice of its own a video leaves the music of other apps alone. */
    private void focus() { player.setAudioAttributes(MOVIE, sound && !muted); }

    /** Codec and frames per second, or an empty text. */
    String format() {
        Format f = player == null || !known ? null : player.getVideoFormat();
        if (f == null) return "";
        String mime = f.sampleMimeType == null ? "" : f.sampleMimeType, name;
        switch (mime) {
            case MimeTypes.VIDEO_H264: name = "H.264"; break;
            case MimeTypes.VIDEO_H265: name = "H.265"; break;
            case MimeTypes.VIDEO_AV1: name = "AV1"; break;
            case MimeTypes.VIDEO_VP9: name = "VP9"; break;
            case MimeTypes.VIDEO_VP8: name = "VP8"; break;
            default: name = mime.startsWith("video/") ? mime.substring(6).toUpperCase(Locale.ROOT) : "";
        }
        if (f.frameRate <= 0) return name;
        return name + (name.isEmpty() ? "" : ", ") + Math.round(f.frameRate) + " fps";
    }

    @Override public void onTracksChanged(Tracks tracks) {
        if (page == null || tracks.isEmpty()) return;
        boolean first = !known;
        known = true;
        sound = tracks.containsType(C.TRACK_TYPE_AUDIO);
        focus();
        player.setRepeatMode(loops() ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        if (first && wanted) player.play();
        host.video();
    }
    @Override public void onVideoSizeChanged(VideoSize s) {
        if (page != null && s.width > 0) page.natural(s.width * s.pixelWidthHeightRatio, s.height);
    }
    @Override public void onRenderedFirstFrame() { if (page != null) page.lift(); }
    @Override public void onIsPlayingChanged(boolean playing) { if (page != null) host.video(); }
    @Override public void onPlayWhenReadyChanged(boolean play, int reason) {
        // Headphones out, a call, another player: stay stopped until the person asks again.
        if (page == null) return;
        if (known) wanted = play;
        host.video();
    }
    @Override public void onPlaybackStateChanged(int state) { if (page != null) host.video(); }
    @Override public void onPlayerError(PlaybackException e) {
        StagePage broken = page;
        if (broken == null) return;
        if (e.errorCode == PlaybackException.ERROR_CODE_TIMEOUT) {
            // A slow phone took too long to let go of the last surface. The file has nothing wrong.
            player.prepare();
            return;
        }
        leave();
        host.failed(broken, e.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND);
    }
}
