package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * A small picture for each place Riva can read: a print, a clip, a spool of thread. They say what one finds there and
 * are drawn for Riva; none of them is, or recalls, the mark or the colors of the site.
 */
final class SiteMark extends RivaIcon {
    private static final int IRIS = 0, LAGUNA = 1, CORAL = 2, OCEAN = 3, SUN = 4, PLUM = 5;
    private static final float PI = (float) Math.PI;
    private static final float[] SOUND = {2.1f, 4.6f, 6.4f, 3.4f};
    private static final float[][] WORDS = {{5, 8, 14}, {9, 12, 19}, {4.4f, 16, 10.4f}, {13.6f, 16, 17.6f}};

    final Forms.Kind form;
    /** Ground of the shape that carries the picture. */
    final int ground;
    private final String site;
    private final int main, soft, warm;

    SiteMark(Ui u, String site, int size) {
        super("site", u.onTint, size);
        this.site = site;
        int a, b;
        switch (site) {
            case "Instagram": form = Forms.Kind.SHELL; a = LAGUNA; b = SUN; break;
            case "TikTok": form = Forms.Kind.PEBBLE; a = IRIS; b = SUN; break;
            case "Facebook": form = Forms.Kind.HELM; a = CORAL; b = LAGUNA; break;
            case "X": form = Forms.Kind.KITE; a = LAGUNA; b = CORAL; break;
            case "Threads": form = Forms.Kind.SUN; a = PLUM; b = LAGUNA; break;
            case "Pinterest": form = Forms.Kind.DROP; a = OCEAN; b = SUN; break;
            case "Bluesky": form = Forms.Kind.ROCK; a = CORAL; b = SUN; break;
            case "Twitch": form = Forms.Kind.FAN; a = LAGUNA; b = SUN; break;
            case "Imgur": form = Forms.Kind.BUOY; a = PLUM; b = SUN; break;
            case "Reddit": form = Forms.Kind.SHELL; a = OCEAN; b = LAGUNA; break;
            case "Vimeo": form = Forms.Kind.PEBBLE; a = CORAL; b = SUN; break;
            case "Tumblr": form = Forms.Kind.KITE; a = IRIS; b = CORAL; break;
            case "Dailymotion": form = Forms.Kind.HELM; a = LAGUNA; b = SUN; break;
            case "Streamable": form = Forms.Kind.DROP; a = LAGUNA; b = OCEAN; break;
            case "Snapchat": form = Forms.Kind.FAN; a = PLUM; b = CORAL; break;
            case "LinkedIn": form = Forms.Kind.SUN; a = CORAL; b = SUN; break;
            case "Mastodon": form = Forms.Kind.ROCK; a = LAGUNA; b = SUN; break;
            case "Bilibili": form = Forms.Kind.BUOY; a = IRIS; b = LAGUNA; break;
            default: form = Forms.Kind.BUOY; a = OCEAN; b = SUN;
        }
        int tone = hue(u, a);
        ground = Ui.mix(u.surface, tone, u.dark ? .23f : .15f);
        main = u.dark ? Ui.mix(tone, 0xffffffff, .16f) : Ui.mix(tone, 0xff0c1030, .16f);
        soft = Ui.mix(ground, main, .4f);
        warm = u.dark ? hue(u, b) : Ui.mix(hue(u, b), 0xffffffff, .12f);
    }

    /** The colors of the bay, all leaning a little towards the chosen palette. */
    private static int hue(Ui u, int which) {
        int[] set = u.dark ? Ui.NIGHT : Ui.DAY;
        int c = which == SUN ? u.sun : which == PLUM ? Ui.mix(set[IRIS], set[CORAL], .55f) : set[which];
        return Ui.mix(c, u.accent, .16f);
    }

    private Paint fill(int color) { return tone(color, Paint.Style.FILL, 0); }
    private Paint pen(int color, float width) { return tone(color, Paint.Style.STROKE, width); }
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

    @Override void paint(Canvas c) {
        // One small jump of the whole, then whatever the thing does.
        float up = 1 + .05f * bump - .07f * press;
        c.scale(up, up, 12, 12);
        switch (site) {
            case "Instagram": print(c); break;
            case "TikTok": clip(c); break;
            case "Facebook": talk(c); break;
            case "X": horn(c); break;
            case "Threads": spool(c); break;
            case "Pinterest": pin(c); break;
            case "Bluesky": cloud(c); break;
            case "Twitch": clapper(c); break;
            case "Imgur": pile(c); break;
            case "Reddit": votes(c); break;
            case "Vimeo": film(c); break;
            case "Tumblr": note(c); break;
            case "Dailymotion": day(c); break;
            case "Streamable": stream(c); break;
            case "Snapchat": sand(c); break;
            case "LinkedIn": work(c); break;
            case "Mastodon": island(c); break;
            case "Bilibili": crowd(c); break;
            default: globe(c);
        }
    }

    /** A photo print of a sunset, a little askew. */
    private void print(Canvas c) {
        c.rotate(-7 + 10 * swing, 12, 12);
        box(c, 3.4f, 2.2f, 20.6f, 21.8f, 2.4f, main);
        path.rewind();
        block(5.7f, 4.5f, 18.3f, 16.3f, 1.1f);
        c.drawPath(path, fill(ground));
        int save = c.save();
        c.clipPath(path);
        c.drawCircle(14.6f, 11.4f + 2.4f * press - 2.6f * bump, 2.9f, fill(warm));
        path.rewind();
        path.moveTo(5, 10.6f);
        path.cubicTo(7.4f, 9.4f, 9, 10, 10.8f, 11.6f);
        path.cubicTo(12.8f, 13.4f, 15.6f, 13.4f, 19, 12.4f);
        path.lineTo(19, 17);
        path.lineTo(5, 17);
        path.close();
        c.drawPath(path, fill(soft));
        c.restoreToCount(save);
    }

    /** A tall clip and the sound that comes with it. */
    private void clip(Canvas c) {
        box(c, 5, 1.6f, 19, 22.4f, 3.8f, main);
        for (int i = 0; i < 4; i++) {
            float h = SOUND[i] * (1 - .4f * press) + (q == 1 ? 0 : 2.6f * (float) Math.sin(2 * PI * (2 * q + .3f * i)) * (1 - q));
            h = Math.max(.4f, Math.min(6.8f, h));
            c.drawLine(8.1f + 2.6f * i, 12 - h, 8.1f + 2.6f * i, 12 + h, pen(i == 2 ? warm : ground, 1.6f));
        }
    }

    /** Two people talking. */
    private void talk(Canvas c) {
        int save = c.save();
        c.translate(1.2f * swing, -.8f * bump);
        path.rewind();
        block(9.4f, 2.8f, 22.4f, 12.8f, 4.4f);
        path.moveTo(17.4f, 11.6f);
        path.quadTo(18.4f, 14.6f, 21.2f, 15.4f);
        path.quadTo(21.4f, 12.8f, 20.6f, 10.6f);
        path.close();
        c.drawPath(path, fill(warm));
        c.restoreToCount(save);
        c.translate(-1.2f * swing, 0);
        path.rewind();
        block(1.4f, 7.8f, 16.6f, 18.6f, 4.8f);
        path.moveTo(3.4f, 15.8f);
        path.quadTo(3.6f, 19.4f, 2.4f, 21.6f);
        path.quadTo(6.6f, 21, 8.6f, 18);
        path.close();
        c.drawPath(path, pen(ground, 2.2f));
        c.drawPath(path, fill(main));
        for (int i = 0; i < 3; i++) {
            float t = q * 1.6f - .2f * i, hop = t > 0 && t < 1 ? 1.7f * (float) Math.sin(PI * t) : 0;
            c.drawCircle(5.4f + 3.6f * i, 13.2f - hop, 1.15f, fill(ground));
        }
    }

    /** A horn that speaks to the whole square. */
    private void horn(Canvas c) {
        c.rotate(-14 + 9 * swing, 9, 13);
        box(c, 6.4f, 13.6f, 10.4f, 21.2f, 1.7f, soft);
        path.rewind();
        path.moveTo(4.6f, 8.6f);
        path.lineTo(8.6f, 8.6f);
        path.cubicTo(11, 8.4f, 13.6f, 6.6f, 15.2f, 4.6f);
        path.cubicTo(16.2f, 3.4f, 17.6f, 3.8f, 17.6f, 5.4f);
        path.lineTo(17.6f, 19);
        path.cubicTo(17.6f, 20.6f, 16.2f, 21, 15.2f, 19.8f);
        path.cubicTo(13.6f, 17.8f, 11, 16, 8.6f, 15.8f);
        path.lineTo(4.6f, 15.8f);
        path.cubicTo(1, 15.8f, 1, 8.6f, 4.6f, 8.6f);
        path.close();
        c.drawPath(path, fill(main));
        c.drawLine(9, 9.4f, 9, 15, pen(ground, 1.3f));
        path.rewind();
        float far = 1.4f * bump;
        path.moveTo(20.2f + far, 9);
        path.quadTo(22.2f + far, 12.2f, 20.2f + far, 15.4f);
        c.drawPath(path, pen(warm, 1.9f));
    }

    /** A spool, with the end of the thread already loose. */
    private void spool(Canvas c) {
        path.rewind();
        path.moveTo(17, 16.4f);
        path.cubicTo(20.6f, 16.6f, 22.6f, 14.8f - swing, 21.6f, 12.4f);
        path.cubicTo(20.8f, 10.4f, 19, 11.6f, 19.8f, 13.4f + 2 * swing);
        c.drawPath(path, pen(warm, 1.5f));
        path.rewind();
        path.moveTo(5.4f, 5.6f);
        path.lineTo(16.6f, 5.6f);
        path.cubicTo(17.6f, 9.6f, 17.6f, 14.4f, 16.6f, 18.4f);
        path.lineTo(5.4f, 18.4f);
        path.cubicTo(4.4f, 14.4f, 4.4f, 9.6f, 5.4f, 5.6f);
        path.close();
        c.drawPath(path, fill(warm));
        int save = c.save();
        c.clipPath(path);
        float run = 3.2f * (q == 1 ? 0 : 2 * part(0, 1));
        for (int i = -2; i < 5; i++) {
            float y = 7 + 3.2f * i + run % 3.2f;
            path.rewind();
            path.moveTo(4, y + 1.4f);
            path.quadTo(11, y + 1.8f, 18, y - .8f);
            c.drawPath(path, pen(ground, 1));
        }
        c.restoreToCount(save);
        box(c, 2.8f, 2.4f, 19.2f, 6.2f, 1.8f, main);
        box(c, 2.8f, 17.8f, 19.2f, 21.6f, 1.8f, main);
    }

    /** A push pin, on its way into the board. */
    private void pin(Canvas c) {
        c.rotate(32, 12, 12);
        float in = 1.6f * press - 2.2f * bump;
        c.translate(0, in);
        c.drawLine(12, 15, 12, 22.4f - in, pen(soft, 1.7f));
        path.rewind();
        path.moveTo(8.9f, 4);
        path.lineTo(15.1f, 4);
        path.cubicTo(14.7f, 7.4f, 15, 9.4f, 16, 11);
        path.lineTo(8, 11);
        path.cubicTo(9, 9.4f, 9.3f, 7.4f, 8.9f, 4);
        path.close();
        c.drawPath(path, fill(warm));
        box(c, 6.6f, 1.4f, 17.4f, 5, 1.7f, main);
        path.rewind();
        path.moveTo(5.4f, 14.4f);
        path.cubicTo(5.4f, 11.6f, 7.4f, 10.4f, 9.2f, 10.4f);
        path.lineTo(14.8f, 10.4f);
        path.cubicTo(16.6f, 10.4f, 18.6f, 11.6f, 18.6f, 14.4f);
        path.cubicTo(18.6f, 15.4f, 18.2f, 15.8f, 17.2f, 15.8f);
        path.lineTo(6.8f, 15.8f);
        path.cubicTo(5.8f, 15.8f, 5.4f, 15.4f, 5.4f, 14.4f);
        path.close();
        c.drawPath(path, fill(main));
    }

    /** A cloud that lets the sun through. */
    private void cloud(Canvas c) {
        c.drawCircle(15.8f, 8.4f + 2 * press - 1.8f * bump, 4.9f, fill(warm));
        c.translate(-2 * swing, 0);
        path.rewind();
        path.moveTo(6.6f, 20.4f);
        path.cubicTo(3.4f, 20.4f, 1.4f, 18.4f, 1.4f, 15.8f);
        path.cubicTo(1.4f, 13.4f, 3.2f, 11.5f, 5.6f, 11.3f);
        path.cubicTo(6.2f, 8.4f, 8.6f, 6.6f, 11.4f, 6.8f);
        path.cubicTo(14.4f, 7, 16.4f, 9, 16.8f, 11.8f);
        path.cubicTo(20.2f, 11.5f, 22.6f, 13.4f, 22.6f, 16);
        path.cubicTo(22.6f, 18.6f, 20.6f, 20.4f, 17.8f, 20.4f);
        path.close();
        c.drawPath(path, pen(ground, 2));
        c.drawPath(path, fill(main));
    }

    private void clapper(Canvas c) {
        box(c, 2.4f, 9.6f, 21.6f, 21.4f, 2.8f, main);
        c.drawLine(6.4f, 14, 14.4f, 14, pen(ground, 1.5f));
        c.drawLine(6.4f, 17.4f, 11, 17.4f, pen(ground, 1.5f));
        // It opens under the finger and claps when it is let go.
        c.rotate(-13 - 11 * press + 14 * Math.abs(swing), 3.4f, 8.6f);
        path.rewind();
        block(2.4f, 4.4f, 21.6f, 9, 1.6f);
        c.drawPath(path, fill(main));
        c.clipPath(path);
        for (int i = 0; i < 3; i++) {
            path.rewind();
            path.moveTo(6.2f + 5.6f * i, 4.2f);
            path.lineTo(9 + 5.6f * i, 4.2f);
            path.lineTo(7 + 5.6f * i, 9.2f);
            path.lineTo(4.2f + 5.6f * i, 9.2f);
            path.close();
            c.drawPath(path, fill(warm));
        }
    }

    /** Pictures on top of pictures. */
    private void pile(Canvas c) {
        float open = 1 + .5f * bump - .5f * press;
        for (int i = 2; i >= 0; i--) {
            int save = c.save();
            c.rotate((9 * i - 6) * open, 6, 21);
            path.rewind();
            block(3.8f, 5.4f, 16.8f, 20.4f, 2.4f);
            c.drawPath(path, pen(ground, 1.8f));
            c.drawPath(path, fill(i == 0 ? main : i == 1 ? warm : soft));
            if (i == 0) {
                c.drawCircle(7.8f, 9.6f, 1.5f, fill(ground));
                path.rewind();
                path.moveTo(5.6f, 17.8f);
                path.cubicTo(7.4f, 14, 9, 13.4f, 10.4f, 15.4f);
                path.cubicTo(11.6f, 12.6f, 13.6f, 12.4f, 15, 15.4f);
                path.lineTo(15, 17.8f);
                path.quadTo(15, 18.6f, 14.2f, 18.6f);
                path.lineTo(6.4f, 18.6f);
                path.close();
                c.drawPath(path, fill(ground));
            }
            c.restoreToCount(save);
        }
    }

    /** What rises, and what is said under it. */
    private void votes(Canvas c) {
        float lift = 1.4f * press - 2.4f * bump;
        path.rewind();
        path.moveTo(9.7f, 2.9f + lift);
        path.cubicTo(11, 1.4f + lift, 13, 1.4f + lift, 14.3f, 2.9f + lift);
        path.lineTo(18.8f, 7.6f + lift);
        path.cubicTo(20, 9 + lift, 19.4f, 10.3f + lift, 17.8f, 10.3f + lift);
        path.lineTo(15.4f, 10.3f + lift);
        path.lineTo(15.4f, 13);
        path.quadTo(15.4f, 14.2f, 14.2f, 14.2f);
        path.lineTo(9.8f, 14.2f);
        path.quadTo(8.6f, 14.2f, 8.6f, 13);
        path.lineTo(8.6f, 10.3f + lift);
        path.lineTo(6.2f, 10.3f + lift);
        path.cubicTo(4.6f, 10.3f + lift, 4, 9 + lift, 5.2f, 7.6f + lift);
        path.close();
        c.drawPath(path, fill(main));
        c.drawLine(4.2f, 17.6f, 19.8f, 17.6f, pen(warm, 2.1f));
        c.drawLine(8, 21.4f, 19.8f - 2 * swing, 21.4f, pen(soft, 2.1f));
    }

    private void film(Canvas c) {
        c.rotate(-12, 12, 12);
        path.rewind();
        block(1.8f, 4, 22.2f, 20, 2.2f);
        c.drawPath(path, fill(main));
        c.clipPath(path);
        // The strip runs one frame forward.
        c.translate(-11.4f * (q == 1 ? 0 : part(.05f, .8f)), 0);
        for (int i = 0; i < 9; i++) for (int k = 0; k < 2; k++)
            c.drawRoundRect(3.2f + 3.8f * i, k == 0 ? 5.4f : 16.9f, 5.2f + 3.8f * i, k == 0 ? 7.1f : 18.6f, .6f, .6f, fill(ground));
        for (int i = 0; i < 3; i++) {
            float x = 3.2f + 11.4f * i;
            box(c, x, 8.8f, x + 9.8f, 15.2f, 1.1f, i == 1 ? soft : ground);
            c.drawCircle(x + 6.6f, 11.4f, 1.7f, fill(warm));
        }
    }

    private void note(Canvas c) {
        c.rotate(6 * swing, 12, 21);
        path.rewind();
        path.moveTo(7.4f, 2.2f);
        path.lineTo(13.6f, 2.2f);
        path.lineTo(19.8f, 8.4f);
        path.lineTo(19.8f, 18.6f);
        path.cubicTo(19.8f, 20.8f, 18.8f, 21.8f, 16.6f, 21.8f);
        path.lineTo(7.4f, 21.8f);
        path.cubicTo(5.2f, 21.8f, 4.2f, 20.8f, 4.2f, 18.6f);
        path.lineTo(4.2f, 5.4f);
        path.cubicTo(4.2f, 3.2f, 5.2f, 2.2f, 7.4f, 2.2f);
        path.close();
        c.drawPath(path, fill(main));
        path.rewind();
        path.moveTo(13.6f, 1.6f);
        path.lineTo(20.4f, 8.4f);
        path.lineTo(16, 8.4f);
        path.cubicTo(14.2f, 8.4f, 13.6f, 7.8f, 13.6f, 6);
        path.close();
        c.drawPath(path, fill(warm));
        float write = q == 1 ? 1 : part(.05f, .7f);
        c.drawLine(7.8f, 12.2f, 7.8f + 8.4f * Math.min(1, write * 2), 12.2f, pen(ground, 1.6f));
        if (write > .5f) c.drawLine(7.8f, 16.4f, 7.8f + 5 * (write * 2 - 1), 16.4f, pen(ground, 1.6f));
    }

    /** Today's page, with something to watch. */
    private void day(Canvas c) {
        box(c, 2.8f, 4, 21.2f, 21.6f, 3.6f, main);
        box(c, 4.9f, 9.4f, 19.1f, 19.5f, 1.8f, ground);
        c.drawLine(7.8f, 2.4f + .8f * press, 7.8f, 5.8f, pen(warm, 2));
        c.drawLine(16.2f, 2.4f + .8f * press, 16.2f, 5.8f, pen(warm, 2));
        float grow = 1 - .16f * press + .2f * swing;
        c.scale(grow, grow, 12, 14.4f);
        triangle(c, 12.4f, 14.4f, 3.3f, warm);
    }
    private void triangle(Canvas c, float x, float y, float r, int color) {
        path.rewind();
        path.moveTo(x - .62f * r, y - .9f * r);
        path.lineTo(x + .95f * r, y);
        path.lineTo(x - .62f * r, y + .9f * r);
        path.close();
        tone(color, Paint.Style.FILL_AND_STROKE, .5f * r);
        c.drawPath(path, p);
    }

    /** A film carried by the current. */
    private void stream(Canvas c) {
        int save = c.save();
        c.translate(0, -1.6f * swing + press);
        c.rotate(-8 + 10 * swing, 12, 12);
        triangle(c, 11.8f, 8.4f, 5.4f, main);
        c.restoreToCount(save);
        for (int i = 0; i < 2; i++) {
            float y = 16.6f + 4 * i, x = -4 - 3 * i + (q == 1 ? 0 : 9.2f * part(0, 1));
            path.rewind();
            path.moveTo(1.8f, y);
            path.cubicTo(4.6f, y - 2.6f - x * .02f, 6.6f, y - 2.6f, 9, y);
            path.cubicTo(11.4f, y + 2.6f, 13.2f, y + 2.6f, 15.6f, y);
            path.cubicTo(17.4f, y - 2, 19.6f, y - 2.4f, 22.2f, y - .6f);
            c.drawPath(path, pen(i == 0 ? warm : soft, 2.2f));
        }
    }

    /** Things that last as long as the sand. */
    private void sand(Canvas c) {
        c.rotate(q == 1 ? 10 * press : 180 * spring(q), 12, 12);
        path.rewind();
        path.moveTo(6.4f, 4.4f);
        path.lineTo(17.6f, 4.4f);
        path.cubicTo(17.6f, 9, 13.8f, 10, 13.8f, 12);
        path.cubicTo(13.8f, 14, 17.6f, 15, 17.6f, 19.6f);
        path.lineTo(6.4f, 19.6f);
        path.cubicTo(6.4f, 15, 10.2f, 14, 10.2f, 12);
        path.cubicTo(10.2f, 10, 6.4f, 9, 6.4f, 4.4f);
        path.close();
        c.drawPath(path, fill(soft));
        path.rewind();
        path.moveTo(8, 7.4f);
        path.lineTo(16, 7.4f);
        path.cubicTo(15, 9.4f, 12.8f, 10.2f, 12.6f, 12);
        path.cubicTo(12.8f, 15.6f, 15.8f, 15.4f, 16.6f, 19);
        path.lineTo(7.4f, 19);
        path.cubicTo(8.2f, 15.4f, 11.2f, 15.6f, 11.4f, 12);
        path.cubicTo(11.2f, 10.2f, 9, 9.4f, 8, 7.4f);
        path.close();
        c.drawPath(path, fill(warm));
        box(c, 4, 1.8f, 20, 5.2f, 1.7f, main);
        box(c, 4, 18.8f, 20, 22.2f, 1.7f, main);
    }

    private void work(Canvas c) {
        c.rotate(5 * swing, 12, 4);
        path.rewind();
        path.moveTo(8, 8);
        path.lineTo(8, 6.2f);
        path.cubicTo(8, 4.2f, 9, 3.4f, 10.8f, 3.4f);
        path.lineTo(13.2f, 3.4f);
        path.cubicTo(15, 3.4f, 16, 4.2f, 16, 6.2f);
        path.lineTo(16, 8);
        c.drawPath(path, pen(soft, 2.1f));
        box(c, 1.8f, 7, 22.2f, 20.8f, 3.4f, main);
        path.rewind();
        path.moveTo(1.8f, 12.4f);
        path.cubicTo(7, 14.8f, 17, 14.8f, 22.2f, 12.4f);
        c.drawPath(path, pen(ground, 1.4f));
        box(c, 9.8f, 11.8f - 1.2f * bump, 14.2f, 16.8f - 1.2f * bump, 1.4f, warm);
    }

    /** Many small islands, each with its own rules: this is one. */
    private void island(Canvas c) {
        c.drawCircle(17.4f, 7.4f + 1.6f * press - 1.4f * bump, 3.2f, fill(warm));
        int save = c.save();
        c.rotate(9 * swing, 10, 18);
        path.rewind();
        path.moveTo(9.4f, 18);
        path.cubicTo(10.4f, 14.4f, 10.4f, 11.4f, 9.4f, 8.4f);
        c.drawPath(path, pen(main, 2));
        for (int i = 0; i < 4; i++) {
            float side = i < 2 ? -1 : 1, low = i % 2;
            path.rewind();
            path.moveTo(9.4f, 8.6f);
            path.cubicTo(9.4f + side * 2.4f, 5.2f + 1.6f * low, 9.4f + side * 5.4f, 4.8f + 2.8f * low, 9.4f + side * (7 - .8f * low), 7.6f + 4.2f * low);
            path.cubicTo(9.4f + side * 4.8f, 7 + 2.6f * low, 9.4f + side * 2.4f, 7.4f + 1.6f * low, 9.4f, 8.6f);
            path.close();
            tone(main, Paint.Style.FILL_AND_STROKE, .8f);
            c.drawPath(path, p);
        }
        c.restoreToCount(save);
        path.rewind();
        path.moveTo(3.6f, 19.2f);
        path.cubicTo(6, 15.8f, 15, 15.4f, 19, 19.2f);
        path.close();
        tone(main, Paint.Style.FILL_AND_STROKE, 1);
        c.drawPath(path, p);
        c.drawLine(2.4f + 1.4f * swing, 21.8f, 21.6f + 1.4f * swing, 21.8f, pen(soft, 1.8f));
    }

    /** Comments that cross the picture while it runs. */
    private void crowd(Canvas c) {
        path.rewind();
        block(1.8f, 4, 22.2f, 20, 4);
        c.drawPath(path, fill(main));
        c.clipPath(path);
        float run = q == 1 ? 0 : 24 * part(0, .95f);
        for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) {
            float x = 24 * k - run + (i == 1 ? .8f : 0) * press;
            c.drawLine(WORDS[i][0] + x, WORDS[i][1], WORDS[i][2] + x, WORDS[i][1], pen(i == 1 ? warm : i == 3 ? soft : ground, 2));
        }
    }

    private void globe(Canvas c) {
        path.rewind();
        path.addCircle(12, 12, 9.8f, Path.Direction.CW);
        c.drawPath(path, fill(main));
        float turn = 4.6f * (q == 1 ? 1 : (float) Math.cos(2 * PI * part(0, .9f)));
        path.rewind();
        path.moveTo(12, 2.6f);
        path.cubicTo(12 + turn * 1.3f, 7.4f, 12 + turn * 1.3f, 16.6f, 12, 21.4f);
        path.cubicTo(12 - turn * 1.3f, 16.6f, 12 - turn * 1.3f, 7.4f, 12, 2.6f);
        path.moveTo(3.4f, 9);
        path.quadTo(12, 11.6f, 20.6f, 9);
        c.drawPath(path, pen(ground, 1.4f));
        c.drawCircle(18, 17.6f, 4.4f, fill(ground));
        c.drawCircle(18, 17.6f - .8f * bump, 2.9f, fill(warm));
    }
}
