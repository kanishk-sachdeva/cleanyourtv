package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.tv.TvContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Now-playing history recorded from media sessions (for apps that publish no Watch Next rows,
 * e.g. YouTube) and the merge with the system Watch Next rows. Stored only in this app's
 * private storage; nothing leaves the TV. Titles/logs are never printed.
 */
public final class ContinueHistory {
    private static final String PREFS = "continue_history";
    private static final String KEY = "rows";
    private static final int MAX_STORED = 50;
    private static final int MAX_SHOWN = 8;
    private static final long CUTOFF_MS = 90L * 24 * 60 * 60 * 1000;
    private static final double FINISHED = 0.95;

    private ContinueHistory() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Reads the stored history rows as items (no intent URI/poster; label resolved live). */
    public static List<WatchNextItem> read(Context context) {
        Context app = context.getApplicationContext();
        PackageManager pm = app.getPackageManager();
        List<WatchNextItem> out = new ArrayList<>();
        String json = prefs(app).getString(KEY, "[]");
        try {
            JSONArray rows = new JSONArray(json);
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String pkg = row.optString("p", "");
                String title = row.optString("t", "");
                if (pkg.isEmpty() || title.trim().isEmpty()) continue;
                long time = row.optLong("w", 0L);
                long pos = row.optLong("o", 0L);
                long dur = row.optLong("d", 0L);
                if (dur > 0 && (double) pos / dur >= FINISHED) continue;
                out.add(new WatchNextItem(-(i + 1L), title, null, pkg, appLabel(pm, pkg),
                        null, null, null, time, pos, dur,
                        TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE));
            }
        } catch (Exception corrupt) {
            return new ArrayList<>();
        }
        return out;
    }

    /** Saves one playing session (called only by NowPlayingListener). */
    public static void record(Context context, String pkg, String title, long timeMs,
            long positionMs, long durationMs) {
        if (pkg == null || pkg.trim().isEmpty() || title == null || title.trim().isEmpty()) return;
        List<WatchNextItem> items = read(context);
        String key = dedupeKey(pkg, title);
        items.removeIf(old -> dedupeKey(old.packageName, old.title).equals(key));
        items.add(0, new WatchNextItem(-1L, title.trim(), null, pkg, null, null, null, null,
                timeMs, Math.max(0L, positionMs), Math.max(0L, durationMs),
                TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE));
        JSONArray rows = new JSONArray();
        try {
            for (int i = 0; i < Math.min(items.size(), MAX_STORED); i++) {
                WatchNextItem it = items.get(i);
                rows.put(new JSONObject().put("p", it.packageName).put("t", it.title)
                        .put("w", it.lastEngagementTimeUtcMillis)
                        .put("o", it.lastPlaybackPositionMillis).put("d", it.durationMillis));
            }
        } catch (Exception cannotHappen) {
            return;
        }
        prefs(context).edit().putString(KEY, rows.toString()).apply();
    }

    /**
     * Merges Watch Next rows with the recorded history. Stale (>90 days) and finished (>=95%) rows
     * are dropped, one row per title (Watch Next data wins for intent/poster), newest first,
     * in-progress first, capped to 8 for the home row.
     */
    public static List<WatchNextItem> merge(Context context, List<WatchNextItem> watchNext, long now) {
        return mergeInternal(context, watchNext, now, MAX_SHOWN);
    }

    /** Merge with a bounded global safety cap; callers group by package and cap per package. */
    public static List<WatchNextItem> mergeAll(Context context, List<WatchNextItem> watchNext, long now) {
        return mergeInternal(context, watchNext, now, 64);
    }

    private static List<WatchNextItem> mergeInternal(Context context, List<WatchNextItem> watchNext, long now, int cap) {
        Map<String, WatchNextItem> unique = new HashMap<>();
        if (watchNext != null) {
            for (WatchNextItem item : watchNext) {
                if (item == null) continue;
                if (!item.isInProgress()) continue;
                if (item.lastEngagementTimeUtcMillis > 0 && now - item.lastEngagementTimeUtcMillis > CUTOFF_MS) continue;
                String key = dedupeKey(item.packageName, item.title);
                WatchNextItem prev = unique.get(key);
                if (prev == null || item.lastEngagementTimeUtcMillis > prev.lastEngagementTimeUtcMillis) {
                    unique.put(key, item);
                }
            }
        }
        PackageManager pm = context.getApplicationContext().getPackageManager();
        for (WatchNextItem h : read(context)) {
            if (h.lastEngagementTimeUtcMillis > 0 && now - h.lastEngagementTimeUtcMillis > CUTOFF_MS) continue;
            String key = dedupeKey(h.packageName, h.title);
            WatchNextItem existing = unique.get(key);
            if (existing == null) {
                unique.put(key, new WatchNextItem(h.rowId, h.title, null, h.packageName,
                        appLabel(pm, h.packageName), null, null, null,
                        h.lastEngagementTimeUtcMillis, h.lastPlaybackPositionMillis,
                        h.durationMillis, h.watchNextType));
            } else if (h.lastEngagementTimeUtcMillis > existing.lastEngagementTimeUtcMillis) {
                // Keep Watch Next intent/poster but the newer timestamp/progress from history.
                unique.put(key, new WatchNextItem(existing.rowId, existing.title, existing.episodeTitle,
                        existing.packageName, existing.applicationLabel, existing.intentUri,
                        existing.posterArtUri, existing.internalProviderId,
                        h.lastEngagementTimeUtcMillis, h.lastPlaybackPositionMillis,
                        h.durationMillis, existing.watchNextType));
            }
        }
        ArrayList<WatchNextItem> result = new ArrayList<>(unique.values());
        result.sort(Comparator.comparing((WatchNextItem i) -> !i.isInProgress())
                .thenComparing(Comparator.comparingLong(
                        (WatchNextItem i) -> i.lastEngagementTimeUtcMillis).reversed())
                .thenComparing(Comparator.comparingLong(
                        (WatchNextItem i) -> i.lastPlaybackPositionMillis).reversed())
                .thenComparing(i -> i.title.toLowerCase(Locale.ROOT)));
        if (result.size() > cap) return new ArrayList<>(result.subList(0, cap));
        return result;
    }

    private static String dedupeKey(String pkg, String title) {
        return (pkg == null ? "" : pkg) + "\u0000" + (title == null ? "" : title.trim().toLowerCase(Locale.ROOT));
    }

    private static String appLabel(PackageManager pm, String pkg) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence label = pm.getApplicationLabel(info);
            return label == null || label.toString().trim().isEmpty() ? pkg : label.toString();
        } catch (Exception e) {
            return pkg;
        }
    }
}
