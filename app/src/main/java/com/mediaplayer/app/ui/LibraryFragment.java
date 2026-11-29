package com.mediaplayer.app.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.mediaplayer.app.R;
import com.mediaplayer.app.data.DatabaseHelper;
import com.mediaplayer.app.data.LibraryRepository;
import com.mediaplayer.app.model.Track;
import com.mediaplayer.app.player.PlayerViewModel;
import com.mediaplayer.app.ui.adapter.PlaylistAdapter;
import com.mediaplayer.app.ui.adapter.TrackAdapter;
import com.mediaplayer.app.ui.dialog.PlaylistDialogs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LibraryFragment extends Fragment {

    private LibraryRepository repository;
    private PlayerViewModel playerViewModel;
    private TrackAdapter adapter;

    private TextView textCount;
    private TextView textEmpty;
    private EditText editSearch;
    private LinearProgressIndicator progressImporting;

    private List<Track> allBaseTracks = new ArrayList<>();
    private String searchQuery = "";

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_library, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = LibraryRepository.getInstance(requireContext());
        playerViewModel = new ViewModelProvider(requireActivity()).get(PlayerViewModel.class);

        textCount = view.findViewById(R.id.text_library_count);
        textEmpty = view.findViewById(R.id.text_empty_library);
        editSearch = view.findViewById(R.id.edit_search);
        progressImporting = view.findViewById(R.id.progress_importing);

        RecyclerView recycler = view.findViewById(R.id.recycler_tracks);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new TrackAdapter(new TrackAdapter.Listener() {
            @Override
            public void onTrackClick(Track track, int position) {
                playFromBase(track);
            }

            @Override
            public void onTrackMoreClick(Track track, int position, View anchor) {
                showTrackMenu(track, anchor);
            }
        });
        recycler.setAdapter(adapter);

        view.findViewById(R.id.btn_add_files).setOnClickListener(v -> {
            if (getActivity() instanceof MainHost) {
                ((MainHost) getActivity()).openFilePicker(DatabaseHelper.BASE_PLAYLIST_ID);
            }
        });

        view.findViewById(R.id.btn_add_folder).setOnClickListener(v -> {
            if (getActivity() instanceof MainHost) {
                ((MainHost) getActivity()).openFolderPicker(DatabaseHelper.BASE_PLAYLIST_ID);
            }
        });

        editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        repository.getBaseTracksLiveData().observe(getViewLifecycleOwner(), tracks -> {
            allBaseTracks = tracks != null ? tracks : new ArrayList<>();
            textCount.setText("Базовый плейлист • " + PlaylistAdapter.formatTrackCount(allBaseTracks.size()));
            applyFilter();
        });

        repository.getTrackPositionsLiveData().observe(getViewLifecycleOwner(), positions ->
                adapter.setTrackPositions(positions));

        repository.getImportingLiveData().observe(getViewLifecycleOwner(), importing ->
                progressImporting.setVisibility(Boolean.TRUE.equals(importing) ? View.VISIBLE : View.GONE));

        playerViewModel.getCurrentTrackId().observe(getViewLifecycleOwner(), id ->
                adapter.setActiveTrackId(id != null ? id : -1L));

        playerViewModel.getPositionMs().observe(getViewLifecycleOwner(), pos -> {
            Long dur = playerViewModel.getDurationMs().getValue();
            if (pos != null) {
                adapter.updateActivePlaybackProgress(pos, dur != null ? dur : 0L);
            }
        });
    }

    private void applyFilter() {
        List<Track> filtered;
        if (searchQuery.isEmpty()) {
            filtered = allBaseTracks;
        } else {
            filtered = new ArrayList<>();
            for (Track t : allBaseTracks) {
                if (t.getTitle().toLowerCase(Locale.ROOT).contains(searchQuery)
                        || t.getArtist().toLowerCase(Locale.ROOT).contains(searchQuery)
                        || (t.getAlbum() != null && t.getAlbum().toLowerCase(Locale.ROOT).contains(searchQuery))) {
                    filtered.add(t);
                }
            }
        }
        adapter.submitList(filtered);
        textEmpty.setVisibility(allBaseTracks.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void playFromBase(Track track) {
        if (allBaseTracks.isEmpty()) return;
        int idx = 0;
        for (int i = 0; i < allBaseTracks.size(); i++) {
            if (allBaseTracks.get(i).getId() == track.getId()) {
                idx = i;
                break;
            }
        }
        // Start playback without opening full-screen player
        playerViewModel.playTracks(
                allBaseTracks,
                idx,
                DatabaseHelper.BASE_PLAYLIST_ID,
                DatabaseHelper.BASE_PLAYLIST_NAME
        );
    }

    private void showTrackMenu(Track track, View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add(0, 1, 0, "Воспроизвести");
        popup.getMenu().add(0, 2, 1, "Добавить в плейлист");
        popup.getMenu().add(0, 3, 2,
                track.isAudiobook() ? "Снять отметку аудиокниги" : "Отметить как аудиокнигу");
        if (track.isAudiobook() && track.getLastPositionMs() > 0) {
            popup.getMenu().add(0, 4, 3, "Сбросить прогресс книги");
        }
        popup.getMenu().add(0, 5, 4, "Удалить из библиотеки");

        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                playFromBase(track);
                return true;
            } else if (id == 2) {
                PlaylistDialogs.showAddTrackToPlaylistDialog(requireContext(), repository, track);
                return true;
            } else if (id == 3) {
                boolean next = !track.isAudiobook();
                repository.setTrackAudiobookAsync(track.getId(), next, () -> {
                    if (isAdded()) {
                        Toast.makeText(
                                requireContext(),
                                next ? "Отмечено как аудиокнига" : "Отметка аудиокниги снята",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                });
                return true;
            } else if (id == 4) {
                repository.resetTrackPositionAsync(track.getId(), () -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), "Прогресс сброшен", Toast.LENGTH_SHORT).show();
                    }
                });
                return true;
            } else if (id == 5) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Удалить трек?")
                        .setMessage("«" + track.getTitle() + "» будет удалён из базового списка и всех плейлистов.")
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.delete, (d, w) ->
                                repository.removeTrackFromPlaylist(DatabaseHelper.BASE_PLAYLIST_ID, track.getId(), null))
                        .show();
                return true;
            }
            return false;
        });
        popup.show();
    }
}
