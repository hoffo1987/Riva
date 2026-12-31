package io.github.hoffo1987.riva;

import android.content.Context;
import android.util.Log;

import com.chaquo.python.Python;

import org.json.JSONArray;
import org.json.JSONObject;

/** A second opinion on formats of equal measure. Never accepts raw links from intents. */
final class YtFormats implements InstagramLookup.Formats {
    YtFormats(Context app) {}

    @Override public JSONArray rank(JSONObject item) throws Exception {
        // The Java ranking measures the same files. It is not worth starting Python for this, and
        // starting it here would fix the bundled yt-dlp for the whole session.
        if (!Python.isStarted()) return null;
        try {
            String result = Python.getInstance().getModule("riva_formats").callAttr("rank", item.toString()).toString();
            JSONArray indices = new JSONArray(result);
            Log.i("RivaFormats", "yt-dlp: " + indices.length() + " formats");
            return indices;
        } catch (Exception | LinkageError unavailable) {
            // No exception text: Python tracebacks could contain the post or CDN URLs.
            Log.w("RivaFormats", "Native ranking (" + unavailable.getClass().getSimpleName() + ")");
            return null;
        }
    }
}
