package com.gathin.tvhome;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.tv.TvContract;
import android.net.Uri;
import android.net.http.HttpResponseCache;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.net.ssl.HttpsURLConnection;

/**
 * The pictures apps publish to the TV for a home screen to show (Background: App preview). The only part of the launcher
 * that goes online, and only while that background is chosen: each picture comes from the address the app itself gave,
 * over https, and nothing about the TV or its owner is sent with the request.
 */
final class AppPreviews {
    static final String PERMISSION = "android.permission.READ_TV_LISTINGS";
    private static final int MAX_PER_APP = 8, MAX_BYTES = 4 * 1024 * 1024, TIMEOUT_MS = 6000;

    static final class Item {
        final String title, url;

        Item(String title, String url) {
            this.title = title;
            this.url = url;
        }
    }

    private volatile Map<String, List<Item>> byApp = Collections.emptyMap();
    private final Context context;

    AppPreviews(Context context) {
        this.context = context.getApplicationContext();
    }

    List<Item> of(String pkg) {
        List<Item> items = byApp.get(pkg);
        return items == null ? Collections.emptyList() : items;
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Reads the listings again. Not on the UI thread. */
    void load() {
        if (!allowed(context)) return;
        Map<String, List<Item>> found = new HashMap<>();
        // What was being watched first, then what the app suggests.
        read(TvContract.WatchNextPrograms.CONTENT_URI, found);
        read(TvContract.PreviewPrograms.CONTENT_URI, found);
        byApp = found;
        if (HttpResponseCache.getInstalled() == null) {
            try {
                HttpResponseCache.install(new File(context.getCacheDir(), "previews"), 16L * 1024 * 1024);
            } catch (IOException ignored) {
            }
        }
    }

    private void read(Uri table, Map<String, List<Item>> found) {
        // Named columns and no selection: without ACCESS_ALL_EPG_DATA a selection is refused (docs/watch-next.md).
        String[] columns = {"package_name", "title", "thumbnail_uri", "poster_art_uri"};
        try (Cursor c = context.getContentResolver().query(table, columns, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String pkg = c.getString(0), url = https(c.getString(2));
                if (url == null) url = https(c.getString(3));
                if (pkg == null || url == null) continue;
                List<Item> items = found.computeIfAbsent(pkg, k -> new ArrayList<>());
                if (items.size() < MAX_PER_APP) items.add(new Item(Cards.cleanLabel(c.getString(1) == null ? "" : c.getString(1), ""), url));
            }
        } catch (RuntimeException ignored) {
            // A provider that refuses or lacks a column has no previews to show.
        }
    }

    static String https(String url) {
        return url != null && url.startsWith("https://") && url.length() < 2048 ? url : null;
    }

    /** Downloads one picture, at most about 1280 pixels wide; null when it cannot be had. Not on the UI thread. */
    static Bitmap fetch(String address) {
        HttpsURLConnection http = null;
        try {
            http = (HttpsURLConnection) new URL(address).openConnection();
            http.setConnectTimeout(TIMEOUT_MS);
            http.setReadTimeout(TIMEOUT_MS);
            // The default names the TV's model and build.
            http.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (http.getResponseCode() != 200 || http.getContentLength() > MAX_BYTES) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream(128 * 1024);
            try (InputStream in = http.getInputStream()) {
                byte[] buf = new byte[16 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_BYTES || Thread.currentThread().isInterrupted()) return null;
                }
            }
            byte[] bytes = out.toByteArray();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
            if (o.outWidth <= 0 || o.outHeight <= 0 || o.outWidth > 8192 || o.outHeight > 8192) return null;
            o.inJustDecodeBounds = false;
            for (o.inSampleSize = 1; o.outWidth / (o.inSampleSize * 2) >= 960; ) o.inSampleSize *= 2;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (http != null) http.disconnect();
        }
    }
}
