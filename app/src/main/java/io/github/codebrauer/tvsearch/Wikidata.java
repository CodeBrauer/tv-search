package io.github.codebrauer.tvsearch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The ids streaming services use for a title. TMDB only says which service has it. */
final class Wikidata {
    private static final String API = "https://www.wikidata.org/w/api.php?action=wbgetclaims&format=json";

    private Wikidata() {
    }

    /** The address to open for a title in an app, or null for the app itself. Blocks: call it off the main thread. */
    static String link(StreamingApp app, Title title) throws IOException {
        if (app == StreamingApp.ARTE) return Arte.titlePage(title.name());
        String property = app.wikidataProperty(title.isShow());
        String page = null;
        if (property != null && title.wikidataId() != null) {
            String url = API + "&entity=" + Http.encode(title.wikidataId()) + "&property=" + property;
            page = app.titleUrl(title.isShow(), values(Http.getJson(url, null), property));
        }
        if (page != null) return page;
        return app.canSearch() ? app.searchUrl(title.name()) : app.searchScreen();
    }

    static List<String> values(JSONObject json, String property) {
        List<String> values = new ArrayList<>();
        JSONObject claims = json.optJSONObject("claims");
        JSONArray list = claims == null ? null : claims.optJSONArray(property);
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject value = list.optJSONObject(i).optJSONObject("mainsnak");
            value = value == null ? null : value.optJSONObject("datavalue");
            if (value != null) values.add(value.optString("value"));
        }
        return values;
    }
}
