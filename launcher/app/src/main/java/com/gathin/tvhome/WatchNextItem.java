package com.gathin.tvhome;

import android.media.tv.TvContract;

/** Immutable row from the system Watch Next provider. */
public final class WatchNextItem {
    public final long rowId;
    public final String title;
    public final String episodeTitle;
    public final String packageName;
    public final String applicationLabel;
    public final String intentUri;
    public final String posterArtUri;
    public final String internalProviderId;
    public final long lastEngagementTimeUtcMillis;
    public final long lastPlaybackPositionMillis;
    public final long durationMillis;
    public final int watchNextType;
    public String seasonDisplayNumber;
    public String episodeDisplayNumber;

    public WatchNextItem(long rowId, String title, String episodeTitle, String packageName,
            String applicationLabel, String intentUri, String posterArtUri,
            String internalProviderId, long lastEngagementTimeUtcMillis,
            long lastPlaybackPositionMillis, long durationMillis, int watchNextType) {
        this.rowId = rowId;
        this.title = title;
        this.episodeTitle = episodeTitle;
        this.packageName = packageName;
        this.applicationLabel = applicationLabel;
        this.intentUri = intentUri;
        this.posterArtUri = posterArtUri;
        this.internalProviderId = internalProviderId;
        this.lastEngagementTimeUtcMillis = lastEngagementTimeUtcMillis;
        this.lastPlaybackPositionMillis = lastPlaybackPositionMillis;
        this.durationMillis = durationMillis;
        this.watchNextType = watchNextType;
        this.seasonDisplayNumber = "";
        this.episodeDisplayNumber = "";
    }

    public WatchNextItem(long rowId, String title, String episodeTitle, String packageName,
            String applicationLabel, String intentUri, String posterArtUri,
            String internalProviderId, long lastEngagementTimeUtcMillis,
            long lastPlaybackPositionMillis, long durationMillis, int watchNextType,
            String seasonDisplayNumber, String episodeDisplayNumber) {
        this(rowId, title, episodeTitle, packageName, applicationLabel, intentUri, posterArtUri,
                internalProviderId, lastEngagementTimeUtcMillis, lastPlaybackPositionMillis,
                durationMillis, watchNextType);
        this.seasonDisplayNumber = seasonDisplayNumber == null ? "" : seasonDisplayNumber;
        this.episodeDisplayNumber = episodeDisplayNumber == null ? "" : episodeDisplayNumber;
    }

    public String displayTitle() { return title == null ? "" : title; }

    public boolean isInProgress() {
        if (lastPlaybackPositionMillis < 0 || durationMillis < 0) return false;
        if (durationMillis > 0) {
            return lastPlaybackPositionMillis > 0
                    && lastPlaybackPositionMillis < durationMillis
                    && ((double) lastPlaybackPositionMillis / durationMillis) < 0.95;
        }
        return watchNextType == TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE
                && lastPlaybackPositionMillis >= 0;
    }
}
