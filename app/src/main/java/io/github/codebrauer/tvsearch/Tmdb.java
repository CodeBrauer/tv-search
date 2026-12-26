package io.github.codebrauer.tvsearch;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Titles and where they are included, from TMDB. Its availability data comes from JustWatch. */
final class Tmdb {
    private static final String API = "https://api.themoviedb.org/3/";
    private static final String POSTERS = "https://image.tmdb.org/t/p/w342";
    private static final int MAX_RESULTS = 8;
    private static final int MAX_GENRES = 2;
    private static final String FILM = "movie";
    private static final String SHOW = "tv";
    /** The offers without an extra charge. The others are "rent" and "buy". */
    private static final List<String> NO_EXTRA_COST = List.of("flatrate", "free", "ads");

    /** A search result: enough to ask for the title's details. */
    record Match(String type, int id) {
    }

    private final ExecutorService details = Executors.newFixedThreadPool(MAX_RESULTS);
    private final String token;
    private final String language;
    private final String country;

    Tmdb(String token, String language, String country) {
        this.token = token;
        this.language = language;
        this.country = country;
    }

    /** As TMDB knows it: "he" instead of Java's old "iw", and no script or other additions. */
    static String language(Locale locale) {
        return new Locale(locale.getLanguage(), locale.getCountry()).toLanguageTag();
    }

    /** The first candidate that is a country code. A time zone without a country has the region "001". */
    static String country(String... candidates) {
        for (String candidate : candidates) {
            if (candidate.matches("[A-Z]{2}")) return candidate;
        }
        throw new IllegalArgumentException("No country code");
    }

    /** Apps are limited to {@code installed}. Blocks: call it off the main thread. */
    List<Title> search(String query, Set<StreamingApp> installed) throws IOException, InterruptedException {
        String locale = "language=" + language;
        List<Future<Title>> answers = new ArrayList<>();
        try {
            JSONObject found = Http.getJson(API + "search/multi?" + locale + "&query=" + Http.encode(query), token);
            for (Match match : matches(found)) {
                String url = API + match.type() + "/" + match.id() + "?" + locale
                        + "&append_to_response=watch/providers,external_ids";
                answers.add(details.submit(() -> title(match, Http.getJson(url, token), country, installed)));
            }
            List<Title> titles = new ArrayList<>();
            ExecutionException failure = null;
            for (Future<Title> answer : answers) {
                try {
                    titles.add(answer.get());
                } catch (ExecutionException e) {
                    failure = e;
                }
            }
            // One title without details is left out. None at all is a failed search.
            if (titles.isEmpty() && failure != null) throw failure;
            return titles;
        } catch (JSONException e) {
            throw new IOException("Unexpected answer from TMDB", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException cause) throw cause;
            throw new IOException("Unexpected answer from TMDB", e.getCause());
        }
    }

    void close() {
        details.shutdownNow();
    }

    static List<Match> matches(JSONObject found) throws JSONException {
        JSONArray results = found.getJSONArray("results");
        List<Match> matches = new ArrayList<>();
        for (int i = 0; i < results.length() && matches.size() < MAX_RESULTS; i++) {
            JSONObject result = results.getJSONObject(i);
            String type = result.optString("media_type");
            // The rest are people.
            if (type.equals(FILM) || type.equals(SHOW)) matches.add(new Match(type, result.getInt("id")));
        }
        return matches;
    }

    static Title title(Match match, JSONObject json, String country, Set<StreamingApp> installed)
            throws JSONException {
        boolean isShow = match.type().equals(SHOW);
        String poster = text(json, "poster_path");
        double rating = json.optDouble("vote_average", 0);
        JSONObject ids = json.getJSONObject("external_ids");
        return new Title(
                json.getString(isShow ? "name" : "title"),
                isShow,
                facts(json, isShow),
                poster == null ? null : POSTERS + poster,
                rating > 0 ? rating : null,
                text(ids, "imdb_id"),
                text(ids, "wikidata_id"),
                apps(json.getJSONObject("watch/providers").getJSONObject("results").optJSONObject(country),
                        installed));
    }

    private static Title.Facts facts(JSONObject json, boolean isShow) throws JSONException {
        List<String> genres = new ArrayList<>();
        JSONArray list = json.optJSONArray("genres");
        for (int i = 0; list != null && i < list.length() && genres.size() < MAX_GENRES; i++) {
            genres.add(list.getJSONObject(i).getString("name"));
        }
        if (!isShow) {
            return new Title.Facts(year(json, "release_date"), null, false, positive(json, "runtime"), null, genres);
        }
        return new Title.Facts(year(json, "first_air_date"), year(json, "last_air_date"),
                json.optBoolean("in_production"), null, positive(json, "number_of_seasons"), genres);
    }

    private static String year(JSONObject json, String key) {
        String date = text(json, key);
        return date == null ? null : date.split("-")[0];
    }

    private static Integer positive(JSONObject json, String key) {
        int value = json.optInt(key);
        return value > 0 ? value : null;
    }

    private static Set<StreamingApp> apps(JSONObject offers, Set<StreamingApp> installed) throws JSONException {
        Set<Integer> providers = new HashSet<>();
        for (String kind : NO_EXTRA_COST) {
            JSONArray list = offers == null ? null : offers.optJSONArray(kind);
            for (int i = 0; list != null && i < list.length(); i++) {
                providers.add(list.getJSONObject(i).getInt("provider_id"));
            }
        }
        Set<StreamingApp> apps = EnumSet.noneOf(StreamingApp.class);
        for (StreamingApp app : installed) {
            for (int provider : app.tmdbProviders) {
                if (providers.contains(provider)) apps.add(app);
            }
        }
        return apps;
    }

    /** Null for a missing, null or empty value: TMDB uses all three. */
    private static String text(JSONObject json, String key) {
        String value = json.isNull(key) ? "" : json.optString(key);
        return value.isEmpty() ? null : value;
    }
}
