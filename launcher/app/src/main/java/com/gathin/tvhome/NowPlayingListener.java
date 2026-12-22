package com.gathin.tvhome;

import android.content.ComponentName;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;

import java.util.HashSet;
import java.util.Set;

/**
 * Recorded what is playing from Android's media sessions, so apps that never write Watch Next
 * rows (YouTube etc.) appear in Continue watching. Reads media sessions only: no notification
 * callback is overridden and nothing is logged. A title must be playing on two checks in a row
 * (30 s apart) before it is saved, which keeps out home-screen previews.
 */
public class NowPlayingListener extends NotificationListenerService {
    private static final long CHECK_MS = 15_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = this::check;
    private Set<String> playingLastCheck = new HashSet<>();
    private boolean started;

    @Override
    public void onCreate() {
        super.onCreate();
        handler.removeCallbacks(check);
        handler.post(check);
    }

    @Override
    public void onListenerConnected() {
        handler.removeCallbacks(check);
        handler.post(check);
    }

    @Override
    public void onListenerDisconnected() {
        handler.removeCallbacks(check);
        playingLastCheck = new HashSet<>();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(check);
        super.onDestroy();
    }

    private void check() {
        Set<String> playing = new HashSet<>();
        try {
            MediaSessionManager sessions = getSystemService(MediaSessionManager.class);
            if (sessions != null) {
                for (MediaController controller : sessions.getActiveSessions(
                        new ComponentName(this, NowPlayingListener.class))) {
                    String pkg = controller.getPackageName();
                    if (pkg == null || pkg.equals(getPackageName())) continue;
                    PlaybackState state = controller.getPlaybackState();
                    MediaMetadata meta = controller.getMetadata();
                    if (state == null || meta == null
                            || state.getState() != PlaybackState.STATE_PLAYING) continue;
                    String title = meta.getString(MediaMetadata.METADATA_KEY_TITLE);
                    if (title == null) title = meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                    if (title == null || title.trim().isEmpty()) continue;
                    long pos = Math.max(0L, state.getPosition());
                    long dur = Math.max(0L, meta.getLong(MediaMetadata.METADATA_KEY_DURATION));
                    if (dur > 0 && (double) pos / dur >= 0.95) continue;
                    String key = pkg + "\u0000" + title.trim().toLowerCase(java.util.Locale.ROOT);
                    playing.add(key);
                    if (playingLastCheck.contains(key)) {
                        ContinueHistory.record(this, pkg, title.trim(), System.currentTimeMillis(), pos, dur);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Permission withdrawn or session service gone: keep quiet and retry on the next tick.
        }
        playingLastCheck = playing;
        handler.postDelayed(check, CHECK_MS);
    }
}
