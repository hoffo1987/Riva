package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.text.Layout;
import android.text.SpannedString;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.widget.TextView;

/** Words whose figures can roll to the next value. What has not changed only slides to its new place. */
@SuppressLint({"ViewConstructor", "AppCompatCustomView"})
final class Digits extends TextView {
    private static final int STEP = 24;
    /** Space between the lines of small text: up to two, and from the third on. */
    static final float CLOSE = 1.12f, AIRY = 1.24f;
    /** Null while the constructor of TextView is still running. */
    private final Ui u;
    /** The words before the last change, and where their line began. */
    private CharSequence old;
    private float oldX, newX;

    private boolean rolling, ready;
    /** Where the figures were when the words changed again before they had settled. */
    private float carry;
    private long since;
    private final TextPaint ink = new TextPaint();
    private StaticLayout from, to;
    /** One column for every piece that moves by itself: left and right edge before and after, NaN when it is not there. */
    private float[] a0, a1, b0, b1, rest;
    private int[] way;
    private int columns, wheels, lead;

    Digits(Ui u) {
        super(u.a);
        this.u = u;
    }

    @Override protected void onMeasure(int w, int h) {
        super.onMeasure(w, h);
        float now = getLineSpacingMultiplier(), next = getLineCount() > 2 ? AIRY : CLOSE;
        if (now == next || now != CLOSE && now != AIRY) return;
        setLineSpacing(0, next);
        super.onMeasure(w, h);
    }

    @Override public void setText(CharSequence s, BufferType type) {
        if (u != null && u.fx != null && u.fx.enabled() && simple()) {
            old = SpannedString.valueOf(getText());
            oldX = getCompoundPaddingLeft() + getLayout().getLineLeft(0);
        }
        super.setText(s, type);
    }
    /** One whole line from left to right: anything else changes at once. */
    private boolean simple() {
        Layout l = getLayout();
        return l != null && l.getLineCount() == 1 && length() > 0 && length() < 60 && l.getEllipsisCount(0) == 0 && l.getParagraphDirection(0) == Layout.DIR_LEFT_TO_RIGHT;
    }

    /** False when these words have no figures to roll. Then they need another way to change. */
    boolean roll() {
        CharSequence now = getText();
        if (old == null || !isShown() || now.toString().contentEquals(old)) return false;
        String[] x = old.toString().split(" "), y = now.toString().split(" ");
        boolean figures = false;
        for (int i = 0; i < x.length && x.length == y.length; i++) figures |= figure(x[i]) && figure(y[i]);
        if (!figures) return rolling = false;
        carry = rolling && ready && wheels > 0 ? (1 - turned(0)) * lead : 0;
        rolling = true;
        ready = false;
        invalidate();
        return true;
    }
    private float turned(float wait) { return Motion.QUICK.getInterpolation((SystemClock.uptimeMillis() - since - wait) / Motion.QUICK.millis); }
    private static boolean figure(String s) { return !s.isEmpty() && Character.isDigit(s.charAt(0)); }

    private void prepare() {
        ink.set(getPaint());
        CharSequence now = SpannedString.valueOf(getText());
        from = line(old);
        to = line(now);
        newX = getCompoundPaddingLeft() + getLayout().getLineLeft(0);
        int most = old.length() + now.length() + 1;
        a0 = new float[most];
        a1 = new float[most];
        b0 = new float[most];
        b1 = new float[most];
        rest = new float[most];
        way = new int[most];
        columns = wheels = 0;
        String[] x = old.toString().split(" "), y = now.toString().split(" ");
        int p = 0, q = 0;
        for (int i = 0; i < x.length; i++) {
            int m = x[i].length(), n = y[i].length();
            if (x[i].equals(y[i])) { if (m > 0) column(p, p + m, q, q + n, 0); }
            else if (figure(x[i]) && figure(y[i])) {
                int up = value(y[i]) >= value(x[i]) ? 1 : -1;
                // The units turn first.
                for (int k = 1; k <= Math.max(m, n); k++) {
                    boolean had = k <= m, has = k <= n, same = had && has && x[i].charAt(m - k) == y[i].charAt(n - k);
                    column(had ? p + m - k : -1, p + m - k + 1, has ? q + n - k : -1, q + n - k + 1, same ? 0 : up);
                }
            } else {
                int same = 0;
                while (same < Math.min(m, n) && x[i].charAt(same) == y[i].charAt(same)) same++;
                if (same > 0) column(p, p + same, q, q + same, 0);
                column(same < m ? p + same : -1, p + m, same < n ? q + same : -1, q + n, 1);
            }
            p += m + 1;
            q += n + 1;
        }
        since = SystemClock.uptimeMillis();
        ready = true;
    }
    private static double value(String s) {
        StringBuilder n = new StringBuilder();
        for (char c : s.toCharArray()) if (Character.isDigit(c)) n.append(Character.getNumericValue(c)); else if (c == ',' || c == '.') n.append('.');
        try { return Double.parseDouble(n.toString()); } catch (NumberFormatException grouped) { return 0; }
    }
    private StaticLayout line(CharSequence s) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), ink, 1 << 14).setIncludePad(false).build();
    }
    private void column(int p, int pe, int q, int qe, int turn) {
        int i = columns++;
        a0[i] = p < 0 ? Float.NaN : oldX + from.getPrimaryHorizontal(p);
        a1[i] = p < 0 ? Float.NaN : oldX + from.getPrimaryHorizontal(pe);
        b0[i] = q < 0 ? Float.NaN : newX + to.getPrimaryHorizontal(q);
        b1[i] = q < 0 ? Float.NaN : newX + to.getPrimaryHorizontal(qe);
        way[i] = turn;
        if (turn != 0 && wheels == 0) lead = turn;
        rest[i] = turn == 0 ? 0 : STEP * wheels++;
    }

    @Override protected void onDraw(Canvas c) {
        if (rolling && !ready) { if (simple()) prepare(); else rolling = false; }
        long gone = rolling ? SystemClock.uptimeMillis() - since : 0;
        if (rolling && gone > Motion.QUICK.millis + STEP * wheels) rolling = false;
        if (!rolling) { super.onDraw(c); return; }
        ink.setColor(getCurrentTextColor());
        float base = getBaseline(), high = to.getHeight() * 1.05f, top = base - to.getLineBaseline(0) - u.density, low = top + to.getHeight() + 2 * u.density;
        for (int i = 0; i < columns; i++) {
            float t = turned(rest[i]);
            boolean had = !Float.isNaN(a0[i]), has = !Float.isNaN(b0[i]);
            float x = had && has ? a0[i] + (b0[i] - a0[i]) * t : has ? b0[i] : a0[i];
            float wide = Math.max(had ? a1[i] - a0[i] : 0, has ? b1[i] - b0[i] : 0);
            int save = c.save();
            c.clipRect(x - .5f, top, x + wide + .5f, low);
            if (has) piece(c, to, x - b0[i] + newX, base - to.getLineBaseline(0) + (1 - t) * high * way[i]);
            if (had && way[i] != 0) piece(c, from, x - a0[i] + oldX, base - from.getLineBaseline(0) + (carry * (1 - t) - t * way[i]) * high);
            c.restoreToCount(save);
        }
        postInvalidateOnAnimation();
    }
    private void piece(Canvas c, StaticLayout l, float x, float y) {
        c.save();
        c.translate(x, y);
        l.draw(c);
        c.restore();
    }
}
