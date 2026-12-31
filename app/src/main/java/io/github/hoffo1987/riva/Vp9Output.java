package io.github.hoffo1987.riva;

import android.media.MediaCodec;
import android.media.MediaFormat;
import androidx.media3.common.Format;
import androidx.media3.common.util.MediaFormatUtil;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.muxer.BufferInfo;
import androidx.media3.muxer.Mp4Muxer;
import androidx.media3.muxer.MuxerException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Collections;

/** MP4 writer for the higher VP9 picture of a confirmed original-sound Reel. */
@androidx.annotation.OptIn(markerClass = UnstableApi.class)
final class Vp9Output implements OriginalPicture.Output {
    private final Mp4Muxer mux;
    private final FileOutputStream stream;
    private final byte[] config;

    Vp9Output(File picture, File dest) throws IOException {
        try (FileInputStream in = new FileInputStream(picture)) {
            byte[] prefix = new byte[(int)Math.min(picture.length(), 384 * 1024)];
            new java.io.DataInputStream(in).readFully(prefix);
            config = VideoQuality.vp9Config(prefix);
        }
        stream = new FileOutputStream(dest);
        try {
            // The input buffer is reused by MediaExtractor immediately after each write.
            mux = new Mp4Muxer.Builder(stream).setSampleCopyingEnabled(true).build();
        } catch (RuntimeException unavailable) {
            stream.close();
            throw unavailable;
        }
    }

    @Override public int addTrack(MediaFormat track) throws IOException {
        Format format = MediaFormatUtil.createFormatFromMediaFormat(track);
        if (MediaFormat.MIMETYPE_VIDEO_VP9.equals(format.sampleMimeType)) {
            if (config != null) format = format.buildUpon()
                    .setInitializationData(Collections.singletonList(config)).build();
            if (format.initializationData.isEmpty()) throw new IOException("VP9 senza configurazione");
        } else if (!MediaFormat.MIMETYPE_AUDIO_AAC.equals(format.sampleMimeType)) {
            throw new IOException("Formato audio non supportato");
        }
        try { return mux.addTrack(format); }
        catch (MuxerException problem) { throw new IOException(problem); }
    }

    @Override public void start() { /* Media3 starts on the first sample. */ }

    @Override public void writeSampleData(int index, ByteBuffer buffer, MediaCodec.BufferInfo info) throws IOException {
        buffer.position(info.offset).limit(info.offset + info.size);
        try {
            mux.writeSampleData(index, buffer, new BufferInfo(info.presentationTimeUs, info.size, info.flags));
        } catch (MuxerException problem) { throw new IOException(problem); }
    }

    @Override public void close() throws IOException {
        try { mux.close(); }
        catch (MuxerException problem) { throw new IOException(problem); }
        finally { stream.close(); }
    }
}
