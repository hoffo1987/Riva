package io.github.hoffo1987.riva;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.net.ssl.HttpsURLConnection;

/**
 * Session scoped to one anonymous TikTok share. The system and WebView cookie
 * stores are never read or modified. CookieManager applies domain, path,
 * expiry and secure rules, including on redirects within tiktok.com.
 */
final class Visit {
    private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER);

    /**
     * A page read in the in-app browser hands out files tied to that visit. Only the anonymous
     * chain token follows it here, never the cookies of a signed-in account.
     */
    static Visit from(String cookies) {
        Visit visit = new Visit();
        if (cookies != null) for (String part : cookies.split(";")) {
            String pair = part.trim();
            if (!pair.matches("tt_chain_token=[A-Za-z0-9+/=_%.-]{1,512}")) continue;
            try {
                visit.accept(URI.create(Links.TT), Collections.singletonMap("Set-Cookie",
                        Collections.singletonList(pair + "; Domain=.tiktok.com; Path=/; Secure")));
            } catch (IOException impossible) { return visit; }
        }
        return visit;
    }

    private boolean eligible(URI uri) {
        String host = uri.getHost();
        return host != null && (host.equals("tiktok.com") || host.endsWith(".tiktok.com"))
                && MediaStoreIO.allowed(uri.toString(), "TikTok");
    }

    void accept(URI uri, Map<String,List<String>> headers) throws IOException {
        if (eligible(uri)) cookies.put(uri, headers);
    }

    String header(URI uri) throws IOException {
        if (!eligible(uri)) return "";
        List<String> values = cookies.get(uri, Collections.emptyMap()).get("Cookie");
        return values == null ? "" : String.join("; ", values);
    }

    void apply(URI uri, HttpsURLConnection http) throws IOException {
        String value = header(uri);
        if (!value.isEmpty()) http.setRequestProperty("Cookie", value);
    }
}
