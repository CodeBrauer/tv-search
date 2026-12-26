# TV Search

[![CI](https://github.com/CodeBrauer/tv-search/actions/workflows/ci.yml/badge.svg)](https://github.com/CodeBrauer/tv-search/actions/workflows/ci.yml)

A search across the streaming apps on an Android TV. Type part of a name, pick a film or series, and open it in an
installed app that includes it at no extra cost. Any text can also be searched directly in the apps that accept a
search link. Made for the [CleanYourTV](https://github.com/Gathin23/cleanyourtv) launcher.

![Search results for “star trek”](docs/results.jpg)

| While typing | A film with its scores | Any text |
|---|---|---|
| ![Results for “stranger th” above the on-screen keyboard](docs/typing.jpg) | ![“Glass Onion”, included in Netflix](docs/film.jpg) | ![Apps to search for “dune trailer” in](docs/text.jpg) |

Taken in the Android TV emulator, with placeholders for the streaming apps. [On a Sony BRAVIA, in German](screenshot.jpg).

- **Matches** come with poster, years, genre, runtime or seasons, and the scores of TMDB, IMDb and Rotten Tomatoes, as
  far as they are known.
- **Included in** lists installed apps only. Rent, buy and add-on channel offers are left out. It knows the service,
  not your account: an app without an active subscription is listed too.
- **Search for “…” in** opens the search page of an app with the text filled in. Apps that include the title are not
  repeated there. The first card in the row does this for exactly what you typed.

## On the home screen

- **Button in the top bar:** add the package to `top_bar_apps` in the theme's `config.json` and push the theme with the
  launcher's `tools/theme.sh`. The button sits next to Inputs, network and Settings, and the app leaves the grid.

  ```json
  "top_bar_apps": ["io.github.codebrauer.tvsearch"]
  ```

- **Card in the grid:** without that setting the launcher asks once whether to show the module card.

## Apps

| App | From “Included in” | Opens a search |
|---|---|---|
| Disney+ | the title, otherwise its search | yes |
| Prime Video, WOW | its search | yes |
| ARD Mediathek | its search | yes |
| SmartTube, YouTube | – | yes |
| Netflix | the title, otherwise the start page | – |
| ARTE | the title, otherwise the start page | its best match |
| Joyn | its empty search | – |
| ZDF | the start page | – |

These links are checked on a Sony BRAVIA with Android TV 10. The ones below come from other projects or the apps' own
link lists and are not confirmed yet. An app that does not know its link opens on the start page.

| App | From “Included in” | Opens a search |
|---|---|---|
| HBO Max | the title, otherwise its search | yes |
| Paramount+, Hulu, Tubi, Globoplay | its search | yes |
| Crunchyroll | the title, otherwise the start page | – |
| Apple TV | the title, otherwise its empty search | – |
| Plex, RTL+, Sony LIV | its empty search | – |
| Stremio | – | yes |
| Peacock, Pluto TV, MUBI, CANAL+, Viaplay, JioHotstar, Stan | the start page | – |

To add an app, add it to `StreamingApp.java` and its package to `<queries>` in the manifest.

## How it works

1. **While typing**, TMDB returns up to eight matches, and for each one the services that include it in the TV's country.
2. **For the focused match**, that list is reduced to the apps on this TV.
3. **When a title is opened**, Wikidata gives the id the service uses for it, and the app gets the address of the
   title's page. Without an id, the app opens its search with the title, or its start page.

Most TV apps do not document their links, so some of them look odd in the code:

- **Netflix** drops a title link that comes without a `source`, and does not read it when the app is already running.
  So the link is sent with `source=30`, and Netflix is started anew.
- **ARTE** registers a search link, but shows an empty page for it. Title pages work, so the address of the page comes
  from the search of ARTE's website.
- **WOW** takes its search text wrapped in JSON.

## Data sources

| Source | What for | When |
|---|---|---|
| [TMDB](https://www.themoviedb.org) | titles, posters, rating, availability | while typing |
| [OMDb](https://www.omdbapi.com) | IMDb and Rotten Tomatoes scores | for the selected title |
| [Wikidata](https://www.wikidata.org) | the id a streaming service uses for the title | when a title is opened |
| [ARTE](https://www.arte.tv) | the address of a title's page, from the undocumented search of its website | when ARTE is opened |

This product uses the TMDB API but is not endorsed or certified by TMDB. Its availability data comes from JustWatch.
TMDB is free for non-commercial use only.

The language follows the TV's language setting, the country its time zone. The app itself is in
English and German. TMDB does not correct typing errors, and not every title has its service id in Wikidata.

## Keys

Both keys are free. Put them in `local.properties`, which Git ignores:

```properties
tmdb.token=<API read access token from themoviedb.org/settings/api>
omdb.key=<key from omdbapi.com/apikey.aspx>
```

Without the OMDb key the app works, but shows no IMDb and Rotten Tomatoes scores. The keys end up readable in the APK,
so only share the source, not an APK built with your keys.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | The data sources above. |

What is sent: the text you type to TMDB, the selected title to OMDb and an opened title to Wikidata. ARTE gets the
title or text only when you open ARTE. No telemetry, no background service, nothing is stored.

## Build and install

JDK 17 and Android SDK 34, with the [keys](#keys) in place:

```bash
./gradlew testDebugUnitTest lintDebug assembleRelease
adb connect <tv ip>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```

To remove it: `adb uninstall io.github.codebrauer.tvsearch`.

## Problems and missing apps

Please [open an issue](https://github.com/CodeBrauer/tv-search/issues). These details help most:

- the TV and its Android version, the app and its version
- the title or text you searched for, and what the app showed instead

Reports about the unconfirmed apps are welcome too, also when a link works.

## License

Copyright (C) 2026 CodeBrauer. Released under the [GNU General Public License v3.0](LICENSE).

The TMDB logo, posters, app names and trademarks belong to their owners and are not covered by it.
