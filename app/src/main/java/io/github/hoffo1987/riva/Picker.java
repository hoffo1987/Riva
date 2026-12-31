package io.github.hoffo1987.riva;

import android.animation.ValueAnimator;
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
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.LruCache;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Which slides of a post to keep. What is chosen stays in the group, what is not steps back from it. */
final class Picker implements Engine.Watcher {
    /** Choices still open, so that rotating the phone does not start them over. */
    private static final Map<Long, BitSet> KEPT = new HashMap<>();
    /** The list each of them was made on. Its places say nothing about another one. */
    private static final Map<Long, String> LISTS = new HashMap<>();
    private static final int WHITE = 0xffffffff, VEIL = 0xb3101022;

    private final Ui u;
    private final Engine engine;
    private final long id;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final FrameLayout body;
    private final LinearLayout foot;
    private Runnable chosen = () -> {}, dropped = () -> {};
    /** The slides have just been read again and the content is new. The host may glide to its height. */
    Runnable turn = () -> {};
    /** An answer was given. Whatever the request does next is no longer about the choice. */
    boolean answered;

    private Album album;
    /** By position in album.slides. */
    private BitSet picks;
    private final List<Tile> tiles = new ArrayList<>();
    private TextView save, every;
    private ExecutorService pool;
    private LruCache<Integer, Bitmap> cache;
    private boolean asked;
    private final Gleam gleam;

    Picker(Ui u, Engine engine, long id) {
        this.u = u;
        this.engine = engine;
        this.id = id;
        gleam = new Gleam(u);
        foot = u.col();
        body = new FrameLayout(u.a) {
            @Override protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                if (pool == null) open();
            }
            @Override protected void onDetachedFromWindow() {
                super.onDetachedFromWindow();
                main.post(() -> { if (!isAttachedToWindow()) close(); });
            }
        };
        engine.renew(id);
        album = engine.album(id);
        fill();
    }

    /** chosen runs just before the answer reaches the engine, dropped when the request is given up. */
    Picker then(Runnable chosen, Runnable dropped) {
        this.chosen = chosen;
        this.dropped = dropped;
        return this;
    }
    View content() { return body; }
    View footer() { return foot; }

    void show(MainActivity a) {
        Sheet[] s = new Sheet[1];
        then(() -> s[0].close(), () -> { engine.cancel(id); s[0].close(); });
        turn = () -> s[0].swap(content(), footer());
        s[0] = a.sheet(title(), content(), footer(), () -> a.root.post(() -> {
            // The panel went away because the page was built again, not because someone closed it.
            Download d = engine.find(id);
            if (a.ui != u && !answered && !a.isDestroyed() && d != null &&
                    (d.state == Download.State.CHOOSE || album == null && d.state.active())) new Picker(a.ui, engine, id).show(a);
        }));
        lost = d -> {
            s[0].close();
            if (d != null && d.state == Download.State.FAILED) new Arrivals(a).show(id);
        };
    }
    /** The request changed for another reason, for example from its notification. Hosts that watch it need nothing here. */
    private java.util.function.Consumer<Download> lost = d -> {};

    // Life

    private void open() {
        pool = Executors.newFixedThreadPool(3);
        cache = new LruCache<Integer, Bitmap>((int) Math.min(28 << 20, Runtime.getRuntime().maxMemory() / 8)) {
            @Override protected int sizeOf(Integer key, Bitmap b) { return b.getAllocationByteCount(); }
        };
        engine.watch(this);
        if (album == null) main.post(this::remind);
    }
    private void close() {
        if (pool == null) return;
        engine.unwatch(this);
        main.removeCallbacksAndMessages(null);
        for (Tile t : tiles) t.free(true);
        pool.shutdownNow();
        pool = null;
        cache = null;
    }
    /** The slides are gone and nobody is reading them again. */
    private void remind() {
        Download d = engine.find(id);
        if (album != null || asked || d == null || d.state != Download.State.CHOOSE) return;
        asked = true;
        engine.retry(id);
    }

    @Override public void onDownloads(List<Download> all) {
        if (answered) return;
        Download d = engine.find(id);
        if (d != null && d.state == Download.State.CHOOSE) {
            Album now = engine.album(id);
            if (now == null || now == album) return;
            album = now;
            fill();
            turn.run();
        } else if (d == null || album != null || !d.state.active()) {
            answered = true;
            lost.accept(d);
        }
    }

    // Content

    private void fill() {
        body.removeAllViews();
        tiles.clear();
        if (album == null) { wait(body); SharePanel.foot(u, foot, null, u.button(R.string.cancel, false, this::drop)); return; }
        String list = album.kinds() + album.ids();
        picks = list.equals(LISTS.put(id, list)) ? KEPT.get(id) : null;
        if (picks == null) KEPT.put(id, picks = start(album));
        if (album.slides.size() == 1) one(album.slides.get(0)); else grid();
    }

    /** Everything that is not saved yet, unless the link pointed at one slide in the middle of others. */
    static BitSet start(Album album) {
        BitSet all = new BitSet(), marked = new BitSet(), rest = new BitSet();
        for (int i = 0; i < album.slides.size(); i++) if (!album.slides.get(i).unavailable) {
            all.set(i);
            if (!album.saved.contains(album.slides.get(i).index)) rest.set(i);
            if (album.slides.get(i).selected) marked.set(i);
        }
        // The story that was asked for is not here. Which of the others to take is not a guess to make.
        if (album.gone) return new BitSet();
        // Readers mark the first slide of every post, so that alone says nothing.
        boolean single = marked.cardinality() == 1 && (marked.nextSetBit(0) > 0 || album.linked > 0);
        if (single && marked.intersects(rest)) return marked;
        return rest.isEmpty() ? all : rest;
    }

    private void wait(FrameLayout into) {
        LinearLayout box = u.col();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        u.pad(box, 0, 40, 0, 34);
        u.add(box, new Loader(u, 60), 60, 60);
        u.gap(box, 18);
        TextView t = u.text(R.string.pick_reading, 14.5f, false, u.muted);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(box, t, Ui.W, Ui.W);
        into.addView(box, Ui.M, Ui.W);
    }

    /** A single file is a question, not a grid. */
    private void one(Album.Slide s) {
        Tile tile = new Tile(0, s);
        tile.solo = true;
        tile.corners(20, 20, 20, 20);
        tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tiles.add(tile);
        CharSequence title = u.a.getText(s.silent ? R.string.pick_silent_title : s.video ? R.string.pick_one_video : R.string.pick_one_photo);
        CharSequence text = album.gone ? about(true) : s.silent ? u.a.getText(R.string.pick_silent_body) : album.author.isEmpty() ? album.origin : "@" + album.author;
        body.addView(SharePanel.words(u, title, text, tile, 96, 120), Ui.M, Ui.W);
        picks.set(0);
        SharePanel.foot(u, foot, u.plain(R.string.cancel, this::drop),
                u.button(s.silent ? R.string.pick_silent_save : R.string.save, true, this::submit));
        body.post(this::look);
    }

    private void grid() {
        LinearLayout box = u.col();
        // With little room the switch goes below, and the title keeps the whole line.
        boolean tight = u.tight();
        LinearLayout head = tight ? u.col() : u.row();
        TextView title = u.title(title(), 22), about = u.text(about(tight), 14.5f, false, u.muted);
        if (tight) { u.add(head, title); u.add(head, about); } else u.flex(head, title);
        every = u.plain("", () -> {
            boolean on = picks.cardinality() < album.usable();
            for (Tile t : tiles) if (!t.slide.unavailable) picks.set(t.position, on);
            for (Tile t : tiles) t.refresh(true);
            update(true);
        });
        // As wide as the longer of its two words, so nothing moves when they change.
        every.setMinWidth(Math.round(Math.max(every.getPaint().measureText(u.a.getString(R.string.pick_all)),
                every.getPaint().measureText(u.a.getString(R.string.pick_none)))) + u.dp(29));
        every.setGravity(Gravity.CENTER_VERTICAL | (tight ? Gravity.START : Gravity.END));
        u.add(head, every, Ui.W, Ui.W);
        LinearLayout.LayoutParams edge = (LinearLayout.LayoutParams) every.getLayoutParams();
        if (tight) edge.setMarginStart(-u.dp(14)); else edge.setMarginEnd(-u.dp(14));
        head.setClipToPadding(false);
        u.add(box, head);
        if (!tight) u.add(box, about);
        if (!album.safe && !album.gone && !"Import".equals(album.origin) && ("Instagram".equals(album.origin) || "TikTok".equals(album.origin))) {
            u.gap(box, 4);
            u.add(box, u.text(R.string.pick_page, 13.5f, false, u.muted));
        }
        u.gap(box, tight ? 4 : 14);
        Grid grid = new Grid();
        for (int i = 0; i < album.slides.size(); i++) {
            Tile t = new Tile(i, album.slides.get(i));
            tiles.add(t);
            grid.addView(t);
        }
        u.add(box, grid);
        body.addView(box, Ui.M, Ui.W);
        // Among many stories the one of the link can be below the edge.
        if (album.linked > 0) grid.post(() -> {
            Tile t = tiles.isEmpty() ? null : tiles.get(album.linked - 1);
            if (t != null) t.requestRectangleOnScreen(new Rect(0, 0, t.getWidth(), t.getHeight()), !u.fx.enabled());
        });
        save = u.button("", true, this::submit);
        save.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        SharePanel.foot(u, foot, u.plain(R.string.cancel, this::drop), save);
        update(false);
    }

    private CharSequence title() {
        if (album == null || !Links.igSeries(Links.mediaKey(album.page)) || album.slides.size() < 2) return u.a.getText(R.string.pick_title);
        if (album.author.isEmpty()) return u.a.getText(R.string.story_pick_nobody);
        return u.a.getString(Links.mediaKey(album.page).startsWith("highlight:") ? R.string.story_pick_lit : R.string.story_pick_title, "@" + album.author);
    }

    private CharSequence about(boolean brief) {
        int photos = 0, videos = 0;
        for (Album.Slide s : album.slides) if (s.unavailable) continue; else if (s.video) videos++; else photos++;
        android.content.res.Resources r = u.a.getResources();
        String p = r.getQuantityString(R.plurals.pick_photos, photos, photos), v = r.getQuantityString(R.plurals.pick_videos, videos, videos);
        String kinds = photos == 0 ? v : videos == 0 ? p : u.a.getString(R.string.pick_both, p, v);
        int lost = album.slides.size() - album.usable();
        if (album.gone) return u.a.getString(R.string.story_pick_gone, kinds);
        if (album.linked > 0 && album.slides.size() > 1) return u.a.getString(R.string.story_pick_linked, kinds);
        String text = (album.author.isEmpty() ? kinds : u.a.getString(R.string.share_with, "@" + album.author, kinds)) + ".";
        int saved = album.saved.size();
        if (saved > 0) text += " " + r.getQuantityString(R.plurals.engine_kept, saved, saved);
        if (lost == 0 && (brief || saved > 0)) return text;
        return text + " " + (lost == 0 ? u.a.getString(R.string.pick_hint) : r.getQuantityString(R.plurals.pick_missing, lost, lost, album.origin));
    }

    private void update(boolean animate) {
        int n = picks.cardinality(), all = album.slides.size();
        every.setText(n == album.usable() ? R.string.pick_none : R.string.pick_all);
        long sum = 0;
        for (int i = picks.nextSetBit(0); i >= 0 && sum >= 0; i = picks.nextSetBit(i + 1)) {
            long size = album.slides.get(i).bytes;
            sum = size > 0 ? sum + size : -1;
        }
        String label = n == 0 ? u.a.getString(R.string.pick_empty) : u.a.getString(R.string.pick_save, n, all);
        SpannableStringBuilder s = new SpannableStringBuilder(label);
        String size = sum > 0 ? Formatter.formatShortFileSize(u.a, sum) : "";
        if (!size.isEmpty()) {
            s.append("   ").append(size);
            s.setSpan(new RelativeSizeSpan(.87f), label.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new ForegroundColorSpan(Ui.alpha(u.onAccent, .8f)), label.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        save.setText(s);
        save.setContentDescription(size.isEmpty() ? label : label + ", " + size);
        save.setTextColor(n == 0 ? u.muted : u.onAccent);
        save.setBackground(u.shape(n == 0 ? u.high : u.accent, 28));
        save.setEnabled(n > 0);
        if (animate) u.fx.count(save);
    }

    private void submit() {
        // Read again a moment ago: the new list is on its way here, and these places belong to the old one.
        if (answered || picks.isEmpty() || engine.album(id) != album) return;
        List<Integer> indexes = new ArrayList<>();
        for (int i = picks.nextSetBit(0); i >= 0; i = picks.nextSetBit(i + 1)) indexes.add(album.slides.get(i).index);
        answered = true;
        forget();
        chosen.run();
        engine.choose(id, indexes);
    }
    private void drop() {
        answered = true;
        forget();
        dropped.run();
    }
    private void forget() {
        KEPT.remove(id);
        LISTS.remove(id);
    }

    // Previews

    /** Loads what is on screen and one row around it, and lets go of the rest. */
    private void look() {
        if (pool == null || tiles.isEmpty()) return;
        ScrollView scroll = scroller();
        int top = 0, bottom = Integer.MAX_VALUE;
        int[] at = new int[2];
        if (scroll != null) {
            scroll.getLocationInWindow(at);
            top = at[1];
            bottom = top + scroll.getHeight();
        }
        for (Tile t : tiles) {
            if (t.getHeight() == 0) continue;
            t.getLocationInWindow(at);
            int h = t.getHeight(), away = Math.max(top - at[1] - h, at[1] - bottom);
            if (away < h) t.load(); else if (away > h * 2) t.free(false);
        }
    }
    private ScrollView scroller() {
        for (ViewParent p = body.getParent(); p != null; p = p.getParent()) if (p instanceof ScrollView) return (ScrollView) p;
        return null;
    }

    /** Rows as even as possible, so the group is always a full rectangle and no slide is left alone. */
    static int[] rows(int n, int per) {
        int count = (n + per - 1) / per;
        int[] rows = new int[count];
        for (int i = 0; i < count; i++) rows[i] = n / count + (i < n % count ? 1 : 0);
        return rows;
    }

    @SuppressLint("ViewConstructor")
    private final class Grid extends ViewGroup {
        private final int gap = u.dp(3), slop = ViewConfiguration.get(u.a).getScaledTouchSlop();
        private int[] rows = {};
        private float downX, downY, rawX, rawY;
        private boolean painting, value;
        private int anchor, current;
        private BitSet before;
        private boolean landed;
        private final ViewTreeObserver.OnScrollChangedListener scrolled = Picker.this::look;

        Grid() { super(u.a); }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnScrollChangedListener(scrolled);
        }
        @Override protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnScrollChangedListener(scrolled);
            removeCallbacks(crawl);
            super.onDetachedFromWindow();
        }

        /** Usual proportions of this post. Very tall slides are cropped so that two rows fit on a phone. */
        private float ratio() {
            List<Float> known = new ArrayList<>();
            for (Tile t : tiles) if (t.slide.width > 0 && t.slide.height > 0) known.add(t.slide.width / (float) t.slide.height);
            if (known.isEmpty()) known.add(.8f);
            known.sort(null);
            // Sideways there is little height: squares show a whole row and the start of the next.
            return Math.max(u.landscape() && !u.wide() ? 1.15f : .75f, Math.min(1.3f, known.get(known.size() / 2)));
        }
        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), n = tiles.size();
            float dp = w / u.density;
            int per = dp >= 460 ? Math.min(n, Math.round(dp / 128)) : n == 4 || n == 2 || u.tight() ? 2 : 3;
            rows = rows(n, per);
            float ratio = ratio();
            int y = 0, i = 0, full = Math.round((w - gap * (rows[0] - 1)) / (float) rows[0] / ratio);
            for (int row : rows) {
                int side = (w - gap * (row - 1)) / row, h = row == rows[0] ? full : Math.round(full * 1.22f);
                for (int c = 0; c < row; c++, i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(
                        c == row - 1 ? w - (side + gap) * c : side, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
                y += h + gap;
            }
            setMeasuredDimension(w, y - gap);
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int i = 0, y = 0;
            for (int row = 0; row < rows.length; row++) {
                int x = 0;
                for (int c = 0; c < rows[row]; c++, i++) {
                    Tile v = tiles.get(i);
                    int w = v.getMeasuredWidth(), left = rtl ? r - l - x - w : x;
                    v.layout(left, y, left + w, y + v.getMeasuredHeight());
                    boolean top = row == 0, bottom = row == rows.length - 1, first = c == 0, last = c == rows[row] - 1;
                    v.corners(top && first ? 28 : 6, top && last ? 28 : 6, bottom && last ? 28 : 6, bottom && first ? 28 : 6);
                    x += w + gap;
                }
                y += tiles.get(i - 1).getMeasuredHeight() + gap;
            }
            post(Picker.this::look);
            if (!landed) wave();
        }
        /** The slides arrive one after the other from the side that was touched, once. */
        private void wave() {
            landed = true;
            if (!u.fx.enabled()) return;
            for (Tile v : tiles) {
                v.setAlpha(0);
                v.setScaleX(.78f);
                v.setScaleY(.78f);
                v.setTranslationY(u.dp(22));
                u.fx.move(v, Motion.SOFT).setStartDelay(30 + u.fx.ripple(v)).alpha(1).scaleX(1).scaleY(1).translationY(0).start();
            }
        }

        // One finger over many slides. It starts sideways or after a long press, so scrolling still works.

        void begin(int index) {
            Tile t = tiles.get(index);
            if (painting || t.slide.unavailable) return;
            painting = true;
            value = !picks.get(index);
            anchor = index;
            current = -1;
            before = (BitSet) picks.clone();
            getParent().requestDisallowInterceptTouchEvent(true);
            paint(index);
            postOnAnimation(crawl);
        }
        private void paint(int to) {
            if (to == current || to < 0) return;
            current = to;
            boolean changed = false;
            for (int i = 0; i < tiles.size(); i++) {
                if (tiles.get(i).slide.unavailable) continue;
                boolean want = i >= Math.min(anchor, to) && i <= Math.max(anchor, to) ? value : before.get(i);
                if (picks.get(i) == want) continue;
                picks.set(i, want);
                tiles.get(i).refresh(true);
                changed = true;
            }
            if (!changed) return;
            u.buzz(this, Build.VERSION.SDK_INT >= 34 ? HapticFeedbackConstants.SEGMENT_FREQUENT_TICK : HapticFeedbackConstants.CLOCK_TICK);
            update(true);
        }
        private int under(float x, float y) {
            int best = -1;
            float near = Float.MAX_VALUE;
            for (int i = 0; i < tiles.size(); i++) {
                Tile t = tiles.get(i);
                float dx = Math.max(0, Math.max(t.getLeft() - x, x - t.getRight())), dy = Math.max(0, Math.max(t.getTop() - y, y - t.getBottom()));
                if (dx + dy < near) { near = dx + dy; best = i; }
            }
            return best;
        }
        /** Near the edge of the panel the grid keeps scrolling under the finger. */
        private final Runnable crawl = new Runnable() {
            @Override public void run() {
                if (!painting) return;
                ScrollView s = scroller();
                int[] at = new int[2];
                if (s != null) {
                    s.getLocationOnScreen(at);
                    float edge = u.dp(56), over = rawY < at[1] + edge ? rawY - at[1] - edge : Math.max(0, rawY - (at[1] + s.getHeight() - edge));
                    if (over != 0) s.scrollBy(0, Math.round(Math.max(-1, Math.min(1, over / edge)) * u.dp(9)));
                }
                getLocationOnScreen(at);
                paint(under(rawX - at[0], rawY - at[1]));
                postOnAnimation(this);
            }
        };

        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            rawX = e.getRawX();
            rawY = e.getRawY();
            return super.dispatchTouchEvent(e);
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
                painting = false;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float dx = Math.abs(e.getX() - downX);
                if (!painting && dx > slop && dx > Math.abs(e.getY() - downY) * 1.2f) begin(under(downX, downY));
            }
            return painting && e.getActionMasked() == MotionEvent.ACTION_MOVE;
        }
        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) painting = false;
            return true;
        }
    }

    @SuppressLint("ViewConstructor")
    private final class Tile extends View {
        final int position;
        final Album.Slide slide;
        /** Alone in a question: nothing to tick. */
        boolean solo;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), photo = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path(), sign = new Path();
        private final RectF box = new RectF();
        private final float[] radii = new float[8], base = new float[8];
        private final Matrix fit = new Matrix();
        private final Drawable kind;
        private final RivaIcon tick;
        private Bitmap picture;
        private Future<?> job;
        private boolean failed;
        private int veil = VEIL;
        /** What the corner says: the place in a post, the age of a story, or that it is the one of the link. */
        private final String name;
        /** 1 while chosen. It can pass 1 for a moment. */
        private float in, seen = 1;
        private ValueAnimator move;

        Tile(int position, Album.Slide slide) {
            super(u.a);
            this.position = position;
            this.slide = slide;
            in = picks.get(position) ? 1 : 0;
            name = slide.index == album.linked ? u.a.getString(R.string.story_pick_this)
                    : slide.taken > 0 ? age().toString() : String.valueOf(slide.index);
            kind = u.pict(slide.unavailable ? "info" : slide.video ? "video" : "photo", u.muted, 26);
            tick = new RivaIcon("tick", u.onAccent, u.dp(16));
            label.setTypeface(u.heavy);
            label.setTextSize(u.dp(12.5f * Math.min(1.35f, u.fontScale)));
            StringBuilder says = new StringBuilder(u.a.getString(slide.video ? R.string.pick_video : R.string.pick_photo, slide.index, album.slides.size()));
            if (slide.video && slide.duration > 0) says.append(", ").append(DateUtils.formatElapsedTime(slide.duration / 1000));
            if (slide.silent) says.append(", ").append(u.a.getText(R.string.pick_silent));
            if (album.saved.contains(slide.index)) says.append(", ").append(u.a.getText(R.string.pick_saved));
            if (slide.taken > 0) says.append(", ").append(age());
            if (slide.index == album.linked) says.append(", ").append(u.a.getText(R.string.story_pick_this));
            if (slide.unavailable) says.append(", ").append(u.a.getText(R.string.pick_unavailable));
            setContentDescription(says);
            if (album.slides.size() == 1) return;
            setBackground(u.shape(0, 16));
            u.press(this, () -> {
                picks.flip(position);
                refresh(true);
                update(true);
            });
            setOnLongClickListener(v -> {
                ((Grid) getParent()).begin(position);
                return true;
            });
            setEnabled(!slide.unavailable);
            setAccessibilityDelegate(new AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo node) {
                    super.onInitializeAccessibilityNodeInfo(host, node);
                    node.setClassName("android.widget.CheckBox");
                    node.setCheckable(!slide.unavailable);
                    node.setChecked(picks.get(position));
                    node.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
                    node.setLongClickable(false);
                }
            });
        }

        /** A story is known by its time, not by its place. */
        private CharSequence age() {
            return DateUtils.getRelativeTimeSpanString(slide.taken, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE);
        }

        /** Clockwise from the start of the first line, in dp, mirrored when the layout is. */
        void corners(int ts, int te, int be, int bs) {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int[] c = rtl ? new int[]{te, ts, bs, be} : new int[]{ts, te, be, bs};
            for (int i = 0; i < 4; i++) base[i * 2] = base[i * 2 + 1] = u.dp(c[i]);
            invalidate();
        }

        void refresh(boolean animate) {
            float goal = picks.get(position) ? 1 : 0;
            if (move != null) move.cancel();
            if (goal == in) return;
            if (!animate || !u.fx.enabled()) { in = goal; invalidate(); return; }
            move = ValueAnimator.ofFloat(in, goal);
            Motion.Spring s = goal == 1 ? Motion.LIVELY : Motion.QUICK;
            move.setInterpolator(s);
            move.setDuration(s.millis);
            move.setStartDelay(u.fx.ripple(this));
            move.addUpdateListener(v -> { in = (float) v.getAnimatedValue(); invalidate(); });
            move.start();
        }

        void load() {
            if (picture != null || job != null || failed || slide.unavailable || pool == null) return;
            Bitmap kept = cache.get(position);
            if (kept != null) { put(kept); return; }
            int side = Math.min(720, Math.max(getWidth(), getHeight()));
            job = pool.submit(() -> {
                Bitmap b = null;
                try { b = engine.preview(album, slide, side); } catch (RuntimeException unreadable) { /* The sign of its kind stays. */ }
                Bitmap done = b;
                main.post(() -> {
                    if (job == null || pool == null) return;
                    job = null;
                    if (done == null) { failed = true; return; }
                    cache.put(position, done);
                    put(done);
                    if (!u.fx.enabled()) return;
                    ValueAnimator a = ValueAnimator.ofFloat(0, 1);
                    a.setInterpolator(Motion.EFFECT);
                    a.setDuration(Motion.EFFECT.millis);
                    a.addUpdateListener(v -> { seen = (float) v.getAnimatedValue(); invalidate(); });
                    a.start();
                });
            });
        }
        private void put(Bitmap b) {
            picture = b;
            photo.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            fit();
            invalidate();
        }
        void free(boolean end) {
            if (job != null) job.cancel(true);
            job = null;
            if (picture == null && !end) return;
            picture = null;
            photo.setShader(null);
            if (move != null) move.cancel();
        }
        private void fit() {
            if (picture == null || getWidth() == 0) return;
            float w = getWidth(), h = getHeight(), s = Math.max(w / picture.getWidth(), h / picture.getHeight());
            fit.setScale(s, s);
            fit.postTranslate((w - picture.getWidth() * s) / 2, (h - picture.getHeight() * s) / 2);
            photo.getShader().setLocalMatrix(fit);
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { fit(); }

        @Override protected void onDraw(Canvas c) {
            float t = solo ? 1 : in, calm = Math.max(0, Math.min(1, t)), d = u.density;
            float inset = slide.unavailable ? 0 : 7 * d * (1 - t);
            box.set(inset, inset, getWidth() - inset, getHeight() - inset);
            for (int i = 0; i < 8; i++) radii[i] = slide.unavailable ? base[i] : base[i] * calm + 18 * d * (1 - calm);
            path.rewind();
            path.addRoundRect(box, radii, Path.Direction.CW);
            p.setStyle(Paint.Style.FILL);
            p.setColor(slide.unavailable ? Ui.mix(u.low, u.high, .55f) : u.high);
            boolean waits = job != null && picture == null && u.fx.enabled();
            c.drawPath(path, waits ? gleam.over(this) : p);
            if (waits) postInvalidateOnAnimation();
            if (slide.unavailable) { refused(c); return; }
            if (picture == null || seen < 1) {
                int half = kind.getIntrinsicWidth() / 2, x = getWidth() / 2, y = getHeight() / 2;
                kind.setBounds(x - half, y - half, x + half, y + half);
                kind.draw(c);
            }
            if (picture != null) {
                photo.setAlpha(Math.round(255 * seen * (.34f + .66f * calm)));
                c.drawPath(path, photo);
            }
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float pad = 7 * d;
            if (!solo) {
                veil = slide.index == album.linked ? u.accent : VEIL;
                pill(c, name, false, box.left + pad + (rtl ? 30 * d : 0), box.right - pad - (rtl ? 0 : 30 * d), box.top + pad, rtl, false);
                veil = VEIL;
            }
            String low = slide.silent ? u.a.getString(R.string.pick_silent) : slide.duration > 0 ? DateUtils.formatElapsedTime(slide.duration / 1000) : "";
            if (!solo && album.saved.contains(slide.index)) pill(c, u.a.getString(R.string.pick_saved), false, box.left + pad, box.right - pad, box.bottom - pad, rtl, true);
            else if (slide.video && !(solo && slide.silent)) pill(c, low, !slide.silent, box.left + pad, box.right - pad, box.bottom - pad, rtl, true);
            if (!solo) seal(c, rtl ? box.left + pad + 13 * d : box.right - pad - 13 * d, box.top + pad + 12 * d, t, calm);
        }

        private void refused(Canvas c) {
            label.setColor(u.muted);
            int w = Math.max(1, getWidth() - u.dp(16));
            StaticLayout text = StaticLayout.Builder.obtain(getTextOf(), 0, getTextOf().length(), label, w)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
            int half = kind.getIntrinsicWidth() / 2, x = getWidth() / 2, y = (getHeight() - text.getHeight() - u.dp(6)) / 2;
            kind.setBounds(x - half, y - half, x + half, y + half);
            kind.draw(c);
            c.save();
            c.translate(u.dp(8), y + half + u.dp(6));
            text.draw(c);
            c.restore();
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            label.setColor(u.muted);
            String n = name;
            c.drawText(n, rtl ? getWidth() - u.dp(14) - label.measureText(n) : u.dp(14), u.dp(12) - label.ascent(), label);
        }
        private CharSequence getTextOf() { return u.a.getText(R.string.pick_unavailable); }

        /** Small dark label over the picture. y is its top, or its bottom when up. */
        private void pill(Canvas c, String text, boolean play, float from, float to, float y, boolean rtl, boolean up) {
            float d = u.density, h = Math.max(24 * d, label.getTextSize() * 1.5f), sign = play ? 9 * d : 0, between = play && !text.isEmpty() ? 5 * d : 0;
            float room = to - from - 16 * d - sign - between;
            String fits = TextUtils.ellipsize(text, label, Math.max(0, room), TextUtils.TruncateAt.END).toString();
            float w = Math.max(h, label.measureText(fits) + sign + between + 16 * d), x = rtl ? to - w : from, top = up ? y - h : y;
            p.setColor(veil);
            c.drawRoundRect(x, top, x + w, top + h, h / 2, h / 2, p);
            float cursor = x + (w - label.measureText(fits) - sign - between) / 2, middle = top + h / 2;
            if (play) {
                p.setColor(WHITE);
                this.sign.rewind();
                this.sign.moveTo(cursor + d, middle - 5 * d);
                this.sign.lineTo(cursor + 9.5f * d, middle);
                this.sign.lineTo(cursor + d, middle + 5 * d);
                this.sign.close();
                c.drawPath(this.sign, p);
            }
            label.setColor(veil == VEIL ? WHITE : u.onAccent);
            c.drawText(fits, cursor + sign + between, middle - (label.ascent() + label.descent()) / 2, label);
        }

        /** An empty ring that fills into a shell. */
        private void seal(Canvas c, float x, float y, float t, float calm) {
            float d = u.density, r = 12.5f * d * (.9f + .1f * t);
            p.setColor(Ui.alpha(calm > .5f ? u.onAccent : u.surface, .5f + .5f * calm));
            Forms.trace(sign, Forms.Kind.BUOY, Forms.Kind.SHELL, calm, x, y, r + 1.8f * d * calm, 40 * (1 - calm));
            c.drawPath(sign, p);
            if (calm > 0) {
                Forms.trace(sign, Forms.Kind.BUOY, Forms.Kind.SHELL, calm, x, y, r * calm, 40 * (1 - calm));
                p.setColor(u.accent);
                c.drawPath(sign, p);
                int half = Math.round(8 * d * Math.max(0, t));
                tick.setBounds(Math.round(x) - half, Math.round(y) - half, Math.round(x) + half, Math.round(y) + half);
                tick.setAlpha(Math.round(255 * calm));
                tick.reveal(calm);
                tick.draw(c);
            }
            if (calm == 1) return;
            p.setStyle(Paint.Style.STROKE);
            if (move != null && move.isRunning() && picks.get(position)) {
                // Taken: it sends out one ring.
                p.setStrokeWidth(2.5f * d * (1 - calm));
                p.setColor(Ui.alpha(u.accent, .7f * (1 - calm)));
                c.drawCircle(x, y, r * (1 + 1.3f * calm), p);
            }
            p.setStrokeWidth(2 * d);
            p.setColor(Ui.alpha(u.ink, .62f * (1 - calm)));
            c.drawCircle(x, y, r - d, p);
            p.setStyle(Paint.Style.FILL);
        }
    }
}
