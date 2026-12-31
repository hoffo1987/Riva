package io.github.hoffo1987.riva;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Everything inside Riva that somebody else wrote, with its own terms. */
final class Licenses {
    private static final class Part {
        final String name, version, license, file, url;
        Part(String name, String version, String license, String file, String url) {
            this.name = name; this.version = version; this.license = license; this.file = file; this.url = url;
        }
    }

    private Licenses() {}

    static void open(MainActivity a) {
        new Guide.Page(a, R.string.licenses_title, into -> {
            Ui u = a.ui;
            u.add(into, u.text(R.string.licenses_lead, 14.5f, false, u.muted));
            u.gap(into, 20);
            List<Part> parts = parts(a);
            View[] rows = new View[parts.size()];
            for (int i = 0; i < rows.length; i++) {
                Part p = parts.get(i);
                rows[i] = u.setting(null, null, p.name, p.version.isEmpty() ? p.license : a.getString(R.string.licenses_row, p.version, p.license),
                        null, () -> show(a, p));
                u.pad(rows[i], 20, 12, 18, 12);
                rows[i].setMinimumHeight(u.dp(64));
            }
            u.add(into, u.group(rows));
        }).open();
    }

    private static List<Part> parts(MainActivity a) {
        List<Part> all = new ArrayList<>();
        try {
            JSONArray list = new JSONArray(read(a, "licenses/index.json"));
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.getJSONObject(i);
                all.add(new Part(o.getString("name"), o.optString("version"), o.optString("license", o.optString("licence")),
                        o.getString("file"), o.optString("url")));
            }
        } catch (IOException | JSONException absent) {
            all.clear();
            all.add(new Part("yt-dlp", "", "Unlicense", "yt-dlp-LICENSE.txt", "https://github.com/yt-dlp/yt-dlp"));
            all.add(new Part("DM Sans", "", "OFL-1.1", "OFL.txt", "https://github.com/googlefonts/dm-fonts"));
        }
        return all;
    }

    private static void show(MainActivity a, Part p) {
        Ui u = a.ui;
        String text;
        try { text = read(a, p.file); }
        catch (IOException absent) { a.snack(R.string.licenses_missing); return; }
        LinearLayout box = u.col();
        u.add(box, u.title(p.name, 22));
        u.gap(box, 5);
        u.add(box, u.text(p.license, 14, false, u.muted));
        // One view for each block of text: a single one of forty thousand characters takes too long to lay out.
        for (String block : text.trim().split("\\n\\s*\\n")) {
            u.gap(box, 13);
            TextView t = u.text(flow(block), 14, false, u.ink);
            t.setTextIsSelectable(true);
            u.add(box, t);
        }
        View site = p.url.isEmpty() ? null : u.button(R.string.licenses_site, false, () -> {
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(p.url))); }
            catch (ActivityNotFoundException none) { a.snack(R.string.settings_no_page); }
        });
        a.sheet(p.name, box, site, null);
    }

    /** These files are wrapped for a terminal. The words stay, the line ends that only cut a sentence go. */
    private static String flow(String block) {
        StringBuilder out = new StringBuilder();
        int last = 0;
        for (String raw : block.split("\n")) {
            String line = raw.trim();
            boolean table = line.contains("    ");
            boolean joins = last > 48 && !table && !line.matches("(?:[-*=•]|\\(?[0-9a-z]{1,3}[.)]) .*|[-=*]{4,}.*");
            if (out.length() > 0) out.append(joins ? ' ' : '\n');
            out.append(line);
            last = table || line.matches("[-=*]{4,}") ? 0 : line.length();
        }
        return out.toString();
    }

    private static String read(MainActivity a, String asset) throws IOException {
        try (InputStream in = a.getAssets().open(asset); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) != -1; ) bytes.write(buf, 0, n);
            return bytes.toString("UTF-8").replace("\r", "");
        }
    }
}
