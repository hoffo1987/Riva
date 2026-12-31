package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * A small still life for each place Riva can read, all from the same bay: a print hung out to dry, a kite, a lighthouse.
 * They say what one finds there and are drawn for Riva; none of them is, or recalls, the mark or the colors of the site.
 * One sun for all, high on the right: every thing has a face in the light, one in the shade, and stands on its shadow.
 * In each picture one thing, and only one, has the orange of the sail.
 */
final class SiteMark extends RivaIcon {
    private static final int IRIS = 0, LAGUNA = 1, CORAL = 2, OCEAN = 3, PLUM = 4, STONE = 5;
    /** The materials of the bay: body, light and shade by day, then by night. */
    private static final int[][] HUES = {
            {0xff453cae, 0xff8a83e2, 0xff2a2470, 0xffa9a1f3, 0xffd3ceff, 0xff645bb4},
            {0xff0b6660, 0xff3fa79a, 0xff0b3f4d, 0xff69c9bd, 0xffa9eee3, 0xff33808a},
            {0xff98384a, 0xffd9777a, 0xff5e2143, 0xfff09ca0, 0xffffcbc8, 0xffa8586e},
            {0xff1c548e, 0xff5798d0, 0xff16305f, 0xff7bafe6, 0xffb3d8fc, 0xff416ca8},
            {0xff703e7e, 0xffb07cba, 0xff432559, 0xffc79ad3, 0xffe9caf0, 0xff815791},
            {0xff8d5a3a, 0xffcf9866, 0xff5b3338, 0xffdcac7e, 0xfff8d8b2, 0xff9c6847}};
    private static final float PI = (float) Math.PI;
    private static final float[] SOUND = {3, 6.2f, 4.4f};

    /** Ground of the shape that carries the picture. */
    final int ground;
    private final String site;
    /** body, light, shade: one material. glass: what one sees through, and the shadow on the ground. */
    private final int main, lit, dim, glass, cream, dusk, beach, glow, warm, ember;

    SiteMark(Ui u, String site, int size) {
        super("site", u.onTint, size);
        this.site = site;
        int[] hue = HUES[hue(site)];
        int at = u.dark ? 3 : 0;
        // All of them lean a little towards the chosen palette. The orange of the sail is always itself.
        main = Ui.mix(hue[at], u.accent, .12f);
        lit = Ui.mix(hue[at + 1], u.accent, .08f);
        dim = Ui.mix(hue[at + 2], u.accent, .08f);
        ground = Ui.mix(u.surface, u.dark ? dim : lit, u.dark ? .4f : .24f);
        glass = Ui.mix(ground, u.dark ? dim : lit, .45f);
        cream = u.dark ? 0xfff7f1e8 : 0xfffffbf2;
        dusk = Ui.mix(cream, u.dark ? dim : lit, .42f);
        beach = Ui.mix(cream, 0xffd59a5c, .4f);
        glow = Ui.mix(ground, u.dark ? 0xffffb35c : 0xffffd9a0, u.dark ? .5f : .8f);
        warm = u.sail;
        ember = Ui.mix(warm, 0xffb02a3c, .42f);
    }

    /** Neighbors on the wall of Home never share a color, and no site gets one of its own. */
    private static int hue(String site) {
        switch (site) {
            case "Instagram": case "Streamable": case "Mastodon": return LAGUNA;
            case "TikTok": case "Reddit": case "Tumblr": case "Imgur": case "Bilibili": return IRIS;
            case "Facebook": case "Vimeo": case "LinkedIn": return CORAL;
            case "Threads": case "Bluesky": case "Dailymotion": return PLUM;
            case "X": case "Snapchat": return STONE;
            default: return OCEAN;
        }
    }

    private Paint fill(int color) { return tone(color, Paint.Style.FILL, 0); }
    private Paint pen(int color, float width) { return tone(color, Paint.Style.STROKE, width); }
    /** A cut shape whose corners are as soft as the width of its edge. */
    private Paint soft(int color, float width) { return tone(color, Paint.Style.FILL_AND_STROKE, width); }
    private Paint tone(int color, Paint.Style style, float width) {
        p.setStyle(style);
        p.setStrokeWidth(width);
        p.setColor(color);
        p.setAlpha(getAlpha());
        return p;
    }
    private void box(Canvas c, float l, float t, float r, float b, float round, int color) {
        path.rewind();
        block(l, t, r, b, round);
        c.drawPath(path, fill(color));
    }
    /** Where a thing touches the ground. The light comes from the right: the shadow leans to the left. */
    private void shadow(Canvas c, float l, float r) { c.drawOval(l - 1.2f, 20.4f, r - .4f, 23, fill(glass)); }

    @Override void paint(Canvas c) {
        // One small jump of the whole, then whatever the thing does.
        float up = 1 + .05f * bump - .07f * press;
        c.scale(up, up, 12, 12);
        switch (site) {
            case "Instagram": print(c); break;
            case "TikTok": clip(c); break;
            case "Facebook": parasol(c); break;
            case "X": horn(c); break;
            case "Threads": spool(c); break;
            case "Pinterest": jar(c); break;
            case "Bluesky": kite(c); break;
            case "Twitch": lighthouse(c); break;
            case "Imgur": pile(c); break;
            case "Reddit": signpost(c); break;
            case "Vimeo": camera(c); break;
            case "Tumblr": bottle(c); break;
            case "Dailymotion": day(c); break;
            case "Streamable": stream(c); break;
            case "Snapchat": sand(c); break;
            case "LinkedIn": work(c); break;
            case "Mastodon": island(c); break;
            case "Bilibili": cinema(c); break;
            default: globe(c);
        }
    }

    /** A print of the bay, pegged to a line. Its shaded edge holds the white paper on a pale ground. */
    private void print(Canvas c) {
        path.rewind();
        path.moveTo(.6f, 3);
        path.quadTo(12, 5.8f, 23.4f, 2.4f);
        c.drawPath(path, pen(dim, 1.1f));
        c.rotate(-4 + 10 * swing, 12, 4.4f);
        box(c, 2.8f, 5, 18.6f, 23, 1.5f, dim);
        box(c, 4.2f, 4.4f, 20, 22, 1.4f, cream);
        box(c, 5.8f, 6, 18.4f, 17.6f, .9f, lit);
        c.drawCircle(14.2f, 11.2f + 2.4f * press - 2.2f * bump, 2.9f, fill(warm));
        path.rewind();
        path.moveTo(5.8f, 7.8f);
        path.cubicTo(8.4f, 8, 9.8f, 9.8f, 12, 12.2f);
        path.lineTo(5.8f, 12.2f);
        path.close();
        c.drawPath(path, fill(dim));
        path.rewind();
        path.moveTo(5.8f, 11.5f);
        path.lineTo(18.4f, 11.5f);
        path.lineTo(18.4f, 16.7f);
        path.quadTo(18.4f, 17.6f, 17.5f, 17.6f);
        path.lineTo(6.7f, 17.6f);
        path.quadTo(5.8f, 17.6f, 5.8f, 16.7f);
        path.close();
        c.drawPath(path, fill(main));
        c.drawLine(12.8f, 14.4f, 15.4f, 14.4f, pen(lit, .9f));
        box(c, 10.8f, 1.8f, 13.2f, 7.2f, .9f, dim);
    }

    /** A short clip of the sea: the wave has already left the screen, and its sound stands above it. */
    private void clip(Canvas c) {
        box(c, 2.4f, 1.8f, 14.8f, 21.6f, 3, dim);
        box(c, 3.6f, 1.4f, 16.2f, 21.2f, 3, main);
        box(c, 5.2f, 3.2f, 14.6f, 19.4f, 1.6f, cream);
        for (int i = 0; i < 3; i++) {
            float h = SOUND[i] * (1 - .4f * press) + (q == 1 ? 0 : 2.2f * (float) Math.sin(2 * PI * (2 * q + .3f * i)) * (1 - q));
            float x = 7.3f + 2.6f * i;
            c.drawLine(x, 17, x, 11.2f - Math.max(.6f, Math.min(6.4f, h)), pen(warm, 1.6f));
        }
        c.rotate(3 * swing - 3 * press, 12, 22);
        path.rewind();
        path.moveTo(.8f, 18.4f);
        path.cubicTo(5.6f, 18.2f, 7.4f, 16, 9.4f, 12.8f);
        path.cubicTo(11.6f, 9.2f, 14.8f, 7.6f, 18.2f, 8.4f);
        path.cubicTo(21.4f, 9.2f, 23, 11.8f, 22.6f, 15);
        path.cubicTo(21.4f, 12.8f, 19.4f, 12.4f, 18, 13.4f);
        path.cubicTo(16.2f, 14.8f, 16.8f, 17.8f, 19.4f, 18.4f);
        path.cubicTo(21, 18.8f, 22.2f, 18.4f, 23.4f, 17.8f);
        path.cubicTo(21.6f, 24, 3.6f, 24.4f, .8f, 18.4f);
        path.close();
        c.drawPath(path, pen(ground, 1.6f));
        c.drawPath(path, fill(main));
        path.rewind();
        path.moveTo(5.4f, 19.8f);
        path.cubicTo(10, 18.6f, 11.4f, 11.4f, 17.4f, 10.4f);
        path.cubicTo(13.2f, 13.2f, 13.8f, 19.2f, 18.4f, 20.8f);
        path.cubicTo(14.2f, 22, 8.4f, 22, 5.4f, 19.8f);
        path.close();
        c.drawPath(path, fill(lit));
    }

    /** Two chairs that face each other, under one parasol. */
    private void parasol(Canvas c) {
        shadow(c, 3, 21.6f);
        for (int i = -1; i <= 1; i += 2) {
            c.drawLine(12 + 7.2f * i, 19, 12 + 8 * i, 21.6f, pen(dim, 1.5f));
            c.drawLine(12 + 3.6f * i, 19, 12 + 3.2f * i, 21.6f, pen(dim, 1.5f));
            path.rewind();
            path.moveTo(12 + 9.2f * i, 13.4f);
            path.lineTo(12 + 7 * i, 18.2f);
            path.lineTo(12 + 3.2f * i, 18.2f);
            c.drawPath(path, pen(i < 0 ? main : warm, 2.3f));
        }
        c.rotate(5 * swing, 12, 21);
        c.drawLine(12, 4, 12, 21.4f, pen(dim, 1.5f));
        float t = 10.8f + .8f * bump - press;
        path.rewind();
        path.moveTo(1.4f, t);
        path.cubicTo(2, 5.2f, 6.8f, 1.8f, 12, 1.8f);
        path.cubicTo(17.2f, 1.8f, 22, 5.2f, 22.6f, t);
        for (int i = 4; i >= 0; i--) path.quadTo(3.52f + 4.24f * i, t - 1.5f, 1.4f + 4.24f * i, t);
        path.close();
        c.drawPath(path, fill(main));
        panel(c, 1.4f, 5.64f, t, dim);
        panel(c, 5.64f, 9.88f, t, dusk);
        panel(c, 14.12f, 18.36f, t, cream);
        c.drawLine(12, 1.6f, 12, 1.2f, pen(dim, 1.3f));
    }
    /** One gore of the parasol, from its tip to the edge. */
    private void panel(Canvas c, float a, float b, float t, int color) {
        path.rewind();
        path.moveTo(12, 1.8f);
        if (a < 2) path.cubicTo(6.8f, 1.8f, 2, 5.2f, a, t);
        else path.quadTo(12 + (a - 12) * .86f, 4.8f, a, t);
        path.quadTo((a + b) / 2, t - 1.5f, b, t);
        path.quadTo(12 + (b - 12) * .86f, 4.8f, 12, 1.8f);
        path.close();
        c.drawPath(path, fill(color));
    }

    /** A brass horn that speaks to the whole harbor. */
    private void horn(Canvas c) {
        c.rotate(-14 + 9 * swing, 9, 13);
        box(c, 5.8f, 13.6f, 9.4f, 21.6f, 1.6f, dim);
        path.rewind();
        path.moveTo(3.8f, 8.8f);
        path.lineTo(7, 8.8f);
        path.cubicTo(10.4f, 8.6f, 13.6f, 6.6f, 16.2f, 3.4f);
        path.lineTo(16.2f, 20.8f);
        path.cubicTo(13.6f, 17.6f, 10.4f, 15.6f, 7, 15.4f);
        path.lineTo(3.8f, 15.4f);
        path.cubicTo(.6f, 15.4f, .6f, 8.8f, 3.8f, 8.8f);
        path.close();
        c.drawPath(path, fill(main));
        path.rewind();
        path.moveTo(1.5f, 12.8f);
        path.lineTo(7, 12.8f);
        path.cubicTo(10.4f, 13, 13.6f, 14.4f, 16.2f, 16.6f);
        path.lineTo(16.2f, 20.8f);
        path.cubicTo(13.6f, 17.6f, 10.4f, 15.6f, 7, 15.4f);
        path.lineTo(3.8f, 15.4f);
        path.cubicTo(2.4f, 15.4f, 1.6f, 14.2f, 1.5f, 12.8f);
        path.close();
        c.drawPath(path, fill(dim));
        c.drawOval(13.2f, 3, 19.2f, 21.2f, fill(lit));
        c.drawOval(14.5f, 5, 18.5f, 19.2f, fill(dim));
        path.rewind();
        float far = 1.4f * bump;
        path.moveTo(21 + far, 8.6f);
        path.quadTo(23 + far, 12.1f, 21 + far, 15.6f);
        c.drawPath(path, pen(warm, 1.9f));
    }

    /** The thread of the sailmaker, already in the needle. */
    private void spool(Canvas c) {
        shadow(c, 3, 18);
        path.rewind();
        path.moveTo(4.6f, 5);
        path.lineTo(16, 5);
        path.cubicTo(17, 9.4f, 17, 14.4f, 16, 18.8f);
        path.lineTo(4.6f, 18.8f);
        path.cubicTo(3.6f, 14.4f, 3.6f, 9.4f, 4.6f, 5);
        path.close();
        c.drawPath(path, fill(main));
        int save = c.save();
        c.clipPath(path);
        c.drawRect(3, 4, 7, 20, fill(dim));
        float run = 2.9f * (q == 1 ? 0 : 2 * part(0, 1));
        for (int i = -1; i < 5; i++) {
            float y = 6.6f + 2.9f * i + run % 2.9f;
            path.rewind();
            path.moveTo(3, y + 1.4f);
            path.quadTo(10.3f, y + 1.8f, 17.4f, y - .6f);
            c.drawPath(path, pen(lit, .9f));
        }
        c.restoreToCount(save);
        box(c, 2, 1.8f, 18.6f, 5.6f, 1.7f, dim);
        box(c, 2, 18, 18.6f, 21.8f, 1.7f, dim);
        c.drawLine(9.6f, 3.4f, 16.6f, 3.4f, pen(lit, .9f));
        path.rewind();
        path.moveTo(16.2f, 16);
        path.cubicTo(20.4f, 16.6f, 17.4f - swing, 7.6f, 21, 4.4f);
        path.cubicTo(22.6f, 5.2f, 23.2f, 7.2f, 22.6f + swing, 9.2f);
        c.drawPath(path, pen(main, 1.1f));
        c.rotate(5 * swing, 18.6f, 21.6f);
        path.rewind();
        path.moveTo(18.6f, 21.6f);
        path.lineTo(20.4f, 7);
        path.cubicTo(18.8f, 3.2f, 20.2f, 1.6f, 21, 1.6f);
        path.cubicTo(21.8f, 1.6f, 22.9f, 3.4f, 20.4f, 7);
        c.drawPath(path, pen(warm, 1.3f));
    }

    /** The one thing brought home from the beach, kept in a jar. */
    private void jar(Canvas c) {
        shadow(c, 4.6f, 19.6f);
        path.rewind();
        block(4.2f, 5, 19.8f, 21.6f, 4);
        c.drawPath(path, fill(glass));
        path.rewind();
        path.moveTo(4.2f, 17);
        path.cubicTo(7.4f, 15.2f, 10.4f, 15.8f, 12.6f, 16.8f);
        path.cubicTo(15, 17.8f, 17.4f, 17.6f, 19.8f, 16.4f);
        path.cubicTo(19.8f, 20, 18.2f, 21.6f, 14.6f, 21.6f);
        path.lineTo(9.4f, 21.6f);
        path.cubicTo(5.8f, 21.6f, 4.2f, 20, 4.2f, 17);
        path.close();
        c.drawPath(path, fill(beach));
        int save = c.save();
        c.translate(11.8f, 13.4f);
        c.rotate(-9 + 22 * swing);
        path.rewind();
        for (int i = 0; i < 5; i++) {
            float x = STAR[i * 4], y = STAR[i * 4 + 1];
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            path.lineTo(STAR[i * 4 + 2], STAR[i * 4 + 3]);
        }
        path.close();
        c.drawPath(path, soft(warm, 1.6f));
        // A dot on each arm: a starfish and not a star.
        for (int i = 0; i < 5; i++) c.drawCircle(.56f * STAR[i * 4], .56f * STAR[i * 4 + 1], .5f, fill(ember));
        c.restoreToCount(save);
        path.rewind();
        block(4.2f, 5, 19.8f, 21.6f, 4);
        c.drawPath(path, pen(main, 1.5f));
        c.drawLine(17.7f, 8.4f, 17.7f, 10.4f, pen(cream, 1.1f));
        c.translate(0, -1.6f * bump);
        c.rotate(-5 * bump, 5.4f, 6);
        box(c, 5.4f, 1.6f, 18.6f, 6, 1.6f, main);
        c.drawLine(7.2f, 4.7f, 16.8f, 4.7f, pen(dim, 1.2f));
    }
    private static final float[] STAR = star(4.5f, 2);
    private static float[] star(float far, float near) {
        float[] s = new float[20];
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * (i / 5.0 - .5);
            s[2 * i] = (i % 2 == 0 ? far : near) * (float) Math.cos(a);
            s[2 * i + 1] = (i % 2 == 0 ? far : near) * (float) Math.sin(a);
        }
        return s;
    }

    /** A kite over a cloud. */
    private void kite(Canvas c) {
        path.rewind();
        path.moveTo(13.6f, 22.4f);
        path.cubicTo(10.6f, 22.4f, 10.6f, 18.6f, 13.8f, 18.6f);
        path.cubicTo(14.6f, 15.2f, 19.4f, 15.2f, 20.2f, 18.2f);
        path.cubicTo(24, 17.8f, 24.2f, 22.4f, 21, 22.4f);
        path.close();
        c.drawPath(path, fill(cream));
        c.translate(12.8f - 1.2f * swing, 8.6f + press - 1.2f * bump);
        c.rotate(26 + 9 * swing);
        c.scale(1.14f, 1.14f);
        path.rewind();
        path.moveTo(0, 8);
        path.cubicTo(1.8f, 10.4f + swing, -2.2f, 11, -.6f, 13.8f - swing);
        c.drawPath(path, pen(dim, 1));
        // Two wings that turn the same way: drawn in one crossing line, Android leaves one of them hollow.
        path.rewind();
        path.moveTo(-.2f, 11.4f);
        path.lineTo(-3, 10);
        path.lineTo(-3, 12.6f);
        path.close();
        path.moveTo(-.2f, 11.4f);
        path.lineTo(2.6f, 12.8f);
        path.lineTo(2.6f, 10.2f);
        path.close();
        c.drawPath(path, soft(warm, .9f));
        path.rewind();
        path.moveTo(0, -7.4f);
        path.lineTo(6.2f, 0);
        path.lineTo(0, 8.6f);
        path.lineTo(-6.2f, 0);
        path.close();
        c.drawPath(path, soft(main, .8f));
        path.rewind();
        path.moveTo(0, -7.4f);
        path.lineTo(6.2f, 0);
        path.lineTo(0, 0);
        path.close();
        c.drawPath(path, fill(lit));
        path.rewind();
        path.moveTo(0, 0);
        path.lineTo(0, 8.6f);
        path.lineTo(-6.2f, 0);
        path.close();
        c.drawPath(path, fill(dim));
    }

    /** The light that tells everybody: now. */
    private void lighthouse(Canvas c) {
        float far = 11.2f * (1 - .4f * press) + bump, wide = 3.4f + bump;
        path.rewind();
        for (int i = -1; i <= 1; i += 2) {
            path.moveTo(12, 6.4f);
            path.lineTo(12 + far * i, 6.8f - wide);
            path.lineTo(12 + far * i, 6.8f + wide);
            path.close();
        }
        c.drawPath(path, fill(glow));
        path.rewind();
        path.moveTo(1.6f, 22.6f);
        path.cubicTo(2.8f, 18.8f, 6.6f, 18, 9.4f, 18.8f);
        path.cubicTo(13, 17, 20.6f, 17.4f, 22.4f, 22.6f);
        path.close();
        c.drawPath(path, fill(dim));
        path.rewind();
        path.moveTo(9.2f, 9.4f);
        path.lineTo(14.8f, 9.4f);
        path.lineTo(17.2f, 20.4f);
        path.lineTo(6.8f, 20.4f);
        path.close();
        c.drawPath(path, fill(dim));
        path.rewind();
        path.moveTo(11, 9.4f);
        path.lineTo(14.8f, 9.4f);
        path.lineTo(17.2f, 20.4f);
        path.lineTo(10.2f, 20.4f);
        path.close();
        c.drawPath(path, fill(main));
        band(c, 12.6f, 16.2f);
        box(c, 8, 8.4f, 16, 10.2f, .7f, dim);
        box(c, 9.9f, 4.4f, 14.1f, 8.8f, .5f, warm);
        path.rewind();
        path.moveTo(9, 5);
        path.cubicTo(9.4f, 2.8f, 10.6f, 1.7f, 12, 1.2f);
        path.cubicTo(13.4f, 1.7f, 14.6f, 2.8f, 15, 5);
        path.close();
        c.drawPath(path, soft(main, .5f));
    }
    /** A white band around the tower, darker where it turns away from the sun. */
    private void band(Canvas c, float t, float b) {
        float up = 2.8f + (t - 9.4f) * .218f, low = 2.8f + (b - 9.4f) * .218f;
        path.rewind();
        path.moveTo(12 - up, t);
        path.lineTo(12 + up, t);
        path.lineTo(12 + low, b);
        path.lineTo(12 - low, b);
        path.close();
        c.drawPath(path, fill(cream));
        path.rewind();
        path.moveTo(12 - up, t);
        path.lineTo(11.2f - (t - 9.4f) * .073f, t);
        path.lineTo(11.2f - (b - 9.4f) * .073f, b);
        path.lineTo(12 - low, b);
        path.close();
        c.drawPath(path, fill(lit));
    }

    /** Picture cards on top of picture cards. */
    private void pile(Canvas c) {
        shadow(c, 3.4f, 21);
        float open = 1 + .4f * bump - .5f * press;
        for (int i = 2; i >= 0; i--) {
            int save = c.save();
            c.rotate(-12 * i * open, 5.4f, 20.4f);
            path.rewind();
            block(2.8f, 8.6f, 21.2f, 21.6f, 1.7f);
            if (i > 0) c.drawPath(path, fill(i == 1 ? main : dim));
            else {
                c.drawPath(path, pen(ground, 1.2f));
                c.drawPath(path, fill(cream));
                box(c, 4.6f, 10.4f, 19.4f, 19.8f, .8f, lit);
                c.drawCircle(15.6f, 13.2f, 1.7f, fill(warm));
                path.rewind();
                path.moveTo(9.4f, 19.8f);
                path.lineTo(14, 14.8f);
                path.quadTo(14.8f, 14, 15.6f, 14.8f);
                path.lineTo(19.4f, 18.6f);
                path.lineTo(19.4f, 19);
                path.quadTo(19.4f, 19.8f, 18.6f, 19.8f);
                path.close();
                c.drawPath(path, fill(main));
                path.rewind();
                path.moveTo(4.6f, 17);
                path.lineTo(8.2f, 13);
                path.quadTo(9, 12.2f, 9.8f, 13);
                path.lineTo(15.6f, 19.8f);
                path.lineTo(5.4f, 19.8f);
                path.quadTo(4.6f, 19.8f, 4.6f, 19);
                path.close();
                c.drawPath(path, fill(dim));
            }
            c.restoreToCount(save);
        }
    }

    /** One post, and a way to every place. */
    private void signpost(Canvas c) {
        shadow(c, 7, 18);
        box(c, 11, 1.2f, 13.2f, 21.8f, 1, dim);
        board(c, 1, 5, 21.4f, 2.8f, 7.6f, main, cream);
        board(c, -1, 5.4f, 21.6f, 9, 13.6f, lit, cream);
        board(c, 1, 7.4f, 18.6f, 15, 18.8f, warm, ember);
    }
    /** way: 1 points to the right, -1 to the left. from and to are measured from the side of the tail. */
    private void board(Canvas c, int way, float from, float to, float t, float b, int color, int word) {
        int save = c.save();
        c.scale(way, 1, 12, 12);
        c.rotate(-3 + 7 * swing, 12, (t + b) / 2);
        path.rewind();
        path.moveTo(from, t);
        path.lineTo(to - 3, t);
        path.lineTo(to, (t + b) / 2);
        path.lineTo(to - 3, b);
        path.lineTo(from, b);
        path.close();
        c.drawPath(path, soft(color, .9f));
        c.drawLine(from + 2, (t + b) / 2, to - 5.6f, (t + b) / 2, pen(word, 1.2f));
        c.restoreToCount(save);
    }

    /** A cine camera with its two reels. */
    private void camera(Canvas c) {
        shadow(c, 4.4f, 16.6f);
        path.rewind();
        path.moveTo(4.6f, 21.8f);
        path.lineTo(9.6f, 17);
        path.lineTo(14.6f, 21.8f);
        c.drawPath(path, pen(dim, 1.5f));
        float turn = q == 1 ? 0 : 240 * part(.05f, .95f);
        reel(c, 5.8f, 6.6f, 3.9f, turn);
        reel(c, 13.4f, 5.6f, 4.6f, turn);
        path.rewind();
        path.moveTo(15.4f, 12.6f);
        path.lineTo(20.4f, 10.2f);
        path.lineTo(20.4f, 18);
        path.lineTo(15.4f, 15.8f);
        path.close();
        c.drawPath(path, fill(dim));
        box(c, 2, 10, 16.8f, 18.4f, 1.9f, main);
        box(c, 2, 10, 5.6f, 18.4f, 1.8f, dim);
        box(c, 7.6f, 12.2f, 14.4f, 14.2f, .9f, lit);
        c.drawLine(21, 10.6f, 21, 17.6f, pen(warm, 1.7f));
    }
    private void reel(Canvas c, float x, float y, float r, float turn) {
        c.drawCircle(x, y, r, fill(main));
        c.drawCircle(x, y, r - .9f, fill(lit));
        for (int i = 0; i < 3; i++) {
            double a = Math.toRadians(turn + 120 * i - 90);
            c.drawCircle(x + .52f * r * (float) Math.cos(a), y + .52f * r * (float) Math.sin(a), .24f * r, fill(dim));
        }
    }

    /** Words that somebody has given to the sea. */
    private void bottle(Canvas c) {
        int save = c.save();
        c.translate(12, 10.7f + .4f * press - 1.2f * bump);
        c.rotate(24 + 9 * swing);
        box(c, -1.7f, -11.6f, 1.7f, -7.4f, .9f, main);
        path.rewind();
        path.moveTo(-2.1f, -8.6f);
        path.lineTo(2.1f, -8.6f);
        path.lineTo(2.1f, -6.2f);
        path.cubicTo(2.1f, -3.4f, 6.1f, -3.2f, 6.1f, .6f);
        path.lineTo(6.1f, 7);
        path.cubicTo(6.1f, 9.2f, 4.9f, 10.4f, 2.7f, 10.4f);
        path.lineTo(-2.7f, 10.4f);
        path.cubicTo(-4.9f, 10.4f, -6.1f, 9.2f, -6.1f, 7);
        path.lineTo(-6.1f, .6f);
        path.cubicTo(-6.1f, -3.2f, -2.1f, -3.4f, -2.1f, -6.2f);
        path.close();
        c.drawPath(path, fill(dim));
        c.drawPath(path, pen(main, 1.3f));
        // The letter is rolled and tied. It has slid into a corner: a label would stand straight.
        c.rotate(-13 - 5 * swing, .4f, 8);
        box(c, -2.1f, -1.8f, 2.9f, 8.6f, 1.2f, cream);
        c.drawOval(-2.1f, -2.9f, 2.9f, -.7f, fill(dusk));
        c.drawRect(-2.1f, 1.8f, 2.9f, 3.6f, fill(warm));
        c.restoreToCount(save);
        path.rewind();
        float y = 19 - .8f * swing;
        path.moveTo(.8f, y + .6f);
        path.cubicTo(3.6f, y - 1.8f, 6.6f, y - 2, 9.4f, y - .4f);
        path.cubicTo(12, y + 1, 14, y + 1, 16.4f, y - .4f);
        path.cubicTo(18.6f, y - 1.6f, 21, y - 1.2f, 23.2f, y + .6f);
        path.cubicTo(20.4f, 24.6f, 3.6f, 24.6f, .8f, y + .6f);
        path.close();
        c.drawPath(path, pen(ground, 1.6f));
        c.drawPath(path, fill(main));
    }

    /** Today's page: every day the sun comes up again. */
    private void day(Canvas c) {
        shadow(c, 3, 21);
        box(c, 2.4f, 3.8f, 19.8f, 22, 2.6f, dim);
        box(c, 3.6f, 3.2f, 21.2f, 21.4f, 2.6f, cream);
        c.drawCircle(12.4f, 16.2f + 1.4f * press - 2 * bump, 3.7f, fill(warm));
        path.rewind();
        path.moveTo(3.6f, 16.4f);
        path.cubicTo(7, 15, 9.4f, 15.2f, 12.4f, 16.4f);
        path.cubicTo(15.4f, 17.6f, 18, 17.4f, 21.2f, 16.2f);
        path.lineTo(21.2f, 18);
        path.cubicTo(21.2f, 20.4f, 20.2f, 21.4f, 17.8f, 21.4f);
        path.lineTo(7, 21.4f);
        path.cubicTo(4.6f, 21.4f, 3.6f, 20.4f, 3.6f, 18);
        path.close();
        c.drawPath(path, fill(lit));
        path.rewind();
        path.moveTo(3.6f, 9.2f);
        path.lineTo(3.6f, 6.6f);
        path.cubicTo(3.6f, 4.2f, 4.6f, 3.2f, 7, 3.2f);
        path.lineTo(17.8f, 3.2f);
        path.cubicTo(20.2f, 3.2f, 21.2f, 4.2f, 21.2f, 6.6f);
        path.lineTo(21.2f, 9.2f);
        path.close();
        c.drawPath(path, fill(main));
        for (int i = 0; i < 2; i++) c.drawLine(8.2f + 8.4f * i, 1.8f + .8f * press, 8.2f + 8.4f * i, 5.4f, pen(dim, 1.8f));
    }

    /** Press play and it sails. */
    private void stream(Canvas c) {
        int save = c.save();
        c.translate(1.6f * bump, -1.2f * swing + .3f * press);
        c.rotate(-3 + 7 * swing, 12, 18);
        path.rewind();
        path.moveTo(7.2f, 5.6f);
        path.lineTo(20.2f, 10.2f);
        path.lineTo(7.2f, 14.8f);
        path.close();
        c.drawPath(path, soft(main, 1.8f));
        path.rewind();
        path.moveTo(7.2f, 5.6f);
        path.lineTo(20.2f, 10.2f);
        path.lineTo(7.2f, 10.2f);
        path.close();
        c.drawPath(path, soft(lit, 1.8f));
        c.drawLine(5.8f, 1.4f, 5.8f, 16.6f, pen(dim, 1.3f));
        path.rewind();
        path.moveTo(6.4f, 1.2f);
        path.lineTo(11, 2.4f);
        path.lineTo(6.4f, 3.6f);
        path.close();
        c.drawPath(path, soft(warm, .7f));
        path.rewind();
        path.moveTo(2.6f, 16.4f);
        path.lineTo(20.8f, 16.4f);
        path.cubicTo(19.8f, 19.4f, 18, 20.8f, 15, 20.8f);
        path.lineTo(7.4f, 20.8f);
        path.cubicTo(4.8f, 20.8f, 3.2f, 19.2f, 2.6f, 16.4f);
        path.close();
        c.drawPath(path, soft(dim, .6f));
        c.restoreToCount(save);
        float x = q == 1 ? 0 : 1.4f * (float) Math.sin(PI * part(0, 1));
        path.rewind();
        path.moveTo(1, 19.2f);
        path.cubicTo(4.4f, 17.6f - x, 7.4f, 17.8f, 10.4f, 19.2f);
        path.cubicTo(13.6f, 20.6f + x, 16, 20.4f, 18.4f, 19.2f);
        path.quadTo(20.8f, 18.2f, 23, 19);
        path.cubicTo(21, 23.6f, 3, 23.6f, 1, 19.2f);
        path.close();
        c.drawPath(path, fill(lit));
    }

    /** Things that last as long as the sand. */
    private void sand(Canvas c) {
        shadow(c, 4, 20);
        float angle = q == 1 ? 10 * press : 180 * spring(q);
        c.rotate(angle, 12, 12);
        // The sun does not turn with the glass. When it stands again the sand is where it was.
        float side = angle > 90 ? -1 : 1, t = part(.3f, 1);
        if (q == 1) t = 0;
        path.rewind();
        path.moveTo(5.8f, 4.4f);
        path.lineTo(18.2f, 4.4f);
        path.cubicTo(18.2f, 9.2f, 13.6f, 10, 13.6f, 12);
        path.cubicTo(13.6f, 14, 18.2f, 14.8f, 18.2f, 19.6f);
        path.lineTo(5.8f, 19.6f);
        path.cubicTo(5.8f, 14.8f, 10.4f, 14, 10.4f, 12);
        path.cubicTo(10.4f, 10, 5.8f, 9.2f, 5.8f, 4.4f);
        path.close();
        c.drawPath(path, fill(cream));
        float top = 4.8f + .4f * t, low = 5.2f - .4f * t, above = 12 - 3.4f * t, below = 15.4f - 3.4f * t;
        path.rewind();
        path.moveTo(12 - top, 7.4f - 2.8f * t);
        path.lineTo(12 + top, 7.4f - 2.8f * t);
        path.cubicTo(15.4f + 1.4f * t, 9.6f - 2.6f * t, 12.7f + 1.9f * t, 10 - 1.8f * t, 12.6f, above);
        path.lineTo(12.6f, below);
        path.cubicTo(14.6f - 1.9f * t, 15.8f - 1.8f * t, 16.8f - 1.4f * t, 17 - 2.6f * t, 12 + low, 19.4f - 2.8f * t);
        path.lineTo(12 - low, 19.4f - 2.8f * t);
        path.cubicTo(7.2f + 1.4f * t, 17 - 2.6f * t, 9.4f + 1.9f * t, 15.8f - 1.8f * t, 11.4f, below);
        path.lineTo(11.4f, above);
        path.cubicTo(11.3f - 1.9f * t, 10 - 1.8f * t, 8.6f - 1.4f * t, 9.6f - 2.6f * t, 12 - top, 7.4f - 2.8f * t);
        path.close();
        c.drawPath(path, fill(warm));
        c.drawLine(12 - 7.2f * side, 4, 12 - 7.2f * side, 20, pen(dim, 1.4f));
        c.drawLine(12 + 7.2f * side, 4, 12 + 7.2f * side, 20, pen(main, 1.4f));
        for (int i = -1; i <= 1; i += 2) {
            box(c, 3.2f, 10 + 8.4f * i, 20.8f, 14 + 8.4f * i, 1.7f, main);
            float y = 12 + 8.4f * i - .4f * side;
            c.drawLine(12, y, 12 + 6.8f * side, y, pen(lit, .9f));
        }
    }

    /** The bag of somebody who goes to work, with today's paper. */
    private void work(Canvas c) {
        shadow(c, 2.6f, 22.4f);
        c.rotate(5 * swing, 12, 4);
        int save = c.save();
        c.translate(0, 1.2f * press - 1.4f * bump);
        c.rotate(14, 18, 8);
        box(c, 15.4f, 2.6f, 20.4f, 14, .8f, cream);
        c.drawLine(17, 4.8f, 18.8f, 4.8f, pen(lit, .9f));
        c.restoreToCount(save);
        path.rewind();
        path.moveTo(7.6f, 8.4f);
        path.lineTo(7.6f, 6.4f);
        path.cubicTo(7.6f, 4.2f, 8.6f, 3.2f, 10.6f, 3.2f);
        path.lineTo(12.4f, 3.2f);
        path.cubicTo(14.4f, 3.2f, 15.4f, 4.2f, 15.4f, 6.4f);
        path.lineTo(15.4f, 8.4f);
        c.drawPath(path, pen(dim, 1.8f));
        box(c, 1.4f, 7.4f, 22.4f, 21.6f, 3, dim);
        path.rewind();
        path.moveTo(1.4f, 11);
        path.cubicTo(1.4f, 8.4f, 2.4f, 7.4f, 5, 7.4f);
        path.lineTo(18.8f, 7.4f);
        path.cubicTo(21.4f, 7.4f, 22.4f, 8.4f, 22.4f, 11);
        path.lineTo(22.4f, 12);
        path.cubicTo(20, 15.6f, 3.8f, 15.6f, 1.4f, 12);
        path.close();
        c.drawPath(path, fill(main));
        c.drawLine(13.4f, 9, 19.4f, 9, pen(lit, .9f));
        box(c, 9.8f, 12.2f - 1.2f * bump, 14, 17.2f - 1.2f * bump, 1.2f, warm);
    }

    /** Many small islands, each with its own rules: this is one. */
    private void island(Canvas c) {
        c.drawCircle(18, 7.2f + 1.6f * press - 1.4f * bump, 3.4f, fill(warm));
        path.rewind();
        path.moveTo(1, 20.2f);
        path.cubicTo(4.4f, 18.6f, 7, 18.8f, 10, 20);
        path.cubicTo(13.4f, 21.4f, 16, 21, 18.4f, 20);
        path.quadTo(20.8f, 19, 23, 19.8f);
        path.cubicTo(21, 23.4f, 3, 23.4f, 1, 20.2f);
        path.close();
        c.drawPath(path, fill(lit));
        path.rewind();
        path.moveTo(3.4f, 19.6f);
        path.cubicTo(5.4f, 15.6f, 15.6f, 15, 19.4f, 19.8f);
        path.cubicTo(15, 21.4f, 8, 20.8f, 3.4f, 19.6f);
        path.close();
        c.drawPath(path, fill(beach));
        c.rotate(7 * swing, 11, 18);
        path.rewind();
        path.moveTo(10.2f, 17.8f);
        path.cubicTo(12, 14.2f, 11.6f, 10.6f, 9.4f, 7.8f);
        c.drawPath(path, pen(dim, 1.7f));
        for (int i = 0; i < 5; i++) {
            // Each leaf rises from the crown and falls under its own weight.
            float x = LEAVES[i * 2], y = LEAVES[i * 2 + 1];
            path.rewind();
            path.moveTo(9.4f, 8);
            path.cubicTo(9.4f + .3f * x, 8 + .3f * y - 3.6f, 9.4f + .9f * x, 8 + .3f * y - 3, 9.4f + x, 8 + y);
            path.cubicTo(9.4f + .72f * x, 8 + .5f * y - .6f, 9.4f + .4f * x, 8 + .4f * y - .2f, 9.4f, 8);
            path.close();
            c.drawPath(path, soft(i > 2 ? main : dim, .7f));
        }
    }
    private static final float[] LEAVES = {-8.2f, 1, -5, 5, -3.6f, -4.6f, 4.8f, 5.2f, 8, 1.6f};

    /** The open-air cinema, with the comments of everybody that cross the picture. */
    private void cinema(Canvas c) {
        box(c, 1.2f, 2.2f, 21.6f, 17.6f, 2.2f, dim);
        box(c, 2.4f, 1.6f, 22.8f, 17, 2.2f, main);
        path.rewind();
        block(4, 3.2f, 21.2f, 15.4f, 1.1f);
        c.drawPath(path, fill(cream));
        int save = c.save();
        c.clipPath(path);
        path.rewind();
        path.moveTo(3, 11.6f);
        path.cubicTo(8, 9.2f, 11, 9.8f, 14, 11.2f);
        path.cubicTo(17, 12.4f, 19, 12, 22, 10.8f);
        path.lineTo(22, 16);
        path.lineTo(3, 16);
        path.close();
        c.drawPath(path, fill(lit));
        float run = q == 1 ? 0 : 20 * part(0, .95f);
        for (int i = 0; i < 3; i++) for (int k = 0; k < 2; k++) {
            float x = 20 * k - run + (i == 1 ? .8f : 0) * press;
            c.drawLine(WORDS[i][0] + x, WORDS[i][1], WORDS[i][2] + x, WORDS[i][1], pen(i == 1 ? warm : main, 1.7f));
        }
        c.restoreToCount(save);
        for (int i = 0; i < 3; i++) {
            float x = 5.2f + 7.1f * i, y = (i == 1 ? 18.4f : 19) - (i == 1 ? 1 : .5f) * bump;
            c.drawCircle(x, y, 1.9f, fill(dim));
            path.rewind();
            path.moveTo(x - 3.2f, 23);
            path.cubicTo(x - 3, y + 1.6f, x + 3, y + 1.6f, x + 3.2f, 23);
            path.close();
            c.drawPath(path, fill(dim));
        }
    }
    private static final float[][] WORDS = {{6.2f, 5.8f, 12}, {12.4f, 8.8f, 18.8f}, {6.4f, 13, 10.4f}};

    /** The whole sea, and one sail on it. */
    private void globe(Canvas c) {
        shadow(c, 6, 18.4f);
        c.drawCircle(12, 11.8f, 9.8f, fill(main));
        path.rewind();
        path.moveTo(12, 2);
        path.cubicTo(-1, 2.2f, -1, 21.4f, 12, 21.6f);
        path.cubicTo(4.4f, 19.4f, 4.4f, 4.2f, 12, 2);
        path.close();
        c.drawPath(path, fill(dim));
        float turn = 6.4f * (q == 1 ? 1 : (float) Math.cos(2 * PI * part(0, .9f)));
        path.rewind();
        path.moveTo(12, 2.6f);
        path.cubicTo(12 + turn, 5.4f, 12 + turn, 18.2f, 12, 21);
        path.cubicTo(12 - turn, 18.2f, 12 - turn, 5.4f, 12, 2.6f);
        path.moveTo(4, 7.6f);
        path.quadTo(12, 9.8f, 20, 7.6f);
        c.drawPath(path, pen(lit, 1));
        int save = c.save();
        c.translate(12.6f + bump, 15.2f - .6f * bump);
        c.rotate(4 + 9 * swing);
        path.rewind();
        path.moveTo(.4f, -1);
        path.lineTo(.4f, -8.8f);
        path.quadTo(4.8f, -6, 5.4f, -1);
        path.close();
        c.drawPath(path, soft(warm, .9f));
        path.rewind();
        path.moveTo(-1.6f, -1);
        path.lineTo(-1.6f, -5.6f);
        path.quadTo(-2.6f, -3, -4.2f, -1);
        path.close();
        path.moveTo(-5.2f, .9f);
        path.lineTo(6.2f, .9f);
        path.quadTo(5, 4.2f, 2, 4.2f);
        path.lineTo(-1.6f, 4.2f);
        path.quadTo(-4.2f, 4.2f, -5.2f, .9f);
        path.close();
        c.drawPath(path, soft(cream, .8f));
        c.restoreToCount(save);
        // The water ends where the globe ends.
        path.rewind();
        path.moveTo(3.15f, 16);
        path.cubicTo(6, 15.4f - swing, 7.6f, 17.4f, 11, 17.4f);
        path.cubicTo(14.4f, 17.4f, 16, 15.4f + swing, 20.85f, 16);
        path.arcTo(2.2f, 2, 21.8f, 21.6f, 25.4f, 129.2f, false);
        path.close();
        c.drawPath(path, fill(lit));
    }
}
