package io.github.hoffo1987.riva;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * A pocket-sized Riviera that is also the queue: every active download is a boat on its way to the harbor.
 * Still artwork is kept in display lists, water, boats and life are drawn at every frame.
 */
final class RivaBay extends BayInk {
    /** One download seen from the shore. */
    static final class Boat {
        final long id;
        /** Where it is and where it should be, 0 under the headland and 1 at the jetty. */
        float at, to;
        /** Its place in the lane, which leaves room to the others, and the one it is moving to. */
        float way, goal;
        /** 1 while it can be seen. */
        float here;
        /** 1 with the sails up. */
        float hoist = 1;
        /** The download is over; arrived says that there is something to celebrate. */
        boolean done, arrived;
        /** Seconds since it touched the jetty. */
        float moored;
        final RivaSail rig;
        Boat(long id, RivaSail rig) { this.id = id; this.rig = rig; }
    }

    private static final int[] BANDS = {0xff2f9c96, 0xffffb63d, 0xffe2574c, 0xff5b7de0};
    private static final int SKY = 0, HIGH = 1, LOW = 2, HILLS = 3, LAND = 4;

    final List<Boat> fleet = new ArrayList<>();
    /** Set by whoever moves the scene: wind and heel, sideways and vertical parallax, scroll of the page in dp. */
    float wind = .2f, heel, pan, nod, lift, push;
    /** Where the text over the sky ends, in dp. Read by size. */
    int title;
    /** What the shell covers on the left, in dp. */
    float left;
    /** Set where a first frame at once counts more than a complete one. late says that something is still on its way. */
    boolean eager, late;
    /** Seconds since the last arrival, negative when it is over. */
    float party = -1;
    /** The circle left by a finger: x, y from the horizon, seconds. */
    float touchX, touchY, touched = -1;
    /** A gust that crosses the picture: 0..1, and the side it blows to. */
    float gale = 1, galeSide = 1;

    /** Threads that paint, gone when they have nothing to do. */
    static final ThreadPoolExecutor HANDS = new ThreadPoolExecutor(3, 3, 2, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> new Thread(r, "Riva bay"));
    static { HANDS.allowCoreThreadTimeOut(true); }
    private final Sheet[] sheets = new Sheet[LAND + 1];
    private FutureTask<?> boat;
    private static final int GUSTS = 4, STEPS = 30;
    private float[] gusts;
    private int[] gustTints;
    private short[] gustOrder;
    private final Paint smooth = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Ui ui;
    private final BayLight sun;
    private RivaSail sail;
    private final int foam, buoy, buoyShade, seed = (int) (System.nanoTime() >>> 20) & 0xff;
    private final float density;
    private int width, height, margin;
    private BayCoast coast;
    private BaySea sea;
    private BayLife life;
    private boolean asked;
    /** The lane of the small boats: headland, near water and jetty, the turns between them, and the part of it that one boat fills with its flag. */
    private float mainX, farX, farY, farS, nearY, nearS, homeX, homeY, homeS, turnIn, turnOut, gap, letters = 11;

    RivaBay(Ui ui, BayLight sun) {
        this.ui = ui;
        this.sun = sun;
        density = ui.density;
        foam = Ui.mix(0xffffffff, sun.spark, .5f);
        buoy = Ui.mix(0xffee5f40, sun.veil, .7f * sun.cover);
        buoyShade = Ui.mix(buoy, 0xff2a2360, .38f);
        sail = rig(0xfffa7945);
    }
    private RivaSail rig(int band) {
        return new RivaSail(ui, sun.night, sun.night ? Ui.mix(band, 0xffffc58a, .22f) : band, sun.night ? sun.veil : sun.edge, sun.night ? .10f + .06f * sun.depth : 1.1f * sun.cover, sun.night ? 1 - sun.depth : 0);
    }
    Boat launch(long id) {
        Boat b = new Boat(id, rig(BANDS[(int) Math.floorMod(id, (long) BANDS.length)]));
        fleet.add(b);
        return b;
    }

    void release() {
        // Megabytes of pixels that would wait for the collector.
        for (Sheet s : sheets) if (s != null) s.drop();
        Arrays.fill(sheets, null);
        boat = null;
        sail.release();
        for (Boat boat : fleet) boat.rig.release();
        if (sea != null) sea.release();
    }

    void size(int pxWidth, int pxHeight, int insetDp) {
        if (coast != null && pxWidth == width && pxHeight == height && insetDp == coast.inset && title == coast.title) return;
        release();
        width = pxWidth;
        height = pxHeight;
        margin = Math.round(32 * density);
        coast = new BayCoast(ui, sun, width / density, height / density, insetDp, title);
        sea = new BaySea(coast, sun, density);
        life = new BayLife(ui, coast, sun, seed);
        asked = false;
        chart();
    }
    /** Lays the lane around the main boat: down from the headland, across the near water below the hull, up to the jetty. */
    void chart() {
        if (coast == null) return;
        BayCoast k = coast;
        letters = 11 * Math.max(1, Math.min(1.35f, ui.fontScale));
        float keel = k.line + 32 * k.size, flag = 3.7f * letters;
        mainX = k.w * .518f + left * .22f;
        float bow = mainX + 58 * k.size + 14, stern = mainX - 50 * k.size - 29;
        nearY = Math.min(k.h - 36, keel + 48 * k.size + 8);
        nearS = Math.max(.22f, Math.min(.44f * k.size, (nearY - keel - 6) / 104));
        farS = .24f * k.size;
        farX = k.w - 7 - flag;
        farY = k.line + 27 * k.scale;
        homeS = Math.min(nearS, .40f * k.size);
        homeX = Math.max(left > 0 ? left + 58 * homeS + 4 : 0, Math.min(k.w * .19f, 80 * k.scale) - 3.5f * (letters - 11));
        // Beside a rail there is no jetty to be seen, and no water to climb to it.
        homeY = left > 0 ? nearY - 3 : k.line + 4 + 31 * k.size;
        turnIn = Math.max(.05f, Math.min(.45f, (farX - bow) / (farX - homeX)));
        turnOut = Math.max(.55f, Math.min(.95f, (farX - stern) / (farX - homeX)));
        gap = (58 * nearS + Math.max(50 * nearS, flag + 4) + 6) / (farX - homeX);
        if (!ui.fx.enabled()) settle(-1);
    }
    /** y of the horizon, in pixels. */
    float horizon() { return coast == null ? 0 : coast.line * density; }

    // Reflections

    /** What the water reflects takes a few milliseconds: true once per size, then call reflect somewhere else and give it back to accept. */
    boolean asks() {
        if (asked || coast == null) return false;
        return asked = true;
    }
    /** Safe on any thread: paints with a coast of its own. */
    Runnable reflect(BayCoast now) {
        BaySea.Reflection made = BaySea.reflect(new BayCoast(ui, sun, now.w, now.h, now.inset, now.title), rig(0xfffa7945));
        String water = android.os.Build.VERSION.SDK_INT < 33 ? null : source();
        return () -> { if (coast == now) sea.reflect(made, water); };
    }
    BayCoast coast() { return coast; }
    private static String water;
    private String source() {
        if (water != null) return water;
        try (InputStream in = ui.a.getAssets().open("sea.agsl")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] part = new byte[4096];
            for (int n; (n = in.read(part)) > 0; ) out.write(part, 0, n);
            return water = out.toString("UTF-8");
        } catch (IOException e) { return null; }
    }

    // Time

    /** Moves the boats. True when one has just reached the jetty with something in the hold. */
    boolean sail(float dt) {
        boolean welcome = false;
        for (Iterator<Boat> i = fleet.iterator(); i.hasNext(); ) {
            Boat b = i.next();
            float goal = b.to < 0 ? Math.min(.14f, b.at + dt * .02f) : b.to;
            // Never faster than a boat: even a photo that takes an instant is seen crossing.
            float step = (goal - b.at) * Math.min(1, dt * 2.6f), top = dt * (b.done ? .62f : .40f);
            b.at += Math.max(-top, Math.min(top, step));
            boolean there = b.done && (!b.arrived || b.at > .985f && b.way > .97f);
            // Nobody comes in, or is overtaken, on top of another.
            Boat ahead = next(b);
            boolean room = ahead == null || Math.abs(ahead.way - b.way) > gap * .7f;
            if (!there) b.here = room ? Math.min(1, b.here + dt * 1.8f) : Math.max(0, b.here - dt * 3);
            else {
                if (b.moored == 0 && b.arrived) welcome = true;
                b.moored += dt;
                b.hoist = 1 - ease(.1f, 1.3f, b.moored);
                if (b.moored > (b.arrived ? 2.9f : .2f)) b.here -= dt * 1.4f;
                if (b.here <= 0) {
                    b.rig.release();
                    i.remove();
                }
            }
        }
        settle(dt);
        return welcome;
    }
    private Boat next(Boat b) {
        int i = fleet.indexOf(b) + 1;
        return i < fleet.size() ? fleet.get(i) : null;
    }
    /** One lane for everybody: a boat keeps the place of its progress as long as the one ahead leaves it free. At once when dt is negative. */
    void settle(float dt) {
        // Far boats first, and among equals the one that came last.
        fleet.sort((a, b) -> a.at == b.at ? Long.compare(b.id, a.id) : Float.compare(a.at, b.at));
        int n = fleet.size();
        float space = Math.min(gap, 1f / Math.max(1, n - 1)), last = 1 + space;
        for (int i = n - 1; i >= 0; i--) fleet.get(i).goal = last = Math.min(clamp(fleet.get(i).at), last - space);
        last = -space;
        for (int i = 0; i < n; i++) {
            Boat b = fleet.get(i);
            b.goal = last = Math.max(b.goal, last + space);
            float step = b.goal - b.way, top = dt * .75f;
            b.way = dt < 0 ? b.goal : b.way + Math.max(-top, Math.min(top, step * Math.min(1, dt * 5)));
        }
    }

    // Picture

    void draw(Canvas c, float entrance, float t) {
        if (width <= 0 || height <= 0) return;
        if (!c.isHardwareAccelerated() && asks()) reflect(coast).run();
        BayCoast k = coast;
        float drift = (1 - entrance) * (1 - entrance), size = k.size, side = pan + drift * 5;
        if (c.isHardwareAccelerated()) start();
        late = false;
        life.turn(t, party);
        int count = c.save();
        layer(c, SKY, side * .08f, lift * .10f);
        layer(c, HIGH, 9 * sin(t * .061f) + side * .2f + 3 * wind, nod * .4f + lift * .08f);
        layer(c, LOW, 15 * sin(t * .079f + .9f) - 8 * drift + side * .4f + 5 * wind, nod * .8f + lift * .06f);
        c.save();
        c.scale(density, density);
        c.translate(side * .25f, lift * .06f);
        life.sky(c, t, wind, party);
        c.restore();
        layer(c, HILLS, side * .45f, lift * .03f);

        c.scale(density, density);
        // The swell under the boat lifts it, tips it and leans with the wind on the sails.
        float bob = (1.35f * sin(t * 1.12f) + .75f * sin(t * 1.83f + .6f)) * (1 + .5f * Math.abs(heel) / 8);
        float roll = 1.15f * sin(t * 1.12f + 1.2f) + .65f * sin(t * 1.83f + 1.7f) - 4 * drift + heel;
        float x = mainX + size * (4 * sin(t * .34f) - 33 * drift) + push + side * 1.42f, y = k.line + 32 * size + nod * 2.8f + bob;
        reflected(0, x, y - k.line, size, 1);
        for (int i = 1; i < BaySea.BOATS; i++) {
            Boat b = i <= fleet.size() ? fleet.get(i - 1) : null;
            if (b == null) reflected(i, 0, 0, 1, 0);
            else reflected(i, x(b, side), y(b, t) - k.line, -scale(b), b.here * (.3f + .7f * b.hoist));
        }
        c.save();
        c.translate(0, k.line);
        sea.beamX = life.beamX;
        sea.beamY = life.beamY;
        sea.beam = life.beam;
        sea.flash = life.flash;
        float old = touched / 1.9f;
        boolean wet = touched >= 0 && old < 1;
        sea.ring[0] = touchX;
        sea.ring[1] = touchY;
        sea.ring[2] = 6 + 120 * (1 - (1 - old) * (1 - old));
        sea.ring[3] = wet ? (1 - old) * (1 - old) : 0;
        sea.draw(c, t, side, Math.min(1.5f, Math.abs(heel) / 7), eager);
        if (sea.seen > 0 && sea.seen < 1) late = true;
        c.restore();
        life.far(c, t);

        c.save();
        c.scale(1 / density, 1 / density);
        layer(c, LAND, side, nod * 1.8f);
        c.restore();
        c.save();
        c.translate(side, nod * 1.8f);
        life.village(c, t, wind, party);
        shoreline(c, t);
        life.lighthouse(c, t, party);
        c.restore();

        life.near(c, t);
        c.save();
        c.translate(x, y);
        c.scale(size, size);
        wake(c, t, 1 + .5f * Math.abs(wind));
        c.restore();
        if (boat != null) take(boat);
        sail.draw(c, x, y, size, roll, wind, t, 1);
        c.save();
        c.translate(x, y);
        c.scale(size, size);
        bow(c, t, 1 + .7f * Math.abs(wind));
        c.restore();
        course(c, t, side);
        for (int i = 0; i < fleet.size(); i++) boat(c, fleet.get(i), t, side);
        if (gale < 1) gale(c);
        for (int i = 0; i < fleet.size(); i++) label(c, fleet.get(i), t, side);
        c.restoreToCount(count);
    }
    private void reflected(int i, float x, float y, float scale, float here) {
        sea.boats[i * 4] = x;
        sea.boats[i * 4 + 1] = y;
        sea.boats[i * 4 + 2] = scale;
        sea.boats[i * 4 + 3] = here;
    }

    // Fleet

    /** A measure along the lane, from its values under the headland, below the main boat and at the jetty. */
    private float bend(float f, float far, float near, float home) { return f < turnIn ? mix(far, near, ease(0, turnIn, f)) : mix(near, home, ease(turnOut, 1, f)); }
    private float x(float f) { return mix(farX, homeX, f); }
    private float y(float f) { return bend(f, farY, nearY, homeY); }
    /** How much the lane follows the eye: near things move more. */
    private float near(float f) { return bend(f, .5f, .9f, .6f); }
    private float x(Boat b, float side) { return x(b.way) + side * (.6f + near(b.way)) + push * .7f; }
    private float y(Boat b, float t) { return y(b.way) + near(b.way) * sin((t + b.id * 1.7f) * 1.6f) + nod * 2.6f; }
    private float scale(Boat b) { return bend(b.way, farS, nearS, homeS) * (.7f + .3f * clamp(b.here)); }

    /** The route as it is drawn on a chart, with a mark outside each turn. */
    private void course(Canvas c, float t, float side) {
        if (fleet.isEmpty()) return;
        float shown = 0, last = 1;
        for (int i = 0; i < fleet.size(); i++) {
            Boat b = fleet.get(i);
            if (b.done && b.moored > 0) continue;
            shown = Math.max(shown, b.here);
            last = Math.min(last, b.way);
        }
        if (shown == 0) return;
        int many = Math.round((farX - homeX) / 10);
        for (int i = 0; i < many; i++) {
            float f = i / (float) many;
            if (f < last + .03f || f > .94f) continue;
            float n = near(f), x = x(f) + side * (.6f + n), y = y(f) + nod * 2.6f + .8f * sin(t * 1.6f + i * .7f);
            fill(foam, .62f * shown * ease(last + .02f, last + .09f, f));
            dash(c, x - 1.2f - 2 * n, y, 2.4f + 4 * n, .8f + 1.1f * n);
        }
        for (int i = 0; i < 2; i++) {
            float s = 1.1f * coast.size, at = i == 0 ? x(turnIn) + 50 * nearS + 20 : x(turnOut) - 58 * nearS - 16;
            if (at < left + 8) continue;
            c.save();
            c.translate(at + side * 1.5f, Math.min(coast.h - 34, nearY + 12) - 3 * s + nod * 2.6f + .5f * sin(t * 1.8f + i * 2));
            c.scale(s, s);
            // What the water gives back of it.
            fill(buoy, .30f * shown);
            dash(c, -2.4f, 4.6f, 4.8f, 1.5f);
            dash(c, -1.2f, 6.5f, 2.8f, 1);
            c.save();
            c.rotate(7 * sin(t * 1.4f + i), 0, 2.6f);
            // A mast on a float, half of it in the light.
            fill(buoyShade, shown);
            begin(-1.6f, 1); path.lineTo(-.7f, -5); path.lineTo(.7f, -5); path.lineTo(1.6f, 1); finish(c);
            begin(-3.6f, .5f); path.quadTo(0, -.7f, 3.6f, .5f); path.lineTo(2.9f, 3.2f); path.lineTo(-2.9f, 3.2f); finish(c);
            fill(buoy, shown);
            begin(-.1f, .4f); path.lineTo(0, -5); path.lineTo(.7f, -5); path.lineTo(1.5f, .4f); finish(c);
            begin(-1.4f, -.1f); path.quadTo(1.4f, -.5f, 3.6f, .5f); path.lineTo(2.9f, 3.2f); path.lineTo(-.6f, 3.2f); finish(c);
            fill(0xfffff6e2, shown);
            begin(-1.33f, -.9f); path.lineTo(-1, -3.1f); path.lineTo(1, -3.1f); path.lineTo(1.33f, -.9f); finish(c);
            boolean blink = sun.night && sin(t * 2.4f - i * .9f) > .2f;
            fill(blink ? 0xffffe49a : 0xffffc95e, shown);
            c.drawCircle(0, -6, blink ? 1.6f : 1.05f, p);
            c.restore();
            fill(foam, .8f * shown);
            dash(c, -4.3f, 3.2f, 8.6f, .8f);
            c.restore();
        }
    }

    private void boat(Canvas c, Boat b, float t, float side) {
        float s = scale(b), phase = t + b.id * 1.7f, x = x(b, side), y = y(b, t), here = clamp(b.here);
        if (here == 0) return;
        // It slows down before it touches.
        float speed = b.moored > 0 ? Math.max(0, 1 - b.moored) : 1;
        int save = c.save();
        c.translate(x, y);
        // It heads for the village, so everything is mirrored.
        c.scale(-1, 1);
        if (here < 1) c.saveLayerAlpha(-90 * s, -110 * s, 90 * s, 16 * s, Math.round(255 * here));
        c.save();
        c.scale(s, s);
        if (speed > 0) wake(c, phase, speed * 1.5f);
        c.restore();
        b.rig.draw(c, 0, 0, s, 1.6f * sin(phase * 1.4f) + 1.5f * speed + heel * .4f, .35f * sin(phase * 1.9f) + .25f + wind * .5f, phase, b.hoist);
        c.save();
        c.scale(s, s);
        if (speed > 0) bow(c, phase, speed * 1.2f);
        c.restore();
        c.restoreToCount(save);
    }

    /** Foam that opens behind the stern and slides back along the hull. In units of the boat, at its waterline. */
    private void wake(Canvas c, float t, float speed) {
        fill(Ui.mix(sun.deep, 0xff0b1540, .5f), .34f);
        c.drawOval(-52, -2.4f, 52, 5, p);
        for (int i = 0; i < 16; i++) {
            float f = (t * .30f * (.7f + .5f * seed(i)) * Math.min(1.4f, speed) + i * .0625f) % 1, way = i % 2 == 0 ? 1 : -.45f;
            fill(foam, (sun.night ? .52f : .82f) * Math.min(1, speed) * sin(PI * Math.min(1, f * 1.1f)) * (1 - .5f * f));
            float len = 12 + 24 * f;
            dash(c, -38 - 58 * f - len, .7f + way * (.6f + 8 * f), len, 1.15f * (1 - .5f * f));
        }
    }
    /** The wave under the stem, its spray, and a line of foam where hull and water meet. */
    private void bow(Canvas c, float t, float speed) {
        float swell = .5f + .5f * sin(t * 2.3f), high = Math.min(1.7f, speed) * (.75f + .45f * swell), on = Math.min(1, speed);
        // The sea comes up over the foot of the hull, and a thread of foam runs where they meet.
        side(t);
        path.cubicTo(38, 6, -36, 6, -45, .4f);
        fill(Ui.mix(sun.deep, 0xff0b1540, .42f), .72f);
        finish(c);
        side(t);
        stroke(c, .8f, Ui.alpha(foam, .45f + .4f * on));
        // Glassy water pushed aside by the stem, with its crest breaking forward.
        fill(Ui.mix(foam, sun.mid, .45f), .80f * on);
        begin(8, 1.6f);
        path.quadTo(32, 1.2f, 45, -2.2f * high);
        path.quadTo(52, -4 * high, 57.4f, -.8f * high);
        path.quadTo(52, .8f, 47, 2.8f);
        path.quadTo(30, 3.8f, 8, 1.6f);
        finish(c);
        fill(foam, on);
        begin(19, 1.2f);
        path.quadTo(37, .4f, 45, -2.8f * high);
        path.quadTo(49.6f, -4.9f * high, 53.4f, -2.6f * high);
        path.quadTo(50.4f, -2.9f * high, 48.6f, -1.1f * high);
        path.quadTo(52, -1.6f * high, 55.6f, .2f);
        path.quadTo(47, .6f, 40, 1.9f);
        path.quadTo(30, 2.6f, 19, 1.2f);
        finish(c);
        for (int i = 0; i < 8; i++) {
            float f = (t * .8f + i * .137f) % 1, up = (4 + 6 * seed(i + 3)) * high;
            fill(foam, on * .95f * sin(PI * f));
            c.drawCircle(48 + (6 + 11 * seed(i)) * f, -2.4f * high - up * 4 * f * (1 - f) * .6f + 2 * f, .55f + .6f * (1 - f) * seed(i + 9) + .2f, p);
        }
    }

    /** The edge of the water along the hull, from stern to stem. */
    private void side(float t) {
        begin(-45, .4f);
        for (int i = 1; i <= 7; i++) {
            float x = -45 + 13 * i, y = .2f + .45f * sin(t * 1.9f + i * 1.7f);
            path.quadTo(x - 6.5f, y + (i % 2 == 0 ? .9f : -.9f), x, y);
        }
    }

    /** The percentage flies from the mast like a flag, behind the boat; at the jetty a tick takes its place above. */
    private void label(Canvas c, Boat b, float t, float side) {
        boolean tick = b.arrived && b.moored > 0;
        if (b.here <= 0 || !tick && (b.done && !b.arrived || b.to < 0)) return;
        float s = scale(b), x = x(b, side), y = y(b, t) - s * 100 - 14, here = clamp(b.here), half, high = tick ? 10 : letters * .8f;
        p.setShader(null);
        p.setTypeface(ui.heavy);
        p.setTextSize(letters);
        p.setTextAlign(Paint.Align.CENTER);
        String text = tick ? "" : Math.round(100 * clamp(b.done ? 1 : b.to)) + "%";
        half = tick ? 11 : p.measureText(text) / 2 + 6;
        float grow = tick ? (float) (1 + .42 * Math.exp(-4 * b.moored) * Math.cos(11 * b.moored)) : 1;
        if (tick) y = Math.min(y + s * 60 * (1 - b.hoist), y(b, t) - s * 30 - 14);
        else {
            x += 5 * s + 2 + half;
            y += 13 + high;
        }
        x = Math.max(half + 4, Math.min(coast.w - half - 4, x));
        c.save();
        c.translate(x, y);
        c.scale(grow, grow);
        fill(0xff0d1540, .16f * here);
        c.drawRoundRect(-half, 1.6f - high, half, 1.6f + high, high, high, p);
        fill(tick ? ui.accent : ui.surface, (tick ? 1 : .96f) * here);
        c.drawRoundRect(-half, -high, half, high, high, high, p);
        if (tick) { begin(-3.6f, 9.4f); path.quadTo(-.4f, 10.4f, 0, 14); path.quadTo(.4f, 10.4f, 3.6f, 9.4f); }
        else { begin(-half + high, -high); path.lineTo(-half - 2, -high); path.lineTo(-half - 2, high * .55f); path.quadTo(-half, high, -half + high, high); }
        finish(c);
        if (tick) {
            float draw = ease(.08f, .38f, b.moored);
            begin(-4.4f, .2f);
            path.lineTo(-4.4f + 3.1f * Math.min(1, draw * 2.6f), .2f + 3.1f * Math.min(1, draw * 2.6f));
            if (draw > .385f) path.lineTo(-1.3f + 5.9f * (draw - .385f) / .615f, 3.3f - 6.5f * (draw - .385f) / .615f);
            stroke(c, 2.1f, Ui.alpha(ui.onAccent, here));
        } else {
            fill(ui.ink, here);
            c.drawText(text, 0, letters * .355f, p);
        }
        c.restore();
    }

    /** Small water that comes and goes along quay, rocks and jetty. */
    private void shoreline(Canvas c, float t) {
        float k = coast.scale;
        for (int i = 0; i < 15; i++) {
            float breath = .5f + .5f * sin(t * (1 + .5f * seed(i + 4)) + i * 2.3f), x, y;
            if (i < 6) { x = 60 + 13 * i; y = 13.3f - .72f * i; }
            else if (i < 10) { x = -24 + 19 * (i - 6); y = 27.6f + (i % 2); }
            else { x = (coast.tower - (62 - 19 * (i - 10)) * k) / k; y = 6.4f + 1.9f * (i - 10); }
            fill(foam, .22f + .5f * breath);
            dash(c, (x - 4 * breath) * k, coast.line + y * k, (9 + 10 * breath) * k, .75f + .4f * breath);
        }
    }

    /** The wind itself: a few long strokes that cross the bay and curl at the end. One mesh, thin and soft at both ends. */
    private void gale(Canvas c) {
        if (gusts == null) {
            gusts = new float[GUSTS * STEPS * 6];
            gustTints = new int[gusts.length];
            gustOrder = new short[GUSTS * (STEPS - 1) * 12];
            for (int i = 0, n = 0; i < GUSTS; i++) for (int j = 0; j < STEPS - 1; j++) for (int row = 0; row < 2; row++) {
                int at = (i * STEPS + j) * 3 + row;
                for (int corner : new int[]{0, 1, 3, 1, 4, 3}) gustOrder[n++] = (short) (at + corner);
            }
        }
        int tint = sun.night ? sun.lit : 0xffffffff;
        for (int i = 0, n = 0; i < GUSTS; i++) {
            float f = clamp((gale - .09f * i) / .72f), seen = sin(PI * f);
            float y = coast.line - (92 - 27 * i) * coast.scale + 5 * sin(i * 2.1f), head = coast.w * (-.05f + 1.15f * (1 - (1 - f) * (1 - f))), len = (78 + 40 * seed(i + 3)) * seen;
            float oldX = -len - 1, oldY = 3;
            for (int j = 0; j < STEPS; j++, n++) {
                float s = j / (STEPS - 1f), g = Math.min(1, s / .62f), px = -len * (1 - g), py = 3 * (1 - g) + 9 * sin(g * 2 * PI) * g * (1 - g);
                if (s > .62f) {
                    // The last third rolls up on itself.
                    float turn = (s - .62f) / .38f * (i % 2 == 0 ? 4.6f : .9f), r = 6.4f - 3.2f * (s - .62f) / .38f;
                    px = r * sin(turn) * (i % 2 == 0 ? 1 : 2);
                    py = -6.4f + r * (float) Math.cos(turn);
                }
                float dx = px - oldX, dy = py - oldY, d = Math.max(.001f, (float) Math.sqrt(dx * dx + dy * dy)), half = .3f + 1.5f * sin(PI * Math.min(1, .12f + s * .8f));
                for (int row = 0; row < 3; row++) {
                    int at = n * 3 + row;
                    gusts[at * 2] = head * galeSide + (galeSide < 0 ? coast.w : 0) + galeSide * (px - dy / d * half * (row - 1));
                    gusts[at * 2 + 1] = y + py + dx / d * half * (row - 1);
                    gustTints[at] = row == 1 ? Ui.alpha(tint, seen * Math.min(1, Math.min(s, 1 - s) * 7 + .05f)) : tint & 0xffffff;
                }
                oldX = px;
                oldY = py;
            }
        }
        fill(0xffffffff);
        c.drawVertices(Canvas.VertexMode.TRIANGLES, gusts.length, gusts, 0, null, 0, gustTints, 0, gustOrder, 0, gustOrder.length, p);
    }

    // Layers

    /** One layer of still artwork, painted once by another thread and then only composited: hundreds of paths and gradients would hold up the first frame. */
    private final class Sheet {
        final int index, cut, wide, span, sample;
        /** When it was first shown, for the sheets that came after the first frame. */
        long since;
        final FutureTask<Bitmap> art = new FutureTask<>(this::paint);
        private final BayCoast from = coast;

        Sheet(int index) {
            this.index = index;
            // The two bands around the horizon are oversampled on coarse displays, with a pixel of bleed for the parallax.
            boolean band = index >= HILLS;
            sample = band && width <= 1000 && density < 2.8f ? 2 : 1;
            cut = band ? Math.max(0, margin + (int) ((coast.line - (index == HILLS ? 82 : 96) * coast.scale) * density) - 2) :
                    index == SKY ? 0 : Math.max(0, margin + (int) (coast.inset * density));
            wide = width + margin * 2;
            span = band ? (int) Math.ceil((index == HILLS ? 85 : 132) * coast.scale * density) + 4 : margin + (int) (coast.line * density) + 2 - cut;
        }
        void drop() {
            if (art.cancel(false)) return;
            Bitmap b = take(art);
            if (b != null) b.recycle();
        }
        private Bitmap paint() {
            Bitmap b = Bitmap.createBitmap(wide * sample, Math.max(1, span * sample), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(sample, sample);
            // A coast of its own: the brush is not shared between threads.
            BayCoast own = new BayCoast(ui, sun, from.w, from.h, from.inset, from.title);
            c.translate(0, -cut);
            record(c, own, index);
            if (index == LAND) System.arraycopy(own.lamps, 0, from.lamps, 0, own.lamps.length);
            return b;
        }
    }
    /** The result of a task, which this thread runs itself if nobody has started it. */
    private static <T> T take(FutureTask<T> task) {
        task.run();
        try { return task.get(); }
        catch (InterruptedException | ExecutionException failed) { return null; }
    }
    /** Paints everything that stands still. Early if the size is known early, or else at the first frame. */
    void start() {
        if (boat != null || coast == null) return;
        float size = coast.size;
        for (int i = 0; i < sheets.length; i++) sheets[i] = new Sheet(i);
        // A sail of its own for every painting: the old one may still be in the hands of a thread.
        RivaSail own = sail = rig(0xfffa7945);
        boat = new FutureTask<>(() -> own.prepare(size), null);
        // First what the first frame cannot do without, the longest before the others.
        HANDS.execute(sheets[LAND].art);
        HANDS.execute(boat);
        for (int i : new int[]{HILLS, SKY, LOW, HIGH}) HANDS.execute(sheets[i].art);
    }

    private void layer(Canvas c, int index, float x, float y) {
        c.save();
        c.translate(x * density - margin, y * density - margin);
        Sheet s = c.isHardwareAccelerated() ? sheets[index] : null;
        // Clouds can come a moment later, everything else is there from the first frame.
        boolean light = eager && index > SKY && index < HILLS;
        if (s != null && light && !s.art.isDone()) {
            s.since = -1;
            late = true;
            c.restore();
            return;
        }
        Bitmap art = s == null ? null : take(s.art);
        if (art != null) {
            long now = SystemClock.uptimeMillis();
            if (s.since < 0) s.since = now;
            float seen = s.since == 0 ? 1 : Math.min(1, (now - s.since) / 420f);
            if (seen < 1) late = true;
            smooth.setAlpha(Math.round(255 * seen));
            c.translate(0, s.cut);
            if (s.sample > 1) c.scale(1f / s.sample, 1f / s.sample);
            c.drawBitmap(art, 0, 0, smooth);
        } else record(c, coast, index);
        c.restore();
    }
    private void record(Canvas c, BayCoast coast, int index) {
        c.translate(margin, margin);
        c.scale(density, density);
        switch (index) {
            case SKY: coast.sky(c, 32); break;
            case HIGH: coast.highClouds(c); break;
            case LOW: coast.lowClouds(c); break;
            case HILLS: coast.hills(c); break;
            default: coast.village(c); coast.lighthouse(c);
        }
    }
}
