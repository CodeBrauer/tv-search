package io.github.codebrauer.tvsearch;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads posters in the background and keeps the most recent ones in memory. */
final class Posters {
    private static final String TAG = "TvSearch";
    private static final int THREADS = 3;
    private static final int MAX_CACHED = 30;
    private static final int TIMEOUT_MS = 8000;

    private final ExecutorService executor = Executors.newFixedThreadPool(THREADS);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache = new LruCache<>(MAX_CACHED);

    void load(String url, ImageView view) {
        Bitmap cached = cache.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        executor.execute(() -> {
            // The card was replaced by newer results while this request was waiting.
            if (!view.isAttachedToWindow()) return;
            Bitmap poster = download(url);
            if (poster == null) return;
            cache.put(url, poster);
            main.post(() -> view.setImageBitmap(poster));
        });
    }

    void close() {
        executor.shutdownNow();
    }

    private static Bitmap download(String url) {
        try {
            URLConnection connection = new URL(url).openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            try (InputStream in = connection.getInputStream()) {
                return BitmapFactory.decodeStream(in, null, options);
            }
        } catch (IOException e) {
            Log.w(TAG, "No poster: " + e.getMessage());
            return null;
        }
    }
}
