package io.github.codebrauer.tvsearch;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

final class Http {
    private static final int TIMEOUT_MS = 6000;
    private static final int BUFFER_BYTES = 8192;
    private static final String USER_AGENT = "tv-search/" + BuildConfig.VERSION_NAME + " (Android TV app)";

    /** An answer other than 200. The message leaves the address out, because it can hold a key. */
    static final class StatusException extends IOException {
        final int status;

        StatusException(int status) {
            super("HTTP " + status);
            this.status = status;
        }
    }

    private Http() {
    }

    /** {@code token} is sent as a bearer token, or nothing when null. */
    static JSONObject getJson(String url, String token) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token);
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) throw new StatusException(status);
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[BUFFER_BYTES];
                for (int read; (read = in.read(buffer)) != -1; ) bytes.write(buffer, 0, read);
                return new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            }
        } catch (JSONException e) {
            throw new IOException("Unexpected answer", e);
        } finally {
            connection.disconnect();
        }
    }

    /** Spaces become %20: YouTube on TV shows a "+" literally. */
    static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8").replace("+", "%20");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
