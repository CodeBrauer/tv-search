package io.github.codebrauer.tvsearch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class TmdbTest {
    private static final Set<StreamingApp> ALL = EnumSet.allOf(StreamingApp.class);
    private static final Tmdb.Match FILM = new Tmdb.Match("movie", 1);
    private static final Tmdb.Match SHOW = new Tmdb.Match("tv", 2);

    private static JSONObject film(String offers) throws JSONException {
        return new JSONObject("""
                {"title": "Dune", "release_date": "2021-09-15", "poster_path": "/dune.jpg", "vote_average": 7.8,
                 "runtime": 155, "genres": [{"name": "Science Fiction"}, {"name": "Abenteuer"}, {"name": "Drama"}],
                 "external_ids": {"imdb_id": "tt1160419", "wikidata_id": "Q60834962"},
                 "watch/providers": {"results": {"DE": %s, "US": {"flatrate": [{"provider_id": 337}]}}}}
                """.formatted(offers));
    }

    @Test
    public void skipsPeopleInSearchResults() throws JSONException {
        List<Tmdb.Match> matches = Tmdb.matches(new JSONObject("""
                {"results": [{"media_type": "person", "id": 9}, {"media_type": "tv", "id": 2},
                 {"media_type": "movie", "id": 1}]}"""));
        assertEquals(List.of(SHOW, FILM), matches);
    }

    @Test
    public void readsFilm() throws JSONException {
        Title title = Tmdb.title(FILM, film("{\"flatrate\": [{\"provider_id\": 8}]}"), "DE", ALL);
        assertEquals(new Title("Dune", false,
                new Title.Facts("2021", null, false, 155, null, List.of("Science Fiction", "Abenteuer")), "https://image.tmdb.org/t/p/w342/dune.jpg", 7.8, "tt1160419",
                "Q60834962", EnumSet.of(StreamingApp.NETFLIX)), title);
    }

    @Test
    public void toleratesUnknownFacts() throws JSONException {
        Title title = Tmdb.title(SHOW, new JSONObject("""
                {"name": "New", "first_air_date": "", "poster_path": null, "vote_average": 0,
                 "external_ids": {"imdb_id": null}, "watch/providers": {"results": {}}}"""), "DE", ALL);
        assertEquals(new Title("New", true, new Title.Facts(null, null, false, null, null, List.of()), null, null,
                null, null, Set.of()), title);
    }

    @Test
    public void readsYearsAndSeasonsOfSeries() throws JSONException {
        Title title = Tmdb.title(SHOW, new JSONObject("""
                {"name": "The Last of Us", "first_air_date": "2023-01-15", "last_air_date": "2025-05-25",
                 "in_production": true, "number_of_seasons": 2, "episode_run_time": [],
                 "external_ids": {}, "watch/providers": {"results": {}}}"""), "DE", ALL);
        assertEquals(new Title.Facts("2023", "2025", true, null, 2, List.of()), title.facts());
    }

    @Test
    public void leavesOutRentBuyAndChannels() throws JSONException {
        String offers = """
                {"rent": [{"provider_id": 350}], "buy": [{"provider_id": 9}],
                 "flatrate": [{"provider_id": 1825}, {"provider_id": 1899}], "ads": [{"provider_id": 304}]}""";
        assertEquals("HBO Max itself and Joyn, but not the HBO Max channel (1825) or the purchase offers",
                EnumSet.of(StreamingApp.HBO_MAX, StreamingApp.JOYN), Tmdb.title(FILM, film(offers), "DE", ALL).apps());
    }

    @Test
    public void listsAppWithTwoPlansOnce() throws JSONException {
        String offers = "{\"flatrate\": [{\"provider_id\": 9}, {\"provider_id\": 2100}]}";
        assertEquals(EnumSet.of(StreamingApp.PRIME_VIDEO), Tmdb.title(FILM, film(offers), "DE", ALL).apps());
    }

    @Test
    public void knowsTheNumbersOfOtherCountries() throws JSONException {
        assertEquals("Prime Video in the Netherlands", EnumSet.of(StreamingApp.PRIME_VIDEO),
                Tmdb.title(FILM, film("{\"flatrate\": [{\"provider_id\": 119}]}"), "DE", ALL).apps());
        assertEquals("Paramount+ in the USA", EnumSet.of(StreamingApp.PARAMOUNT_PLUS_US),
                Tmdb.title(FILM, film("{\"flatrate\": [{\"provider_id\": 2616}]}"), "DE", ALL).apps());
    }

    @Test
    public void namesLanguagesLikeTmdb() {
        assertEquals("de-DE", Tmdb.language(Locale.GERMANY));
        assertEquals("Hebrew, which Java calls iw", "he-IL", Tmdb.language(new Locale("iw", "IL")));
        assertEquals("Indonesian, which Java calls in", "id-ID", Tmdb.language(new Locale("in", "ID")));
        assertEquals("Script and units are left out", "zh-TW",
                Tmdb.language(Locale.forLanguageTag("zh-Hant-TW-u-mu-celsius")));
        assertEquals("A language without a country", "en", Tmdb.language(Locale.ENGLISH));
    }

    @Test
    public void takesFirstCountryCode() {
        assertEquals("The time zone wins over the language", "DE", Tmdb.country("DE", "US", "FR"));
        assertEquals("001 is the whole world", "US", Tmdb.country("001", "US", "FR"));
        assertEquals("Neither names a country", "FR", Tmdb.country("", "419", "FR"));
    }

    @Test
    public void listsInstalledAppsOnly() throws JSONException {
        String offers = "{\"flatrate\": [{\"provider_id\": 8}]}";
        assertTrue("Netflix has it but is not installed",
                Tmdb.title(FILM, film(offers), "DE", EnumSet.of(StreamingApp.WOW)).apps().isEmpty());
    }

    @Test
    public void readsScores() throws JSONException {
        Omdb.Scores scores = Omdb.parse(new JSONObject("""
                {"imdbRating": "8.0", "Ratings": [{"Source": "Internet Movie Database", "Value": "8.0/10"},
                 {"Source": "Rotten Tomatoes", "Value": "83%"}]}"""));
        assertEquals(new Omdb.Scores(8.0, 83), scores);
    }

    @Test
    public void toleratesMissingScores() throws JSONException {
        assertEquals(new Omdb.Scores(null, null), Omdb.parse(new JSONObject("{\"imdbRating\": \"N/A\"}")));
        Omdb.Scores unknown = Omdb.parse(new JSONObject("{\"Response\": \"False\", \"Error\": \"Not found\"}"));
        assertNull("An error answer has no scores", unknown.imdb());
    }
}
