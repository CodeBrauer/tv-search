package io.github.codebrauer.tvsearch;

import android.app.Activity;
import android.content.Intent;
import android.icu.util.TimeZone;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * One screen: the search field, a row of matches and, for the focused match, the apps that have it. The first card
 * stands for the typed text itself, so any text can be searched in the apps, not only known titles.
 */
public final class SearchActivity extends Activity {
    private static final String TAG = "TvSearch";
    private static final int MIN_QUERY_LENGTH = 2;
    private static final long TYPING_PAUSE_MS = 300;
    private static final float FOCUSED_SCALE = 1.06f;
    private static final long FOCUS_ANIMATION_MS = 120;
    private static final long SCORES_PAUSE_MS = 400;
    private static final int MINUTES_PER_HOUR = 60;
    private static final String DEFAULT_COUNTRY = "DE";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    /** Scores and links: apart from the search, so a slow answer to one does not hold up the other. */
    private final ExecutorService lookups = Executors.newCachedThreadPool();
    private final Runnable search = this::search;
    private final Posters posters = new Posters();

    private InstalledApps apps;
    private Tmdb tmdb;
    private final Omdb omdb = new Omdb(BuildConfig.OMDB_KEY);
    /** Raised with every change of the text, so late answers to older text are dropped. */
    private volatile int generation;
    /** The search key was pressed before the results were there: the focus moves on once they are. */
    private boolean leaveWhenFound;
    /** The title whose details are on screen, or null. */
    private Title shown;
    /** The title being opened, until its app starts or the user leaves. */
    private Object opening;

    private EditText field;
    private HorizontalScrollView cardsScroll;
    private ViewGroup cards;
    private TextView title;
    private TextView status;
    private ViewGroup badges;
    private TextView watchLabel;
    private ViewGroup watchApps;
    private TextView searchLabel;
    private ViewGroup searchApps;
    private View tmdbLogo;
    private TextView sources;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_search);
        field = findViewById(R.id.field);
        cardsScroll = findViewById(R.id.cards_scroll);
        cards = findViewById(R.id.cards);
        title = findViewById(R.id.title);
        status = findViewById(R.id.status);
        badges = findViewById(R.id.badges);
        watchLabel = findViewById(R.id.watch_label);
        watchApps = findViewById(R.id.watch_apps);
        searchLabel = findViewById(R.id.search_label);
        searchApps = findViewById(R.id.search_apps);
        tmdbLogo = findViewById(R.id.tmdb_logo);
        sources = findViewById(R.id.sources);
        // A scroll view makes itself focusable whatever its layout says, and the focus would vanish in an empty one.
        for (ViewGroup row : List.of(cards, watchApps, searchApps)) ((View) row.getParent()).setFocusable(false);

        cards.setMinimumHeight(cardSize(R.dimen.card_height)
                + 2 * getResources().getDimensionPixelSize(R.dimen.card_row_padding));

        Locale locale = Locale.getDefault();
        tmdb = new Tmdb(BuildConfig.TMDB_TOKEN, Tmdb.language(locale), country(locale));

        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                generation++;
                leaveWhenFound = false;
                main.removeCallbacks(search);
                main.postDelayed(search, TYPING_PAUSE_MS);
            }
        });
        field.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            leaveWhenFound = true;
            leaveField();
            return true;
        });
        clear();
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Read again each time: an app may have been installed or removed meanwhile.
        apps = new InstalledApps(this);
    }

    @Override
    protected void onStop() {
        opening = null;
        super.onStop();
    }

    /** Opened again from Home: a new search. Back from an app does not come here, so the results are still there. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        field.setText("");
        clear();
        field.requestFocus();
        getSystemService(InputMethodManager.class).showSoftInput(field, 0);
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        lookups.shutdownNow();
        tmdb.close();
        posters.close();
        super.onDestroy();
    }

    /** Where the TV is. Its language setting often names another country, so that comes second. */
    private static String country(Locale locale) {
        String region = "";
        try {
            region = TimeZone.getRegion(TimeZone.getDefault().getID());
        } catch (IllegalArgumentException e) {
            Log.i(TAG, "The time zone belongs to no country", e);
        }
        return Tmdb.country(region, locale.getCountry(), DEFAULT_COUNTRY);
    }

    private String query() {
        return field.getText().toString().trim();
    }

    private void leaveField() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(), 0);
        View next = findViewById(field.getNextFocusDownId());
        if (next != null) next.requestFocus();
    }

    private void search() {
        String query = query();
        if (query.length() < MIN_QUERY_LENGTH) {
            clear();
            return;
        }
        // Earlier results stay until the new ones are there.
        if (cards.getChildCount() == 0) status.setText(R.string.searching);
        int asked = generation;
        Set<StreamingApp> installed = apps.all();
        executor.execute(() -> {
            if (asked != generation) return;
            List<Title> found = List.of();
            int status = R.string.no_results;
            try {
                found = tmdb.search(query, installed);
            } catch (Http.StatusException e) {
                Log.w(TAG, "Search failed", e);
                status = e.status == HttpURLConnection.HTTP_UNAUTHORIZED ? R.string.bad_key : R.string.offline;
            } catch (IOException e) {
                Log.w(TAG, "Search failed", e);
                status = R.string.offline;
            } catch (InterruptedException e) {
                return;
            }
            List<Title> titles = found;
            String emptyStatus = getString(status);
            main.post(() -> {
                if (asked == generation) show(query, titles, emptyStatus);
            });
        });
    }

    private void clear() {
        cards.removeAllViews();
        field.setNextFocusDownId(View.NO_ID);
        shown = null;
        showDetails("", "", "");
        tmdbLogo.setVisibility(View.VISIBLE);
        sources.setText(R.string.notice);
        watchApps.removeAllViews();
        searchLabel.setText("");
        searchApps.removeAllViews();
    }

    /** {@code emptyStatus} says why there are no titles. The typed text can still be searched in the apps then. */
    private void show(String query, List<Title> titles, String emptyStatus) {
        String typedStatus = titles.isEmpty() ? emptyStatus : "";
        boolean moveOn = leaveWhenFound || !field.hasFocus();
        leaveWhenFound = false;
        cards.removeAllViews();
        cardsScroll.scrollTo(0, 0);
        tmdbLogo.setVisibility(View.GONE);
        sources.setText(R.string.source);
        View typed = addCard(getString(R.string.search_text, query), null,
                card -> selectTyped(card, query, typedStatus));
        View first = typed;
        for (Title found : titles) {
            View card = addCard(found.name(), found.posterUrl(), view -> selectTitle(view, found));
            if (first == typed) first = card;
        }
        if (first == typed) {
            selectTyped(typed, query, typedStatus);
        } else {
            selectTitle(first, titles.get(0));
        }
        if (moveOn) first.requestFocus();
    }

    /** Posters give up the room that larger system text needs below them. */
    private int cardSize(int dimen) {
        float textScale = Math.max(1f, getResources().getConfiguration().fontScale);
        return Math.round(getResources().getDimension(dimen) / textScale);
    }

    private interface OnSelect {
        void select(View card);
    }

    private View addCard(String name, String posterUrl, OnSelect onSelect) {
        View card = getLayoutInflater().inflate(R.layout.item_card, cards, false);
        card.getLayoutParams().width = cardSize(R.dimen.card_width);
        card.getLayoutParams().height = cardSize(R.dimen.card_height);
        card.setId(View.generateViewId());
        card.setContentDescription(name);
        card.setClipToOutline(true);
        card.setNextFocusUpId(R.id.field);
        card.<TextView>findViewById(R.id.name).setText(name);
        card.setOnFocusChangeListener((view, focused) -> {
            float scale = focused ? FOCUSED_SCALE : 1f;
            view.animate().scaleX(scale).scaleY(scale).setDuration(FOCUS_ANIMATION_MS);
            if (focused) onSelect.select(view);
        });
        card.setOnClickListener(view -> focusFirstApp());
        cards.addView(card);
        if (posterUrl != null) posters.load(posterUrl, card.<ImageView>findViewById(R.id.poster));
        return card;
    }

    private void focusFirstApp() {
        ViewGroup row = watchApps.getChildCount() > 0 ? watchApps : searchApps;
        if (row.getChildCount() > 0) row.getChildAt(0).requestFocus();
    }

    private void selectTyped(View card, String query, String status) {
        shown = null;
        activate(card);
        showDetails(query, status, "");
        watchApps.removeAllViews();
        showSearchApps(query, card, Set.of());
    }

    private void selectTitle(View card, Title selected) {
        // Back up from the apps: the details are still there.
        if (selected == shown) return;
        shown = selected;
        activate(card);
        boolean included = !selected.apps().isEmpty();
        showDetails(selected.name(), "", getString(included ? R.string.watch_in : R.string.not_included));
        showBadges(selected);
        watchApps.removeAllViews();
        for (StreamingApp app : selected.apps()) {
            addApp(watchApps, app, () -> openTitle(app, selected)).setNextFocusUpId(card.getId());
        }
        keepFocusInRow(watchApps);
        showSearchApps(selected.name(), card, selected.apps());
        if (selected.imdbId() != null && !BuildConfig.OMDB_KEY.isEmpty()) {
            main.postDelayed(() -> loadScores(selected), SCORES_PAUSE_MS);
        }
    }

    /** Only for a title the user stays on: the free key has a daily limit. */
    private void loadScores(Title selected) {
        if (selected != shown) return;
        lookups.execute(() -> {
            try {
                Omdb.Scores scores = omdb.scores(selected.imdbId());
                main.post(() -> {
                    if (selected == shown) addScores(scores);
                });
            } catch (IOException e) {
                Log.w(TAG, "No scores", e);
            }
        });
    }

    private void openTitle(StreamingApp app, Title selected) {
        openFound(app, selected, app.searchUrl(selected.name()), () -> Wikidata.link(app, selected));
    }

    private void openSearch(StreamingApp app, String text) {
        if (app == StreamingApp.ARTE) {
            openFound(app, text, null, () -> Arte.bestMatch(text));
        } else {
            open(app, app.searchUrl(text));
        }
    }

    private interface Lookup {
        String link() throws IOException;
    }

    /** {@code fallback} is opened when the lookup fails. A second press on the same {@code selected} is ignored. */
    private void openFound(StreamingApp app, Object selected, String fallback, Lookup lookup) {
        if (opening == selected) return;
        opening = selected;
        lookups.execute(() -> {
            String url = fallback;
            try {
                url = lookup.link();
            } catch (IOException e) {
                Log.w(TAG, "No title link", e);
            }
            String link = url;
            main.post(() -> {
                if (opening != selected) return;
                opening = null;
                open(app, link);
            });
        });
    }

    private void open(StreamingApp app, String url) {
        if (!apps.open(app, url)) {
            Toast.makeText(this, getString(R.string.cannot_open, app.label), Toast.LENGTH_LONG).show();
        }
    }

    private void activate(View selected) {
        field.setNextFocusDownId(selected.getId());
        for (int i = 0; i < cards.getChildCount(); i++) {
            View card = cards.getChildAt(i);
            card.setActivated(card == selected);
        }
    }

    private void showDetails(String name, String statusText, String watchText) {
        title.setText(name);
        status.setText(statusText);
        badges.removeAllViews();
        watchLabel.setText(watchText);
    }

    /** {@code included} are left out: they are in the row above already. */
    private void showSearchApps(String text, View card, Set<StreamingApp> included) {
        searchApps.removeAllViews();
        for (StreamingApp app : apps.all()) {
            if (!app.canSearch() || included.contains(app)) continue;
            View chip = addApp(searchApps, app, () -> openSearch(app, text));
            if (watchApps.getChildCount() == 0) chip.setNextFocusUpId(card.getId());
        }
        keepFocusInRow(searchApps);
        searchLabel.setText(searchApps.getChildCount() == 0 ? "" : getString(R.string.search_in, text));
    }

    /** Without this, a press past either end jumps up to a card and so to another title. */
    private static void keepFocusInRow(ViewGroup row) {
        if (row.getChildCount() == 0) return;
        View first = row.getChildAt(0);
        View last = row.getChildAt(row.getChildCount() - 1);
        first.setNextFocusLeftId(first.getId());
        last.setNextFocusRightId(last.getId());
    }

    private View addApp(ViewGroup row, StreamingApp app, Runnable onClick) {
        TextView chip = (TextView) getLayoutInflater().inflate(R.layout.item_app, row, false);
        chip.setId(View.generateViewId());
        chip.setText(app.label);
        chip.setOnClickListener(view -> onClick.run());
        row.addView(chip);
        return chip;
    }

    private void showBadges(Title selected) {
        Title.Facts facts = selected.facts();
        if (selected.isShow()) {
            addBadge(R.drawable.ic_series, getString(R.string.series));
        } else {
            addBadge(R.drawable.ic_film, getString(R.string.film));
        }
        if (facts.year() != null) addBadge(R.drawable.ic_years, years(facts));
        if (facts.seasons() != null) {
            addBadge(R.drawable.ic_seasons,
                    getResources().getQuantityString(R.plurals.seasons, facts.seasons(), facts.seasons()));
        }
        if (facts.minutes() != null) addBadge(R.drawable.ic_runtime, runtime(facts.minutes()));
        if (!facts.genres().isEmpty()) addBadge(R.drawable.ic_genre, String.join(", ", facts.genres()));
        if (selected.rating() != null) {
            addBadge(R.drawable.ic_score_tmdb, getString(R.string.tmdb, selected.rating()));
        }
    }

    /** They arrive later than the rest, so they come last and nothing moves. */
    private void addScores(Omdb.Scores scores) {
        if (scores.imdb() != null) addBadge(R.drawable.ic_score_imdb, getString(R.string.imdb, scores.imdb()));
        if (scores.tomatoes() != null) {
            addBadge(R.drawable.ic_score_tomatoes, getString(R.string.tomatoes, scores.tomatoes()))
                    .setContentDescription(getString(R.string.tomatoes_spoken, scores.tomatoes()));
        }
    }

    private View addBadge(int icon, String text) {
        TextView badge = (TextView) getLayoutInflater().inflate(R.layout.item_badge, badges, false);
        badge.setText(text);
        badge.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        badges.addView(badge);
        return badge;
    }

    private String years(Title.Facts facts) {
        if (facts.running()) return getString(R.string.years_running, facts.year());
        if (facts.lastYear() == null || facts.lastYear().equals(facts.year())) return facts.year();
        return getString(R.string.years, facts.year(), facts.lastYear());
    }

    private String runtime(int minutes) {
        if (minutes < MINUTES_PER_HOUR) return getString(R.string.minutes, minutes);
        return getString(R.string.hours, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR);
    }
}
