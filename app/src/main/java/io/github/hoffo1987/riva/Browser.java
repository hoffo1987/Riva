package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.SystemClock;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Instagram and TikTok inside Riva, opened only by hand. Nothing else can be loaded in it. */
@SuppressLint("ViewConstructor")
final class Browser extends FrameLayout implements MainActivity.Cover, Back.Step, Engine.Watcher {
    private static final int MAX_RESULT_LENGTH = 1_500_000, MAX_ITEMS = 100, STALL = 5000;
    /** instagram.js: a page that is not ready is read again, and its one request is waited for. */
    private static final int AGAIN = 400, READS = 6, POLL = 250, WAIT = 12_000;

    /** These open in Riva, the others leave for the browser of the phone. */
    static boolean inside(String origin) { return "Instagram".equals(origin) || "TikTok".equals(origin); }
    static void open(MainActivity a, String origin) { open(a, origin, null); }
    /** link is what the person shared: saving here means that story or post, until it is saved. */
    static void open(MainActivity a, String origin, String link) {
        boolean ig = "Instagram".equals(origin);
        if (!inside(origin)) {
            for (Sites.Site s : Sites.ALL) if (s.name.equals(origin)) { outside(a, s.home); return; }
            return;
        }
        String own = a.prefs().getString(ig ? "ig" : "tt", "");
        boolean linked = permitted(link) && Links.mediaKey(link) != null;
        String url = linked ? link : !Links.validUser(own) ? ig ? Links.IG : Links.TT : ig ? Links.IG + own + "/" : Links.TT + "@" + own;
        Browser b;
        try { b = new Browser(a, origin); }
        // WebView is a system component that can be missing or in the middle of an update.
        catch (RuntimeException absent) { outside(a, url); return; }
        if (linked) b.link = link;
        // One browser at a time: the page asked for now takes the place of the old one.
        for (int i = a.root.getChildCount() - 1; i >= 0; i--) if (a.root.getChildAt(i) instanceof Browser) {
            Browser old = (Browser) a.root.getChildAt(i);
            // A full-screen video has hidden the system bars.
            old.small();
            a.uncover(old);
        }
        a.cover(b);
        a.back.push(b);
        Guide.below(a, b, false);
        b.web.loadUrl(url);
        if (!b.u.fx.enabled()) return;
        b.setAlpha(0);
        b.setTranslationY(b.u.dp(56));
        b.u.fx.move(b, Motion.SOFT).translationY(0).alpha(1).start();
    }

    /** Signs out of the sites and forgets what their pages stored on the phone. */
    static void clear(MainActivity a, Runnable done) {
        try {
            CookieManager cookies = CookieManager.getInstance();
            WebStorage.getInstance().deleteAllData();
            WebView cache = new WebView(a);
            cache.clearCache(true);
            cache.destroy();
            cookies.removeAllCookies(any -> {
                keep();
                done.run();
            });
        } catch (RuntimeException absent) { done.run(); }
    }

    private static void outside(MainActivity a, String url) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch (RuntimeException none) { a.snack(R.string.browser_no_app); }
    }
    /** Writing cookies to disk can take a while. */
    private static void keep() { CompletableFuture.runAsync(() -> CookieManager.getInstance().flush()); }

    private final MainActivity a;
    private final String site;
    private final Engine engine;
    private final ContextThemeWrapper theme;
    private final Runnable stalled = () -> {
        stop();
        say(R.string.browser_unreadable, R.string.browser_again, this::read);
    };
    private Ui u;
    private WebView web;
    private FrameLayout stage, card, strip;
    private LinearLayout chrome;
    private View problem, wait;
    private ImageView past, previous;
    private TextView host, hint;
    private Tide loading, tide;
    private String shown = "", selector, reader;
    /** The shared link that opened this browser, until its item is saved. */
    private String link;
    /** The sign-in pages of the site are open on the way to that link. */
    private boolean entering;
    /** The request that may still be answered by the page itself, once. */
    private long second = -1;
    /** The item in question, by its number or code: it stays the same when the viewer moves on to the next story. */
    private String aim, pending;
    /** The address the question started from: the person in it must be the owner of what is found. */
    private String at;
    private int progress = 100, generation;
    private boolean scanning, failed, closing, painted;
    /** The post on the page, and what was asked for it. */
    private String post;
    private long download = -1, asked = -1;
    private int note, noteAction;
    private Runnable noteRun;
    private FrameLayout video;
    private WebChromeClient.CustomViewCallback videoEnd;
    private float round;

    private Browser(MainActivity a, String site) {
        super(a);
        this.a = a;
        this.site = site;
        engine = Engine.get(a);
        // The page follows light or dark as declared by the theme it is created with.
        theme = new ContextThemeWrapper(a, theme());
        web = new WebView(theme);
        configure();
        setClickable(true);
        setAccessibilityPaneTitle(a.getString(R.string.browser_title, site));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), round); }
        });
        make();
    }
    private int theme() {
        return a.ui.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar;
    }

    // Page

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    private void configure() {
        WebSettings s = web.getSettings();
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSafeBrowsingEnabled(true);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setGeolocationEnabled(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.setOnTouchListener((v, e) -> { touch = SystemClock.uptimeMillis(); return false; });
        web.setOnKeyListener((v, key, e) -> { touch = SystemClock.uptimeMillis(); return false; });
        web.setDownloadListener((url, agent, disposition, type, length) -> {
            if (type != null && (type.startsWith("image/") || type.startsWith("video/"))) direct(url, type.startsWith("video/"));
            else say(R.string.browser_not_media, 0, null);
        });
        web.setOnLongClickListener(v -> {
            WebView.HitTestResult hit = web.getHitTestResult();
            if (scanning || hit.getType() != WebView.HitTestResult.IMAGE_TYPE &&
                    hit.getType() != WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) return false;
            direct(hit.getExtra(), false);
            return true;
        });
    }

    /** Only the two sites that have a finder. Links.origin may know others. */
    private static boolean permitted(String url) {
        return inside(Links.origin(url));
    }

    /** When the page was last touched. Sites try to leave for their app by themselves, and that is not worth a word. */
    private long touch = -TAP;
    private static final int TAP = 5000;
    /** A real touch started this navigation inside the two sites. If it is then sent outside, however late, the person must know. */
    private boolean led;
    private final Runnable remark = () -> {
        if (closing || note != R.string.browser_only && note != R.string.browser_app) return;
        note = 0;
        update();
    };
    /** Who moves with the voice, a switch or a screen reader touches nothing: there the word of the page is taken. */
    private boolean touched() {
        AccessibilityManager am = a.getSystemService(AccessibilityManager.class);
        return SystemClock.uptimeMillis() - touch < TAP || am != null && am.isEnabled();
    }

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            if (closing) return true;
            String url = request.getUrl().toString();
            if (!request.isForMainFrame()) return false;
            if (permitted(url)) {
                // Before the first page there was nothing to tap: a site that will not open is told by its own screen.
                if (!request.isRedirect()) led = painted && request.hasGesture() && touched();
                return false;
            }
            // The answer of a server carries no gesture any more. This is only a word: the browser of the phone takes a tap of its own.
            boolean asked = request.hasGesture() && touched() || led && request.isRedirect();
            led = false;
            if (asked) {
                boolean web = "https".equals(request.getUrl().getScheme());
                if (web) say(R.string.browser_only, R.string.browser_outside, () -> outside(a, url));
                else say(R.string.browser_app, 0, null);
                // A remark on one tap. The page is what the person came for, so it goes by itself.
                removeCallbacks(remark);
                AccessibilityManager am = a.getSystemService(AccessibilityManager.class);
                postDelayed(remark, am == null ? 6000 : am.getRecommendedTimeoutMillis(6000, AccessibilityManager.FLAG_CONTENT_TEXT | AccessibilityManager.FLAG_CONTENT_CONTROLS));
            } else if (!painted && !request.hasGesture()) fail(R.string.browser_only);
            // Some pages count opening them as a touch. Nobody asked for this, so nothing is said unless no page comes at all.
            else if (!painted) postDelayed(() -> { if (!closing && !painted && !failed && web.getProgress() == 100) fail(R.string.browser_only); }, STALL);
            return true;
        }
        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            // Runs on an IO thread. Never touch the WebView, the activity or the state here.
            if (request.isForMainFrame() && !permitted(request.getUrl().toString()))
                return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
            return null;
        }
        @Override public void onPageStarted(WebView view, String url, Bitmap icon) {
            if (closing) return;
            stop();
            if (!permitted(url)) {
                view.stopLoading();
                fail(R.string.browser_only);
                return;
            }
            recover();
            moved(url);
        }
        @Override public void onPageCommitVisible(WebView view, String url) {
            painted = true;
            led = false;
            if (wait == null) return;
            View old = wait;
            wait = null;
            u.fx.leave(old, 0, 0, () -> card.removeView(old));
        }
        @Override public void doUpdateVisitedHistory(WebView view, String url, boolean reload) {
            if (!closing) moved(url);
        }
        @Override public void onPageFinished(WebView view, String url) {
            if (closing || failed || !permitted(url)) return;
            moved(url);
            keep();
        }
        @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (!closing && request.isForMainFrame()) fail(R.string.browser_offline);
        }
        @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            handler.cancel();
            if (!closing && error.getUrl() != null && error.getUrl().equals(view.getUrl())) fail(R.string.browser_unsafe);
        }
        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            // Without this answer the crash of a page would close the whole app.
            if (closing) return true;
            card.removeView(view);
            close();
            a.snack(R.string.browser_crashed);
            return true;
        }
    }

    private final class Chrome extends WebChromeClient {
        @Override public void onProgressChanged(WebView view, int value) {
            progress = value;
            if (!closing) address();
        }
        /** The page's own remarks carry its addresses: they stay out of the system log. */
        @Override public boolean onConsoleMessage(ConsoleMessage message) { return true; }
        @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> files, FileChooserParams params) {
            files.onReceiveValue(null);
            return true;
        }
        @Override public void onShowCustomView(View view, CustomViewCallback end) {
            if (closing || video != null) { end.onCustomViewHidden(); return; }
            FrameLayout black = new FrameLayout(a);
            black.setBackgroundColor(0xff000000);
            black.setClickable(true);
            black.addView(view, Ui.M, Ui.M);
            video = black;
            videoEnd = end;
            addView(black, Ui.M, Ui.M);
            ((View) stage.getParent()).setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            bars(false);
            u.fx.fadeIn(black);
        }
        @Override public void onHideCustomView() { small(); }
    }

    private void small() {
        if (video == null) return;
        ViewGroup old = video;
        WebChromeClient.CustomViewCallback end = videoEnd;
        // First of all: the page may answer by asking to hide it again.
        video = null;
        videoEnd = null;
        old.removeAllViews();
        removeView(old);
        ((View) stage.getParent()).setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        bars(true);
        end.onCustomViewHidden();
    }
    @SuppressWarnings("deprecation")
    private void bars(boolean visible) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = a.getWindow().getInsetsController();
            if (c == null) return;
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if (visible) c.show(WindowInsets.Type.systemBars()); else c.hide(WindowInsets.Type.systemBars());
        } else {
            View d = a.getWindow().getDecorView();
            int mask = SYSTEM_UI_FLAG_FULLSCREEN | SYSTEM_UI_FLAG_HIDE_NAVIGATION | SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            d.setSystemUiVisibility(visible ? d.getSystemUiVisibility() & ~mask : d.getSystemUiVisibility() | mask);
        }
        a.light(visible && !u.dark);
    }

    /** The address changed, with or without a new page. */
    private void moved(String url) {
        if (link != null && permitted(url)) {
            String path = Objects.toString(Uri.parse(url).getPath(), "");
            boolean signed = InstagramAccess.of(a).session(), item = Links.mediaKey(url) != null;
            // Instagram may still have questions after the password.
            if (path.matches("/(?:challenge|checkpoint|auth_platform|consent)(?:/.*)?") || path.startsWith("/accounts/") && !signed) entering = true;
            else if (entering && !path.startsWith("/accounts/") && (signed || item)) {
                // Signed in, or back on a story. Instagram often goes to its first page: the story is what the person came for.
                entering = false;
                if (!item) { web.loadUrl(link); return; }
            }
        }
        String now = Links.canAuto(url) ? Objects.toString(Links.mediaKey(url), url) : null;
        if (!Objects.equals(now, post)) {
            post = now;
            // Another person's story or another post is what is on screen now, not the link.
            if (link != null && !scanning && now != null && !about(link, now)) link = null;
            // Stories go on by themselves. A question about one item is still good.
            if (!scanning || aim == null) {
                boolean asking = scanning && Links.igSeries(now);
                download = -1;
                note = 0;
                stop();
                if (asking) say(R.string.browser_changed, R.string.browser_again, this::read);
            }
        }
        address();
        update();
    }

    private int why = R.string.browser_offline;
    private void fail(int why) {
        this.why = why;
        stop();
        failed = true;
        if (problem != null) card.removeView(problem);
        if (wait != null) card.removeView(wait);
        wait = null;
        problem = failure(why);
        // Under the round corners, which come last.
        card.addView(problem, card.getChildCount() - 1, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        web.setVisibility(INVISIBLE);
        u.fx.fadeIn(problem);
        update();
    }
    private void recover() {
        if (!failed) return;
        failed = false;
        card.removeView(problem);
        problem = null;
        web.setVisibility(VISIBLE);
    }
    private void reload() {
        stop();
        note = 0;
        String url = web.getUrl();
        if (permitted(url)) web.reload();
        else web.loadUrl("Instagram".equals(site) ? Links.IG : Links.TT);
    }

    // What the page holds

    private void save() {
        String url = web.getUrl();
        if (failed || !Links.canAuto(url)) return;
        note = 0;
        // Without an account Instagram gives no story, and here the story is already on screen.
        if (Links.igSeries(Links.mediaKey(url))) { look(); return; }
        download = second = engine.add(url, false);
        update();
    }

    /** Instagram's own page for a story has no way in for those who already have an account. */
    private void enter() {
        String url = link != null ? link : web.getUrl();
        if (!permitted(url)) return;
        link = url;
        note = 0;
        web.loadUrl(Links.IG + "accounts/login/?next=" + Uri.encode(Objects.toString(Uri.parse(url).getPath(), "/")));
    }

    private void read() {
        if ("Instagram".equals(Links.origin(web.getUrl()))) look(); else scan();
    }

    /** Asks the page of Instagram for the record of the story, reel or post it is showing, or of the link. */
    private void look() {
        String page = web.getUrl();
        if (scanning || failed || closing || !permitted(page)) return;
        if (reader == null) reader = script("instagram.js");
        if (reader == null) { say(R.string.browser_unreadable, 0, null); return; }
        scanning = true;
        note = 0;
        download = -1;
        update();
        postDelayed(stalled, STALL + WAIT);
        at = link != null ? link : page;
        String[] parts = key(at);
        aim = link == null || parts[0].equals("stories") || parts[0].equals("highlight") && parts.length < 3 ? null : parts[parts.length - 1];
        look(aim == null ? options("follow", true) : options("want", aim, "user", parts[0].equals("story") ? parts[1] : null), READS, ++generation);
    }
    private void look(JSONObject options, int reads, int token) {
        script(options, token, answer -> {
            String why = answer.optString("reason", "error");
            if (answer.optBoolean("ok")) { if (!accept(answer)) refuse("error"); return; }
            boolean soon = "loading".equals(why) || "moving".equals(why) || "which".equals(why) || "partial".equals(why) || "other".equals(why);
            if (soon && reads > 1) {
                postDelayed(() -> { if (!closing && token == generation) look(options, reads - 1, token); }, AGAIN);
                return;
            }
            // The record is not in the page, or not whole: one request about this one item, and never another.
            if (aim == null) {
                String[] now = key(at);
                String seen = answer.optString("visible");
                // Reels scroll by and the address may be late. The number after a highlight stays the one of its link.
                aim = now[0].equals("post") && !("reel".equals(answer.optString("kind")) && !seen.isEmpty()) ? now[1] : !seen.isEmpty() ? seen : now[0].equals("story") ? now[2] : null;
            }
            boolean told = "address".equals(why) || "login".equals(why) || "check".equals(why) || "ad".equals(why) ||
                    "owner".equals(why) || "other".equals(why) || "size".equals(why) || "error".equals(why);
            if (told || aim == null) { refuse(why); return; }
            if (InstagramAccess.of(a).paused()) { stop(); say(R.string.story_wait, 0, null); return; }
            script(options("do", "ask", "id", aim, "user", options.opt("user")), token, first -> poll(first, System.nanoTime(), token));
        });
    }
    private void poll(JSONObject answer, long since, int token) {
        String why = answer.optString("reason", "error");
        pending = "pending".equals(why) ? answer.optString("key") : null;
        if (pending != null && System.nanoTime() - since < WAIT * 1_000_000L)
            postDelayed(() -> {
                if (!closing && token == generation) script(options("do", "poll", "key", pending), token, next -> poll(next, since, token));
            }, POLL);
        else if (!answer.optBoolean("ok") || !accept(answer)) refuse(pending != null ? "network" : why);
    }

    /** True when the answer was good. Everything in it is checked again: the page is not trusted. */
    private boolean accept(JSONObject answer) {
        JSONObject item = answer.optJSONObject("item");
        if (item == null) return false;
        String id = answer.optString("id"), code = item.optString("code"), page = at;
        if (aim != null && !aim.equals(id) && !aim.equals(code)) return false;
        String[] key = key(at);
        // The address can be one story or one reel behind the screen. The person in it is still the right one.
        if (key[0].equals("story")) page = Links.IG + "stories/" + key[1] + "/" + id + "/";
        if (key[0].equals("highlight") && link == null) page = Links.IG + "stories/highlights/" + key[1] + "/";
        if (link == null && "reel".equals(answer.optString("kind")) && !code.isEmpty()) page = Links.IG + "reel/" + code + "/";
        Download.Problem[] stated = {Download.Problem.NONE};
        String[] who = {key[0].equals("story") ? key[1] : null};
        JSONArray rows = InstagramItem.rows(answer, page, new InstagramLookup.Notes() {
            @Override public void cause(Download.Problem problem) { stated[0] = problem; }
            @Override public void about(String author, String caption) { if (Links.validUser(author)) who[0] = author; }
        });
        if (rows == null && stated[0] == Download.Problem.RIGHTS) { stop(); say(R.string.engine_rights, 0, null); return true; }
        if (rows == null) return false;
        String exact = InstagramItem.page(answer, page);
        stop();
        // What was shared is answered from here: the request that sent the person here has nothing else to say.
        if (link != null) for (Download d : engine.all())
            if (d.state == Download.State.FAILED && d.need.browser() && d.page != null && Links.within(d.page, exact)) engine.remove(d.id);
        link = null;
        // The record names every slide, so it counts as much as a public lookup.
        download = engine.addFound(rows, "Instagram", exact, PublicPost.AGENT, true, null, who[0]);
        update();
        return true;
    }

    private void refuse(String why) {
        boolean story = Links.igSeries(Links.mediaKey(link != null ? link : web.getUrl()));
        stop();
        switch (why) {
            case "login":
                // A public post can still have its files in view.
                if (!story && Links.canAuto(web.getUrl())) break;
                say(story ? R.string.story_sign_in : R.string.browser_login, R.string.browser_again, this::read);
                return;
            case "check":
            case "later":
                InstagramAccess.of(a).pause();
                say("check".equals(why) ? R.string.story_check : R.string.story_wait, 0, null);
                return;
            case "network": say(R.string.browser_offline, R.string.browser_again, this::read); return;
            case "ad": say(R.string.browser_not_media, 0, null); return;
            case "other":
            case "owner":
            case "moving": say(R.string.browser_changed, R.string.browser_again, this::read); return;
            case "absent":
            case "left":
                // The person sees a story, and the one of the link is gone: from now on the screen counts.
                link = null;
                if (story) { say(R.string.story_hidden, R.string.browser_again, this::read); return; }
                break;
            default:
        }
        // A post can still have files in view. A story never does: what lies around it belongs to others.
        if (story) say("loading".equals(why) || "which".equals(why) ? R.string.browser_unreadable : R.string.story_unread, R.string.browser_again, this::read);
        else scan();
    }

    /** Whether the page can still mean the link: the viewer goes on to the next story of that person by itself. */
    private static boolean about(String link, String now) {
        String[] whole = key(link), here = now.split(":", -1);
        if (!Links.igSeries(Links.mediaKey(link)) || !Links.igSeries(now)) return now.equals(Links.mediaKey(link));
        return whole[1].equals(here[1]) && whole[0].equals("highlight") == here[0].equals("highlight");
    }

    private static String[] key(String url) { return String.valueOf(Links.mediaKey(url)).split(":", -1); }

    private void script(JSONObject options, int token, Consumer<JSONObject> then) {
        web.evaluateJavascript("(" + reader + ")(" + options + ")", raw -> {
            if (closing || token != generation) return;
            JSONObject answer = new JSONObject();
            try { if (raw != null && raw.length() < MAX_RESULT_LENGTH && raw.startsWith("{")) answer = new JSONObject(raw); }
            catch (JSONException malformed) { /* no answer */ }
            then.accept(answer);
        });
    }
    private static JSONObject options(Object... pairs) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i < pairs.length; i += 2) o.put((String) pairs[i], pairs[i + 1]); }
        catch (JSONException impossible) { /* names and texts */ }
        return o;
    }

    /** The second way: one bounded, one-way question to the page. It has no channel to call back. */
    private void scan() {
        String page = web.getUrl();
        if (scanning || failed || closing || !permitted(page)) return;
        if (selector == null) selector = script("select.js");
        if (selector == null) { say(R.string.browser_unreadable, 0, null); return; }
        scanning = true;
        note = 0;
        download = -1;
        update();
        postDelayed(stalled, STALL);
        int token = ++generation;
        web.evaluateJavascript("((rivaAuto)=>\n" + selector + "\n)(false)", raw -> {
            if (closing || token != generation) return;
            stop();
            if (!page.equals(web.getUrl())) { say(R.string.browser_changed, R.string.browser_again, this::read); return; }
            try {
                if (raw == null || raw.length() > MAX_RESULT_LENGTH || !raw.startsWith("{")) throw new JSONException("No result");
                found(page, new JSONObject(raw));
            } catch (JSONException malformed) { say(R.string.browser_unreadable, R.string.browser_again, this::read); }
        });
    }
    private String script(String name) {
        try (InputStream in = a.getAssets().open(name); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) != -1; ) bytes.write(buf, 0, n);
            return bytes.toString("UTF-8");
        } catch (IOException absent) { return null; }
    }
    /** Forgets the question in progress. A late answer has an old token. */
    private void stop() {
        generation++;
        scanning = false;
        aim = null;
        // The page forgets the answer too, and stops waiting for it.
        if (pending != null && web != null && !closing) web.evaluateJavascript("(" + reader + ")(" + options("do", "stop", "key", pending) + ")", null);
        pending = null;
        removeCallbacks(stalled);
    }

    private void found(String page, JSONObject result) throws JSONException {
        JSONArray items = result.optJSONArray("items");
        if (result.optBoolean("login")) say(R.string.browser_login, R.string.browser_again, this::read);
        else if (result.optBoolean("blob")) say("Instagram".equals(Links.origin(page)) ? R.string.browser_unreadable : R.string.browser_stream, R.string.browser_again, this::read);
        else if (items == null || items.length() == 0) say(R.string.browser_nothing, R.string.browser_again, this::read);
        else {
            validate(items, Links.origin(page));
            take(items, page);
        }
    }

    /** A doubtful list is refused whole, never shortened in silence. */
    private static void validate(JSONArray items, String origin) throws JSONException {
        if (items.length() > MAX_ITEMS) throw new JSONException("Too many");
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            String url = item.getString("url"), kind = item.getString("kind");
            if (!"video".equals(kind) && !"image".equals(kind) || !MediaStoreIO.allowed(url, origin) || !seen.add(url))
                throw new JSONException("Invalid media");
            String poster = item.optString("poster");
            if (!poster.isEmpty() && !MediaStoreIO.allowed(poster, origin)) item.remove("poster");
        }
    }

    /** One file the person pointed at, with a long press or with the download button of the page. */
    private void direct(String url, boolean isVideo) {
        String page = web.getUrl();
        if (closing || scanning) return;
        if (!permitted(page) || url == null || !MediaStoreIO.allowed(url, Links.origin(page))) {
            say(R.string.browser_not_media, 0, null);
            return;
        }
        try {
            take(new JSONArray().put(new JSONObject().put("url", url).put("kind", isVideo ? "video" : "image").put("visible", true)), page);
        } catch (JSONException impossible) { say(R.string.browser_not_media, 0, null); }
    }
    private void take(JSONArray items, String page) {
        note = 0;
        String origin = Links.origin(page);
        // The files of TikTok open only with the anonymous token of the visit that listed them.
        String cookies = "TikTok".equals(origin) ? CookieManager.getInstance().getCookie(Links.TT) : null;
        // The address of a TikTok names who made it.
        String path = "TikTok".equals(origin) ? Uri.parse(page).getPath() : null;
        String author = path != null && path.matches("/@[\\w.-]{1,64}(/.*)?") ? path.split("/")[1].substring(1) : null;
        download = engine.addFound(items, origin, page, web.getSettings().getUserAgentString(), false, cookies, author);
        update();
    }

    @Override public void onDownloads(List<Download> all) {
        if (closing || download < 0) return;
        Download d = engine.find(download);
        // Asked for from here, so the question comes up here.
        if (d != null && d.state == Download.State.CHOOSE && asked != download) {
            asked = download;
            a.open(d);
        }
        if (d != null && second == download && !d.state.active()) {
            second = -1;
            // Without an account the post was not there, and here it is on screen: no need for another tap.
            if (d.state == Download.State.FAILED && visible(d)) {
                engine.remove(d.id);
                read();
                return;
            }
        }
        update();
    }

    private boolean visible(Download d) {
        switch (d.problem) {
            case LOGIN: case PRIVATE: case GONE: case SITE: break;
            default: return false;
        }
        return post != null && !scanning && !failed && "Instagram".equals(d.origin);
    }

    // Controls

    private void make() {
        u = a.ui;
        setBackgroundColor(u.bg);
        removeAllViews();
        if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
        web.setBackgroundColor(u.surface);
        shown = "";
        LinearLayout column = u.col();
        addView(column, Ui.M, Ui.M);
        stage = new FrameLayout(a);
        column.addView(stage, new LinearLayout.LayoutParams(Ui.M, 0, 1));
        past = u.icon("back", u.onTint, 24);
        past.setBackground(u.shape(u.tint, 28));
        past.setAlpha(0);
        stage.addView(past, u.frame(56, 56, Gravity.CENTER_VERTICAL | Gravity.LEFT));
        card = new FrameLayout(a) {
            // The page already ends above the keyboard and the bars: Chromium must not subtract them again.
            @SuppressWarnings("deprecation")
            @Override public WindowInsets dispatchApplyWindowInsets(WindowInsets i) {
                return super.dispatchApplyWindowInsets(Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : i.consumeSystemWindowInsets());
            }
        };
        card.setBackgroundColor(u.surface);
        card.addView(web, Ui.M, Ui.M);
        if (!painted) {
            FrameLayout f = new FrameLayout(a);
            f.setBackgroundColor(u.surface);
            f.addView(new Loader(u, 44), u.frame(44, 44, Gravity.CENTER));
            wait = f;
            card.addView(f, Ui.M, Ui.M);
        }
        if (failed) {
            problem = failure(why);
            card.addView(problem, Ui.M, Ui.M);
        }
        card.addView(new Corners(), u.frame(Ui.M, 24, Gravity.BOTTOM));
        stage.addView(card, Ui.M, Ui.M);

        chrome = new LinearLayout(a);
        boolean side = u.landscape() && u.widthDp() >= 560;
        chrome.setOrientation(side ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        chrome.setGravity(Gravity.CENTER);
        strip = new FrameLayout(a);
        // The words inside are made again at every step, so it is the place that speaks.
        strip.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        strip.setVisibility(GONE);
        LinearLayout bar = bar();
        if (side) {
            chrome.addView(bar, new LinearLayout.LayoutParams(0, Ui.W, 1));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.W, 1);
            p.setMarginStart(u.dp(8));
            chrome.addView(strip, p);
        } else {
            u.add(chrome, strip);
            u.add(chrome, bar);
        }
        column.addView(chrome, new LinearLayout.LayoutParams(Ui.M, Ui.W));
        address();
        update();
        place();
    }

    private LinearLayout bar() {
        LinearLayout bar = u.row();
        bar.setBackground(u.shape(u.surface, 28));
        bar.setMinimumHeight(u.dp(56));
        u.pad(bar, 6, 4, 6, 4);
        previous = u.action("back", R.string.browser_back, () -> {
            stop();
            if (web.canGoBack()) web.goBack();
        });
        u.add(bar, previous, 48, 48);
        u.gap(bar, 2);
        ImageView lock = u.icon("lock", u.muted, 16);
        u.add(bar, lock, 16, 16);
        u.gap(bar, 8);
        LinearLayout words = u.col();
        host = u.one("", 14, true, u.ink);
        u.add(words, host);
        FrameLayout under = new FrameLayout(a);
        hint = u.one("", 12, false, u.muted);
        under.addView(hint, Ui.M, Ui.W);
        loading = new Tide(u, false);
        under.addView(loading, u.frame(Ui.M, 16, Gravity.CENTER_VERTICAL));
        u.add(words, under);
        words.setScreenReaderFocusable(true);
        u.flex(bar, words);
        u.gap(bar, 4);
        u.add(bar, u.action("refresh", R.string.browser_reload, this::reload), 48, 48);
        u.add(bar, u.action("close", R.string.browser_close, this::close), 48, 48);
        return bar;
    }

    /** Host, and under it either the page that is coming or what to do here. */
    private void address() {
        String url = web.getUrl(), name = url == null ? null : Uri.parse(url).getHost();
        if (name == null || !permitted(url)) name = "Instagram".equals(site) ? "instagram.com" : "tiktok.com";
        host.setText(name.startsWith("www.") ? name.substring(4) : name);
        boolean busy = progress < 100 && !failed;
        loading.setVisibility(busy ? VISIBLE : INVISIBLE);
        loading.set(busy ? Math.max(.06f, progress / 100f) : -1);
        hint.setVisibility(busy ? INVISIBLE : VISIBLE);
        hint.setText(failed ? R.string.browser_hint_failed : entering ? R.string.browser_hint_enter :
                post == null || wall() ? R.string.browser_hint : R.string.browser_hint_post);
        boolean more = web.canGoBack();
        previous.setEnabled(more);
        previous.setAlpha(more ? 1 : .35f);
    }

    /** The address is that of a story, but signed out Instagram shows only its invitation. */
    private boolean wall() { return post != null && Links.igSeries(post) && !InstagramAccess.of(a).session(); }

    /** One place above the bar for the button, the work in progress and the answer. */
    private void update() {
        Download d = download < 0 ? null : engine.find(download);
        if (d != null && d.state == Download.State.CANCELED) {
            download = -1;
            d = null;
        }
        CharSequence text = "", label = null;
        Runnable run = null;
        boolean working = false;
        float amount = -1;
        Scene.Kind look = null;
        if (scanning) {
            text = a.getText(R.string.browser_reading);
            working = true;
        } else if (note != 0) {
            text = a.getText(note);
            if (noteAction != 0) label = a.getText(noteAction);
            run = noteRun;
            if (note == R.string.browser_login) look = Scene.Kind.CLOSED;
            else if (note == R.string.browser_nothing || note == R.string.browser_unreadable || note == R.string.browser_stream) look = Scene.Kind.LOST;
        } else if (d != null) {
            long id = d.id;
            Download now = d;
            text = Say.title(a, d);
            if (d.state.active()) {
                working = true;
                amount = d.progress();
                run = () -> engine.cancel(id);
            } else if (d.state == Download.State.FAILED) {
                label = a.getText(R.string.browser_from_page);
                look = Scene.of(d);
                run = this::read;
            } else {
                label = a.getText(d.state == Download.State.CHOOSE ? R.string.browser_choose : R.string.see);
                run = () -> a.open(now);
            }
        } else if (!failed && wall()) {
            text = a.getText(R.string.story_sign_in);
            label = a.getText(R.string.browser_sign_in);
            run = this::enter;
            look = Scene.Kind.CLOSED;
        }
        boolean ready = text.length() == 0 && post != null && !failed;
        boolean any = ready || text.length() > 0;
        String next = !any ? "" : ready + "|" + working + "|" + text + "|" + label + "|" + (run != null);
        if (working && next.equals(shown)) tide.set(amount);
        if (next.equals(shown)) return;
        boolean was = !shown.isEmpty();
        shown = next;
        strip.removeAllViews();
        strip.setVisibility(any ? VISIBLE : GONE);
        if (chrome.getOrientation() == LinearLayout.VERTICAL) u.regroup(chrome);
        if (!any) return;
        View inside = ready ? button() : row(look, text, label, run, working, amount);
        int fill = ready ? u.accent : u.surface;
        boolean side = chrome.getOrientation() == LinearLayout.HORIZONTAL;
        strip.setBackground(u.shape(fill, 28, side ? 28 : 4));
        strip.setClipToOutline(true);
        strip.addView(inside, new LayoutParams(Ui.M, Ui.W, Gravity.CENTER));
        if (was) u.fx.fadeIn(inside);
        else u.fx.enter(strip, 26);
    }

    private View button() {
        LinearLayout r = u.row();
        r.setGravity(Gravity.CENTER);
        r.setMinimumHeight(u.dp(56));
        u.pad(r, 20, 8, 20, 8);
        u.add(r, u.icon("download", u.onAccent, 20), 20, 20);
        u.gap(r, 10);
        u.add(r, u.text(R.string.browser_save, 16, true, u.onAccent), Ui.W, Ui.W);
        r.setBackground(u.shape(u.accent, 28, chrome.getOrientation() == LinearLayout.HORIZONTAL ? 28 : 4));
        r.setContentDescription(a.getText(R.string.browser_save));
        r.setAccessibilityDelegate(u.BUTTON);
        u.press(r, this::save);
        return r;
    }

    private View row(Scene.Kind look, CharSequence text, CharSequence label, Runnable run, boolean working, float amount) {
        LinearLayout r = u.row();
        r.setMinimumHeight(u.dp(56));
        u.pad(r, look == null || u.tight() ? 20 : 8, 4, 6, 4);
        if (look != null && !u.tight()) {
            u.add(r, Scene.small(u, look, 48), 48, 48);
            u.gap(r, 12);
        }
        LinearLayout words = u.col();
        TextView title = u.text(text, 14, true, u.ink);
        u.add(words, title);
        if (working) {
            tide = new Tide(u, false);
            tide.set(amount);
            u.add(words, tide, Ui.M, 16);
        }
        u.pad(words, 0, 6, 0, 6);
        u.flex(r, words);
        u.gap(r, 6);
        if (label != null) {
            TextView act = u.plain(label, run);
            if (u.tight()) {
                r.setOrientation(LinearLayout.VERTICAL);
                r.setGravity(Gravity.START);
                words.setLayoutParams(new LinearLayout.LayoutParams(Ui.M, Ui.W));
                act.setPadding(0, 0, u.dp(14), 0);
            }
            u.add(r, act, Ui.W, Ui.W);
        } else if (run != null) u.add(r, u.action("close", R.string.cancel, run), 48, 48);
        // A remark can be put away: the button of the post is under it.
        else if (!working) u.add(r, u.action("close", R.string.browser_dismiss, () -> { note = 0; update(); }), 48, 48);
        return r;
    }

    private void say(int text, int action, Runnable run) {
        note = text;
        noteAction = action;
        noteRun = run == null ? null : () -> {
            note = 0;
            update();
            run.run();
        };
        update();
    }

    private View failure(int why) {
        LinearLayout box = u.col();
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(u.surface);
        u.pad(box, 28, 20, 28, 40);
        if (!u.landscape()) {
            Scene scene = Scene.of(u, why == R.string.browser_offline ? Scene.Kind.OFFLINE : Scene.Kind.CLOSED);
            u.add(box, scene, u.wide() ? 480 : Ui.M, Ui.W);
            u.gap(box, 24);
        }
        TextView title = u.title(R.string.browser_failed, 22);
        title.setGravity(Gravity.CENTER);
        u.add(box, title);
        u.gap(box, 8);
        TextView more = u.body(why);
        more.setGravity(Gravity.CENTER);
        u.add(box, more);
        u.gap(box, 20);
        TextView again = u.button(R.string.retry, true, this::reload);
        u.pad(again, 32, 14, 32, 14);
        u.add(box, again, Ui.W, Ui.W);
        u.gap(box, 4);
        String home = "Instagram".equals(site) ? Links.IG : Links.TT;
        u.add(box, u.plain(R.string.browser_outside, () -> {
            String url = web.getUrl();
            outside(a, permitted(url) ? url : home);
        }), Ui.W, Ui.W);
        return box;
    }

    /** Rounds the lower edge of the page without asking Chromium to draw through a mask. */
    private final class Corners extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        Corners() {
            super(a);
            p.setColor(u.bg);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            path.rewind();
            path.addRect(0, 0, w, h + 1, Path.Direction.CW);
            path.addRoundRect(0, -h * 2, w, h, h, h, Path.Direction.CCW);
        }
        @Override protected void onDraw(Canvas c) { c.drawPath(path, p); }
    }

    // Shell

    private void place() {
        boolean typing = a.keyboard > 0;
        chrome.setVisibility(typing ? GONE : VISIBLE);
        int side = u.dp(10), room = u.dp(u.widthDp()) - a.bars.left - a.bars.right;
        int spare = Math.max(side, (room - u.dp(chrome.getOrientation() == LinearLayout.HORIZONTAL ? 960 : 560)) / 2);
        chrome.setPadding(spare, u.dp(8), spare, u.dp(8));
        ((View) stage.getParent()).setPadding(a.bars.left, a.bars.top, a.bars.right, typing ? a.keyboard : a.bars.bottom);
    }
    @Override public WindowInsets dispatchApplyWindowInsets(WindowInsets i) {
        // The activity has measured the bars and the keyboard just before handing this down.
        if (chrome != null) place();
        return super.dispatchApplyWindowInsets(i);
    }
    @Override protected void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        // By then the activity has the new theme.
        post(() -> {
            if (closing || a.ui == u) return;
            theme.getTheme().applyStyle(theme(), true);
            View playing = video;
            if (playing != null) removeView(playing);
            make();
            if (playing != null) addView(playing, Ui.M, Ui.M);
            Guide.below(a, this, false);
        });
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        engine.watch(this);
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (web == null) return;
        if (visibility == VISIBLE) web.onResume();
        else {
            web.onPause();
            keep();
        }
    }
    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        closing = true;
        engine.unwatch(this);
        removeCallbacks(stalled);
        removeCallbacks(remark);
        a.back.remove(this);
        if (web == null) return;
        if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
        web.destroy();
        web = null;
        keep();
    }

    @Override public void back() {
        if (closing) return;
        if (video != null) { small(); return; }
        if (!web.canGoBack()) { close(); return; }
        stop();
        web.goBack();
        settle();
    }
    /** At once and whatever page it is on, for who comes back into Riva by another way. */
    void leave() {
        if (closing) return;
        // A full-screen video has hidden the system bars.
        small();
        a.uncover(this);
    }
    private void close() {
        if (closing) return;
        small();
        closing = true;
        a.back.remove(this);
        Guide.below(a, this, true);
        u.fx.leave(this, 0, u.dp(56), () -> {
            a.uncover(this);
            // Said once, after a sign-in: from now on it can also serve the stories that are shared.
            if (!a.isDestroyed() && InstagramAccess.of(a).untold()) Consent.show(a, () -> {}, () -> {});
        });
    }
    @Override public void progress(float amount, boolean left) {
        if (closing || video != null || !u.fx.enabled()) return;
        if (web.canGoBack()) {
            // The page moves aside and shows that there is another one behind it.
            LayoutParams p = (LayoutParams) past.getLayoutParams();
            int edge = Gravity.CENTER_VERTICAL | (left ? Gravity.LEFT : Gravity.RIGHT);
            if (p.gravity != edge) { p.gravity = edge; past.setLayoutParams(p); }
            card.animate().cancel();
            card.setTranslationX((left ? 1 : -1) * u.dp(88) * amount);
            past.setTranslationX((left ? 1 : -1) * u.dp(16));
            past.setAlpha(Math.min(1, amount * 2));
            past.setScaleX(.5f + .5f * amount);
            past.setScaleY(.5f + .5f * amount);
            return;
        }
        animate().cancel();
        setAlpha(1);
        round(u.dp(32) * Math.min(1, amount * 3));
        setScaleX(1 - .1f * amount);
        setScaleY(1 - .1f * amount);
        setTranslationX((left ? 1 : -1) * u.dp(20) * amount);
    }
    @Override public void cancel() {
        settle();
        u.fx.move(this, Motion.QUICK).translationX(0).scaleX(1).scaleY(1).setListener(u.fx.once(this, () -> round(0))).start();
    }
    private void settle() {
        if (card.getTranslationX() == 0) return;
        u.fx.move(card, Motion.SOFT).translationX(0).start();
        u.fx.move(past, Motion.EFFECT).alpha(0).start();
    }
    private void round(float value) {
        round = value;
        setClipToOutline(value > 0);
        invalidateOutline();
    }
}
