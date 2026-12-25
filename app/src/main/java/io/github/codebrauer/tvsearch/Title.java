package io.github.codebrauer.tvsearch;

import java.util.List;
import java.util.Set;

/**
 * A film or series with the apps that include it at no extra cost. {@code rating} is TMDB's, from 0 to 10. All but
 * the name, the facts and the lists are null when unknown.
 */
record Title(String name, boolean isShow, Facts facts, String posterUrl, Double rating, String imdbId,
             String wikidataId, Set<StreamingApp> apps) {

    /**
     * {@code year} is the release or the first season, {@code lastYear} the end of a series. Null when unknown, and
     * so is {@code minutes} for a series and {@code seasons} for a film.
     */
    record Facts(String year, String lastYear, boolean running, Integer minutes, Integer seasons,
                 List<String> genres) {
    }
}
