package com.mediaplayer.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class DatabaseHelper extends SQLiteOpenHelper {
    public static final String DATABASE_NAME = "mediaplayer.db";
    public static final int DATABASE_VERSION = 2;
    public static final long BASE_PLAYLIST_ID = 1L;
    public static final String BASE_PLAYLIST_NAME = "Все файлы";

    public static final String TABLE_TRACKS = "tracks";
    public static final String TABLE_PLAYLISTS = "playlists";
    public static final String TABLE_PLAYLIST_TRACKS = "playlist_tracks";

    public DatabaseHelper(Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_TRACKS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "uri TEXT NOT NULL UNIQUE, "
                + "title TEXT NOT NULL, "
                + "artist TEXT NOT NULL, "
                + "album TEXT NOT NULL, "
                + "duration_ms INTEGER NOT NULL DEFAULT 0, "
                + "mime_type TEXT, "
                + "format_label TEXT, "
                + "cover_path TEXT, "
                + "added_at INTEGER NOT NULL, "
                + "last_position_ms INTEGER NOT NULL DEFAULT 0, "
                + "is_audiobook INTEGER NOT NULL DEFAULT 0"
                + ")");

        db.execSQL("CREATE TABLE " + TABLE_PLAYLISTS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL, "
                + "is_base INTEGER NOT NULL DEFAULT 0, "
                + "created_at INTEGER NOT NULL"
                + ")");

        db.execSQL("CREATE TABLE " + TABLE_PLAYLIST_TRACKS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "playlist_id INTEGER NOT NULL, "
                + "track_id INTEGER NOT NULL, "
                + "position INTEGER NOT NULL, "
                + "UNIQUE(playlist_id, track_id) ON CONFLICT IGNORE, "
                + "FOREIGN KEY(playlist_id) REFERENCES " + TABLE_PLAYLISTS + "(id) ON DELETE CASCADE, "
                + "FOREIGN KEY(track_id) REFERENCES " + TABLE_TRACKS + "(id) ON DELETE CASCADE"
                + ")");

        db.execSQL("CREATE INDEX idx_playlist_tracks_pid ON " + TABLE_PLAYLIST_TRACKS + "(playlist_id, position)");

        insertBasePlaylist(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE_TRACKS + " ADD COLUMN is_audiobook INTEGER NOT NULL DEFAULT 0");
        }
    }

    public void ensureBasePlaylistExists(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery(
                "SELECT id FROM " + TABLE_PLAYLISTS + " WHERE is_base = 1 LIMIT 1", null)) {
            if (!c.moveToFirst()) {
                insertBasePlaylist(db);
            }
        }
    }

    private void insertBasePlaylist(SQLiteDatabase db) {
        ContentValues values = new ContentValues();
        values.put("id", BASE_PLAYLIST_ID);
        values.put("name", BASE_PLAYLIST_NAME);
        values.put("is_base", 1);
        values.put("created_at", System.currentTimeMillis());
        db.insertWithOnConflict(TABLE_PLAYLISTS, null, values, SQLiteDatabase.CONFLICT_IGNORE);
    }
}

