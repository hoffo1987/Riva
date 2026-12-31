package io.github.hoffo1987.riva;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

/** Asks GitHub which release of Riva is the latest. Only after a tap: nothing here ever runs by itself. */
final class Updates {
    enum Result { SAME, NEWER, NONE, OFFLINE, BUSY }
    interface Done { void onAnswer(Result result, String version, String page); }

    private static final Pattern REPOSITORY = Pattern.compile("https://github\\.com/([A-Za-z0-9-]{1,39}/[A-Za-z0-9._-]{1,100})/?");
    private static final Pattern VERSION = Pattern.compile("[vV]?([0-9]{1,5}(?:\\.[0-9]{1,5}){1,3})");
    private static final int LIMIT = 1024 * 1024;

    private Updates() {}

    static String installed(Context c) {
        try {
            String name = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (PackageManager.NameNotFoundException impossible) { return ""; /* It is this app. */ }
    }

    /** source is where the code of this build lives: a copy of Riva kept by someone else asks its own repository. */
    static void ask(Context context, String source, Done done) {
        String now = installed(context);
        new Thread(() -> {
            Result result;
            String[] found = new String[2];
            try {
                Matcher m = REPOSITORY.matcher(source);
                if (!m.matches()) result = Result.NONE;
                else {
                    int[] status = new int[1];
                    String text = load("https://api.github.com/repos/" + m.group(1) + "/releases/latest", status);
                    result = read(status[0], text, now, "https://github.com/" + m.group(1), found);
                }
            }
            // HttpsURLConnection reports some broken answers with unchecked exceptions.
            catch (IOException | RuntimeException offline) { result = Result.OFFLINE; }
            Result last = result;
            new Handler(Looper.getMainLooper()).post(() -> done.onAnswer(last, found[0], found[1]));
        }, "Riva-version").start();
    }

    /** found gets the version and the page of its release, built here: an address that comes with the answer is not opened. */
    static Result read(int status, String text, String now, String repository, String[] found) {
        // A private repository, or one with no release yet, says the same thing.
        if (status == 404) return Result.NONE;
        if (status != 200) return Result.BUSY;
        try {
            String tag = new JSONObject(text).getString("tag_name");
            Matcher latest = VERSION.matcher(tag), mine = Pattern.compile(VERSION.pattern() + ".*").matcher(now);
            if (!latest.matches() || !mine.matches()) return Result.BUSY;
            found[0] = latest.group(1);
            found[1] = repository + "/releases/tag/" + tag;
            return Core.compare(latest.group(1), mine.group(1)) > 0 ? Result.NEWER : Result.SAME;
        } catch (JSONException unexpected) { return Result.BUSY; }
    }

    private static String load(String url, int[] status) throws IOException {
        HttpsURLConnection http = (HttpsURLConnection) URI.create(url).toURL().openConnection();
        try {
            http.setInstanceFollowRedirects(false);
            http.setUseCaches(false);
            http.setConnectTimeout(12000);
            http.setReadTimeout(15000);
            // GitHub wants a name, and the name of the app is all it gets.
            http.setRequestProperty("User-Agent", "Riva");
            http.setRequestProperty("Accept", "application/vnd.github+json");
            status[0] = http.getResponseCode();
            if (status[0] != 200) return "";
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = http.getInputStream()) {
                byte[] buffer = new byte[16384];
                for (int n; (n = in.read(buffer)) != -1; ) {
                    if (out.size() + n > LIMIT) { status[0] = 0; return ""; }
                    out.write(buffer, 0, n);
                }
            }
            return out.toString(StandardCharsets.UTF_8.name());
        } finally { http.disconnect(); }
    }
}
