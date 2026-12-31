package io.github.hoffo1987.riva;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Stable positions survive partial retries and a fresh MediaStore query. */
final class Sequence {
    private static final Pattern NAME = Pattern.compile(
            "^((?:TikTok|Instagram|Facebook|X|Threads|Pinterest|Bluesky|Twitch|Imgur|LinkedIn|Tumblr|Dailymotion|Snapchat|Mastodon)" +
            "_\\d{8}_\\d{6}_\\d{3})_(\\d{3})of(\\d{3})\\.[a-zA-Z0-9]+$");
    final String group;
    final int index, count;

    private Sequence(String group, int index, int count) {
        this.group = group;
        this.index = index;
        this.count = count;
    }

    static String stamp() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(new Date());
    }

    static String suffix(String stamp, int index, int count) {
        if (count < 2) return stamp;
        if (count > 100 || index < 1 || index > count) throw new IllegalArgumentException();
        return String.format(Locale.ROOT, "%s_%03dof%03d", stamp, index, count);
    }

    static Sequence parse(String name) {
        if (name == null) return null;
        Matcher m = NAME.matcher(name);
        if (!m.matches()) return null;
        int n = Integer.parseInt(m.group(2)), total = Integer.parseInt(m.group(3));
        if (n <= 0 || total < 2 || total > 100 || n > total) return null;
        return new Sequence(m.group(1) + "_" + total, n, total);
    }

    String label() { return index + "/" + count; }

    /** Preserve date order between groups. Inside an album always follow the publisher. */
    static <T> void arrange(List<T> rows, Function<T, Sequence> lookup, boolean oldest) {
        LinkedHashMap<String, List<T>> groups = new LinkedHashMap<>();
        int singles = 0;
        for (T row : rows) {
            Sequence position = lookup.apply(row);
            String key = position == null ? "#" + (++singles) : position.group;
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }
        List<List<T>> ordered = new ArrayList<>(groups.values());
        if (oldest) Collections.reverse(ordered);
        rows.clear();
        for (List<T> group : ordered) {
            if (group.size() > 1)
                group.sort((a,b) -> Integer.compare(lookup.apply(a).index, lookup.apply(b).index));
            rows.addAll(group);
        }
    }
}
