package io.github.hoffo1987.riva;

import android.content.Context;

/** Where files go: Download/Riva, or a folder inside it for each author. Old files stay where they are. */
final class Folders {
    static final String PREFERENCE = "authorFolders", ROOT = "Download/Riva/";
    /** MediaStore condition for every file of Riva, in its folder or in the ones inside it. */
    static final String INSIDE = "relative_path LIKE '" + ROOT + "%'";

    private Folders() {}

    static String of(Context c, String author) {
        return c.getSharedPreferences("riva", 0).getBoolean(PREFERENCE, false) ? ROOT + name(author) : ROOT;
    }

    /** "name/", or nothing when no name can be made: those files stay in the main folder. */
    static String name(String author) {
        if (author == null) return "";
        // Letters of any script are welcome. Signs that a card, a computer or a hidden folder would refuse are not.
        String s = edges(author.replaceAll("[\\p{Cc}\\p{Cf}\\p{Co}\\p{Cs}]", "").replaceAll("[\\\\/:*?\"<>|\\s]+", " "));
        // A name on disk holds 255 bytes, and a character takes up to four.
        if (s.codePointCount(0, s.length()) > 60) s = edges(s.substring(0, s.offsetByCodePoints(0, 60)));
        return s.isEmpty() ? "" : s + "/";
    }
    private static String edges(String s) { return s.replaceAll("^[@.\\s]+|[.\\s]+$", ""); }

    /** As people read it: without the last slash. */
    static String shown(String path) {
        if (path == null || path.isEmpty()) path = ROOT;
        return path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }
}
