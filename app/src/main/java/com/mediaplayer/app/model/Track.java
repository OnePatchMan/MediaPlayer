package com.mediaplayer.app.model;

import androidx.annotation.Nullable;

import java.util.Objects;

public class Track {
    private final long id;
    private final String uri;
    private final String title;
    private final String artist;
    private final String album;
    private final long durationMs;
    private final String mimeType;
    private final String formatLabel;
    @Nullable
    private final String coverPath;
    private final long addedAt;
    private final long lastPositionMs;
    private final boolean isAudiobook;

    public Track(
            long id,
            String uri,
            String title,
            String artist,
            String album,
            long durationMs,
            String mimeType,
            String formatLabel,
            @Nullable String coverPath,
            long addedAt,
            long lastPositionMs,
            boolean isAudiobook
    ) {
        this.id = id;
        this.uri = uri;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.durationMs = durationMs;
        this.mimeType = mimeType;
        this.formatLabel = formatLabel;
        this.coverPath = coverPath;
        this.addedAt = addedAt;
        this.lastPositionMs = lastPositionMs;
        this.isAudiobook = isAudiobook;
    }

    public long getId() {
        return id;
    }

    public String getUri() {
        return uri;
    }

    public String getTitle() {
        return title;
    }

    public String getArtist() {
        return artist;
    }

    public String getAlbum() {
        return album;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public String getMimeType() {
        return mimeType;
    }

    public String getFormatLabel() {
        return formatLabel;
    }

    @Nullable
    public String getCoverPath() {
        return coverPath;
    }

    public long getAddedAt() {
        return addedAt;
    }

    public long getLastPositionMs() {
        return lastPositionMs;
    }

    public boolean isAudiobook() {
        return isAudiobook;
    }

    public int getProgressPercent() {
        return computeProgressPercent(lastPositionMs, durationMs);
    }

    public static int computeProgressPercent(long positionMs, long durationMs) {
        if (durationMs <= 0 || positionMs <= 0) return 0;
        long pct = Math.round((positionMs * 100.0) / durationMs);
        return (int) Math.max(0L, Math.min(100L, pct));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Track)) return false;
        Track track = (Track) o;
        return id == track.id
                && durationMs == track.durationMs
                && addedAt == track.addedAt
                && lastPositionMs == track.lastPositionMs
                && isAudiobook == track.isAudiobook
                && Objects.equals(uri, track.uri)
                && Objects.equals(title, track.title)
                && Objects.equals(artist, track.artist)
                && Objects.equals(coverPath, track.coverPath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, uri, title, artist, durationMs, coverPath, addedAt, lastPositionMs, isAudiobook);
    }
}
