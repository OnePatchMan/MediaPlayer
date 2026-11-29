package com.mediaplayer.app.ui.dialog;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.mediaplayer.app.R;
import com.mediaplayer.app.data.LibraryRepository;
import com.mediaplayer.app.model.Playlist;
import com.mediaplayer.app.model.Track;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PlaylistDialogs {

    private PlaylistDialogs() {
    }

    public static void showCreatePlaylistDialog(
            Context context,
            LibraryRepository repository,
            @Nullable LibraryRepository.ResultCallback<Playlist> callback
    ) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_playlist_name, null);
        TextInputEditText edit = view.findViewById(R.id.edit_playlist_name);

        new MaterialAlertDialogBuilder(context)
                .setTitle("Новый плейлист")
                .setView(view)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.create, (d, w) -> {
                    String name = edit.getText() != null ? edit.getText().toString().trim() : "";
                    if (name.isEmpty()) {
                        Toast.makeText(context, "Введите название", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    repository.createPlaylist(name, playlist -> {
                        Toast.makeText(context, "Плейлист «" + name + "» создан", Toast.LENGTH_SHORT).show();
                        if (callback != null) callback.onResult(playlist);
                    });
                })
                .show();
    }

    public static void showRenamePlaylistDialog(
            Context context,
            LibraryRepository repository,
            Playlist playlist
    ) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_playlist_name, null);
        TextInputEditText edit = view.findViewById(R.id.edit_playlist_name);
        edit.setText(playlist.getName());
        if (edit.getText() != null) {
            edit.setSelection(edit.getText().length());
        }

        new MaterialAlertDialogBuilder(context)
                .setTitle("Переименовать плейлист")
                .setView(view)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String name = edit.getText() != null ? edit.getText().toString().trim() : "";
                    if (!name.isEmpty()) {
                        repository.renamePlaylist(playlist.getId(), name);
                    }
                })
                .show();
    }

    public static void showAddTrackToPlaylistDialog(
            Context context,
            LibraryRepository repository,
            Track track
    ) {
        List<Playlist> allPlaylists = repository.getPlaylistsLiveData().getValue();
        List<Playlist> customPlaylists = new ArrayList<>();
        if (allPlaylists != null) {
            for (Playlist p : allPlaylists) {
                if (!p.isBase()) {
                    customPlaylists.add(p);
                }
            }
        }

        List<String> labels = new ArrayList<>();
        for (Playlist p : customPlaylists) {
            labels.add(p.getName() + " (" + p.getTrackCount() + ")");
        }
        labels.add("+ Создать новый плейлист");

        new MaterialAlertDialogBuilder(context)
                .setTitle("Добавить в плейлист")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    if (which < customPlaylists.size()) {
                        Playlist chosen = customPlaylists.get(which);
                        repository.addTracksToPlaylist(
                                chosen.getId(),
                                Collections.singletonList(track.getId()),
                                () -> Toast.makeText(
                                        context,
                                        "Добавлено в «" + chosen.getName() + "»",
                                        Toast.LENGTH_SHORT
                                ).show()
                        );
                    } else {
                        showCreatePlaylistDialog(context, repository, created -> {
                            if (created != null) {
                                repository.addTracksToPlaylist(
                                        created.getId(),
                                        Collections.singletonList(track.getId()),
                                        () -> Toast.makeText(
                                                context,
                                                "Добавлено в «" + created.getName() + "»",
                                                Toast.LENGTH_SHORT
                                        ).show()
                                );
                            }
                        });
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public static void showPickTracksForPlaylistDialog(
            Context context,
            LibraryRepository repository,
            long playlistId,
            List<Track> existingInPlaylist,
            Runnable onAdded
    ) {
        List<Track> allTracks = repository.getBaseTracksLiveData().getValue();
        if (allTracks == null || allTracks.isEmpty()) {
            Toast.makeText(context, "Сначала добавьте файлы в библиотеку", Toast.LENGTH_SHORT).show();
            return;
        }

        Set<Long> existingIds = new HashSet<>();
        if (existingInPlaylist != null) {
            for (Track t : existingInPlaylist) {
                existingIds.add(t.getId());
            }
        }

        List<Track> candidates = new ArrayList<>();
        for (Track t : allTracks) {
            if (!existingIds.contains(t.getId())) {
                candidates.add(t);
            }
        }

        if (candidates.isEmpty()) {
            Toast.makeText(context, "Все файлы уже добавлены в этот плейлист", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] titles = new String[candidates.size()];
        boolean[] checked = new boolean[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            Track t = candidates.get(i);
            titles[i] = t.getTitle() + " — " + t.getArtist();
            checked[i] = false;
        }

        new MaterialAlertDialogBuilder(context)
                .setTitle("Выберите треки")
                .setMultiChoiceItems(titles, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Добавить", (dialog, which) -> {
                    List<Long> selectedIds = new ArrayList<>();
                    for (int i = 0; i < candidates.size(); i++) {
                        if (checked[i]) {
                            selectedIds.add(candidates.get(i).getId());
                        }
                    }
                    if (!selectedIds.isEmpty()) {
                        repository.addTracksToPlaylist(playlistId, selectedIds, onAdded);
                    }
                })
                .show();
    }
}

