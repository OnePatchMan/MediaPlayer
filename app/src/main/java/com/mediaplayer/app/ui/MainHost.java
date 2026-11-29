package com.mediaplayer.app.ui;

public interface MainHost {
    void openFilePicker(long targetPlaylistId);
    void openFolderPicker(long targetPlaylistId);
    void openPlaylistDetail(long playlistId);
    void switchToPlayerTab();
}

