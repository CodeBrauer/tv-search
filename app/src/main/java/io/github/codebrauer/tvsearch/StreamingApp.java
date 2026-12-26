package io.github.codebrauer.tvsearch;

import org.json.JSONObject;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The apps this search can open. A new package name also needs an entry under {@code <queries>} in the manifest.
 * An app that does not take a link just opens on its start page.
 */
enum StreamingApp {
    NETFLIX("Netflix", Set.of(8, 1796),
            new TitlePage("P1874", "P1874", "[0-9]+", "https://www.netflix.com/title/", "https://www.netflix.com/title/"),
            null, "com.netflix.ninja"),
    PRIME_VIDEO("Prime Video", Set.of(9, 119, 2100), null, "https://app.primevideo.com/search?phrase=",
            "com.amazon.amazonvideo.livingroom"),
    DISNEY_PLUS("Disney+", Set.of(337),
            new TitlePage("P13902", "P13902", "entity-[0-9a-f-]{36}", "https://www.disneyplus.com/browse/",
                    "https://www.disneyplus.com/browse/"),
            "https://www.disneyplus.com/search?q=", "com.disney.disneyplus"),
    HBO_MAX("HBO Max", Set.of(1899),
            new TitlePage("P8298", "P8298", "(show|movie)/[0-9a-f-]{36}", "https://play.hbomax.com/",
                    "https://play.hbomax.com/"),
            "https://play.hbomax.com/search/result?q=", "com.wbd.stream"),
    WOW("WOW", Set.of(30), null, "https://www.wowtv.de/deeplink?deeplinkData=", "de.sky.online") {
        @Override
        String searchValue(String text) {
            return "{\"search\":" + JSONObject.quote(text) + "}";
        }
    },
    PARAMOUNT_PLUS("Paramount+", Set.of(531, 2303, 2304), null, "pplusintl://www.paramountplus.com/search?q=",
            "com.cbs.ca"),
    PARAMOUNT_PLUS_US("Paramount+", Set.of(531, 2303, 2616), null, "pplus://www.paramountplus.com/search?q=",
            "com.cbs.ott"),
    APPLE_TV("Apple TV", Set.of(350),
            new TitlePage("P9586", "P9751", "umc\\.cmc\\.[0-9a-z]+", "https://tv.apple.com/movie/",
                    "https://tv.apple.com/show/"),
            null, "com.apple.atve.sony.appletv", "com.apple.atve.androidtv.appletv"),
    HULU("Hulu", Set.of(15), null, "hulu://hulu.com/search?query=", "com.hulu.livingroomplus"),
    PEACOCK("Peacock", Set.of(386, 387), null, null, "com.peacocktv.peacockandroid"),
    CRUNCHYROLL("Crunchyroll", Set.of(283),
            new TitlePage("P11330", "P11330", "[0-9A-Z]+", "crunchyroll://series/", "crunchyroll://series/"),
            null, "com.crunchyroll.crunchyroid"),
    TUBI("Tubi", Set.of(73), null, "https://tubitv.com/search/", "com.tubitv", "com.tubitv.ott"),
    PLUTO_TV("Pluto TV", Set.of(300), null, null, "tv.pluto.android"),
    PLEX("Plex", Set.of(538), null, null, "com.plexapp.android"),
    MUBI("MUBI", Set.of(11), null, null, "com.mubi"),
    CANAL_PLUS("CANAL+", Set.of(381, 2101), null, null, "com.canal.android.canal"),
    VIAPLAY("Viaplay", Set.of(76), null, null, "com.viaplay.android"),
    JIOHOTSTAR("JioHotstar", Set.of(2336), null, null, "in.startv.hotstar"),
    SONY_LIV("Sony LIV", Set.of(237), null, null, "com.sonyliv"),
    GLOBOPLAY("Globoplay", Set.of(307), null, "https://globoplay.globo.com/busca/?q=", "com.globo.globotv"),
    STAN("Stan", Set.of(21), null, null, "au.com.stan.and"),
    RTL_PLUS("RTL+", Set.of(2750), null, null, "de.rtli.tvnow"),
    ARD("ARD Mediathek", Set.of(219), null, "https://www.ardmediathek.de/suche/", "de.swr.avp.ard.tv"),
    ZDF("ZDF", Set.of(537), null, null, "com.zdf.android.mediathek"),
    ARTE("ARTE", Set.of(234), null, null, "tv.arte.plus7"),
    JOYN("Joyn", Set.of(304), null, null, "de.prosiebensat1digital.seventv"),
    STREMIO("Stremio", Set.of(), null, "stremio:///search?search=", "com.stremio.one"),
    SMARTTUBE("SmartTube", Set.of(), null, "https://www.youtube.com/results?search_query=", "org.smarttube.stable"),
    YOUTUBE("YouTube", Set.of(), null, "https://www.youtube.com/results?search_query=",
            "com.google.android.youtube.tv");

    /** How to build the address of a title's page from the service's id for it, which is a Wikidata property. */
    private record TitlePage(String filmProperty, String showProperty, String idPattern, String filmPrefix,
                             String showPrefix) {
    }

    final String label;
    /** All ids TMDB uses for this service: they differ by country and by plan. */
    final Set<Integer> tmdbProviders;
    final List<String> packages;
    private final TitlePage titlePage;
    private final String searchPrefix;

    StreamingApp(String label, Set<Integer> tmdbProviders, TitlePage titlePage, String searchPrefix,
                 String... packages) {
        this.label = label;
        this.tmdbProviders = tmdbProviders;
        this.titlePage = titlePage;
        this.searchPrefix = searchPrefix;
        this.packages = List.of(packages);
    }

    /** ARTE has no working search link, but {@link Arte} finds a page to open. */
    boolean canSearch() {
        return searchPrefix != null || this == ARTE;
    }

    /** Null when the app has no known search link. */
    String searchUrl(String text) {
        return searchPrefix != null ? searchPrefix + Http.encode(searchValue(text)) : null;
    }

    /** The address of the app's empty search, for apps that take no text with it. Otherwise null. */
    String searchScreen() {
        return switch (this) {
            case APPLE_TV -> "https://tv.apple.com/search";
            case JOYN -> "https://www.joyn.de/search";
            case PLEX -> "plex://search";
            case RTL_PLUS -> "https://plus.rtl.de/suche";
            case SONY_LIV -> "sony://search";
            default -> null;
        };
    }

    /** What the search link carries for a text: the text itself, unless the app wants it wrapped. */
    String searchValue(String text) {
        return text;
    }

    /** The Wikidata property with this service's id of a title, or null. */
    String wikidataProperty(boolean isShow) {
        if (titlePage == null) return null;
        return isShow ? titlePage.showProperty : titlePage.filmProperty;
    }

    /** The address of the title's page for the first usable id, or null. */
    String titleUrl(boolean isShow, List<String> ids) {
        for (String id : ids) {
            if (Pattern.matches(titlePage.idPattern, id)) {
                return (isShow ? titlePage.showPrefix : titlePage.filmPrefix) + id;
            }
        }
        return null;
    }
}
