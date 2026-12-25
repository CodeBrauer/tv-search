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
    PRIME_VIDEO("Prime Video", Set.of(9, 2100), null, "https://app.primevideo.com/search?phrase=",
            "com.amazon.amazonvideo.livingroom"),
    DISNEY_PLUS("Disney+", Set.of(337),
            new TitlePage("P13902", "P13902", "entity-[0-9a-f-]{36}", "https://www.disneyplus.com/browse/",
                    "https://www.disneyplus.com/browse/"),
            "https://www.disneyplus.com/search?q=", "com.disney.disneyplus"),
    HBO_MAX("HBO Max", Set.of(1899),
            new TitlePage("P8298", "P8298", "(show|movie)/[0-9a-f-]{36}", "https://play.hbomax.com/",
                    "https://play.hbomax.com/"),
            null, "com.wbd.stream"),
    WOW("WOW", Set.of(30), null, "https://www.wowtv.de/deeplink?deeplinkData=", "de.sky.online") {
        @Override
        String searchValue(String text) {
            return "{\"search\":" + JSONObject.quote(text) + "}";
        }
    },
    PARAMOUNT_PLUS("Paramount+", Set.of(531), null, null, "com.cbs.ca"),
    APPLE_TV("Apple TV", Set.of(350),
            new TitlePage("P9586", "P9751", "umc\\.cmc\\.[0-9a-z]+", "https://tv.apple.com/movie/",
                    "https://tv.apple.com/show/"),
            null, "com.apple.atve.sony.appletv", "com.apple.atve.androidtv.appletv"),
    ARD("ARD Mediathek", Set.of(219), null, "https://www.ardmediathek.de/suche/", "de.swr.avp.ard.tv"),
    ZDF("ZDF", Set.of(537), null, null, "com.zdf.android.mediathek"),
    ARTE("ARTE", Set.of(234), null, null, "tv.arte.plus7"),
    JOYN("Joyn", Set.of(304), null, null, "de.prosiebensat1digital.seventv"),
    SMARTTUBE("SmartTube", Set.of(), null, "https://www.youtube.com/results?search_query=", "org.smarttube.stable"),
    YOUTUBE("YouTube", Set.of(), null, "https://www.youtube.com/results?search_query=",
            "com.google.android.youtube.tv");

    /** How to build the address of a title's page from the service's id for it, which is a Wikidata property. */
    private record TitlePage(String filmProperty, String showProperty, String idPattern, String filmPrefix,
                             String showPrefix) {
    }

    final String label;
    /** The ids TMDB uses for this service, with its ad-supported plan where that is a separate entry. */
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

    boolean canSearch() {
        return searchPrefix != null;
    }

    /** Null when the app has no known search link. */
    String searchUrl(String text) {
        return canSearch() ? searchPrefix + Http.encode(searchValue(text)) : null;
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
