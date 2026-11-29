package com.mediaplayer.app.player;

import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;

import com.mediaplayer.app.model.Track;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class MediaItemMapper {

    public static final String EXTRA_TRACK_ID = "extra_track_id";
    public static final String EXTRA_PLAYLIST_ID = "extra_playlist_id";
    public static final String EXTRA_PLAYLIST_NAME = "extra_playlist_name";
    public static final String EXTRA_FORMAT_LABEL = "extra_format_label";
    public static final String EXTRA_COVER_PATH = "extra_cover_path";
    public static final String EXTRA_DURATION_MS = "extra_duration_ms";
    public static final String EXTRA_IS_AUDIOBOOK = "extra_is_audiobook";

    private MediaItemMapper() {
    }

    @NonNull
    public static MediaItem toMediaItem(@NonNull Track track, long playlistId, @Nullable String playlistName) {
        Bundle extras = new Bundle();
        extras.putLong(EXTRA_TRACK_ID, track.getId());
        extras.putLong(EXTRA_PLAYLIST_ID, playlistId);
        extras.putString(EXTRA_PLAYLIST_NAME, playlistName != null ? playlistName : "");
        extras.putString(EXTRA_FORMAT_LABEL, track.getFormatLabel() != null ? track.getFormatLabel() : "AUDIO");
        extras.putString(EXTRA_COVER_PATH, track.getCoverPath());
        extras.putLong(EXTRA_DURATION_MS, track.getDurationMs());
        extras.putBoolean(EXTRA_IS_AUDIOBOOK, track.isAudiobook());

        MediaMetadata.Builder metaBuilder = new MediaMetadata.Builder()
                .setTitle(track.getTitle())
                .setArtist(track.getArtist())
                .setAlbumTitle(track.getAlbum())
                .setExtras(extras);

        if (!TextUtils.isEmpty(track.getCoverPath())) {
            File coverFile = new File(track.getCoverPath());
            if (coverFile.exists()) {
                metaBuilder.setArtworkUri(Uri.fromFile(coverFile));
            }
        }

        return new MediaItem.Builder()
                .setMediaId(String.valueOf(track.getId()))
                .setUri(Uri.parse(track.getUri()))
                .setMediaMetadata(metaBuilder.build())
                .build();
    }

    @NonNull
    public static List<MediaItem> toMediaItems(
            @NonNull List<Track> tracks,
            long playlistId,
            @Nullable String playlistName
    ) {
        List<MediaItem> items = new ArrayList<>(tracks.size());
        for (Track track : tracks) {
            items.add(toMediaItem(track, playlistId, playlistName));
        }
        return items;
    }

    public static long getTrackId(@Nullable MediaItem item) {
        if (item == null) return -1L;
        if (item.mediaMetadata.extras != null && item.mediaMetadata.extras.containsKey(EXTRA_TRACK_ID)) {
            return item.mediaMetadata.extras.getLong(EXTRA_TRACK_ID, -1L);
        }
        try {
            return Long.parseLong(item.mediaId);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    public static long getPlaylistId(@Nullable MediaItem item) {
        if (item == null || item.mediaMetadata.extras == null) return -1L;
        return item.mediaMetadata.extras.getLong(EXTRA_PLAYLIST_ID, -1L);
    }

    @NonNull
    public static String getPlaylistName(@Nullable MediaItem item) {
        if (item == null || item.mediaMetadata.extras == null) return "";
        String name = item.mediaMetadata.extras.getString(EXTRA_PLAYLIST_NAME, "");
        return name != null ? name : "";
    }

    @NonNull
    public static String getFormatLabel(@Nullable MediaItem item) {
        if (item == null || item.mediaMetadata.extras == null) return "AUDIO";
        String fmt = item.mediaMetadata.extras.getString(EXTRA_FORMAT_LABEL, "AUDIO");
        return fmt != null ? fmt : "AUDIO";
    }

    @Nullable
    public static String getCoverPath(@Nullable MediaItem item) {
        if (item == null || item.mediaMetadata.extras == null) return null;
        return item.mediaMetadata.extras.getString(EXTRA_COVER_PATH, null);
    }

    public static boolean isAudiobook(@Nullable MediaItem item) {
        if (item == null || item.mediaMetadata.extras == null) return false;
        return item.mediaMetadata.extras.getBoolean(EXTRA_IS_AUDIOBOOK, false);
    }
}

