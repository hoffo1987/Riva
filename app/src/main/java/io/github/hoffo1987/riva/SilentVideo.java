package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONObject;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import java.io.StringReader;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/** Metadata only. Accept standalone, explicitly video-only files in static, single-period MPDs. */
final class SilentVideo {
    private static final String DASH = "urn:mpeg:dash:schema:mpd:2011";
    private static final Pattern CODEC = Pattern.compile(
            "(?i)(?:avc[13](?:\\.[0-9a-f]{6})?|(?:hvc1|hev1)(?:\\.[abc]?[0-9]{1,3}\\.[0-9a-f]{1,8}" +
            "\\.[lh][0-9]{1,3}(?:\\.[0-9a-f]{1,2}){0,6})?|av01(?:\\.[0-2]\\.[0-9]{2}[mh]" +
            "\\.(?:08|10|12)(?:\\.[0-9]{1,3}){0,6})?|vp9|vp09(?:\\.[0-9]{2}){0,8})");
    private static final Pattern RANGE = Pattern.compile("[0-9]{1,19}-[0-9]{1,19}");
    private static final Pattern PART = Pattern.compile(
            "(?i)(?:^|&)(?:bytestart|byteend|range|startbyte|endbyte)=|=audio/");
    private SilentVideo() {}

    static JSONArray parse(String xml) {
        return parse(xml, null);
    }

    static JSONArray parse(String xml, String extra) {
        Map<URI, Variant> variants = variants(xml);
        Map<URI, Variant> enhanced = variants(extra);
        if (variants == null) variants = enhanced;
        else if (enhanced != null) enhanced.forEach(variants::putIfAbsent);
        if (variants == null) return null;
        try {
            return rank(new ArrayList<>(variants.values()));
        } catch (org.json.JSONException malformed) {
            return null;
        }
    }

    private static Map<URI,Variant> variants(String xml) {
        if (xml == null || xml.length() > 1024 * 1024 || xml.contains("<!") || xml.indexOf('\0') >= 0)
            return null;
        try {
            if (xml.startsWith("\ufeff")) xml = xml.substring(1);
            if (xml.indexOf("<?", xml.startsWith("<?xml ") ? 5 : 0) >= 0) return null;
            int tags = 0;
            for (int i = 0; i < xml.length(); i++) if (xml.charAt(i) == '<' && ++tags > 4096) return null;
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setValidating(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> { throw new SAXException("External entity"); });
            builder.setErrorHandler(new DefaultHandler());
            Element mpd = builder.parse(new InputSource(new StringReader(xml))).getDocumentElement();
            if (!"MPD".equals(mpd.getLocalName()) || !DASH.equals(mpd.getNamespaceURI()) ||
                    !"static".equals(mpd.getAttribute("type"))) return null;
            Element period = only(mpd, "Period");
            Map<URI, Variant> variants = new HashMap<>();
            Set<String> audioPaths = new HashSet<>();
            for (Element set : children(period, "AdaptationSet")) {
                String type = set.getAttribute("contentType");
                boolean video = "video".equals(type);
                if (!video && !"audio".equals(type)) return null;
                if (video && !videoOnly(set)) return null;
                List<Element> reps = children(set, "Representation", video ? "Role" : "AudioChannelConfiguration",
                        "SupplementalProperty");
                for (Element rep : reps) {
                    if (!"Representation".equals(rep.getLocalName())) {
                        if ("SupplementalProperty".equals(rep.getLocalName()) &&
                                (!video || !"urn:mpeg:mpegB:cicp:TransferCharacteristics".equals(rep.getAttribute("schemeIdUri"))
                                        || !rep.getAttribute("value").matches("[0-9]{1,3}"))) return null;
                        children(rep);
                        continue;
                    }
                    Element base = null, segment = null;
                    for (Element e : children(rep, "BaseURL", "SegmentBase",
                            video ? "Role" : "AudioChannelConfiguration")) {
                        switch (e.getLocalName()) {
                            case "BaseURL":
                                if (base != null) return null;
                                base = e;
                                break;
                            case "SegmentBase":
                                if (segment != null) return null;
                                segment = e;
                                break;
                            default: children(e);
                        }
                    }
                    if (base == null || base.hasAttribute("byteRange")) return null;
                    children(base);
                    String url = base.getTextContent().trim();
                    if (!MediaStoreIO.allowed(url, "Instagram")) return null;
                    URI uri = URI.create(url);
                    String host = uri.getHost().toLowerCase(Locale.ROOT);
                    if (!(domain(host, "cdninstagram.com") || domain(host, "fbcdn.net")) ||
                            uri.getFragment() != null || uri.getRawPath().isEmpty()) return null;
                    if (segment != null) checkSegment(segment);
                    if (!video) {
                        // Never select audio. Detect the same file even with different URL signatures.
                        audioPaths.add(path(uri));
                        continue;
                    }
                    String path = uri.getPath().toLowerCase(Locale.ROOT);
                    if (segment == null || !videoOnly(rep) || !"video/mp4".equals(rep.getAttribute("mimeType")) ||
                            !CODEC.matcher(rep.getAttribute("codecs")).matches() ||
                            !path.endsWith(".mp4") || path.endsWith("/audio.mp4") || path.contains("/audio/") ||
                            (uri.getQuery() != null && PART.matcher(uri.getQuery()).find())) return null;
                    Variant variant = new Variant(rep, url);
                    if (variants.put(uri, variant) != null) return null;
                }
            }
            if (variants.isEmpty()) return null;
            for (URI url : variants.keySet()) if (audioPaths.contains(path(url))) return null;
            return variants;
        } catch (Exception malformed) {
            return null;
        }
    }

    private static JSONArray rank(List<Variant> ranked) throws org.json.JSONException {
        ranked.sort(Comparator.comparingLong((Variant v) -> (long) v.width * v.height)
                .thenComparingLong(v -> VideoQuality.rateClass(v.fps)).thenComparingLong(v -> v.bandwidth).reversed()
                .thenComparing(v -> v.url));
        Variant best = ranked.get(0);
        JSONArray urls = new JSONArray(), pictures = new JSONArray();
        for (int i = 0; i < Math.min(ranked.size(), MediaStoreIO.IG_VIDEO_LIMIT); i++) {
            Variant v = ranked.get(i);
            urls.put(v.url);
            pictures.put(new JSONObject().put("url", v.url).put("width", v.width).put("height", v.height)
                    .put("fps", v.fps).put("bandwidth", v.bandwidth));
        }
        return new JSONArray().put(new JSONObject().put("url", best.url).put("urls", urls)
                .put("kind", "video").put("silent", true).put("visible", true).put("pictures", pictures)
                .put("width", best.width).put("height", best.height));
    }

    private static boolean domain(String host, String suffix) {
        return host.equals(suffix) || host.endsWith("." + suffix);
    }

    private static String path(URI uri) {
        return uri.getHost().toLowerCase(Locale.ROOT) + uri.normalize().getPath();
    }

    private static boolean videoOnly(Element e) {
        return (!e.hasAttribute("contentType") || "video".equals(e.getAttribute("contentType"))) &&
                (!e.hasAttribute("mimeType") || "video/mp4".equals(e.getAttribute("mimeType"))) &&
                (!e.hasAttribute("codecs") || CODEC.matcher(e.getAttribute("codecs")).matches()) &&
                !e.hasAttribute("audioSamplingRate") && !e.hasAttribute("audioChannels") &&
                !e.hasAttribute("dependencyId") && !e.hasAttribute("associationId");
    }

    private static void checkSegment(Element segment) {
        Element init = only(segment, "Initialization");
        children(init);
        String range = init.getAttribute("range");
        if (init.hasAttribute("sourceURL") || !RANGE.matcher(range).matches() || !range.startsWith("0-"))
            throw new IllegalArgumentException();
        long end = Long.parseLong(range.substring(2));
        if (end <= 0) throw new IllegalArgumentException();
        if (segment.hasAttribute("indexRange")) {
            String index = segment.getAttribute("indexRange");
            if (!RANGE.matcher(index).matches()) throw new IllegalArgumentException();
            int split = index.indexOf('-');
            long first = Long.parseLong(index.substring(0, split));
            if (first <= end || first > Long.parseLong(index.substring(split + 1)))
                throw new IllegalArgumentException();
        }
    }

    private static Element only(Element parent, String name) {
        List<Element> elements = children(parent, name);
        if (elements.size() != 1) throw new IllegalArgumentException();
        return elements.get(0);
    }

    /** A closed element vocabulary also excludes protection, external references and segment lists. */
    private static List<Element> children(Element parent, String... allowed) {
        if (parent.hasAttributeNS("http://www.w3.org/1999/xlink", "href") ||
                parent.hasAttributeNS("http://www.w3.org/XML/1998/namespace", "base"))
            throw new IllegalArgumentException();
        for (int i = 0; i < parent.getAttributes().getLength(); i++) {
            Node attr = parent.getAttributes().item(i);
            if ("default_KID".equalsIgnoreCase(attr.getLocalName()) ||
                    "urn:mpeg:cenc:2013".equals(attr.getNamespaceURI()) ||
                    "ContentProtection".equalsIgnoreCase(attr.getLocalName())) throw new IllegalArgumentException();
        }
        List<Element> result = new ArrayList<>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeType() == Node.TEXT_NODE &&
                    ("BaseURL".equals(parent.getLocalName()) || node.getNodeValue().trim().isEmpty())) continue;
            if (!(node instanceof Element) || !DASH.equals(node.getNamespaceURI()))
                throw new IllegalArgumentException();
            boolean accepted = false;
            for (String name : allowed) if (name.equals(node.getLocalName())) accepted = true;
            if (!accepted) throw new IllegalArgumentException();
            result.add((Element) node);
        }
        return result;
    }

    private static final class Variant {
        final String url;
        final int width, height;
        final double fps;
        final long bandwidth;

        Variant(Element rep, String url) {
            this.url = url;
            width = Integer.parseInt(rep.getAttribute("width"));
            height = Integer.parseInt(rep.getAttribute("height"));
            bandwidth = Long.parseLong(rep.getAttribute("bandwidth"));
            String rate = rep.getAttribute("frameRate");
            if (!rate.matches("[0-9]{1,10}(?:[./][0-9]{1,10})?")) throw new IllegalArgumentException();
            int slash = rate.indexOf('/');
            fps = slash < 0 ? Double.parseDouble(rate) :
                    Double.parseDouble(rate.substring(0, slash)) / Double.parseDouble(rate.substring(slash + 1));
            if (width <= 0 || height <= 0 || bandwidth <= 0 || !Double.isFinite(fps) || fps <= 0)
                throw new IllegalArgumentException();
        }
    }
}
