package io.github.hoffo1987.riva;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** The yt-dlp package inside the app, and its optional update asked for by the person. */
final class Core {
    interface Done { /** Main thread. */ void onCore(Result result, String version); }
    enum Result { CURRENT, READY, OFFLINE, REFUSED }

    /** The version in app/src/main/requirements.txt. */
    static final String BUNDLED = "2026.12.12";
    private static final String INDEX = "https://pypi.org/pypi/yt-dlp/json", FILES = "files.pythonhosted.org";
    private static final int MAX_INDEX = 8 * 1024 * 1024, MAX_WHEEL = 16 * 1024 * 1024, PYTHON = 12;
    private static final Pattern VERSION = Pattern.compile("20[0-9]{2}(?:\\.[0-9]{1,6}){2,3}");
    private static final Pattern NEEDS = Pattern.compile("\\s*>=\\s*3\\.([0-9]{1,2})(?:\\.[0-9]+)?\\s*");

    /** One wheel of the index that passed every check. */
    static final class Wheel {
        final String version, url, sha256;
        final long size;
        Wheel(String version, String url, String sha256, long size) {
            this.version = version; this.url = url; this.sha256 = sha256; this.size = size;
        }
    }

    private static final Object UPDATE = new Object();
    /** Version Python really loaded, null before prepare. */
    private static volatile String loaded;

    private Core() {}

    private static SharedPreferences state(Context c) { return c.getSharedPreferences("core", Context.MODE_PRIVATE); }
    private static File folder(Context c) { return new File(c.getFilesDir(), "core"); }
    private static File file(Context c, String version) { return new File(folder(c), "yt_dlp-" + version + ".zip"); }

    /** Version of a usable update, or null. */
    private static String chosen(Context c) {
        String version = state(c).getString("version", null);
        return version != null && VERSION.matcher(version).matches() && compare(version, BUNDLED) > 0 &&
                file(c, version).isFile() ? version : null;
    }

    /** Version in use, without starting Python. */
    static String version(Context c) {
        String now = loaded, next = now == null ? chosen(c) : null;
        return now != null ? now : next != null ? next : BUNDLED;
    }

    static boolean updated(Context c) { return chosen(c) != null; }

    /** The files of a running process stay until the next start, because Python reads them lazily. */
    static void reset(Context c) { state(c).edit().clear().apply(); }

    /** Starts Python with the right copy of yt-dlp. Worker thread, before any other call to Python. */
    static synchronized void prepare(Context context) {
        if (loaded != null) return;
        Context c = context.getApplicationContext();
        SharedPreferences unpacked = c.getSharedPreferences("python", Context.MODE_PRIVATE);
        File python = new File(c.getFilesDir(), "chaquopy");
        long installed = installed(c);
        if (!Python.isStarted()) {
            Unpacked.before(unpacked, c.getSharedPreferences("chaquopy", Context.MODE_PRIVATE), python, installed);
            Python.start(new AndroidPlatform(c));
        }
        SharedPreferences state = state(c);
        String version = chosen(c), refused = null;
        // A copy that ends the process during the self test would otherwise do it at every start.
        int tries = state.getInt("tries", 0);
        if (version != null && tries >= 2) refused = version;
        if (refused != null || (version != null && !intact(file(c, version), state.getString("sha256", "")))) version = null;
        String path = version == null ? "" : file(c, version).getAbsolutePath();
        if (version != null) state.edit().putInt("tries", tries + 1).commit();
        String got = "";
        try { got = Python.getInstance().getModule("riva_sites").callAttr("load", path).toString(); }
        catch (RuntimeException broken) { Log.w("RivaCore", "Update (" + broken.getClass().getSimpleName() + ")"); }
        if (version != null && got.isEmpty()) {
            refused = version;
            version = null;
        }
        if (version != null) state.edit().remove("tries").commit();
        else if (state.contains("version")) state.edit().clear().putString("refused", refused).commit();
        // Python shows 2027.01.05 where the index says 2027.1.5.
        loaded = VERSION.matcher(got).matches() ? got : BUNDLED;
        if (!got.isEmpty()) Unpacked.after(unpacked, python, installed);
        clean(c, version);
    }

    /** Changes with every install and update, also between two files of the same version. */
    private static long installed(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime; }
        catch (PackageManager.NameNotFoundException impossible) { return 0; /* It is this app. */ }
    }

    private static void clean(Context c, String keep) {
        File[] old = folder(c).listFiles();
        if (old != null) for (File f : old)
            if (!f.getName().endsWith(".part") && (keep == null || !f.equals(file(c, keep)))) f.delete();
    }

    private static boolean intact(File file, String sha256) {
        // Code that this process could still change must not be loaded.
        if (file.canWrite() || file.length() > MAX_WHEEL) return false;
        try (InputStream in = new FileInputStream(file)) { return sha256.equals(copy(in, null, MAX_WHEEL)); }
        catch (IOException unreadable) { return false; }
    }

    /** Only after an explicit tap. READY means the new version is used from the next start. */
    static void update(Context context, Done done) {
        Context c = context.getApplicationContext();
        new Thread(() -> {
            Result result;
            String version = version(c);
            try {
                synchronized (UPDATE) {
                    // What the next start would use. After a reset that is older than the version in use.
                    String next = chosen(c), current = next == null ? BUNDLED : next;
                    Wheel wheel = pick(new JSONObject(index()), current);
                    if (wheel != null) {
                        // It already failed the self test here. READY would be a promise the next start breaks.
                        if (wheel.version.equals(state(c).getString("refused", null))) throw new Refused("self test");
                        save(c, wheel);
                        current = wheel.version;
                    }
                    if (compare(current, version) == 0) result = Result.CURRENT;
                    else {
                        version = current;
                        result = Result.READY;
                    }
                }
            } catch (Refused | JSONException refused) { result = Result.REFUSED; }
            // HttpsURLConnection reports some broken answers with unchecked exceptions.
            catch (IOException | RuntimeException offline) { result = Result.OFFLINE; }
            Result last = result;
            String shown = version;
            new Handler(Looper.getMainLooper()).post(() -> done.onCore(last, shown));
        }, "Riva-core").start();
    }

    private static final class Refused extends IOException {
        Refused(String step) { super(step); }
    }

    /** The pure wheel of the latest release when it is newer and runs on this Python. null when there is nothing newer. */
    static Wheel pick(JSONObject index, String current) throws IOException, JSONException {
        JSONObject info = index.getJSONObject("info");
        String version = info.getString("version");
        if (!"yt-dlp".equals(info.getString("name")) || !VERSION.matcher(version).matches()) throw new Refused("version");
        if (compare(version, current) <= 0) return null;
        if (info.optBoolean("yanked")) throw new Refused("yanked");
        String name = "yt_dlp-" + version + "-py3-none-any.whl";
        JSONArray urls = index.getJSONArray("urls");
        for (int i = 0; i < urls.length(); i++) {
            JSONObject file = urls.getJSONObject(i);
            if (!"bdist_wheel".equals(file.optString("packagetype")) || !name.equals(file.optString("filename"))) continue;
            Matcher needs = NEEDS.matcher(file.optString("requires_python"));
            String url = file.getString("url"), sha256 = file.getJSONObject("digests").getString("sha256");
            long size = file.getLong("size");
            URI address = Sites.plain(url);
            if (file.optBoolean("yanked") || !needs.matches() || Integer.parseInt(needs.group(1)) > PYTHON ||
                    size <= 0 || size > MAX_WHEEL || !sha256.matches("[0-9a-f]{64}") || address == null ||
                    !FILES.equals(address.getHost()) || !address.getPath().endsWith("/" + name)) throw new Refused("wheel");
            return new Wheel(version, url, sha256, size);
        }
        throw new Refused("wheel");
    }

    /** Dates with an optional fourth number. 2027.01.05 and 2027.1.5 are equal. */
    static int compare(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int order = Integer.compare(i < x.length ? Integer.parseInt(x[i]) : 0, i < y.length ? Integer.parseInt(y[i]) : 0);
            if (order != 0) return order;
        }
        return 0;
    }

    private static String index() throws IOException {
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        load(INDEX, text, MAX_INDEX);
        return text.toString(StandardCharsets.UTF_8.name());
    }

    private static void save(Context c, Wheel wheel) throws IOException {
        File folder = folder(c), part = new File(folder, "download.part"), dest = file(c, wheel.version);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new Refused("folder");
        try {
            String sha256;
            part.delete();
            try (FileOutputStream out = new FileOutputStream(part)) {
                sha256 = load(wheel.url, out, MAX_WHEEL);
                out.getFD().sync();
            }
            if (part.length() != wheel.size || !wheel.sha256.equals(sha256)) throw new Refused("digest");
            synchronized (Core.class) {
                if (!part.setReadOnly() || part.canWrite() || !part.renameTo(dest)) throw new Refused("file");
                state(c).edit().clear().putString("version", wheel.version).putString("sha256", sha256).commit();
            }
        } finally { part.delete(); }
    }

    /** SHA-256 of what was read. Redirects are not expected from either host and not followed. */
    private static String load(String url, OutputStream out, int limit) throws IOException {
        HttpsURLConnection http = (HttpsURLConnection) URI.create(url).toURL().openConnection();
        try {
            http.setInstanceFollowRedirects(false);
            http.setUseCaches(false);
            http.setConnectTimeout(12000);
            http.setReadTimeout(15000);
            http.setRequestProperty("User-Agent", PublicPost.AGENT);
            http.setRequestProperty("Accept-Encoding", "identity");
            int status = http.getResponseCode();
            if (status >= 500) throw new IOException("status");
            if (status != 200 || http.getContentLengthLong() > limit) throw new Refused("status");
            try (InputStream in = http.getInputStream()) { return copy(in, out, limit); }
        } finally { http.disconnect(); }
    }

    private static String copy(InputStream in, OutputStream out, int limit) throws IOException {
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new IOException(impossible); }
        byte[] buffer = new byte[65536];
        long total = 0;
        for (int n; (n = in.read(buffer)) != -1; ) {
            if ((total += n) > limit) throw new Refused("size");
            digest.update(buffer, 0, n);
            if (out != null) out.write(buffer, 0, n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format("%02x", b));
        return hex.toString();
    }
}
