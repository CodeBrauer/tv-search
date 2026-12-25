package io.github.codebrauer.tvsearch;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/** The apps from {@link StreamingApp} that are on this TV, and how to open them. */
final class InstalledApps {
    /** Netflix ignores a title link without a source; 30 is one its TV app knows. */
    private static final String NETFLIX_SOURCE_EXTRA = "source";
    private static final String NETFLIX_SOURCE = "30";

    private final Context context;
    private final Map<StreamingApp, Intent> launchIntents = new EnumMap<>(StreamingApp.class);

    InstalledApps(Context context) {
        this.context = context;
        PackageManager packages = context.getPackageManager();
        for (StreamingApp app : StreamingApp.values()) {
            for (String name : app.packages) {
                Intent launch = packages.getLeanbackLaunchIntentForPackage(name);
                if (launch == null) continue;
                launchIntents.put(app, launch);
                break;
            }
        }
    }

    Set<StreamingApp> all() {
        return launchIntents.keySet();
    }

    /** Opens the link in the app, or the app's start page when it does not take the link. */
    boolean open(StreamingApp app, String url) {
        Intent launch = launchIntents.get(app);
        if (launch == null) return false;
        if (url != null) {
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .setPackage(launch.getComponent().getPackageName())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (app == StreamingApp.NETFLIX) {
                // A Netflix that is already running comes to the front without reading the link.
                view.putExtra(NETFLIX_SOURCE_EXTRA, NETFLIX_SOURCE).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
            }
            if (start(view)) return true;
        }
        return start(launch);
    }

    private boolean start(Intent intent) {
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
}
