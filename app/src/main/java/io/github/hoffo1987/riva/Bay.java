package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.util.List;

/** Hosts the illustrated bay: clock, wind, touch, and the boats that stand for active downloads. */
@SuppressLint("ViewConstructor")
final class Bay extends View {
    private static final long ARRIVAL = 1400;
    /** Seconds of ambient life after the last touch. A forgotten screen must not keep drawing. */
    private static final float AWAKE = 28;
    private static final int FLEET = 3;
    /** A finished picture needs a moment of the sea that looks good on its own. */
    static final float STILL = 2.4f;

    private final Ui u;
    private RivaBay bay;
    private BayLight light;
    private final Shore shore;
    private float phase = 1, seconds = STILL, idle;
    private boolean visible, scheduled;
    private long previous, elapsed = -1;
    private int inset;
    /** Wind pushed by the finger, and the springs it moves. */
    private float gust, heelSpeed, panGoal, nodGoal, pushSpeed;
    private float downX, downY, lastX;
    private long lastMove;
    private boolean holding, blowing;
    private final int slop;
    private final Rect area = new Rect();
    private final Runnable frame = this::step;
    private final ViewTreeObserver.OnPreDrawListener watch = () -> {
        if (!scheduled && idle < AWAKE + 2 && canMove()) startMotion();
        return true;
    };

    Bay(Ui u, Shore shore) {
        super(u.a);
        this.u = u;
        this.shore = shore;
        slop = ViewConfiguration.get(u.a).getScaledTouchSlop();
        light = BayLight.now(u.dark);
        bay = new RivaBay(u, light);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Height of the status bar and the title, which the sky leaves free. */
    void inset(int px) {
        int dp = Math.round(px / u.density);
        if (dp == inset) return;
        inset = dp;
        if (getWidth() > 0) bay.size(getWidth(), getHeight(), inset);
        invalidate();
    }

    /** The page knows its measures well before it is laid out: the artwork can start then. text lies over the sky. */
    void expect(View text) {
        if (Build.VERSION.SDK_INT < 30) return;
        Rect window = u.a.getWindowManager().getCurrentWindowMetrics().getBounds();
        ViewGroup.MarginLayoutParams own = (ViewGroup.MarginLayoutParams) getLayoutParams(), its = (ViewGroup.MarginLayoutParams) text.getLayoutParams();
        int room = its.width > 0 ? its.width : window.width() - its.leftMargin - its.rightMargin;
        text.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
        bay.title = Math.round((its.topMargin + text.getMeasuredHeight()) / u.density);
        bay.size(own.width > 0 ? own.width : window.width(), own.height > 0 ? own.height : window.height(), inset);
        bay.start();
    }

    /** Where the text over the sky ends: sun, moon and fireworks stay below it. */
    void title(int px) {
        int dp = Math.round(px / u.density);
        if (dp == bay.title) return;
        bay.title = dp;
        if (getWidth() > 0) bay.size(getWidth(), getHeight(), inset);
        invalidate();
    }

    /** What the shell covers on the left: the small boats stop before it. */
    void left(int px) {
        bay.left = px / u.density;
        bay.chart();
        invalidate();
    }

    /** One boat for each of the first active downloads. */
    void fleet(List<Download> all) {
        boolean moves = u.fx.enabled();
        for (RivaBay.Boat b : bay.fleet) b.done = true;
        int shown = 0;
        for (Download d : all) {
            if (!d.state.active() || shown == FLEET) continue;
            shown++;
            RivaBay.Boat boat = null;
            for (RivaBay.Boat b : bay.fleet) if (b.id == d.id) boat = b;
            if (boat == null) {
                if (bay.fleet.size() >= FLEET + 1) continue;
                boat = bay.launch(d.id);
            }
            boat.done = boat.arrived = false;
            boat.moored = 0;
            boat.hoist = 1;
            boat.to = d.progress();
        }
        // A boat whose download is over sails the rest of the way, unless it brings nothing.
        for (Download d : all) for (RivaBay.Boat b : bay.fleet) if (b.id == d.id && b.done && b.moored == 0) {
            b.arrived = d.state == Download.State.DONE || d.state == Download.State.PARTIAL;
            b.to = b.arrived ? 1 : b.at;
        }
        if (!moves) {
            for (int i = bay.fleet.size() - 1; i >= 0; i--) {
                RivaBay.Boat b = bay.fleet.get(i);
                if (b.done) { b.rig.release(); bay.fleet.remove(i); }
                else { b.at = Math.max(0, b.to); b.here = 1; }
            }
        }
        if (!moves) bay.settle(-1);
        if (!bay.fleet.isEmpty()) wake();
        invalidate();
    }

    /** Keeps the sea moving for a while longer. */
    void wake() {
        boolean slept = idle >= AWAKE;
        idle = 0;
        if (slept) invalidate();
    }

    /** How far the page has come up over the bay, in pixels. Near things sink more than far ones. */
    void lift(int px) {
        wake();
        setTranslationY(-px * .45f);
        bay.lift = px / u.density;
        if (!scheduled) invalidate();
    }

    // Touch

    /** Handles the finger for the view that covers the sea. True when the page must not scroll with it. */
    @SuppressLint("ClickableViewAccessibility")
    boolean touch(MotionEvent e) {
        float x = e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = x;
                downY = e.getY();
                lastMove = e.getEventTime();
                blowing = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!blowing && Math.abs(x - downX) > slop && Math.abs(x - downX) > 1.2f * Math.abs(e.getY() - downY)) {
                    blowing = holding = true;
                    lastX = x;
                }
                if (blowing && canMove()) {
                    // The wind takes the speed of the finger.
                    float dt = Math.max(4, e.getEventTime() - lastMove) * .001f, speed = (x - lastX) / u.density / dt;
                    gust = Math.max(-1.7f, Math.min(1.7f, gust + (x - lastX) / u.density * .011f + speed * .00012f));
                    panGoal = Math.max(-1, Math.min(1, (x - downX) / Math.max(1, getWidth()) * 1.6f));
                    hurry();
                }
                lastX = x;
                lastMove = e.getEventTime();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (blowing && Math.abs(gust) > .45f) gale(Math.signum(gust));
                holding = false;
                panGoal = 0;
                break;
        }
        return blowing;
    }

    /** A gust in the direction of the finger, and a circle where it touched the water. */
    void greet(float x, float y) {
        wake();
        if (!canMove()) return;
        float side = 2 * x / Math.max(1, getWidth()) - 1;
        float way = side < 0 ? -1 : 1;
        gust = Math.max(-1.6f, Math.min(1.6f, gust + way * (.62f + .5f * Math.abs(side))));
        panGoal = side;
        nodGoal = Math.max(-1, Math.min(1, 2 * y / Math.max(1, getHeight()) - 1));
        gale(way);
        float deep = y - bay.horizon();
        if (deep > u.density * 6) {
            bay.touchX = x / u.density;
            bay.touchY = deep / u.density;
            bay.touched = 0;
        }
        hurry();
    }
    private void gale(float side) {
        if (bay.gale < .6f) return;
        bay.gale = 0;
        bay.galeSide = side;
    }
    private void hurry() {
        idle = 0;
        removeCallbacks(frame);
        schedule(0);
    }
    /** On its side the phone shows the bay alone, with nothing over it. */
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        touch(e);
        if (e.getActionMasked() == MotionEvent.ACTION_UP && !blowing) greet(e.getX(), e.getY());
        return true;
    }

    // Time

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(watch);
    }
    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible = shown;
        if (shown) {
            idle = 0;
            relight();
        } else stopMotion();
    }
    /** The pictures go when nobody can see them. */
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) bay.release();
    }
    /** The hour goes on while the app stays open. */
    private void relight() {
        BayLight now = BayLight.now(u.dark);
        if (now.toString().equals(light.toString())) return;
        light = now;
        RivaBay old = bay;
        bay = new RivaBay(u, light);
        bay.lift = old.lift;
        bay.title = old.title;
        bay.left = old.left;
        if (getWidth() > 0) bay.size(getWidth(), getHeight(), inset);
        for (RivaBay.Boat b : old.fleet) {
            RivaBay.Boat same = bay.launch(b.id);
            same.at = b.at; same.to = b.to; same.way = b.way; same.here = b.here; same.hoist = b.hoist;
            same.done = b.done; same.arrived = b.arrived; same.moored = b.moored;
        }
        old.release();
        invalidate();
    }

    private boolean canMove() {
        return visible && isHardwareAccelerated() && isAttachedToWindow() && hasWindowFocus() &&
                u.fx.enabled() && getLocalVisibleRect(area) && area.height() > u.dp(12);
    }
    private void startMotion() {
        if (elapsed < 0) {
            elapsed = Math.min(ARRIVAL, u.fx.bayElapsed());
            phase = elapsed / (float) ARRIVAL;
            seconds = elapsed * .001f;
        }
        previous = SystemClock.uptimeMillis();
        schedule(0);
    }
    private void schedule(long delay) {
        scheduled = true;
        if (delay <= 0) postOnAnimation(frame); else postOnAnimationDelayed(frame, delay);
    }

    private void step() {
        scheduled = false;
        if (!canMove()) return;
        long now = SystemClock.uptimeMillis();
        long ms = Math.max(1, Math.min(64, now - previous));
        previous = now;
        float dt = ms * .001f;
        elapsed = Math.min(ARRIVAL, elapsed + ms);
        phase = elapsed / (float) ARRIVAL;
        idle += dt;
        // The water calms down instead of freezing.
        float calm = Math.max(0, Math.min(1, (AWAKE + 2 - idle) / 2));
        seconds += dt * calm;
        blow(Math.min(dt, .034f), calm);
        if (bay.sail(dt)) {
            // Boats that come in together share one welcome.
            if (bay.party < 0 || bay.party > 2.6f) bay.party = 0;
            idle = 0;
        }
        if (bay.party >= 0 && (bay.party += dt) > BayLife.PARTY) bay.party = -1;
        if (bay.touched >= 0 && (bay.touched += dt) > 1.9f) bay.touched = -1;
        bay.gale = Math.min(1, bay.gale + dt / 1.5f);
        if (shore != null) shore.tick(seconds, gust);
        invalidate();
        if (calm == 0) return;
        // Full rate when something happens. Ambient water is fine with less.
        boolean busy = phase < 1 || holding || Math.abs(gust) > .05f || bay.gale < 1 || bay.touched >= 0 || bay.party >= 0 || !bay.fleet.isEmpty();
        schedule(busy ? 0 : 28);
    }

    /** Wind fills the sails at once, the hull follows like a pendulum. */
    private void blow(float dt, float calm) {
        gust *= (float) Math.exp(-dt / (holding ? .5f : 1.05f));
        float breeze = .26f * (float) Math.sin(seconds * .83) + .15f * (float) Math.sin(seconds * 2.05 + 1);
        bay.wind = gust + breeze * calm;
        heelSpeed += ((gust * 6.4f - bay.heel) * 30 - heelSpeed * 3.4f) * dt;
        bay.heel += heelSpeed * dt;
        pushSpeed += ((gust * 15 - bay.push) * 9 - pushSpeed * 4.2f) * dt;
        bay.push += pushSpeed * dt;
        float ease = 1 - (float) Math.exp(-dt * 5);
        if (!holding) { panGoal *= (float) Math.exp(-dt * 1.7f); nodGoal *= (float) Math.exp(-dt * 1.7f); }
        bay.pan += (panGoal * 9 - bay.pan) * ease;
        bay.nod += (nodGoal * 1.4f - bay.nod) * ease;
    }

    private void stopMotion() {
        removeCallbacks(frame);
        scheduled = false;
        holding = false;
    }
    @Override protected void onDetachedFromWindow() {
        stopMotion();
        if (getViewTreeObserver().isAlive()) getViewTreeObserver().removeOnPreDrawListener(watch);
        bay.release();
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        bay.size(w, h, inset);
    }
    @Override protected void onDraw(Canvas c) {
        if (c.isHardwareAccelerated() && bay.asks()) {
            // The first frame does not wait for the reflections.
            RivaBay asking = bay;
            BayCoast now = bay.coast();
            post(() -> RivaBay.HANDS.execute(() -> {
                Runnable ready = asking.reflect(now);
                post(() -> { ready.run(); invalidate(); });
            }));
        }
        bay.eager = u.fx.enabled();
        bay.draw(c, phase, seconds);
        if (bay.late) postInvalidateOnAnimation();
    }

    /** What lies over the sea while the page scrolls, and gives it back its touches. */
    @SuppressLint("ViewConstructor")
    static final class Water extends View {
        private final Bay bay;
        private float x, y;
        Water(Bay bay) {
            super(bay.getContext());
            this.bay = bay;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setFocusable(false);
        }
        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            x = e.getX();
            y = e.getY();
            boolean tap = !bay.blowing;
            if (!bay.touch(e)) return super.onTouchEvent(e);
            if (tap) {
                // A finger that goes sideways is wind, not a tap and not a scroll.
                getParent().requestDisallowInterceptTouchEvent(true);
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.onTouchEvent(cancel);
                cancel.recycle();
            }
            return true;
        }
        @Override public boolean performClick() {
            super.performClick();
            bay.greet(x, y);
            return true;
        }
    }

    /** Where the sea meets the page. Content rides on it and covers the bay while scrolling. */
    @SuppressLint("ViewConstructor")
    static final class Shore extends View {
        private final Ui u;
        private final BayInk ink = new BayInk();
        private final int fill, foam;
        private final boolean dark;
        private float t = STILL, wind;
        /** Across a wave: air, lace, foam, foam, water, and water down to the page. */
        private static final float[] EDGE = {-5.5f, -1.9f, -.9f, .7f, 1.2f, 0}, FOAM = {0, .30f, 1, 1};
        private static final int SHEETS = 3;
        private int columns;
        private float[] points;
        private int[] tints;
        private short[] order;

        Shore(Ui u, int fill) {
            super(u.a);
            this.u = u;
            this.fill = fill;
            dark = (fill >> 8 & 0xff) < 0x80;
            foam = dark ? 0xffc3cdfb : 0xffffffff;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        void tick(float seconds, float gust) {
            t = seconds;
            wind += (Math.min(1.5f, Math.abs(gust)) - wind) * .08f;
            invalidate();
        }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), u.dp(34)); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            columns = Math.min(160, Math.round(w / u.density / 7)) + 1;
            points = new float[SHEETS * EDGE.length * columns * 2];
            tints = new int[points.length];
            order = new short[SHEETS * (EDGE.length - 1) * (columns - 1) * 6];
            int n = 0;
            for (int s = 0; s < SHEETS; s++) for (int r = 0; r < EDGE.length - 1; r++) for (int i = 0; i < columns - 1; i++) {
                int at = (s * EDGE.length + r) * columns + i;
                order[n++] = (short) at; order[n++] = (short) (at + 1); order[n++] = (short) (at + columns);
                order[n++] = (short) (at + 1); order[n++] = (short) (at + columns + 1); order[n++] = (short) (at + columns);
            }
        }
        @Override protected void onDraw(Canvas c) {
            if (columns < 2) return;
            float w = getWidth() / u.density, h = getHeight() / u.density, high = 1 + .5f * wind;
            c.save();
            c.scale(u.density, u.density);
            // The last three waves run up the page one after the other. Only the nearest has its color, whole.
            sheet(0, w, h, 9 + 2.4f * BayInk.sin(t * .62f), 3.6f * high, 210, t * .5f, .20f, .55f);
            sheet(1, w, h, 15.5f + 2 * BayInk.sin(t * .62f - 1.1f), 4 * high, 164, 2 - t * .62f, .42f, .75f);
            sheet(2, w, h, 23 + 1.2f * BayInk.sin(t * .62f - 2.2f), 4, 236, 4 + t * .8f, 1, 1);
            ink.fill(0xffffffff);
            c.drawVertices(Canvas.VertexMode.TRIANGLES, points.length, points, 0, null, 0, tints, 0, order, 0, order.length, ink.p);
            // Bubbles that the water leaves behind.
            for (int i = 0, many = Math.round(w / 9); i < many; i++) {
                int row = (i % SHEETS * EDGE.length + 2) * columns, at = (int) (BayInk.seed(i) * (columns - 1)) + row;
                float f = (t * (.10f + .08f * BayInk.seed(i + 9)) + BayInk.seed(i + 200)) % 1;
                ink.fill(foam, (dark ? .24f : .66f) * BayInk.sin(BayInk.PI * f));
                c.drawCircle(points[at * 2] + 6 * BayInk.seed(i + 50), points[at * 2 + 1] - 1.5f - 5.4f * f * BayInk.seed(i + 70), .45f + .85f * BayInk.seed(i + 30), ink.p);
            }
            c.restore();
        }
        /** One wave as a mesh: a bend of paths this wide would cost more than the whole sea. */
        private void sheet(int index, float w, float h, float y, float amp, float len, float shift, float body, float light) {
            float strong = (dark ? .30f : .92f) * light * (.86f + .14f * BayInk.sin(t * .62f + y));
            int row = index * EDGE.length * columns, skin = Ui.alpha(fill, body);
            for (int r = 0; r < EDGE.length; r++) {
                int tint = r > 3 ? skin : Ui.alpha(foam, strong * FOAM[r]);
                for (int i = 0; i < columns; i++) {
                    float x = w * i / (columns - 1);
                    int at = (row + r * columns + i) * 2;
                    points[at] = x;
                    points[at + 1] = r == EDGE.length - 1 ? h : r > 0 ? points[at - (r * columns) * 2 + 1] - EDGE[0] + EDGE[r] :
                            EDGE[0] + y + amp * (BayInk.sin(x / len * 6.283f + shift) + .32f * BayInk.sin(x / len * 14.77f - shift * 1.3f));
                    tints[row + r * columns + i] = tint;
                }
            }
        }
    }
}
