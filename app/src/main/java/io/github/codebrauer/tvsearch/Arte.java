package io.github.codebrauer.tvsearch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/**
 * The search of ARTE's website. The TV app opens the page of a title, but shows an empty page for a search link.
 * The address is not documented and can change at any time.
 */
final class Arte {
    private static final String API = "https://api.arte.tv/api/emac/v4/%s/web/pages/SEARCH/?query=%s";
    private static final Set<String> LANGUAGES = Set.of("de", "fr", "en", "es", "pl", "it");
    private static final String DEFAULT_LANGUAGE = "en";
    /** ARTE's shop is in the results too, but its pages do not open in the app. */
    private static final String PAGE_PREFIX = "https://www.arte.tv/";
    /** Between a title and the addition only some catalogues have: "Life on Mars - Gefangen in den 70ern". */
    private static final String ADDITION = " - ";

    private Arte() {
    }

    /** The page of the title with this name, or null. Blocks: call it off the main thread. */
    static String titlePage(String name) throws IOException {
        return page(search(name), name, false);
    }

    /** As {@link #titlePage}, but takes ARTE's first result when no name fits. */
    static String bestMatch(String text) throws IOException {
        return page(search(text), text, true);
    }

    private static JSONObject search(String text) throws IOException {
        String language = Locale.getDefault().getLanguage();
        if (!LANGUAGES.contains(language)) language = DEFAULT_LANGUAGE;
        return Http.getJson(String.format(API, language, Http.encode(text)), null);
    }

    static String page(JSONObject answer, String name, boolean orFirst) {
        String first = null;
        String similar = null;
        JSONArray zones = answer.optJSONArray("zones");
        for (int i = 0; zones != null && i < zones.length(); i++) {
            JSONObject content = zones.optJSONObject(i).optJSONObject("content");
            JSONArray results = content == null ? null : content.optJSONArray("data");
            for (int j = 0; results != null && j < results.length(); j++) {
                JSONObject result = results.optJSONObject(j);
                String url = result.optString("url");
                String title = result.optString("title");
                if (!url.startsWith(PAGE_PREFIX)) continue;
                if (simple(title).equals(simple(name))) return url;
                if (similar == null && differOnlyByAddition(title, name)) similar = url;
                if (first == null) first = url;
            }
        }
        return similar == null && orFirst ? first : similar;
    }

    private static boolean differOnlyByAddition(String title, String name) {
        return simple(title.split(ADDITION, 2)[0]).equals(simple(name))
                || simple(name.split(ADDITION, 2)[0]).equals(simple(title));
    }

    /** Letters and digits only, without accents. */
    private static String simple(String title) {
        return Normalizer.normalize(title, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
