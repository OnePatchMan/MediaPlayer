package com.mediaplayer.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.mediaplayer.app.R;
import com.mediaplayer.app.data.LibraryRepository;
import com.mediaplayer.app.model.Playlist;
import com.mediaplayer.app.player.PlayerViewModel;
import com.mediaplayer.app.ui.adapter.PlaylistAdapter;
import com.mediaplayer.app.ui.dialog.PlaylistDialogs;

public class PlaylistsFragment extends Fragment {

    private LibraryRepository repository;
    private PlayerViewModel playerViewModel;
    private PlaylistAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_playlists, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = LibraryRepository.getInstance(requireContext());
        playerViewModel = new ViewModelProvider(requireActivity()).get(PlayerViewModel.class);

        RecyclerView recycler = view.findViewById(R.id.recycler_playlists);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));

        adapter = new PlaylistAdapter(new PlaylistAdapter.Listener() {
            @Override
            public void onPlaylistClick(Playlist playlist) {
                if (getActivity() instanceof MainHost) {
                    ((MainHost) getActivity()).openPlaylistDetail(playlist.getId());
                }
            }

            @Override
            public void onPlaylistMoreClick(Playlist playlist, View anchor) {
                showPlaylistMenu(playlist, anchor);
            }
        });
        recycler.setAdapter(adapter);

        view.findViewById(R.id.btn_create_playlist).setOnClickListener(v ->
                PlaylistDialogs.showCreatePlaylistDialog(requireContext(), repository, null));

        repository.getPlaylistsLiveData().observe(getViewLifecycleOwner(), adapter::submitList);
    }

    private void showPlaylistMenu(Playlist playlist, View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add(0, 1, 0, "Воспроизвести");
        if (!playlist.isBase()) {
            popup.getMenu().add(0, 2, 1, "Переименовать");
            popup.getMenu().add(0, 3, 2, "Удалить");
        }
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                if (playlist.getTrackCount() == 0) {
                    Toast.makeText(requireContext(), "Плейлист пуст", Toast.LENGTH_SHORT).show();
                    return true;
                }
                playerViewModel.playPlaylist(playlist.getId(), false);
                if (getActivity() instanceof MainHost) {
                    ((MainHost) getActivity()).switchToPlayerTab();
                }
                return true;
            } else if (id == 2 && !playlist.isBase()) {
                PlaylistDialogs.showRenamePlaylistDialog(requireContext(), repository, playlist);
                return true;
            } else if (id == 3 && !playlist.isBase()) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Удалить плейлист?")
                        .setMessage("Плейлист «" + playlist.getName() + "» будет удалён. Файлы останутся в базовом списке.")
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.delete, (d, w) -> repository.deletePlaylist(playlist.getId()))
                        .show();
                return true;
            }
            return false;
        });
        popup.show();
    }
}

