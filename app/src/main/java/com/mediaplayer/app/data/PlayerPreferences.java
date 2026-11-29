package com.mediaplayer.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.media3.common.Player;

public class PlayerPreferences {
    private static final String PREFS_NAME = "media_player_prefs";
    private static final String KEY_REPEAT_MODE = "repeat_mode";
    private static final String KEY_SHUFFLE = "shuffle_enabled";
    private static final String KEY_SPEED = "playback_speed";
    private static final String KEY_LAST_PLAYLIST_ID = "last_playlist_id";
    private static final String KEY_LAST_TRACK_ID = "last_track_id";
    private static final String KEY_LAST_POSITION_MS = "last_position_ms";

    private final SharedPreferences prefs;

    public PlayerPreferences(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public int getRepeatMode() {
        int mode = prefs.getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF);
        if (mode != Player.REPEAT_MODE_OFF
                && mode != Player.REPEAT_MODE_ALL
                && mode != Player.REPEAT_MODE_ONE) {
            return Player.REPEAT_MODE_OFF;
        }
        return mode;
    }

    public void setRepeatMode(int repeatMode) {
        prefs.edit().putInt(KEY_REPEAT_MODE, repeatMode).apply();
    }

    public boolean isShuffleEnabled() {
        return prefs.getBoolean(KEY_SHUFFLE, false);
    }

    public void setShuffleEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SHUFFLE, enabled).apply();
    }

    public float getPlaybackSpeed() {
        float speed = prefs.getFloat(KEY_SPEED, 1.0f);
        if (speed < 0.25f || speed > 3.0f) {
            return 1.0f;
        }
        return speed;
    }

    public void setPlaybackSpeed(float speed) {
        prefs.edit().putFloat(KEY_SPEED, speed).apply();
    }

    public long getLastPlaylistId() {
        return prefs.getLong(KEY_LAST_PLAYLIST_ID, DatabaseHelper.BASE_PLAYLIST_ID);
    }

    public void setLastPlaylistId(long playlistId) {
        prefs.edit().putLong(KEY_LAST_PLAYLIST_ID, playlistId).apply();
    }

    public long getLastTrackId() {
        return prefs.getLong(KEY_LAST_TRACK_ID, -1L);
    }

    public void setLastTrackId(long trackId) {
        prefs.edit().putLong(KEY_LAST_TRACK_ID, trackId).apply();
    }

    public long getLastPositionMs() {
        return prefs.getLong(KEY_LAST_POSITION_MS, 0L);
    }

    public void setLastPositionMs(long positionMs) {
        prefs.edit().putLong(KEY_LAST_POSITION_MS, Math.max(0L, positionMs)).apply();
    }
}

