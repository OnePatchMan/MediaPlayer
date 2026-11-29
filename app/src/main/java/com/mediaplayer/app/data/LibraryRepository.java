package com.mediaplayer.app.data;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.documentfile.provider.DocumentFile;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.mediaplayer.app.model.Playlist;
import com.mediaplayer.app.model.Track;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LibraryRepository {

    public interface ImportCallback {
        void onComplete(List<Track> tracks, int newlyAddedCount);
    }

    public interface ResultCallback<T> {
        void onResult(T result);
    }

    private static final Set<String> SUPPORTED_EXTENSIONS = new HashSet<>(Arrays.asList(
            "mp3", "m4a", "m4b", "aac", "flac", "wav", "ogg", "oga",
            "opus", "wma", "amr", "3gp", "3gpp", "aiff", "aif", "alac", "wv", "mp2", "mka"
    ));

    private static volatile LibraryRepository instance;

    private final Context appContext;
    private final DatabaseHelper dbHelper;
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<List<Track>> baseTracksLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Playlist>> playlistsLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> importingLiveData = new MutableLiveData<>(false);
    private final MutableLiveData<Map<Long, Long>> trackPositionsLiveData = new MutableLiveData<>(new HashMap<>());
    private final Map<Long, Long> positionCache = new HashMap<>();

    private final File coversDir;
    private final File importedAudioDir;

    private LibraryRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.dbHelper = new DatabaseHelper(appContext);
        this.coversDir = new File(appContext.getFilesDir(), "covers");
        this.importedAudioDir = new File(appContext.getFilesDir(), "imported_audio");
        if (!coversDir.exists()) coversDir.mkdirs();
        if (!importedAudioDir.exists()) importedAudioDir.mkdirs();
        refreshAllAsync();
    }

    public static LibraryRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (LibraryRepository.class) {
                if (instance == null) {
                    instance = new LibraryRepository(context);
                }
            }
        }
        return instance;
    }

    public LiveData<List<Track>> getBaseTracksLiveData() {
        return baseTracksLiveData;
    }

    public LiveData<List<Playlist>> getPlaylistsLiveData() {
        return playlistsLiveData;
    }

    public LiveData<Boolean> getImportingLiveData() {
        return importingLiveData;
    }

    public LiveData<Map<Long, Long>> getTrackPositionsLiveData() {
        return trackPositionsLiveData;
    }

    public void refreshAllAsync() {
        dbExecutor.execute(this::refreshAllSync);
    }

    private void refreshAllSync() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        dbHelper.ensureBasePlaylistExists(db);
        List<Track> baseTracks = queryTracksForPlaylistSync(db, DatabaseHelper.BASE_PLAYLIST_ID);
        List<Playlist> playlists = queryPlaylistsSync(db);
        baseTracksLiveData.postValue(baseTracks);
        playlistsLiveData.postValue(playlists);
    }

    public void importUris(@NonNull List<Uri> uris, long targetPlaylistId, @Nullable ImportCallback callback) {
        if (uris.isEmpty()) {
            if (callback != null) {
                mainHandler.post(() -> callback.onComplete(Collections.emptyList(), 0));
            }
            return;
        }
        importingLiveData.postValue(true);
        dbExecutor.execute(() -> {
            List<Track> resolvedTracks = new ArrayList<>();
            int newCount = 0;
            try {
                SQLiteDatabase db = dbHelper.getWritableDatabase();
                dbHelper.ensureBasePlaylistExists(db);

                for (Uri uri : uris) {
                    if (uri == null) continue;
                    ImportItemResult item = importSingleUriSync(db, uri, targetPlaylistId);
                    if (item != null && item.track != null) {
                        resolvedTracks.add(item.track);
                        if (item.isNew) {
                            newCount++;
                        }
                    }
                }
                refreshAllSync();
            } finally {
                importingLiveData.postValue(false);
            }

            final int finalNewCount = newCount;
            if (callback != null) {
                mainHandler.post(() -> callback.onComplete(resolvedTracks, finalNewCount));
            }
        });
    }

    public void importFolder(@NonNull Uri treeUri, long targetPlaylistId, @Nullable ImportCallback callback) {
        importingLiveData.postValue(true);
        dbExecutor.execute(() -> {
            List<Track> resolvedTracks = new ArrayList<>();
            int newCount = 0;
            try {
                try {
                    appContext.getContentResolver().takePersistableUriPermission(
                            treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException | IllegalArgumentException ignored) {
                }

                DocumentFile root = DocumentFile.fromTreeUri(appContext, treeUri);
                List<Uri> audioUris = new ArrayList<>();
                if (root != null) {
                    collectAudioUris(root, audioUris);
                }

                SQLiteDatabase db = dbHelper.getWritableDatabase();
                dbHelper.ensureBasePlaylistExists(db);

                for (Uri uri : audioUris) {
                    ImportItemResult item = importSingleUriSync(db, uri, targetPlaylistId);
                    if (item != null && item.track != null) {
                        resolvedTracks.add(item.track);
                        if (item.isNew) {
                            newCount++;
                        }
                    }
                }
                refreshAllSync();
            } finally {
                importingLiveData.postValue(false);
            }

            final int finalNewCount = newCount;
            if (callback != null) {
                mainHandler.post(() -> callback.onComplete(resolvedTracks, finalNewCount));
            }
        });
    }

    private void collectAudioUris(@NonNull DocumentFile dir, @NonNull List<Uri> out) {
        DocumentFile[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, NATURAL_DOC_COMPARATOR);
        for (DocumentFile file : files) {
            if (file.isDirectory()) {
                collectAudioUris(file, out);
            } else if (isSupportedAudioDocument(file)) {
                out.add(file.getUri());
            }
        }
    }

    private boolean isSupportedAudioDocument(DocumentFile file) {
        String type = file.getType();
        if (type != null) {
            String lower = type.toLowerCase(Locale.ROOT);
            if (lower.startsWith("audio/")
                    || lower.equals("application/ogg")
                    || lower.equals("application/x-ogg")
                    || lower.equals("application/itunes")) {
                return true;
            }
        }
        String name = file.getName();
        if (name == null) return false;
        String ext = extractExtension(name);
        return SUPPORTED_EXTENSIONS.contains(ext);
    }

    private static class ImportItemResult {
        final Track track;
        final boolean isNew;

        ImportItemResult(Track track, boolean isNew) {
            this.track = track;
            this.isNew = isNew;
        }
    }

    private boolean isSupportedAudioUri(Uri uri, @Nullable String displayName) {
        String type = null;
        try {
            type = appContext.getContentResolver().getType(uri);
        } catch (Exception ignored) {
        }
        if (type != null) {
            String lower = type.toLowerCase(Locale.ROOT);
            if (lower.startsWith("audio/")
                    || lower.equals("application/ogg")
                    || lower.equals("application/x-ogg")
                    || lower.equals("application/itunes")) {
                return true;
            }
        }
        String ext = extractExtension(displayName != null ? displayName : uri.toString());
        return SUPPORTED_EXTENSIONS.contains(ext);
    }

    @Nullable
    private ImportItemResult importSingleUriSync(SQLiteDatabase db, Uri rawUri, long targetPlaylistId) {
        String displayName = queryDisplayName(rawUri);
        if (!isSupportedAudioUri(rawUri, displayName)) {
            return null;
        }
        String resolvedUriStr = resolvePersistentUri(rawUri, displayName);
        if (resolvedUriStr == null) {
            return null;
        }

        Track existing = queryTrackByUriSync(db, resolvedUriStr);
        boolean isNew = false;
        long trackId;

        if (existing != null) {
            trackId = existing.getId();
            // Guarantee presence in Base Playlist
            insertTrackIntoPlaylistSync(db, DatabaseHelper.BASE_PLAYLIST_ID, trackId);
        } else {
            TrackMetadata meta = extractMetadata(Uri.parse(resolvedUriStr), displayName);
            ContentValues cv = new ContentValues();
            cv.put("uri", resolvedUriStr);
            cv.put("title", meta.title);
            cv.put("artist", meta.artist);
            cv.put("album", meta.album);
            cv.put("duration_ms", meta.durationMs);
            cv.put("mime_type", meta.mimeType);
            cv.put("format_label", meta.formatLabel);
            cv.put("cover_path", meta.coverPath);
            cv.put("added_at", System.currentTimeMillis());
            cv.put("last_position_ms", 0L);
            cv.put("is_audiobook", "M4B".equalsIgnoreCase(meta.formatLabel) ? 1 : 0);

            trackId = db.insert(DatabaseHelper.TABLE_TRACKS, null, cv);
            if (trackId <= 0) {
                return null;
            }
            isNew = true;
            // Always add every added/opened file to Base Playlist
            insertTrackIntoPlaylistSync(db, DatabaseHelper.BASE_PLAYLIST_ID, trackId);
        }

        if (targetPlaylistId > 0 && targetPlaylistId != DatabaseHelper.BASE_PLAYLIST_ID) {
            insertTrackIntoPlaylistSync(db, targetPlaylistId, trackId);
        }

        Track finalTrack = queryTrackByIdSync(db, trackId);
        return new ImportItemResult(finalTrack, isNew);
    }

    @Nullable
    private String resolvePersistentUri(Uri uri, String displayName) {
        String scheme = uri.getScheme();
        if ("file".equalsIgnoreCase(scheme)) {
            String path = uri.getPath();
            if (path == null) return null;
            File f = new File(path);
            return f.exists() && f.canRead() ? uri.toString() : null;
        }

        if (!"content".equalsIgnoreCase(scheme)) {
            return uri.toString();
        }

        ContentResolver resolver = appContext.getContentResolver();
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException | IllegalArgumentException ignored) {
        }

        for (UriPermission perm : resolver.getPersistedUriPermissions()) {
            if (perm.isReadPermission() && perm.getUri().equals(uri)) {
                return uri.toString();
            }
        }

        // Transient content:// URI (e.g. opened from Telegram / Messenger / Downloads):
        // copy to app internal storage so it remains permanently playable in Base Playlist.
        String safeName = sanitizeFileName(displayName);
        if (TextUtils.isEmpty(safeName)) {
            safeName = "audio_" + UUID.randomUUID().toString() + ".mp3";
        }
        File destFile = new File(importedAudioDir, System.currentTimeMillis() + "_" + safeName);
        try (InputStream in = resolver.openInputStream(uri);
             OutputStream out = new FileOutputStream(destFile)) {
            if (in == null) {
                return null;
            }
            byte[] buf = new byte[16 * 1024];
            int len;
            while ((len = in.read(buf)) != -1) {
                out.write(buf, 0, len);
            }
            out.flush();
            return Uri.fromFile(destFile).toString();
        } catch (IOException | SecurityException e) {
            if (destFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
            }
            return null;
        }
    }

    private static class TrackMetadata {
        String title;
        String artist;
        String album;
        long durationMs;
        String mimeType;
        String formatLabel;
        @Nullable String coverPath;
    }

    private TrackMetadata extractMetadata(Uri uri, @Nullable String displayName) {
        TrackMetadata meta = new TrackMetadata();
        String fallbackName = stripExtension(displayName != null ? displayName : uri.getLastPathSegment());
        if (TextUtils.isEmpty(fallbackName)) {
            fallbackName = "Без названия";
        }

        String mimeType = null;
        try {
            mimeType = appContext.getContentResolver().getType(uri);
        } catch (Exception ignored) {
        }

        String ext = extractExtension(displayName != null ? displayName : uri.toString());
        String title = null;
        String artist = null;
        String album = null;
        long durationMs = 0L;
        String coverPath = null;

        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(appContext, uri);
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            if (TextUtils.isEmpty(artist)) {
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR);
            }
            if (TextUtils.isEmpty(artist)) {
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST);
            }
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
            String durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (!TextUtils.isEmpty(durStr)) {
                try {
                    durationMs = Math.max(0L, Long.parseLong(durStr));
                } catch (NumberFormatException ignored) {
                }
            }
            if (TextUtils.isEmpty(mimeType)) {
                mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
            }
            byte[] embeddedPic = retriever.getEmbeddedPicture();
            if (embeddedPic != null && embeddedPic.length > 0) {
                coverPath = saveCoverThumbnail(embeddedPic, uri.toString());
            }
        } catch (Exception ignored) {
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }

        meta.title = !TextUtils.isEmpty(title) ? title.trim() : fallbackName;
        meta.artist = !TextUtils.isEmpty(artist) ? artist.trim() : "Неизвестный исполнитель";
        meta.album = !TextUtils.isEmpty(album) ? album.trim() : "";
        meta.durationMs = durationMs;
        meta.mimeType = mimeType != null ? mimeType : "audio/*";
        meta.formatLabel = deriveFormatLabel(ext, meta.mimeType);
        meta.coverPath = coverPath;
        return meta;
    }

    @Nullable
    private String saveCoverThumbnail(byte[] data, String key) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);

            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            int sampleSize = 1;
            while (maxDim / sampleSize > 512) {
                sampleSize *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize;
            Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            if (bitmap == null) return null;

            File outFile = new File(coversDir, Math.abs(key.hashCode()) + "_" + System.nanoTime() + ".jpg");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos);
                fos.flush();
            }
            bitmap.recycle();
            return outFile.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private String queryDisplayName(Uri uri) {
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            String path = uri.getPath();
            return path != null ? new File(path).getName() : null;
        }
        try (Cursor cursor = appContext.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    return cursor.getString(idx);
                }
            }
        } catch (Exception ignored) {
        }
        return uri.getLastPathSegment();
    }

    public void createPlaylist(String name, @Nullable ResultCallback<Playlist> callback) {
        String trimmed = name != null ? name.trim() : "";
        if (trimmed.isEmpty()) return;
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues cv = new ContentValues();
            cv.put("name", trimmed);
            cv.put("is_base", 0);
            cv.put("created_at", System.currentTimeMillis());
            long id = db.insert(DatabaseHelper.TABLE_PLAYLISTS, null, cv);
            Playlist created = queryPlaylistByIdSync(db, id);
            refreshAllSync();
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(created));
            }
        });
    }

    public void renamePlaylist(long playlistId, String newName) {
        if (playlistId == DatabaseHelper.BASE_PLAYLIST_ID) return;
        String trimmed = newName != null ? newName.trim() : "";
        if (trimmed.isEmpty()) return;
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues cv = new ContentValues();
            cv.put("name", trimmed);
            db.update(DatabaseHelper.TABLE_PLAYLISTS, cv, "id = ? AND is_base = 0",
                    new String[]{String.valueOf(playlistId)});
            refreshAllSync();
        });
    }

    public void deletePlaylist(long playlistId) {
        if (playlistId == DatabaseHelper.BASE_PLAYLIST_ID) return;
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            db.delete(DatabaseHelper.TABLE_PLAYLISTS, "id = ? AND is_base = 0",
                    new String[]{String.valueOf(playlistId)});
            refreshAllSync();
        });
    }

    public void addTracksToPlaylist(long playlistId, List<Long> trackIds, @Nullable Runnable onDone) {
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            db.beginTransaction();
            try {
                for (Long trackId : trackIds) {
                    if (trackId != null) {
                        insertTrackIntoPlaylistSync(db, playlistId, trackId);
                    }
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            refreshAllSync();
            if (onDone != null) {
                mainHandler.post(onDone);
            }
        });
    }

    public void removeTrackFromPlaylist(long playlistId, long trackId, @Nullable Runnable onDone) {
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            if (playlistId == DatabaseHelper.BASE_PLAYLIST_ID) {
                Track track = queryTrackByIdSync(db, trackId);
                db.delete(DatabaseHelper.TABLE_TRACKS, "id = ?", new String[]{String.valueOf(trackId)});
                if (track != null) {
                    cleanupTrackFiles(track);
                }
            } else {
                db.delete(DatabaseHelper.TABLE_PLAYLIST_TRACKS,
                        "playlist_id = ? AND track_id = ?",
                        new String[]{String.valueOf(playlistId), String.valueOf(trackId)});
            }
            refreshAllSync();
            if (onDone != null) {
                mainHandler.post(onDone);
            }
        });
    }

    public void moveTrackInPlaylist(long playlistId, List<Track> orderedTracks, @Nullable Runnable onDone) {
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            db.beginTransaction();
            try {
                for (int i = 0; i < orderedTracks.size(); i++) {
                    ContentValues cv = new ContentValues();
                    cv.put("position", i);
                    db.update(DatabaseHelper.TABLE_PLAYLIST_TRACKS, cv,
                            "playlist_id = ? AND track_id = ?",
                            new String[]{String.valueOf(playlistId), String.valueOf(orderedTracks.get(i).getId())});
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            refreshAllSync();
            if (onDone != null) {
                mainHandler.post(onDone);
            }
        });
    }

    public void getTracksForPlaylistAsync(long playlistId, ResultCallback<List<Track>> callback) {
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            List<Track> list = queryTracksForPlaylistSync(db, playlistId);
            mainHandler.post(() -> callback.onResult(list));
        });
    }

    public void getPlaylistByIdAsync(long playlistId, ResultCallback<Playlist> callback) {
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            Playlist playlist = queryPlaylistByIdSync(db, playlistId);
            mainHandler.post(() -> callback.onResult(playlist));
        });
    }

    public void getTrackByIdAsync(long trackId, ResultCallback<Track> callback) {
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            Track track = queryTrackByIdSync(db, trackId);
            mainHandler.post(() -> callback.onResult(track));
        });
    }

    public void setTrackAudiobookAsync(long trackId, boolean isAudiobook, @Nullable Runnable onDone) {
        if (trackId <= 0) return;
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues cv = new ContentValues();
            cv.put("is_audiobook", isAudiobook ? 1 : 0);
            db.update(DatabaseHelper.TABLE_TRACKS, cv, "id = ?", new String[]{String.valueOf(trackId)});
            refreshAllSync();
            if (onDone != null) {
                mainHandler.post(onDone);
            }
        });
    }

    public void resetTrackPositionAsync(long trackId, @Nullable Runnable onDone) {
        if (trackId <= 0) return;
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues cv = new ContentValues();
            cv.put("last_position_ms", 0L);
            db.update(DatabaseHelper.TABLE_TRACKS, cv, "id = ?", new String[]{String.valueOf(trackId)});
            synchronized (positionCache) {
                positionCache.put(trackId, 0L);
                trackPositionsLiveData.postValue(new HashMap<>(positionCache));
            }
            refreshAllSync();
            if (onDone != null) {
                mainHandler.post(onDone);
            }
        });
    }

    public void updateTrackPositionAsync(long trackId, long positionMs) {
        updateTrackPositionAsync(trackId, positionMs, 0L, false);
    }

    public void updateTrackPositionAsync(long trackId, long positionMs, long knownDurationMs, boolean refreshPlaylists) {
        if (trackId <= 0) return;
        long clampedPos = Math.max(0L, positionMs);
        synchronized (positionCache) {
            positionCache.put(trackId, clampedPos);
            trackPositionsLiveData.postValue(new HashMap<>(positionCache));
        }
        dbExecutor.execute(() -> {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues cv = new ContentValues();
            cv.put("last_position_ms", clampedPos);
            if (knownDurationMs > 0) {
                Track existing = queryTrackByIdSync(db, trackId);
                if (existing != null && existing.getDurationMs() <= 0) {
                    cv.put("duration_ms", knownDurationMs);
                }
            }
            db.update(DatabaseHelper.TABLE_TRACKS, cv, "id = ?", new String[]{String.valueOf(trackId)});
            if (refreshPlaylists) {
                refreshAllSync();
            }
        });
    }

    private void cleanupTrackFiles(Track track) {
        if (track.getCoverPath() != null) {
            File cover = new File(track.getCoverPath());
            if (cover.exists()) {
                //noinspection ResultOfMethodCallIgnored
                cover.delete();
            }
        }
        Uri uri = Uri.parse(track.getUri());
        if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
            File f = new File(uri.getPath());
            if (f.getAbsolutePath().startsWith(importedAudioDir.getAbsolutePath()) && f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    private void insertTrackIntoPlaylistSync(SQLiteDatabase db, long playlistId, long trackId) {
        int nextPos = 0;
        try (Cursor c = db.rawQuery(
                "SELECT COALESCE(MAX(position), -1) + 1 FROM " + DatabaseHelper.TABLE_PLAYLIST_TRACKS
                        + " WHERE playlist_id = ?",
                new String[]{String.valueOf(playlistId)})) {
            if (c.moveToFirst()) {
                nextPos = c.getInt(0);
            }
        }
        ContentValues cv = new ContentValues();
        cv.put("playlist_id", playlistId);
        cv.put("track_id", trackId);
        cv.put("position", nextPos);
        db.insertWithOnConflict(DatabaseHelper.TABLE_PLAYLIST_TRACKS, null, cv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private List<Playlist> queryPlaylistsSync(SQLiteDatabase db) {
        List<Playlist> list = new ArrayList<>();
        String sql = "SELECT p.id, p.name, p.is_base, p.created_at, "
                + "COUNT(pt.track_id) AS track_count, "
                + "COALESCE(SUM(t.duration_ms), 0) AS total_duration "
                + "FROM " + DatabaseHelper.TABLE_PLAYLISTS + " p "
                + "LEFT JOIN " + DatabaseHelper.TABLE_PLAYLIST_TRACKS + " pt ON p.id = pt.playlist_id "
                + "LEFT JOIN " + DatabaseHelper.TABLE_TRACKS + " t ON pt.track_id = t.id "
                + "GROUP BY p.id "
                + "ORDER BY p.is_base DESC, p.created_at ASC";
        try (Cursor c = db.rawQuery(sql, null)) {
            while (c.moveToNext()) {
                list.add(readPlaylistFromCursor(c));
            }
        }
        return list;
    }

    @Nullable
    private Playlist queryPlaylistByIdSync(SQLiteDatabase db, long playlistId) {
        String sql = "SELECT p.id, p.name, p.is_base, p.created_at, "
                + "COUNT(pt.track_id) AS track_count, "
                + "COALESCE(SUM(t.duration_ms), 0) AS total_duration "
                + "FROM " + DatabaseHelper.TABLE_PLAYLISTS + " p "
                + "LEFT JOIN " + DatabaseHelper.TABLE_PLAYLIST_TRACKS + " pt ON p.id = pt.playlist_id "
                + "LEFT JOIN " + DatabaseHelper.TABLE_TRACKS + " t ON pt.track_id = t.id "
                + "WHERE p.id = ? "
                + "GROUP BY p.id";
        try (Cursor c = db.rawQuery(sql, new String[]{String.valueOf(playlistId)})) {
            if (c.moveToFirst()) {
                return readPlaylistFromCursor(c);
            }
        }
        return null;
    }

    private List<Track> queryTracksForPlaylistSync(SQLiteDatabase db, long playlistId) {
        List<Track> tracks = new ArrayList<>();
        String sql = "SELECT t.* FROM " + DatabaseHelper.TABLE_TRACKS + " t "
                + "INNER JOIN " + DatabaseHelper.TABLE_PLAYLIST_TRACKS + " pt ON t.id = pt.track_id "
                + "WHERE pt.playlist_id = ? "
                + "ORDER BY pt.position ASC, pt.id ASC";
        try (Cursor c = db.rawQuery(sql, new String[]{String.valueOf(playlistId)})) {
            while (c.moveToNext()) {
                tracks.add(readTrackFromCursor(c));
            }
        }
        return tracks;
    }

    @Nullable
    private Track queryTrackByUriSync(SQLiteDatabase db, String uri) {
        try (Cursor c = db.rawQuery(
                "SELECT * FROM " + DatabaseHelper.TABLE_TRACKS + " WHERE uri = ? LIMIT 1",
                new String[]{uri})) {
            if (c.moveToFirst()) {
                return readTrackFromCursor(c);
            }
        }
        return null;
    }

    @Nullable
    private Track queryTrackByIdSync(SQLiteDatabase db, long trackId) {
        try (Cursor c = db.rawQuery(
                "SELECT * FROM " + DatabaseHelper.TABLE_TRACKS + " WHERE id = ? LIMIT 1",
                new String[]{String.valueOf(trackId)})) {
            if (c.moveToFirst()) {
                return readTrackFromCursor(c);
            }
        }
        return null;
    }

    private Playlist readPlaylistFromCursor(Cursor c) {
        return new Playlist(
                c.getLong(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("name")),
                c.getInt(c.getColumnIndexOrThrow("is_base")) == 1,
                c.getLong(c.getColumnIndexOrThrow("created_at")),
                c.getInt(c.getColumnIndexOrThrow("track_count")),
                c.getLong(c.getColumnIndexOrThrow("total_duration"))
        );
    }

    private Track readTrackFromCursor(Cursor c) {
        return new Track(
                c.getLong(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("uri")),
                c.getString(c.getColumnIndexOrThrow("title")),
                c.getString(c.getColumnIndexOrThrow("artist")),
                c.getString(c.getColumnIndexOrThrow("album")),
                c.getLong(c.getColumnIndexOrThrow("duration_ms")),
                c.getString(c.getColumnIndexOrThrow("mime_type")),
                c.getString(c.getColumnIndexOrThrow("format_label")),
                c.getString(c.getColumnIndexOrThrow("cover_path")),
                c.getLong(c.getColumnIndexOrThrow("added_at")),
                c.getLong(c.getColumnIndexOrThrow("last_position_ms")),
                c.getInt(c.getColumnIndexOrThrow("is_audiobook")) == 1
        );
    }

    private static String extractExtension(@Nullable String nameOrUri) {
        if (nameOrUri == null) return "";
        int q = nameOrUri.indexOf('?');
        String clean = q >= 0 ? nameOrUri.substring(0, q) : nameOrUri;
        int dot = clean.lastIndexOf('.');
        int slash = clean.lastIndexOf('/');
        if (dot > slash && dot < clean.length() - 1) {
            return clean.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        return "";
    }

    private static String stripExtension(@Nullable String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            return name.substring(0, dot);
        }
        return name;
    }

    private static String deriveFormatLabel(String ext, @Nullable String mimeType) {
        if (!TextUtils.isEmpty(ext)) {
            return ext.toUpperCase(Locale.ROOT);
        }
        if (mimeType != null && mimeType.contains("/")) {
            String sub = mimeType.substring(mimeType.indexOf('/') + 1).toUpperCase(Locale.ROOT);
            if (sub.equals("MPEG")) return "MP3";
            if (sub.equals("MP4")) return "M4A";
            if (sub.equals("X-WAV")) return "WAV";
            return sub;
        }
        return "AUDIO";
    }

    private static String sanitizeFileName(@Nullable String name) {
        if (name == null) return "";
        return name.replaceAll("[^a-zA-Z0-9._\\-а-яА-ЯёЁ ]", "_").trim();
    }

    private static final Comparator<DocumentFile> NATURAL_DOC_COMPARATOR = (a, b) -> {
        if (a.isDirectory() != b.isDirectory()) {
            return a.isDirectory() ? -1 : 1;
        }
        String na = a.getName() != null ? a.getName() : "";
        String nb = b.getName() != null ? b.getName() : "";
        return compareNatural(na, nb);
    };

    private static int compareNatural(String a, String b) {
        int ia = 0, ib = 0;
        int la = a.length(), lb = b.length();
        while (ia < la && ib < lb) {
            char ca = a.charAt(ia);
            char cb = b.charAt(ib);
            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int sa = ia, sb = ib;
                while (ia < la && Character.isDigit(a.charAt(ia))) ia++;
                while (ib < lb && Character.isDigit(b.charAt(ib))) ib++;
                String numA = a.substring(sa, ia).replaceFirst("^0+(?!$)", "");
                String numB = b.substring(sb, ib).replaceFirst("^0+(?!$)", "");
                if (numA.length() != numB.length()) {
                    return Integer.compare(numA.length(), numB.length());
                }
                int cmp = numA.compareTo(numB);
                if (cmp != 0) return cmp;
            } else {
                int cmp = Character.compare(Character.toLowerCase(ca), Character.toLowerCase(cb));
                if (cmp != 0) return cmp;
                ia++;
                ib++;
            }
        }
        return Integer.compare(la, lb);
    }
}
