package com.gathin.tvhome;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.provider.BaseColumns;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Read-only, bounded access to the system Watch Next table. */
public final class WatchNextRepository {
    private static final String TAG = "ContinueWatching";
    private static final int MAX_ITEMS = 8;
    private final android.content.ContentResolver resolver;
    private final PackageManager packageManager;

    public WatchNextRepository(Context context) {
        Context app = context.getApplicationContext();
        resolver = app.getContentResolver();
        packageManager = app.getPackageManager();
    }

    public static String[] projection() {
        return new String[] {
                BaseColumns._ID,
                TvContract.BaseTvColumns.COLUMN_PACKAGE_NAME,
                TvContract.WatchNextPrograms.COLUMN_TITLE,
                TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE,
                TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER,
                TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,
                TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,
                TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
                TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE,
                TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
                TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
                TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS,
                TvContract.WatchNextPrograms.COLUMN_SEARCHABLE,
                TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
        };
    }

    public List<WatchNextItem> query() throws SecurityException {
        List<WatchNextItem> result = queryAll();
        return result.size() > MAX_ITEMS ? new ArrayList<>(result.subList(0, MAX_ITEMS)) : result;
    }

    /** Bounded provider read used by per-package Continue tabs; avoids starving packages globally. */
    public List<WatchNextItem> queryAll() throws SecurityException {
        final int safetyCap = 100;
        try (Cursor cursor = resolver.query(TvContract.WatchNextPrograms.CONTENT_URI,
                projection(), null, null, null)) {
            if (cursor == null) return Collections.emptyList();
            Map<String, WatchNextItem> unique = new HashMap<>();
            int seen = 0;
            while (cursor.moveToNext() && seen++ < safetyCap) {
                WatchNextItem item = readRow(cursor);
                if (item == null) continue;
                String key = dedupeKey(item);
                WatchNextItem previous = unique.get(key);
                if (previous == null || better(item, previous)) unique.put(key, item);
            }
            ArrayList<WatchNextItem> result = new ArrayList<>(unique.values());
            result.sort(Comparator.comparing((WatchNextItem i) -> !i.isInProgress())
                    .thenComparing(Comparator.comparingLong(
                            (WatchNextItem i) -> i.lastEngagementTimeUtcMillis).reversed())
                    .thenComparing(Comparator.comparingLong(
                            (WatchNextItem i) -> i.lastPlaybackPositionMillis).reversed())
                    .thenComparing(i -> i.title.toLowerCase(Locale.ROOT)));
            return result;
        } catch (SecurityException e) {
            throw e;
        } catch (RuntimeException e) {
            Log.e(TAG, e.getClass().getSimpleName());
            return Collections.emptyList();
        }
    }

    private WatchNextItem readRow(Cursor cursor) {
        String title = string(cursor, TvContract.WatchNextPrograms.COLUMN_TITLE);
        String pkg = string(cursor, TvContract.BaseTvColumns.COLUMN_PACKAGE_NAME);
        if (title == null || title.trim().isEmpty() || pkg == null || pkg.trim().isEmpty()) {
            return null;
        }
        pkg = pkg.trim();
        return new WatchNextItem(number(cursor, BaseColumns._ID), title.trim(),
                string(cursor, TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE), pkg,
                applicationLabel(pkg), string(cursor, TvContract.WatchNextPrograms.COLUMN_INTENT_URI),
                string(cursor, TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI),
                string(cursor, TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID),
                number(cursor, TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS),
                number(cursor, TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS),
                number(cursor, TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS),
                (int) number(cursor, TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE),
                string(cursor, TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER),
                string(cursor, TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER));
    }

    private String applicationLabel(String pkg) {
        try {
            ApplicationInfo info = packageManager.getApplicationInfo(pkg, 0);
            CharSequence label = packageManager.getApplicationLabel(info);
            return label == null || label.toString().trim().isEmpty() ? pkg : label.toString();
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return pkg;
        }
    }

    private static String dedupeKey(WatchNextItem item) {
        if (item.internalProviderId != null && !item.internalProviderId.trim().isEmpty()) {
            return "id\u0000" + item.packageName + "\u0000" + item.internalProviderId;
        }
        return "title\u0000" + item.packageName + "\u0000"
                + item.title.toLowerCase(Locale.ROOT);
    }

    private static boolean better(WatchNextItem a, WatchNextItem b) {
        return a.lastEngagementTimeUtcMillis > b.lastEngagementTimeUtcMillis
                || (a.lastEngagementTimeUtcMillis == b.lastEngagementTimeUtcMillis
                && a.lastPlaybackPositionMillis > b.lastPlaybackPositionMillis);
    }

    private static String string(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        return index < 0 || cursor.isNull(index) ? null : cursor.getString(index);
    }

    private static long number(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        return index < 0 || cursor.isNull(index) ? 0L : cursor.getLong(index);
    }
}
