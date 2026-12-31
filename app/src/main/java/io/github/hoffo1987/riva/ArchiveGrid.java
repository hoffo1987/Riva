package io.github.hoffo1987.riva;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The saved files, one connected block per day or month. Every cell is placed by arithmetic. */
@SuppressLint("ViewConstructor")
final class ArchiveGrid extends RecyclerView {

    // What to show

    /** A file, or a carousel folded into one tile. */
    static final class Entry {
        final long id;
        final List<Library.Item> files;
        final Library.Item item;
        /** Place of the first file among all the files shown, for the viewer. */
        int index;
        long bytes, duration, date;
        /** Written once, when the entry first comes near the screen. */
        private String clip, title, detail, size;

        Entry(long id, List<Library.Item> files) {
            this.id = id;
            this.files = files;
            item = files.get(0);
            for (Library.Item f : files) {
                bytes += f.bytes;
                duration = Math.max(duration, f.duration);
                date = Math.max(date, f.date);
            }
        }
    }
    /** A day, a month or a range of sizes, with its header. */
    static final class Part {
        final long id;
        final String title;
        int from, cells, files;

        Part(String title) {
            this.title = title;
            id = 1L << 60 | title.hashCode() & 0xffffffffL;
        }
    }
    /** Built away from the main thread, never changed afterwards. */
    static final class Model {
        final List<Library.Item> files = new ArrayList<>();
        final List<Part> parts = new ArrayList<>();
        /** Part or Entry, by position in the list. */
        final Object[] cells;
        final Map<Long, Integer> place = new HashMap<>();
        long bytes;
        /** Everything in the archive, before search and filters. */
        int all;
        List<String> sites, authors;

        Model(List<Part> parts, List<Entry> entries) {
            this.parts.addAll(parts);
            cells = new Object[parts.size() + entries.size()];
            int at = 0, next = 0;
            for (Part p : parts) {
                p.from = at;
                cells[at++] = p;
                for (int i = 0; i < p.cells; i++) {
                    Entry e = entries.get(next++);
                    e.index = files.size();
                    files.addAll(e.files);
                    for (Library.Item f : e.files) place.put(f.id, at);
                    p.files += e.files.size();
                    bytes += e.bytes;
                    cells[at++] = e;
                }
            }
        }
        /** Nothing a person could notice has changed. */
        boolean same(Model o) {
            if (o == null || all != o.all || cells.length != o.cells.length || files.size() != o.files.size() ||
                    !sites.equals(o.sites) || !authors.equals(o.authors)) return false;
            for (int i = 0; i < cells.length; i++) if (cells[i] instanceof Part &&
                    (!(o.cells[i] instanceof Part) || ((Part) cells[i]).id != ((Part) o.cells[i]).id)) return false;
            for (int i = 0; i < files.size(); i++) {
                Library.Item x = files.get(i), y = o.files.get(i);
                if (x.id != y.id || x.bytes != y.bytes || x.date != y.date || x.duration != y.duration ||
                        !x.author.equals(y.author) || !x.caption.equals(y.caption)) return false;
            }
            return true;
        }
    }

    // Where it goes

    /** Plain arithmetic over arrays, from the top left corner of the first header. No Android in here, so it runs in a test. */
    static final class Plan {
        static final int TL = 1, TR = 2, BR = 4, BL = 8;
        final int[] left, top, width, height, head;
        final byte[] corners;
        final int end, cell;
        /** Lowest edge up to a position and highest from it on: what is on screen is always one range. */
        private final int[] reach, rise;
        private final int gap, row;

        /** counts: cells of each part. air: room between two parts side by side. row is the height of a list row, 0 for the mosaic. */
        Plan(int[] counts, int wide, int columns, int gap, int title, int between, int air, int row) {
            this.gap = gap;
            this.row = row;
            cell = row > 0 ? row : Math.round((wide - gap * (columns - 1)) / (float) columns);
            int size = counts.length;
            for (int n : counts) size += n;
            left = new int[size];
            top = new int[size];
            width = new int[size];
            height = new int[size];
            reach = new int[size];
            rise = new int[size];
            corners = new byte[size];
            head = new int[counts.length];
            int at = 0, y = 0;
            for (int i = 0, next; i < counts.length; i = next) {
                if (i > 0) y += between;
                // On a large screen short parts stand side by side instead of leaving half of it empty. One column too many is squeezed in.
                int taken = across(counts[i], columns), most = row > 0 || columns < 5 ? columns : columns + 1;
                for (next = i + 1; next < counts.length && taken + across(counts[next], columns) <= most; next++) taken += across(counts[next], columns);
                // Few files get larger tiles until the line is full, but never giants.
                int room = wide - (next - i - 1) * air, low = y;
                float share = Math.max(taken, columns / 1.7f), before = 0;
                int tall = taken < columns ? Math.max(cell, Math.round((room + gap) / share) - gap) : cell;
                for (int k = i; k < next; k++) {
                    int across = across(counts[k], columns), x = Math.round(room * before / share) + (k - i) * air;
                    before += across;
                    int span = Math.round(room * before / share) + (k - i) * air - x - (before < share && next == i + 1 ? gap : 0);
                    head[k] = at;
                    put(at++, x, y, span, title);
                    low = Math.max(low, block(at, counts[k], across, x, span, y + title, tall));
                    at += counts[k];
                }
                y = low;
            }
            end = y;
            for (int i = size - 1, least = Integer.MAX_VALUE; i >= 0; i--) rise[i] = least = Math.min(least, top[i]);
        }
        /** Columns of a part: a few files make a smaller block, not a row of giants. */
        private int across(int n, int columns) {
            if (row > 0 || columns < 5) return columns;
            if (n == 1 || n == 2 || n == 4) return 2;
            for (int a = Math.min(columns, (n - 1) / 2 + 2); a > 3; a--) if (leads(n - 1 - 2 * (a - 2), a)) return a;
            return 3;
        }
        /** The first tile is large when what is left fills its rows. */
        private static boolean leads(int rest, int across) { return rest == 0 || rest >= (across + 1) / 2; }

        private void put(int at, int x, int y, int w, int h) {
            left[at] = x;
            top[at] = y;
            width[at] = w;
            height[at] = h;
            reach[at] = Math.max(at == 0 ? 0 : reach[at - 1], y + h);
        }
        /** Left edge of a column when span is shared by so many of them. Rounded here only, so nothing drifts. */
        private int edge(int column, int among, int span) { return Math.round(column * (span + gap) / (float) among); }

        /** Always a full rectangle: a short last row shares its width instead of leaving a hole. Returns the lower edge. */
        private int block(int at, int n, int across, int from, int span, int y, int cell) {
            if (n == 0) return y;
            int first = at, last = at + n - 1, rest = n - 1 - 2 * (across - 2), line = at;
            if (row == 0 && across > 2 && leads(rest, across)) {
                put(at++, from, y, edge(2, across, span) - gap, 2 * cell + gap);
                for (int r = 0; r < 2; r++) for (int c = 2; c < across; c++) {
                    int x = edge(c, across, span);
                    put(at++, from + x, y + r * (cell + gap), edge(c + 1, across, span) - gap - x, cell);
                }
                corners[first] |= TL;
                corners[first + across - 2] |= TR;
                if (rest == 0) corners[first] |= BL;
                y += 2 * (cell + gap);
            } else rest = n;
            int rows = (rest + across - 1) / across;
            for (int r = 0; r < rows; r++) {
                int among = rest / rows + (r < rest % rows ? 1 : 0), h = cell;
                if (row == 0 && (among == 1 || across == 2 && n == 2)) h = 2 * cell + gap;
                else if (row == 0 && among < across) h = Math.min((span + gap) / among - gap, Math.round(cell * 1.35f));
                line = at;
                for (int c = 0; c < among; c++) {
                    int x = edge(c, among, span);
                    put(at++, from + x, y, edge(c + 1, among, span) - gap - x, h);
                }
                if (line == first) {
                    corners[first] |= TL;
                    corners[at - 1] |= TR;
                }
                y += h + gap;
            }
            if (rest > 0) corners[line] |= BL;
            corners[last] |= BR;
            return y - gap;
        }

        /** First position with something below this line. */
        int first(int line) {
            int lo = 0, hi = reach.length;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (reach[mid] > line) hi = mid; else lo = mid + 1;
            }
            return lo;
        }
        /** Last position that starts above this line. */
        int last(int line) {
            int lo = 0, hi = rise.length;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (rise[mid] < line) lo = mid + 1; else hi = mid;
            }
            return lo - 1;
        }
        /** Last part that starts above this line. */
        int part(int line) {
            int lo = 0, hi = head.length;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (top[head[mid]] <= line) lo = mid + 1; else hi = mid;
            }
            return Math.max(0, lo - 1);
        }
        /** Cell under a point, gaps included. -1 on a header or outside. */
        int at(int x, int y) {
            for (int p = first(y - gap), end = last(y + 1); p <= end; p++)
                if (x >= left[p] && x < left[p] + width[p] + gap && y >= top[p] && y < top[p] + height[p] + gap)
                    return Arrays.binarySearch(head, p) < 0 ? p : -1;
            return -1;
        }
    }

    private final Archive owner;
    private final MainActivity a;
    private final Ui u;
    private final Look look;
    private final Shore shore = new Shore();
    private final Cells cells = new Cells();
    private final Sweep sweep = new Sweep();
    private final Settle settle = new Settle();
    final Rail rail;
    Model model;
    private Plan plan;
    private boolean list, selecting;
    private int full, range, start, side, bottom, sort;
    /** How far a back gesture has already let go of the selection. */
    private float relax;
    private long anchor = -1;
    private int shift;
    /** Files that were not here the last time. They land once. */
    final Set<Long> fresh = new HashSet<>();

    ArchiveGrid(Archive owner) {
        super(owner.a);
        this.owner = owner;
        a = owner.a;
        u = owner.u;
        look = new Look();
        list = !a.prefs().getBoolean("grid", true);
        setLayoutManager(shore);
        setAdapter(cells);
        setHasFixedSize(true);
        setItemAnimator(u.fx.enabled() ? settle : null);
        setItemViewCacheSize(12);
        getRecycledViewPool().setMaxRecycledViews(1, 40);
        getRecycledViewPool().setMaxRecycledViews(2, 20);
        setClipToPadding(false);
        setVerticalScrollBarEnabled(false);
        setFocusable(false);
        addOnItemTouchListener(sweep);
        rail = new Rail();
    }

    /** Heights of the bar over the list, open and folded. */
    void crown(int open, int folded) {
        if (full == open && range == open - folded) return;
        full = open;
        range = open - folded;
        setPadding(0, folded + look.title, 0, bottom);
        requestLayout();
    }
    void sides(int start, int side, int bottom) {
        if (this.start == start && this.side == side && this.bottom == bottom) return;
        if (this.start != start || this.side != side) { hold(); plan = null; }
        this.start = start;
        this.side = side;
        this.bottom = bottom;
        setPadding(0, full - range + look.title, 0, bottom);
        requestLayout();
    }

    private Plan plan() {
        if (plan != null || model == null || getWidth() == 0) return plan;
        int wide = getWidth() - start - side;
        int[] counts = new int[model.parts.size()];
        for (int i = 0; i < counts.length; i++) counts[i] = model.parts.get(i).cells;
        int gap = u.dp(4), columns = list ? wide >= u.dp(640) && !u.tight() ? 2 : 1 : Math.max(3, (wide + gap) / (u.dp(118) + gap));
        plan = new Plan(counts, wide, columns, gap, look.title, u.dp(14), u.dp(22), list ? look.row : 0);
        if (anchor >= 0) {
            Integer at = model.place.get(anchor);
            if (at != null) shore.y = plan.top[at] - shift;
            anchor = -1;
        }
        // The bar never opens by itself because there is less to show.
        shore.keep = Math.min(shore.y, range);
        shore.y = Math.max(0, Math.min(shore.limit(), shore.y));
        return plan;
    }

    /** Remembers the first file on screen that will still be there, and where it is. */
    private void hold() { hold(model); }
    private void hold(Model next) {
        if (anchor >= 0 || plan == null || model == null || shore.y <= range) return;
        for (int p = plan.first(shore.y - range + look.title); p < model.cells.length; p++) {
            if (!(model.cells[p] instanceof Entry)) continue;
            long id = ((Entry) model.cells[p]).item.id;
            if (!next.place.containsKey(id)) continue;
            anchor = id;
            shift = plan.top[p] - shore.y;
            return;
        }
    }

    /** What the person is looking at stays where it is, unless the question itself has changed. */
    boolean show(Model next, boolean again, boolean asList, int order) {
        boolean turned = asList != list || order != sort;
        if (!turned && !again && next.same(model)) return false;
        // A finger that is selecting counts places of the old arrangement.
        sweep.end();
        sort = order;
        if (again) anchor = -1;
        else hold(next);
        if (again) shore.y = Math.min(shore.y, range);
        model = next;
        plan = null;
        list = asList;
        if (turned) {
            setItemAnimator(null);
            cells.notifyDataSetChanged();
            u.fx.fadeIn(this);
            post(() -> setItemAnimator(u.fx.enabled() ? settle : null));
        } else cells.notifyDataSetChanged();
        rail.invalidate();
        return true;
    }

    /** Folded amount of the bar above, 0..1. */
    float fold() { return range <= 0 ? 0 : Math.min(1, shore.y / (float) range); }

    void save(android.os.Bundle to) {
        hold();
        to.putLong("archive_file", anchor);
        to.putInt("archive_shift", shift);
        to.putInt("archive_y", Math.min(shore.y, range));
        anchor = -1;
    }
    void restore(android.os.Bundle from) {
        anchor = from.getLong("archive_file", -1);
        shift = from.getInt("archive_shift");
        shore.y = from.getInt("archive_y");
    }

    void top() {
        stopScroll();
        int far = 3 * getHeight();
        if (!u.fx.enabled()) { scrollBy(0, -shore.y); return; }
        if (shore.y > far) scrollBy(0, far - shore.y);
        smoothScrollBy(0, -shore.y, Motion.EFFECT, 460);
    }
    /** A bar left halfway goes to the nearest end. */
    void rest() {
        if (shore.y <= 0 || shore.y >= range) return;
        int to = shore.y > range / 2 && shore.limit() >= range ? range : 0;
        if (u.fx.enabled()) smoothScrollBy(0, to - shore.y, Motion.EFFECT, 260);
        else scrollBy(0, to - shore.y);
    }

    /** The tile of a file, brought on screen when it is not. */
    View tile(Library.Item item) {
        Plan p = plan();
        Integer at = model == null ? null : model.place.get(item.id);
        if (p == null || at == null) return null;
        int up = p.top[at] + full - shore.y, d = shore.into(up, up + p.height[at]);
        if (d != 0) {
            stopScroll();
            scrollBy(0, d);
        }
        ViewHolder h = findViewHolderForAdapterPosition(at);
        return h == null ? null : h.itemView;
    }

    View seen(Library.Item item) {
        Integer at = model == null ? null : model.place.get(item.id);
        ViewHolder h = at == null ? null : findViewHolderForAdapterPosition(at);
        return h != null && h.itemView instanceof Tile && ((Tile) h.itemView).entry != null && ((Tile) h.itemView).entry.item.id == item.id ? h.itemView : null;
    }

    // Selection

    void select(boolean on) {
        selecting = on;
        relax = 0;
        marks(true);
    }
    /** Brings every mark on screen up to date. */
    void marks(boolean animate) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v instanceof Tile) ((Tile) v).state(animate);
            else ((Month) v).state(animate);
        }
    }
    /** The page has just come in. Cells that bring their picture from another page are already full. */
    void swell() {
        if (!u.fx.enabled()) return;
        for (int i = 0; i < getChildCount(); i++) if (getChildAt(i) instanceof Tile && getChildAt(i).getAlpha() == 1) ((Tile) getChildAt(i)).swell();
    }
    void relax(float amount) {
        relax = amount;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).invalidate();
    }

    @Override public void onScrolled(int dx, int dy) {
        owner.scrolled();
        if (rail != null) rail.scrolled();
    }
    @Override public void onScrollStateChanged(int state) {
        if (state == SCROLL_STATE_DRAGGING) owner.quiet();
        if (state == SCROLL_STATE_IDLE) post(() -> { if (getScrollState() == SCROLL_STATE_IDLE && !sweep.on()) rest(); });
    }

    /** Places the range of cells on screen, plus a spare row on each side for the keyboard and the decoder. */
    private final class Shore extends LayoutManager {
        /** Pixels scrolled. keep holds the bar folded when there is nothing left to scroll. */
        int y, keep;
        private final BitSet here = new BitSet();

        @Override public LayoutParams generateDefaultLayoutParams() { return new LayoutParams(Ui.W, Ui.W); }
        @Override public boolean canScrollVertically() { return true; }

        int limit() { return plan == null ? y : Math.max(keep, full + plan.end + bottom - getHeight()); }

        @Override public void onLayoutChildren(Recycler r, State s) {
            detachAndScrapAttachedViews(r);
            if (plan() == null || s.getItemCount() == 0) return;
            y = Math.max(0, Math.min(limit(), y));
            fill(r);
        }
        @Override public void onLayoutCompleted(State s) {
            super.onLayoutCompleted(s);
            owner.scrolled();
        }

        @Override public int scrollVerticallyBy(int dy, Recycler r, State s) {
            if (plan() == null || getChildCount() == 0) return 0;
            int moved = Math.max(0, Math.min(limit(), y + dy)) - y;
            if (moved == 0) return 0;
            y += moved;
            keep = Math.min(keep, y);
            offsetChildrenVertical(-moved);
            fill(r);
            return moved;
        }

        private void fill(Recycler r) {
            int spare = plan.cell + u.dp(20), line = y - full;
            int from = plan.first(line - spare), to = plan.last(line + getHeight() + spare);
            // Parts side by side share their upper edge, and their headers stay together.
            int part = plan.part(Math.max(0, y - range)), pin = plan.top[plan.head[part]];
            here.clear();
            for (int i = getChildCount() - 1; i >= 0; i--) {
                View v = getChildAt(i);
                int p = getPosition(v);
                if ((p < from || p > to) && !(v instanceof Month && plan.top[p] == pin)) removeAndRecycleViewAt(i, r);
                else here.set(p);
            }
            for (int i = part; i >= 0 && plan.top[plan.head[i]] == pin; i--) {
                int p = plan.head[i];
                if (!here.get(p) && (p < from || p > to)) add(r, p);
            }
            for (int p = from; p <= to; p++) if (!here.get(p)) add(r, p);
            // The header of the current part waits under the bar until the next one pushes it away.
            int under = full - Math.min(y, range);
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (!(v instanceof Month)) continue;
                int p = getPosition(v), want = plan.top[p] - line;
                if (plan.top[p] == pin) {
                    want = Math.max(want, under);
                    if (part + 1 < plan.head.length) want = Math.min(want, plan.top[plan.head[part + 1]] - line - look.title);
                }
                v.offsetTopAndBottom(want - v.getTop());
            }
        }
        private void add(Recycler r, int p) {
            View v = r.getViewForPosition(p);
            addView(v);
            int w = plan.width[p], h = plan.height[p], x = plan.left[p], t = plan.top[p] + full - y;
            if (v.isLayoutRequested() || v.getWidth() != w || v.getHeight() != h)
                v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            x = rtl() ? getWidth() - start - x - w : start + x;
            layoutDecorated(v, x, t, x + w, t + h);
        }

        @Override public void collectAdjacentPrefetchPositions(int dx, int dy, State s, LayoutPrefetchRegistry into) {
            if (plan == null || dy == 0 || s.getItemCount() == 0) return;
            int spare = plan.cell + u.dp(20), line = y - full, step = dy > 0 ? 1 : -1;
            int p = dy > 0 ? plan.last(line + getHeight() + spare) + 1 : plan.first(line - spare) - 1;
            for (int i = 0; i < 6 && p >= 0 && p < plan.top.length; i++, p += step) {
                int away = dy > 0 ? plan.top[p] - line - getHeight() - spare : line - spare - plan.top[p] - plan.height[p];
                into.addPosition(p, Math.max(0, away));
            }
        }

        /** How far to scroll so that this span is clear of the bars. */
        int into(int up, int down) {
            int hi = full - Math.min(y, range) + look.title, lo = getHeight() - bottom;
            if (up < hi) return up - (full - range + look.title);
            return down > lo ? Math.min(down - lo, up - (full - range + look.title)) : 0;
        }
        @Override public boolean requestChildRectangleOnScreen(RecyclerView parent, View child, Rect rect, boolean now, boolean shown) {
            int d = child instanceof Month ? 0 : into(child.getTop(), child.getBottom());
            if (d == 0) return false;
            if (now || !u.fx.enabled()) scrollBy(0, d); else smoothScrollBy(0, d);
            return true;
        }
        @Override public void scrollToPosition(int p) {
            if (plan() == null) return;
            y = Math.max(0, Math.min(limit(), plan.top[p] + range - look.title));
            requestLayout();
        }
        @Override public int computeVerticalScrollOffset(State s) { return y; }
        @Override public int computeVerticalScrollExtent(State s) { return getHeight(); }
        @Override public int computeVerticalScrollRange(State s) { return limit() + getHeight(); }
    }

    private boolean rtl() { return getLayoutDirection() == LAYOUT_DIRECTION_RTL; }

    /** Pictures fade under the date that waits at the top, instead of being cut by a line. */
    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        int past = shore.y - range;
        if (past <= 0 || plan == null) return;
        int edge = -1, under = full - range;
        for (int i = getChildCount() - 1; i >= 0; i--) {
            View v = getChildAt(i);
            if (v instanceof Month && v.getTop() <= under) edge = Math.max(edge, v.getBottom());
        }
        if (edge < 0) return;
        int save = c.save();
        c.translate(0, edge);
        look.veil.setAlpha(Math.min(255, 255 * past / look.soft));
        c.drawRect(0, 0, getWidth(), look.soft, look.veil);
        c.restoreToCount(save);
    }

    private final class Cells extends Adapter<ViewHolder> {
        Cells() { setHasStableIds(true); }
        @Override public int getItemCount() { return model == null ? 0 : model.cells.length; }
        @Override public long getItemId(int p) {
            Object o = model.cells[p];
            return o instanceof Part ? ((Part) o).id : ((Entry) o).id;
        }
        @Override public int getItemViewType(int p) { return model.cells[p] instanceof Part ? 0 : list ? 2 : 1; }
        @Override public ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            return new ViewHolder(type == 0 ? new Month() : new Tile(type == 2)) {};
        }
        @Override public void onBindViewHolder(ViewHolder h, int p) {
            if (h.itemView instanceof Month) ((Month) h.itemView).bind((Part) model.cells[p]);
            else ((Tile) h.itemView).bind((Entry) model.cells[p], plan(), p);
        }
        @Override public void onViewRecycled(ViewHolder h) {
            if (h.itemView instanceof Tile) ((Tile) h.itemView).clear();
        }
    }

    // How it looks

    /** Paints, measures and marks shared by every cell. */
    private final class Look {
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint picture = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final TextPaint small = type(12, true, 0xffffffff), name = type(16, true, u.ink), detail = type(14, false, u.muted);
        final RivaIcon play = new RivaIcon("play", 0xffffffff, u.dp(12)), liked = new RivaIcon("liked", Ui.neutrals(u.palette, true).sail, u.dp(14)),
                tick = new RivaIcon("tick", u.onAccent, u.dp(16)), still = new RivaIcon("photo", u.muted, u.dp(24)), film = new RivaIcon("video", u.muted, u.dp(24));
        final Path path = new Path();
        /** From the page to nothing, soft pixels high. */
        final int soft = u.dp(8);
        final Paint veil = new Paint();
        /** The page under a picture that has been picked, so its edge is plain to see. */
        final int picked = Ui.mix(u.tint, u.accent, .16f);
        final Gleam gleam = new Gleam(u);
        final int title = Math.max(u.dp(46), tall(name) + u.dp(22));
        final int thumb = u.dp(56), pill;
        final int row = Math.max(thumb + u.dp(24), tall(name) + (u.tight() ? 2 : 1) * (tall(detail) + u.dp(4)) + u.dp(28));

        Look() {
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeCap(Paint.Cap.ROUND);
            ring.setStrokeWidth(u.density * 2);
            veil.setShader(Dock.Haze.slope(u.bg, soft));
            // Over a picture the words are a mark: they grow with the text of the phone, but not until they cover it.
            float most = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_DIP, 12 * 1.35f, getResources().getDisplayMetrics());
            small.setTextSize(Math.min(most, small.getTextSize()));
            pill = tall(small) + u.dp(6);
        }
        private TextPaint type(float sp, boolean bold, int color) {
            TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(bold ? u.heavy : u.regular);
            p.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()));
            p.setColor(color);
            return p;
        }
        int tall(TextPaint p) { return Math.round(p.descent() - p.ascent()); }

        /** An empty ring that fills with a tick, 24 dp wide. white: over a picture, where any color can be behind it. */
        void mark(Canvas c, float x, float y, float shown, float on, boolean white) {
            float q = clamp(on), r = u.density * 12, line = u.density * 2;
            if (q < 1 && shown > .01f) {
                float idle = (r - line / 2) * (.7f + .3f * shown);
                if (white) {
                    // Dark enough for the ring to stand out on a white picture too.
                    fill.setColor(Ui.alpha(0xff0a1120, .48f * shown * (1 - q)));
                    c.drawCircle(x, y, idle, fill);
                }
                ring.setColor(Ui.alpha(white ? 0xffffffff : u.outline, shown * (1 - q)));
                c.drawCircle(x, y, idle, ring);
            }
            if (on <= .01f) return;
            float size = r * (.5f + .5f * on);
            if (white) {
                fill.setColor(Ui.alpha(0xffffffff, q));
                c.drawCircle(x, y, size + line, fill);
            }
            fill.setColor(Ui.alpha(u.accent, Math.min(1, q * 2)));
            c.drawCircle(x, y, size, fill);
            tick.reveal(q);
            icon(c, tick, x, y);
        }
        void icon(Canvas c, RivaIcon i, float x, float y) {
            int save = c.save();
            c.translate(x - i.getIntrinsicWidth() / 2f, y - i.getIntrinsicHeight() / 2f);
            i.draw(c);
            c.restoreToCount(save);
        }
        /** Dark ground for white marks on a picture. */
        void ground(Canvas c, float l, float t, float r, float b) {
            fill.setColor(SHADE);
            float round = Math.min(u.dp(12), (b - t) / 2);
            c.drawRoundRect(l, t, r, b, round, round, fill);
        }
    }
    /** Under white marks on a picture. */
    private static final int SHADE = 0xa80a1120;
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    /** A value on a spring, read while drawing, so thousands of cells need no animator. */
    private static final class Glide {
        private float from, to;
        private long since;
        private Motion.Spring spring;

        void to(float v, Motion.Spring s) { to(v, s, 0); }
        void to(float v, Motion.Spring s, long wait) {
            if (s == null) { from = to = v; spring = null; return; }
            if (v == to) return;
            from = now();
            to = v;
            since = SystemClock.uptimeMillis() + wait;
            spring = s;
        }
        float now() {
            if (spring == null) return to;
            float x = (SystemClock.uptimeMillis() - since) / (float) spring.millis;
            if (x >= 1) { spring = null; return to; }
            return from + (to - from) * spring.getInterpolation(x);
        }
        boolean moving() { return spring != null; }
    }

    /** One file, or one carousel. Everything on it is drawn, so a cell is a single view. */
    final class Tile extends ImageView {
        Entry entry;
        private final boolean row;
        private int corners = -1, pixels;
        private String loaded;
        private long asked;
        private Bitmap photo;
        private BitmapShader shader;
        private boolean binding;
        private final Matrix fit = new Matrix();
        private final RectF box = new RectF(), fitted = new RectF();
        private final float[] radii = new float[8];
        private final Path shape = new Path();
        private final Glide pick = new Glide(), mode = new Glide(), fade = new Glide(), love = new Glide();
        private boolean heart;
        private float clipWide, countWide;
        private String count = "", title, detail, size, extra;

        Tile(boolean row) {
            super(u.a);
            this.row = row;
            setFocusable(true);
            setDefaultFocusHighlightEnabled(false);
            setOnClickListener(v -> {
                if (entry == null) return;
                u.buzz(v, HapticFeedbackConstants.VIRTUAL_KEY);
                if (selecting) owner.toggle(entry.files, !owner.picked(entry.files));
                // For one frame the tile can still belong to the arrangement before.
                else if (entry.index < model.files.size() && model.files.get(entry.index).id == entry.item.id) a.view(model.files, entry.index, this);
            });
            setOnLongClickListener(v -> {
                if (entry == null) return false;
                sweep.begin(getChildAdapterPosition(this));
                return true;
            });
        }

        void bind(Entry e, Plan plan, int p) {
            entry = e;
            corner(plan == null ? 0 : plan.corners[p]);
            Library.Item i = e.item;
            String key = i.id + ":" + i.date + ":" + i.bytes;
            int w = row || plan == null ? look.thumb : plan.width[p], h = row || plan == null ? look.thumb : plan.height[p];
            // The short side of the picture has to fill the cell, so tall media ask for a taller thumbnail.
            float ratio = i.width > 0 && i.height > 0 ? Math.max(i.width, i.height) / (float) Math.min(i.width, i.height) : 1.4f;
            int want = Math.round(Math.max(w, h) * Math.min(2, ratio));
            if (!key.equals(loaded)) {
                photo = null;
                shader = null;
                loaded = key;
                pixels = 0;
                asked = SystemClock.uptimeMillis();
            }
            if (pixels < want * .8f) {
                pixels = want;
                binding = true;
                a.library.load(this, i, want);
                binding = false;
            }
            words();
            heart = owner.liked(e.files);
            love.to(heart ? 1 : 0, null);
            state(false);
            invalidate();
        }
        void clear() {
            a.library.cancel(this);
            animate().cancel();
            setAlpha(1f);
            setScaleX(1);
            setScaleY(1);
            setTranslationX(0);
            setTranslationY(0);
            photo = null;
            shader = null;
            loaded = null;
            pixels = 0;
            entry = null;
        }
        /** null only means that a new picture is on its way: the old one stays until then. */
        @Override public void setImageBitmap(Bitmap b) {
            if (b == null || loaded == null) return;
            fade.to(photo == null && !binding && u.fx.enabled() ? 0 : 1, null);
            fade.to(1, u.fx.enabled() ? Motion.EFFECT : null);
            photo = b;
            shader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            fitted.setEmpty();
            invalidate();
        }
        /** Radii of the four corners in pixels, in the order of Path.addRoundRect. */
        float[] radii() { return radii.clone(); }
        /** For whoever wants the picture without asking for it again. */
        @Override public Drawable getDrawable() { return photo == null ? null : new BitmapDrawable(getResources(), photo); }

        private void corner(int next) {
            if (next == corners) return;
            corners = next;
            int around = rtl() ? (next & Plan.TL) << 1 | (next & Plan.TR) >> 1 | (next & Plan.BR) << 1 | (next & Plan.BL) >> 1 : next;
            for (int i = 0; i < 4; i++) radii[2 * i] = radii[2 * i + 1] = u.dp((around >> i & 1) == 1 ? 28 : 4);
            GradientDrawable d = u.shape(0, 4);
            d.setCornerRadii(radii.clone());
            u.fx.feedback(this, d, null);
        }
        void state(boolean animate) {
            if (entry == null) return;
            boolean on = owner.picked(entry.files), run = animate && u.fx.enabled();
            long wait = run ? u.fx.ripple(this) : 0;
            pick.to(on ? 1 : 0, run ? on ? Motion.LIVELY : Motion.QUICK : null, wait);
            mode.to(selecting ? 1 : 0, run ? Motion.EFFECT : null, wait);
            setSelected(on);
            invalidate();
        }
        void hearts() {
            boolean next = entry != null && owner.liked(entry.files);
            if (next == heart) return;
            heart = next;
            love.to(next ? 1 : 0, u.fx.enabled() ? next ? Motion.LIVELY : Motion.EFFECT : null, u.fx.ripple(this));
            invalidate();
        }
        /** The page has just come in: the cells fill one after the other, from the bar that called it. */
        void swell() {
            // Moved as a whole: drawing every cell again in every frame costs more than the pages that carry them.
            if (row || getScaleX() != 1 || getTranslationX() != 0 || getTranslationY() != 0) return;
            resetPivot();
            setScaleX(.88f);
            setScaleY(.88f);
            u.fx.move(this, Motion.SOFT).setStartDelay(u.fx.ripple(this) * 2 / 3).scaleX(1).scaleY(1).start();
        }

        private void words() {
            Library.Item i = entry.item;
            if (entry.clip == null) entry.clip = i.video && entry.duration > 0 ? StagePanel.clock(Math.max(1000, entry.duration)) : "";
            clipWide = entry.clip.isEmpty() ? 0 : look.small.measureText(entry.clip);
            int many = entry.files.size();
            count = many > 1 ? String.valueOf(many) : "";
            countWide = many > 1 ? look.small.measureText(count) : 0;
            if (!row) return;
            if (entry.title == null) {
                entry.title = !i.author.isEmpty() ? Say.who(i.author) : !i.caption.isEmpty() ? i.caption.replaceAll("\\s+", " ").trim() : i.name;
                entry.detail = owner.site(i.origin) + ", " + owner.when(entry.date);
                entry.size = Say.size(u.a, entry.bytes);
            }
            extra = many > 1 ? getResources().getQuantityString(R.plurals.archive_files, many, many) : entry.clip;
            fitWords();
        }
        private void fitWords() {
            if (!row || entry == null || getWidth() == 0) return;
            float room = getWidth() - u.dp(12 + 12 + 16) - look.thumb;
            size = entry.size;
            if (u.tight()) {
                if (!extra.isEmpty()) size = u.a.getString(R.string.archive_sum, size, extra);
                title = name(room);
                detail = cut(entry.detail, look.detail, room);
                return;
            }
            title = name(room - u.dp(12) - look.detail.measureText(size));
            detail = cut(entry.detail, look.detail, room - (extra.isEmpty() ? 0 : u.dp(12) + look.detail.measureText(extra)));
        }
        /** The end of a file name is what tells two of them apart, so the cut is in the middle. */
        private String name(float room) { return cut(entry.title, look.name, room, entry.title.equals(entry.item.name) ? TextUtils.TruncateAt.MIDDLE : TextUtils.TruncateAt.END); }
        private String cut(String s, TextPaint p, float room) { return cut(s, p, room, TextUtils.TruncateAt.END); }
        private String cut(String s, TextPaint p, float room, TextUtils.TruncateAt at) {
            return p.measureText(s) <= room ? s : TextUtils.ellipsize(s, p, Math.max(0, room), at).toString();
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            fitted.setEmpty();
            fitWords();
        }

        @Override protected void onDraw(Canvas c) {
            if (entry == null) return;
            float p = pick.now() * (1 - .7f * relax), m = mode.now(), q = clamp(p);
            // Read here for every kind of cell: what nobody reads would never come to an end.
            love.now();
            fade.now();
            int w = getWidth(), h = getHeight();
            if (row) row(c, w, h, p, q, m);
            else {
                if (q > 0) {
                    look.fill.setColor(look.picked);
                    box.set(0, 0, w, h);
                    draw(c, look.fill, 0, 0);
                }
                float in = Math.max(0, u.dp(10) * p);
                box.set(in, in, w - in, h - in);
                photo(c, q, u.dp(20));
                marks(c, w, h, in);
                look.mark(c, mirror(u.dp(20), w), u.dp(20), m, p, true);
                if (isFocused()) focus(c, w, h);
            }
            if (pick.moving() || mode.moving() || fade.moving() || love.moving()) postInvalidateOnAnimation();
        }
        /** Inside the ring of the keyboard, which has one color, goes the opposite one: together they show on any picture. */
        private void focus(Canvas c, int w, int h) {
            float in = u.dp(4);
            box.set(in, in, w - in, h - in);
            look.ring.setColor(u.bg);
            shape.rewind();
            for (int i = 0; i < 8; i++) blend[i] = Math.max(1, radii[i] - in);
            shape.addRoundRect(box, blend, Path.Direction.CW);
            c.drawPath(shape, look.ring);
        }
        private float mirror(float x, int w) { return rtl() ? w - x : x; }

        /** box with the corners of the cell, on their way to one common radius. */
        private void draw(Canvas c, Paint paint, float amount, float radius) {
            if (corners == 0 || amount >= 1) {
                float r = radii[0] + (radius - radii[0]) * amount;
                c.drawRoundRect(box, r, r, paint);
                return;
            }
            shape.rewind();
            if (amount <= 0) shape.addRoundRect(box, radii, Path.Direction.CW);
            else {
                float[] now = blend;
                for (int i = 0; i < 8; i++) now[i] = radii[i] + (radius - radii[i]) * amount;
                shape.addRoundRect(box, now, Path.Direction.CW);
            }
            c.drawPath(shape, paint);
        }
        private void photo(Canvas c, float amount, float radius) {
            float seen = photo == null ? 0 : fade.now();
            if (seen < 1) {
                look.fill.setColor(u.high);
                draw(c, look.fill, amount, radius);
            }
            if (photo == null) {
                // Slow, or damaged and never coming: in the end the cell says at least what it holds.
                long late = SystemClock.uptimeMillis() - asked - 1600;
                if (u.fx.enabled() && late < 0) {
                    draw(c, look.gleam.over(this), amount, radius);
                    postInvalidateOnAnimation();
                } else if (late < 250) postInvalidateDelayed(late < 0 ? -late : 16);
                if (late <= 0) return;
                RivaIcon kind = entry.item.video ? look.film : look.still;
                kind.setAlpha(Math.round(Math.min(1, late / 250f) * 150));
                if (!row || !entry.item.video) look.icon(c, kind, box.centerX(), box.centerY());
                return;
            }
            if (!box.equals(fitted)) {
                fitted.set(box);
                float scale = Math.max(box.width() / photo.getWidth(), box.height() / photo.getHeight());
                fit.setScale(scale, scale);
                // Faces sit above the middle of a tall picture.
                fit.postTranslate(box.left + (box.width() - photo.getWidth() * scale) / 2, box.top + (box.height() - photo.getHeight() * scale) * .42f);
                shader.setLocalMatrix(fit);
            }
            look.picture.setShader(shader);
            look.picture.setAlpha(Math.round(255 * seen));
            draw(c, look.picture, amount, radius);
        }
        private void marks(Canvas c, int w, int h, float in) {
            float edge = in + u.dp(8), high = look.pill, base = (high - look.tall(look.small)) / 2 - look.small.ascent();
            if (entry.item.video) {
                // The triangle goes first when the tile has no room for both.
                boolean arrow = clipWide + u.dp(31) + 2 * edge <= w;
                float wide = u.dp(clipWide == 0 ? 6 + 12 + 6 : arrow ? 6 + 12 + 5 + 8 : 8 + 8) + clipWide, x = rtl() ? w - edge - wide : edge, y = h - edge - high;
                look.ground(c, x, y, x + wide, y + high);
                if (arrow || clipWide == 0) look.icon(c, look.play, x + u.dp(12), y + high / 2);
                if (clipWide > 0) c.drawText(entry.clip, x + u.dp(arrow ? 23 : 8), y + base, look.small);
            }
            if (countWide > 0) {
                float wide = u.dp(7 + 13 + 5 + 8) + countWide, x = rtl() ? edge : w - edge - wide;
                look.ground(c, x, edge, x + wide, edge + high);
                stack(c, x + u.dp(7), edge + (high - u.dp(13)) / 2f);
                c.drawText(count, x + u.dp(25), edge + base, look.small);
            }
            if (heart || love.moving()) heart(c, rtl() ? edge + high / 2 : w - edge - high / 2, h - edge - high / 2, high / 2);
        }
        private void heart(Canvas c, float x, float y, float r) {
            float s = Math.max(0, love.now()), ring = heart && love.moving() ? clamp((s - .2f) / .8f) : 1;
            if (ring < 1) {
                look.ring.setColor(Ui.alpha(0xffffffff, .8f * (1 - ring)));
                c.drawCircle(x, y, r * (1 + 1.1f * ring), look.ring);
            }
            int save = c.save();
            c.scale(s, s, x, y);
            look.fill.setColor(SHADE);
            c.drawCircle(x, y, r, look.fill);
            look.icon(c, look.liked, x, y + u.density * .5f);
            c.restoreToCount(save);
        }
        /** One sheet in front of another. */
        private void stack(Canvas c, float x, float y) {
            float d = u.density;
            look.fill.setColor(0xffffffff);
            c.drawRoundRect(x, y + 4 * d, x + 9 * d, y + 13 * d, 2.6f * d, 2.6f * d, look.fill);
            look.ring.setColor(0xffffffff);
            look.ring.setStrokeWidth(1.7f * d);
            look.path.rewind();
            look.path.moveTo(x + 4.6f * d, y + 1);
            look.path.lineTo(x + 9.2f * d, y + 1);
            look.path.quadTo(x + 12 * d, y + 1, x + 12 * d, y + 1 + 2.8f * d);
            look.path.lineTo(x + 12 * d, y + 8.4f * d);
            c.drawPath(look.path, look.ring);
            look.ring.setStrokeWidth(2 * d);
        }

        private void row(Canvas c, int w, int h, float p, float q, float m) {
            boolean r = rtl();
            look.fill.setColor(Ui.mix(u.surface, u.tint, q));
            box.set(0, 0, w, h);
            draw(c, look.fill, 0, 0);
            float t = look.thumb, x = r ? w - u.dp(12) - t : u.dp(12), y = (h - t) / 2;
            box.set(x, y, x + t, y + t);
            photo(c, 1, u.dp(12));
            if (entry.item.video && q < 1 && m < 1) {
                look.fill.setColor(Ui.alpha(0xff0a1120, .62f * (1 - m)));
                c.drawCircle(x + t / 2, y + t / 2, u.dp(13), look.fill);
                look.play.setAlpha(Math.round(255 * (1 - m)));
                look.icon(c, look.play, x + t / 2 + u.density, y + t / 2);
                look.play.setAlpha(255);
            }
            if (heart || love.moving()) heart(c, r ? x + u.dp(8) : x + t - u.dp(8), y + t - u.dp(8), u.dp(11));
            look.mark(c, x + t / 2, y + t / 2, m, p, true);

            int name = look.tall(look.name), line = look.tall(look.detail), step = u.dp(4);
            boolean three = u.tight();
            float words = name + (three ? 2 : 1) * (line + step), top = (h - words) / 2;
            float from = r ? w - u.dp(24) - t : u.dp(24) + t, to = r ? u.dp(16) : w - u.dp(16);
            float one = top - look.name.ascent(), two = top + name + step - look.detail.ascent();
            write(c, title, look.name, from, one, r);
            write(c, detail, look.detail, from, two, r);
            if (three) write(c, size, look.detail, from, two + line + step, r);
            else {
                write(c, size, look.detail, to, one, !r);
                write(c, extra, look.detail, to, two, !r);
            }
        }
        private void write(Canvas c, String s, TextPaint p, float x, float y, boolean right) {
            if (s == null || s.isEmpty()) return;
            p.setTextAlign(right ? Paint.Align.RIGHT : Paint.Align.LEFT);
            c.drawText(s, x, y, p);
        }

        /** A screen reader can land on a file that is on screen only under one of the bars. A finger cannot, so nothing moves while exploring. */
        @Override public boolean performAccessibilityAction(int action, android.os.Bundle with) {
            boolean done = super.performAccessibilityAction(action, with);
            if (done && action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS && (getBottom() <= full - Math.min(shore.y, range) + look.title || getTop() >= ArchiveGrid.this.getHeight() - bottom))
                requestRectangleOnScreen(new Rect(0, 0, getWidth(), getHeight()));
            return done;
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
            super.onInitializeAccessibilityNodeInfo(n);
            if (entry == null) return;
            Library.Item i = entry.item;
            StringBuilder s = new StringBuilder(a.describe(i));
            int many = entry.files.size();
            if (!i.author.isEmpty()) s.append(", ").append(i.author);
            if (many > 1) s.append(", ").append(getResources().getQuantityString(R.plurals.archive_say_group, many, many));
            if (entry.clip != null && !entry.clip.isEmpty()) s.append(", ").append(entry.clip);
            if (row) s.append(", ").append(entry.size);
            if (heart) s.append(", ").append(u.a.getString(R.string.archive_say_liked));
            n.setContentDescription(s);
            n.setClassName(Button.class.getName());
            n.setCheckable(selecting);
            n.setChecked(selecting && isSelected());
            if (!selecting) n.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, u.a.getText(R.string.archive_pick)));
        }
    }
    private final float[] blend = new float[8];

    /** Header of a part. While selecting it takes or leaves everything below it. */
    private final class Month extends View {
        private Part part;
        /** Taken when it is bound: the arrangement can change before this header does. */
        private List<Library.Item> files;
        private String count;
        private final Glide pick = new Glide(), mode = new Glide();

        Month() {
            super(u.a);
            setTranslationZ(1);
            setOutlineProvider(null);
            setAccessibilityHeading(true);
            setDefaultFocusHighlightEnabled(false);
            setBackgroundColor(u.bg);
            u.fx.feedback(this, u.shape(0, 14), null);
            setOnClickListener(v -> {
                u.buzz(v, HapticFeedbackConstants.VIRTUAL_KEY);
                owner.toggle(files, !owner.picked(files));
            });
            setClickable(false);
        }
        void bind(Part p) {
            part = p;
            count = String.valueOf(p.files);
            int from = ((Entry) model.cells[p.from + 1]).index;
            files = model.files.subList(from, from + p.files);
            state(false);
        }
        void state(boolean animate) {
            boolean on = selecting && owner.picked(files), run = animate && u.fx.enabled();
            long wait = run ? u.fx.ripple(this) : 0;
            pick.to(on ? 1 : 0, run ? on ? Motion.LIVELY : Motion.QUICK : null, wait);
            mode.to(selecting ? 1 : 0, run ? Motion.EFFECT : null, wait);
            setClickable(selecting);
            setFocusable(selecting);
            setSelected(on);
            invalidate();
        }
        @Override protected void onDraw(Canvas c) {
            boolean r = rtl();
            int w = getWidth(), h = getHeight();
            float base = h - u.dp(12) - look.name.descent(), x = r ? w : 0;
            float room = w - u.dp(48) - u.dp(9) - look.detail.measureText(count);
            look.name.setTextAlign(r ? Paint.Align.RIGHT : Paint.Align.LEFT);
            look.detail.setTextAlign(r ? Paint.Align.RIGHT : Paint.Align.LEFT);
            float wide = look.name.measureText(part.title), squeeze = Math.min(1, room / wide);
            int save = c.save();
            c.scale(squeeze, squeeze, x, base);
            c.drawText(part.title, x, base, look.name);
            c.restoreToCount(save);
            c.drawText(count, r ? w - wide * squeeze - u.dp(9) : wide * squeeze + u.dp(9), base, look.detail);
            float m = mode.now(), p = pick.now() * (1 - .7f * relax);
            look.mark(c, r ? u.dp(12) : w - u.dp(12), base + look.name.ascent() * .36f, m, p, false);
            if (pick.moving() || mode.moving()) postInvalidateOnAnimation();
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
            super.onInitializeAccessibilityNodeInfo(n);
            if (part == null) return;
            String s = u.a.getString(R.string.archive_sum, part.title, getResources().getQuantityString(R.plurals.archive_files, part.files, part.files));
            n.setContentDescription(selecting ? u.a.getString(R.string.archive_pick_part, s) : s);
            n.setCheckable(selecting);
            n.setChecked(selecting && isSelected());
        }
    }

    // Selecting with one movement

    /** A long press takes the first tile, then the finger takes everything on its way. */
    private final class Sweep implements OnItemTouchListener, Runnable {
        private int from = -1, to;
        private boolean add;
        private Set<Long> before;
        private float x, y, speed;

        boolean on() { return from >= 0; }
        void begin(int position) {
            if (position < 0) return;
            u.buzz(ArchiveGrid.this, HapticFeedbackConstants.LONG_PRESS);
            from = to = position;
            before = new HashSet<>(owner.picks);
            add = !owner.picked(((Entry) model.cells[position]).files);
            apply();
        }
        private void apply() {
            Set<Long> now = new HashSet<>(before);
            for (int p = Math.min(from, to); p <= Math.max(from, to) && p < model.cells.length; p++)
                if (model.cells[p] instanceof Entry) for (Library.Item f : ((Entry) model.cells[p]).files)
                    if (add) now.add(f.id); else now.remove(f.id);
            owner.pick(now);
        }
        private void reach() {
            Plan p = plan();
            if (p == null) return;
            int next = p.at(rtl() ? Math.round(getWidth() - start - x) : Math.round(x) - start, Math.round(y) + shore.y - full);
            if (next < 0 || next == to) return;
            to = next;
            u.buzz(ArchiveGrid.this, HapticFeedbackConstants.CLOCK_TICK);
            apply();
        }
        @Override public boolean onInterceptTouchEvent(RecyclerView v, MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) end();
            if (!on()) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) { lift(); return false; }
            v.getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        @Override public void onTouchEvent(RecyclerView v, MotionEvent e) {
            // Also after a new file has ended the selection under the finger.
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) { lift(); return; }
            if (!on()) return;
            x = e.getX();
            y = e.getY();
            // Near an edge the list comes to meet the finger, faster the closer it is.
            float zone = u.dp(72), hi = getPaddingTop() + zone, lo = getHeight() - bottom - zone, was = speed;
            speed = y < hi ? Math.max(-1, (y - hi) / zone) : y > lo ? Math.min(1, (y - lo) / zone) : 0;
            if (was == 0 && speed != 0) postOnAnimation(this);
            reach();
        }
        @Override public void run() {
            if (!on() || speed == 0) return;
            scrollBy(0, Math.round(speed * u.dp(15)));
            reach();
            postOnAnimation(this);
        }
        /** Steps of scrollBy never count as a scroll that ends: the bar above has to be told. Later, or the list would stop it at once. */
        private void lift() {
            end();
            post(ArchiveGrid.this::rest);
        }
        private void end() {
            from = -1;
            before = null;
            speed = 0;
        }
        @Override public void onRequestDisallowInterceptTouchEvent(boolean no) {}
    }

    // Movement of whole cells

    /** Cells that stay glide to their new place and size, new ones land, deleted ones sink. */
    private final class Settle extends ItemAnimator {
        private final List<ViewHolder> running = new ArrayList<>();

        @Override public boolean animateAppearance(ViewHolder h, ItemHolderInfo pre, ItemHolderInfo post) {
            if (pre != null && (pre.left != post.left || pre.top != post.top)) return glide(h, pre, post);
            View v = h.itemView;
            v.setAlpha(0);
            if (v instanceof Month) {
                run(h, u.fx.move(v, Motion.EFFECT).alpha(1));
                return false;
            }
            boolean lands = ((Tile) v).entry != null && fresh.contains(((Tile) v).entry.item.id);
            pivot(v, .5f);
            v.setScaleX(lands ? .6f : .92f);
            v.setScaleY(lands ? .6f : .92f);
            // Alpha ends early on the long spring, so one animator does both.
            run(h, u.fx.move(v, lands ? Motion.LIVELY : Motion.SOFT).alpha(1).scaleX(1).scaleY(1));
            return false;
        }
        @Override public boolean animateDisappearance(ViewHolder h, ItemHolderInfo pre, ItemHolderInfo post) {
            View v = h.itemView;
            float small = v instanceof Month ? 1 : .24f;
            pivot(v, .5f);
            // Under the ones that come to take its place.
            v.setTranslationZ(-1);
            run(h, u.fx.move(v, Motion.QUICK).setInterpolator(Motion.EFFECT).alpha(0).scaleX(small).scaleY(small));
            return false;
        }
        @Override public boolean animatePersistence(ViewHolder h, ItemHolderInfo pre, ItemHolderInfo post) { return glide(h, pre, post); }
        @Override public boolean animateChange(ViewHolder old, ViewHolder next, ItemHolderInfo pre, ItemHolderInfo post) {
            if (old != next) dispatchAnimationFinished(old);
            return glide(next, pre, post);
        }

        private boolean glide(ViewHolder h, ItemHolderInfo pre, ItemHolderInfo post) {
            View v = h.itemView;
            float dx = pre.left + v.getTranslationX() - post.left, dy = pre.top + v.getTranslationY() - post.top;
            float w = post.right - post.left, old = pre.right - pre.left;
            if (dx == 0 && dy == 0 && w == old || w <= 0) return rest(h);
            v.animate().cancel();
            pivot(v, 0);
            v.setTranslationX(dx);
            v.setTranslationY(dy);
            v.setScaleX(old / w);
            v.setScaleY((pre.bottom - pre.top) / (float) Math.max(1, post.bottom - post.top));
            run(h, u.fx.move(v, Motion.SOFT).translationX(0).translationY(0).scaleX(1).scaleY(1));
            return false;
        }
        private void pivot(View v, float at) {
            v.setPivotX(v.getWidth() * at);
            v.setPivotY(v.getHeight() * at);
        }
        private boolean rest(ViewHolder h) {
            dispatchAnimationFinished(h);
            return false;
        }
        private void run(ViewHolder h, ViewPropertyAnimator how) {
            running.add(h);
            how.setListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator x) { finish(h); }
            }).start();
        }
        private void finish(ViewHolder h) {
            if (!running.remove(h)) return;
            View v = h.itemView;
            v.animate().setListener(null);
            v.setAlpha(1);
            v.setScaleX(1);
            v.setScaleY(1);
            v.setTranslationX(0);
            v.setTranslationY(0);
            v.setTranslationZ(v instanceof Month ? 1 : 0);
            v.resetPivot();
            dispatchAnimationFinished(h);
            if (running.isEmpty()) dispatchAnimationsFinished();
        }
        @Override public void runPendingAnimations() {}
        @Override public void endAnimation(ViewHolder h) {
            h.itemView.animate().cancel();
            finish(h);
        }
        @Override public void endAnimations() { for (ViewHolder h : new ArrayList<>(running)) endAnimation(h); }
        @Override public boolean isRunning() { return !running.isEmpty(); }
    }

    // Crossing years of files

    /** A handle on the edge while the list moves. Dragging it names the month it is passing. */
    final class Rail extends View {
        private final Glide shown = new Glide(), held = new Glide();
        private final TextPaint label = look.type(16, true, u.onTint);
        private final Path drop = new Path();
        private final List<Rect> exclusion = Collections.singletonList(new Rect());
        private final Runnable hide = () -> { shown.to(0, Motion.EFFECT); invalidate(); };
        private boolean grabbed;
        private float grip, guarded;
        private int part = -1;

        Rail() {
            super(u.a);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        private boolean far() { return plan != null && shore.limit() > 5 * ArchiveGrid.this.getHeight(); }
        private float from() { return full - range + look.title + u.dp(6); }
        private float to() { return getHeight() - bottom - u.dp(56 + 6); }
        private float at() { return from() + (to() - from()) * shore.y / Math.max(1, shore.limit()); }

        void scrolled() {
            if (!far()) return;
            shown.to(1, u.fx.enabled() ? Motion.EFFECT : null);
            invalidate();
            removeCallbacks(hide);
            if (!grabbed) postDelayed(hide, 1100);
            // The back gesture starts on the same edge.
            float y = at();
            if (Math.abs(y - guarded) < u.dp(20)) return;
            guarded = y;
            int l = rtl() ? 0 : getWidth() - u.dp(40);
            exclusion.get(0).set(l, (int) y - u.dp(12), l + u.dp(40), (int) y + u.dp(68));
            setSystemGestureExclusionRects(exclusion);
        }
        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    float away = rtl() ? e.getX() : getWidth() - e.getX();
                    if (shown.to == 0 || !far() || away > u.dp(40) || Math.abs(e.getY() - at() - u.dp(28)) > u.dp(36)) return false;
                    stopScroll();
                    owner.quiet();
                    grabbed = true;
                    grip = e.getY() - at();
                    part = plan.part(Math.max(0, shore.y - range));
                    held.to(1, u.fx.enabled() ? Motion.QUICK : null);
                    removeCallbacks(hide);
                    u.buzz(this, HapticFeedbackConstants.CLOCK_TICK);
                    break;
                case MotionEvent.ACTION_MOVE:
                    float t = clamp((e.getY() - grip - from()) / Math.max(1, to() - from()));
                    ArchiveGrid.this.scrollBy(0, Math.round(t * shore.limit()) - shore.y);
                    int now = plan.part(Math.max(0, shore.y - range));
                    if (now != part) u.buzz(this, HapticFeedbackConstants.CLOCK_TICK);
                    part = now;
                    break;
                default:
                    grabbed = false;
                    held.to(0, u.fx.enabled() ? Motion.QUICK : null);
                    postDelayed(hide, 900);
                    rest();
            }
            invalidate();
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            float s = shown.now(), g = held.now();
            if (shown.moving() || held.moving()) postInvalidateOnAnimation();
            if (s <= .01f || !far()) return;
            boolean r = rtl();
            float y = at(), wide = u.dp(5) + u.dp(4) * clamp(g), edge = u.dp(5) - u.dp(14) * (1 - s), h = u.dp(56);
            float x = r ? edge : getWidth() - edge - wide;
            look.fill.setColor(Ui.alpha(Ui.mix(u.outline, u.accent, clamp(g)), s));
            c.drawRoundRect(x, y, x + wide, y + h, wide / 2, wide / 2, look.fill);
            if (g <= .01f || part < 0 || part >= model.parts.size()) return;
            String title = model.parts.get(part).title;
            float text = label.measureText(title), high = u.dp(24) + look.tall(label), w = text + u.dp(40), k = .7f + .3f * g;
            float cx = r ? x + wide + u.dp(14) + w / 2 : x - u.dp(14) - w / 2, cy = y + h / 2;
            int save = c.save();
            c.scale(k, k, r ? cx - w / 2 : cx + w / 2, cy);
            drop.rewind();
            drop.addRoundRect(cx - w / 2, cy - high / 2, cx + w / 2, cy + high / 2, high / 2, high / 2, Path.Direction.CW);
            look.fill.setColor(Ui.alpha(u.tint, clamp(g)));
            c.drawPath(drop, look.fill);
            label.setTextAlign(Paint.Align.CENTER);
            label.setColor(Ui.alpha(u.onTint, clamp(g)));
            c.drawText(title, cx, cy - (label.ascent() + label.descent()) / 2, label);
            c.restoreToCount(save);
        }
        @Override protected void onDetachedFromWindow() {
            removeCallbacks(hide);
            super.onDetachedFromWindow();
        }
    }
}
