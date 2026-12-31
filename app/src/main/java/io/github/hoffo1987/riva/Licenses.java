package io.github.hoffo1987.riva;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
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
        new Guide.Page(a, R.string.licenses_title, 640, into -> {
            Ui u = a.ui;
            u.add(into, u.body(R.string.licenses_lead));
            u.gap(into, 24);
            List<Part> parts = parts(a);
            View[] rows = new View[parts.size()];
            for (int i = 0; i < rows.length; i++) {
                Part p = parts.get(i);
                rows[i] = u.setting(null, null, name(a, p.name), about(a, p), null, () -> show(a, p));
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

    // The list is in English, the language of the licenses. Names and terms stay as they are, the words around them do not.

    private static final String FONT = ", Modified Version with a 600 weight made from 400 and 700", WITHIN = "Software incorporated in Python, with ",
            OTHERS = " and others", FREE = "Public domain";
    private static String name(MainActivity a, String name) {
        return name.startsWith(WITHIN) ? a.getString(R.string.licenses_python, name.substring(WITHIN.length())) : name;
    }
    private static String terms(MainActivity a, String terms) {
        if (terms.equals("Several")) return a.getString(R.string.licenses_several);
        if (terms.endsWith(OTHERS)) return a.getString(R.string.licenses_others, terms.substring(0, terms.length() - OTHERS.length()));
        return terms.replace(FREE, a.getString(R.string.licenses_public));
    }
    /** Version and terms, on one line. */
    private static String about(MainActivity a, Part p) {
        String version = p.version;
        if (version.startsWith("in Python ")) version = a.getString(R.string.licenses_inside, version.substring(10));
        if (version.endsWith(FONT)) version = a.getString(R.string.licenses_font, version.substring(0, version.length() - FONT.length()));
        return version.isEmpty() ? terms(a, p.license) : a.getString(R.string.licenses_row, version, terms(a, p.license));
    }

    private static void show(MainActivity a, Part p) {
        Ui u = a.ui;
        String text;
        try { text = read(a, p.file); }
        catch (IOException absent) { a.snack(R.string.licenses_missing); return; }
        LinearLayout box = u.col();
        u.add(box, u.section(name(a, p.name)));
        u.gap(box, 8);
        u.add(box, u.body(about(a, p)));
        if (p.version.endsWith(FONT)) {
            u.gap(box, 12);
            u.add(box, u.text(R.string.licenses_font_more, 14, false, u.ink));
        }
        u.gap(box, 4);
        // One view for each block of text: a single one of forty thousand characters takes too long to lay out.
        for (String block : text.replaceAll("^\\s*\\n|\\s+$", "").split("\\n\\s*\\n")) {
            u.gap(box, 12);
            TextView t = u.text(flow(block), 12, false, u.ink);
            t.setTypeface(Typeface.MONOSPACE);
            t.setLineSpacing(0, 1.3f);
            t.setTextIsSelectable(true);
            u.add(box, t);
        }
        View site = p.url.isEmpty() ? null : u.button(R.string.licenses_site, false, () -> {
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(p.url))); }
            catch (ActivityNotFoundException none) { a.snack(R.string.settings_no_page); }
        });
        a.sheet(p.name, box, site, null);
    }

    /** These files are wrapped for a terminal. The words stay, the line ends that only cut a sentence go. Tables stay as they are. */
    private static String flow(String block) {
        for (String line : block.split("\n")) if (line.trim().matches(".*\\S {4,}\\S.*|.*\\|.*\\|.*")) return block;
        StringBuilder out = new StringBuilder();
        int last = 0;
        for (String raw : block.split("\n")) {
            String line = raw.trim();
            boolean joins = last > 48 && !line.matches("(?:[-*=•]|\\(?[0-9a-z]{1,3}[.)]) .*|[-=*]{4,}.*");
            if (out.length() > 0) out.append(joins ? ' ' : '\n');
            // A rule of eighty signs would break into a line and a stump.
            boolean rule = line.matches("[-=*]{4,}");
            out.append(rule && line.length() > 24 ? line.substring(0, 24) : line);
            last = rule ? 0 : line.length();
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
