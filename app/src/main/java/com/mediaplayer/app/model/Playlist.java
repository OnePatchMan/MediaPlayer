package com.mediaplayer.app.model;

import java.util.Objects;

public class Playlist {
    private final long id;
    private final String name;
    private final boolean isBase;
    private final long createdAt;
    private final int trackCount;
    private final long totalDurationMs;

    public Playlist(long id, String name, boolean isBase, long createdAt, int trackCount, long totalDurationMs) {
        this.id = id;
        this.name = name;
        this.isBase = isBase;
        this.createdAt = createdAt;
        this.trackCount = trackCount;
        this.totalDurationMs = totalDurationMs;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public boolean isBase() {
        return isBase;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public int getTrackCount() {
        return trackCount;
    }

    public long getTotalDurationMs() {
        return totalDurationMs;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Playlist)) return false;
        Playlist playlist = (Playlist) o;
        return id == playlist.id
                && isBase == playlist.isBase
                && trackCount == playlist.trackCount
                && totalDurationMs == playlist.totalDurationMs
                && Objects.equals(name, playlist.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, isBase, trackCount, totalDurationMs);
    }
}

