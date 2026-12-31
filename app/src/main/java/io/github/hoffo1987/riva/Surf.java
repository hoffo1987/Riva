package io.github.hoffo1987.riva;

import android.graphics.Path;

/**
 * The surface of the sea seen from the side: three trochoidal waves added up. Water moves in circles, so crests
 * are narrow and troughs wide, and in deep water a long wave runs faster than a short one.
 */
final class Surf {
    private static final float[] LENGTH = {1, .61f, .37f}, SHARE = {.58f, .29f, .13f}, PHASE = {0, 1.9f, 4.4f};
    private final float[] k = new float[3], w = new float[3];

    /** length of the longest wave and how far it runs in a second, in pixels. */
    Surf(float length, float pace) {
        double gravity = pace * pace * 2 * Math.PI / length;
        for (int i = 0; i < 3; i++) {
            k[i] = (float) (2 * Math.PI / (length * LENGTH[i]));
            w[i] = (float) Math.sqrt(gravity * k[i]);
        }
    }

    /** Up is positive. amp is the height of the tallest crest over still water. */
    float height(float x, float t, float amp) {
        float rest = x;
        for (int turn = 0; turn < 2; turn++) {
            float moved = 0;
            for (int i = 0; i < 3; i++) moved += amp * SHARE[i] * (float) Math.sin(k[i] * rest - w[i] * t + PHASE[i]);
            rest = x + moved;
        }
        float up = 0;
        for (int i = 0; i < 3; i++) up += amp * SHARE[i] * (float) Math.cos(k[i] * rest - w[i] * t + PHASE[i]);
        return up;
    }

    /** Adds the surface from left to right. pin is how much of each end is held down. */
    void trace(Path out, float from, float to, float y, float t, float amp, float step, float pin) {
        boolean first = out.isEmpty();
        for (float at = from; ; at += step) {
            float rest = Math.min(at, to), edge = pin <= 0 ? 1 : Math.max(.12f, Math.min(1, Math.min(rest - from, to - rest) / pin));
            float x = rest, up = 0, a = amp * edge;
            for (int i = 0; i < 3; i++) {
                float angle = k[i] * rest - w[i] * t + PHASE[i];
                x -= a * SHARE[i] * (float) Math.sin(angle);
                up += a * SHARE[i] * (float) Math.cos(angle);
            }
            x = Math.max(from, Math.min(to, x));
            if (first) out.moveTo(x, y - up); else out.lineTo(x, y - up);
            first = false;
            if (at >= to) return;
        }
    }
}
