package com.mediaplayer.app;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.mediaplayer.app.data.LibraryRepository;

public class MediaPlayerApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // Enforce dark theme across all Android versions
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        // Initialize repository early
        LibraryRepository.getInstance(this);
    }
}

