package io.github.codebrauer.tvsearch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** IMDb and Rotten Tomatoes scores. The free key allows 1,000 requests a day, so answers are kept. */
final class Omdb {
    private static final String API = "https://www.omdbapi.com/";
    private static final String TOMATOES = "Rotten Tomatoes";

    /** Null where there is no score, which is common for Rotten Tomatoes on series. */
    record Scores(Double imdb, Integer tomatoes) {
    }

    private final Map<String, Scores> known = new ConcurrentHashMap<>();
    private final String key;

    Omdb(String key) {
        this.key = key;
    }

    /** Blocks: call it off the main thread. */
    Scores scores(String imdbId) throws IOException {
        Scores scores = known.get(imdbId);
        if (scores == null) {
            scores = parse(Http.getJson(API + "?i=" + Http.encode(imdbId) + "&apikey=" + Http.encode(key), null));
            known.put(imdbId, scores);
        }
        return scores;
    }

    static Scores parse(JSONObject json) {
        Integer tomatoes = null;
        JSONArray ratings = json.optJSONArray("Ratings");
        for (int i = 0; ratings != null && i < ratings.length(); i++) {
            JSONObject rating = ratings.optJSONObject(i);
            if (rating == null || !TOMATOES.equals(rating.optString("Source"))) continue;
            Double percent = number(rating.optString("Value").replace("%", ""));
            if (percent != null) tomatoes = (int) Math.round(percent);
        }
        return new Scores(number(json.optString("imdbRating")), tomatoes);
    }

    /** Null for "N/A". */
    private static Double number(String text) {
        try {
            return Double.valueOf(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
