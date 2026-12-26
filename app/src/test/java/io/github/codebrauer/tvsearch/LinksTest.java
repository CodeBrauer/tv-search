package io.github.codebrauer.tvsearch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;

public class LinksTest {
    private static final String UUID = "f96d804e-3330-42f4-8843-1196f13c5359";

    @Test
    public void readsIdsFromWikidata() throws JSONException {
        JSONObject json = new JSONObject("""
                {"claims": {"P1874": [{"mainsnak": {"snaktype": "somevalue"}},
                 {"mainsnak": {"datavalue": {"value": "80057281"}}}]}}""");
        assertEquals(List.of("80057281"), Wikidata.values(json, "P1874"));
        assertEquals("No claim", List.of(), Wikidata.values(new JSONObject("{\"claims\": {}}"), "P1874"));
    }

    @Test
    public void buildsTitlePages() {
        assertEquals("https://www.netflix.com/title/80057281",
                StreamingApp.NETFLIX.titleUrl(true, List.of("80057281")));
        assertEquals("https://www.disneyplus.com/browse/entity-" + UUID,
                StreamingApp.DISNEY_PLUS.titleUrl(false, List.of("entity-" + UUID)));
        assertEquals("https://tv.apple.com/show/umc.cmc.2qoep59s6q",
                StreamingApp.APPLE_TV.titleUrl(true, List.of("umc.cmc.2qoep59s6q")));
        assertEquals("crunchyroll://series/GR097JN7R",
                StreamingApp.CRUNCHYROLL.titleUrl(true, List.of("GR097JN7R")));
    }

    @Test
    public void skipsIdsInAnOldFormat() {
        assertEquals("https://play.hbomax.com/show/" + UUID, StreamingApp.HBO_MAX.titleUrl(true,
                List.of("series/urn:hbo:series:GVU2cggagzYNJjhsJATwo", "show/" + UUID)));
        assertNull(StreamingApp.NETFLIX.titleUrl(false, List.of("../logout")));
    }

    @Test
    public void wrapsWowSearchInJson() {
        assertEquals("https://www.wowtv.de/deeplink?deeplinkData=%7B%22search%22%3A%22Dexter%22%7D",
                StreamingApp.WOW.searchUrl("Dexter"));
        assertEquals("A quote in the text is escaped",
                "https://www.wowtv.de/deeplink?deeplinkData=%7B%22search%22%3A%22a%5C%22b%22%7D",
                StreamingApp.WOW.searchUrl("a\"b"));
    }

    /** Android 11 and newer hide an app that is missing there, without any error. */
    @Test
    public void manifestListsEveryPackage() throws IOException {
        String manifest = new String(Files.readAllBytes(Paths.get("src/main/AndroidManifest.xml")));
        for (StreamingApp app : StreamingApp.values()) {
            for (String name : app.packages) {
                assertTrue(name + " is missing under <queries>",
                        manifest.contains("<package android:name=\"" + name + "\" />"));
            }
        }
    }

    @Test
    public void findsTitlePageAtArte() throws JSONException {
        JSONObject answer = new JSONObject("""
                {"zones": [{"content": {"data": [
                 {"title": "Mars, der Film", "url": "https://www.arte.tv/de/videos/1-A/"},
                 {"title": "Life on Mars", "url": "https://vod.arte.tv/detail/life"},
                 {"title": "Life on Mars - Gefangen in den 70ern", "url": "https://www.arte.tv/de/videos/RC-2/"},
                 {"title": "Amélie!", "url": "https://www.arte.tv/de/videos/3-A/"}]}},
                 {"content": null}]}""");
        assertEquals("Accents, case and punctuation do not matter", "https://www.arte.tv/de/videos/3-A/",
                Arte.page(answer, "amelie", false));
        assertEquals("With an addition, and not from the shop", "https://www.arte.tv/de/videos/RC-2/",
                Arte.page(answer, "Life on Mars", false));
        assertEquals("The addition is on the other side", "https://www.arte.tv/de/videos/3-A/",
                Arte.page(answer, "Amélie - Ein Märchen", false));
        assertNull("Two different additions", Arte.page(answer, "Life on Mars - Folge 1", false));
        assertNull("Another title is no title page", Arte.page(answer, "Mars", false));
        assertEquals("A search takes the first result then", "https://www.arte.tv/de/videos/1-A/",
                Arte.page(answer, "Mars", true));
        assertNull("No results", Arte.page(new JSONObject("{\"zones\": []}"), "Mars", true));
    }

    @Test
    public void searchesArteWithoutLink() {
        assertTrue(StreamingApp.ARTE.canSearch());
        assertNull("Its search link shows an empty page", StreamingApp.ARTE.searchUrl("Mars"));
    }

    /** No Wikidata id, so nothing is asked over the network. */
    @Test
    public void fallsBackToSearchThenToTheApp() throws IOException {
        Title title = new Title("Tom & Jerry 100%", false, null, null, null, null, null, Set.of());
        assertEquals("https://www.disneyplus.com/search?q=Tom%20%26%20Jerry%20100%25",
                Wikidata.link(StreamingApp.DISNEY_PLUS, title));
        assertEquals("The empty search of an app that takes no text", "https://www.joyn.de/search",
                Wikidata.link(StreamingApp.JOYN, title));
        assertNull("Netflix has neither", Wikidata.link(StreamingApp.NETFLIX, title));
    }
}
