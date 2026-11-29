package com.mediaplayer.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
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
import com.mediaplayer.app.R;
import com.mediaplayer.app.data.DatabaseHelper;
import com.mediaplayer.app.data.LibraryRepository;
import com.mediaplayer.app.model.Playlist;
import com.mediaplayer.app.model.Track;
import com.mediaplayer.app.player.PlayerViewModel;
import com.mediaplayer.app.ui.adapter.PlaylistAdapter;
import com.mediaplayer.app.ui.adapter.TrackAdapter;
import com.mediaplayer.app.ui.dialog.PlaylistDialogs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PlaylistDetailFragment extends Fragment {

    private static final String ARG_PLAYLIST_ID = "arg_playlist_id";

    public static PlaylistDetailFragment newInstance(long playlistId) {
        PlaylistDetailFragment fragment = new PlaylistDetailFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_PLAYLIST_ID, playlistId);
        fragment.setArguments(args);
        return fragment;
    }

    private long playlistId = DatabaseHelper.BASE_PLAYLIST_ID;
    private LibraryRepository repository;
    private PlayerViewModel playerViewModel;
    private TrackAdapter adapter;

    private TextView textTitle;
    private TextView textSubtitle;
    private TextView textEmpty;
    private ImageButton btnMenu;
    private View btnAddFromLibrary;

    @Nullable
    private Playlist currentPlaylist;
    private List<Track> playlistTracks = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_playlist_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) {
            playlistId = getArguments().getLong(ARG_PLAYLIST_ID, DatabaseHelper.BASE_PLAYLIST_ID);
        }

        repository = LibraryRepository.getInstance(requireContext());
        playerViewModel = new ViewModelProvider(requireActivity()).get(PlayerViewModel.class);

        textTitle = view.findViewById(R.id.text_playlist_title);
        textSubtitle = view.findViewById(R.id.text_playlist_subtitle);
        textEmpty = view.findViewById(R.id.text_empty_playlist);
        btnMenu = view.findViewById(R.id.btn_playlist_menu);
        btnAddFromLibrary = view.findViewById(R.id.btn_add_from_library);

        if (playlistId == DatabaseHelper.BASE_PLAYLIST_ID) {
            btnMenu.setVisibility(View.INVISIBLE);
            btnAddFromLibrary.setVisibility(View.GONE);
        }

        RecyclerView recycler = view.findViewById(R.id.recycler_playlist_tracks);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new TrackAdapter(new TrackAdapter.Listener() {
            @Override
            public void onTrackClick(Track track, int position) {
                playFromIndex(position);
            }

            @Override
            public void onTrackMoreClick(Track track, int position, View anchor) {
                showTrackMenu(track, position, anchor);
            }
        });
        recycler.setAdapter(adapter);

        view.findViewById(R.id.btn_back).setOnClickListener(v ->
                getParentFragmentManager().popBackStack());

        btnMenu.setOnClickListener(this::showPlaylistOptionsMenu);

        view.findViewById(R.id.btn_play_all).setOnClickListener(v -> {
            if (playlistTracks.isEmpty()) {
                Toast.makeText(requireContext(), "Плейлист пуст", Toast.LENGTH_SHORT).show();
                return;
            }
            playerViewModel.playPlaylist(playlistId, false);
        });

        view.findViewById(R.id.btn_shuffle_play).setOnClickListener(v -> {
            if (playlistTracks.isEmpty()) {
                Toast.makeText(requireContext(), "Плейлист пуст", Toast.LENGTH_SHORT).show();
                return;
            }
            playerViewModel.playPlaylist(playlistId, true);
        });

        btnAddFromLibrary.setOnClickListener(v ->
                PlaylistDialogs.showPickTracksForPlaylistDialog(
                        requireContext(),
                        repository,
                        playlistId,
                        playlistTracks,
                        this::reloadPlaylistData
                ));

        view.findViewById(R.id.btn_add_device_files).setOnClickListener(v -> {
            if (getActivity() instanceof MainHost) {
                ((MainHost) getActivity()).openFilePicker(playlistId);
            }
        });

        repository.getPlaylistsLiveData().observe(getViewLifecycleOwner(), playlists -> reloadPlaylistData());
        repository.getBaseTracksLiveData().observe(getViewLifecycleOwner(), tracks -> reloadPlaylistData());
        repository.getTrackPositionsLiveData().observe(getViewLifecycleOwner(), positions ->
                adapter.setTrackPositions(positions));

        playerViewModel.getCurrentTrackId().observe(getViewLifecycleOwner(), id ->
                adapter.setActiveTrackId(id != null ? id : -1L));
        playerViewModel.getPositionMs().observe(getViewLifecycleOwner(), pos -> {
            Long dur = playerViewModel.getDurationMs().getValue();
            if (pos != null) {
                adapter.updateActivePlaybackProgress(pos, dur != null ? dur : 0L);
            }
        });

        reloadPlaylistData();
    }

    private void reloadPlaylistData() {
        repository.getPlaylistByIdAsync(playlistId, playlist -> {
            if (!isAdded()) return;
            if (playlist == null) {
                getParentFragmentManager().popBackStack();
                return;
            }
            currentPlaylist = playlist;
            textTitle.setText(playlist.getName());
            textSubtitle.setText(PlaylistAdapter.formatTrackCount(playlist.getTrackCount()));
        });

        repository.getTracksForPlaylistAsync(playlistId, tracks -> {
            if (!isAdded()) return;
            playlistTracks = tracks != null ? tracks : new ArrayList<>();
            adapter.submitList(playlistTracks);
            textEmpty.setVisibility(playlistTracks.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private void playFromIndex(int index) {
        if (playlistTracks.isEmpty()) return;
        String name = currentPlaylist != null ? currentPlaylist.getName() : DatabaseHelper.BASE_PLAYLIST_NAME;
        // Start playback without opening full-screen player
        playerViewModel.playTracks(playlistTracks, index, playlistId, name);
    }

    private void showPlaylistOptionsMenu(View anchor) {
        if (currentPlaylist == null || currentPlaylist.isBase()) return;
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add(0, 1, 0, R.string.rename);
        popup.getMenu().add(0, 2, 1, R.string.delete);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                PlaylistDialogs.showRenamePlaylistDialog(requireContext(), repository, currentPlaylist);
                return true;
            } else if (item.getItemId() == 2) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Удалить плейлист?")
                        .setMessage("Плейлист «" + currentPlaylist.getName() + "» будет удалён.")
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.delete, (d, w) -> {
                            repository.deletePlaylist(playlistId);
                            getParentFragmentManager().popBackStack();
                        })
                        .show();
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void showTrackMenu(Track track, int position, View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add(0, 1, 0, "Воспроизвести");
        if (playlistId != DatabaseHelper.BASE_PLAYLIST_ID) {
            if (position > 0) {
                popup.getMenu().add(0, 2, 1, "Переместить вверх");
            }
            if (position < playlistTracks.size() - 1) {
                popup.getMenu().add(0, 3, 2, "Переместить вниз");
            }
        }
        popup.getMenu().add(0, 4, 3, "Добавить в плейлист");
        popup.getMenu().add(0, 5, 4,
                track.isAudiobook() ? "Снять отметку аудиокниги" : "Отметить как аудиокнигу");
        if (track.isAudiobook() && track.getLastPositionMs() > 0) {
            popup.getMenu().add(0, 6, 5, "Сбросить прогресс книги");
        }
        popup.getMenu().add(0, 7, 6,
                playlistId == DatabaseHelper.BASE_PLAYLIST_ID ? "Удалить из библиотеки" : "Удалить из плейлиста");

        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                playFromIndex(position);
                return true;
            } else if (id == 2 && position > 0) {
                Collections.swap(playlistTracks, position, position - 1);
                repository.moveTrackInPlaylist(playlistId, playlistTracks, this::reloadPlaylistData);
                return true;
            } else if (id == 3 && position < playlistTracks.size() - 1) {
                Collections.swap(playlistTracks, position, position + 1);
                repository.moveTrackInPlaylist(playlistId, playlistTracks, this::reloadPlaylistData);
                return true;
            } else if (id == 4) {
                PlaylistDialogs.showAddTrackToPlaylistDialog(requireContext(), repository, track);
                return true;
            } else if (id == 5) {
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
            } else if (id == 6) {
                repository.resetTrackPositionAsync(track.getId(), () -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), "Прогресс сброшен", Toast.LENGTH_SHORT).show();
                    }
                });
                return true;
            } else if (id == 7) {
                repository.removeTrackFromPlaylist(playlistId, track.getId(), this::reloadPlaylistData);
                return true;
            }
            return false;
        });
        popup.show();
    }
}
