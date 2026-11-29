package com.mediaplayer.app.ui;

import android.Manifest;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.card.MaterialCardView;
import com.mediaplayer.app.R;
import com.mediaplayer.app.data.DatabaseHelper;
import com.mediaplayer.app.data.LibraryRepository;
import com.mediaplayer.app.model.Track;
import com.mediaplayer.app.player.MediaItemMapper;
import com.mediaplayer.app.player.PlayerViewModel;
import com.mediaplayer.app.ui.adapter.PlaylistAdapter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements MainHost {

    private static final String TAG_LIBRARY = "tab_library";
    private static final String TAG_PLAYLISTS = "tab_playlists";

    private LibraryRepository repository;
    private PlayerViewModel playerViewModel;

    private BottomNavigationView bottomNav;
    private MaterialCardView miniPlayerContainer;
    private LinearLayout miniSwipeContent;
    private ProgressBar miniProgress;
    private ImageView miniCover;
    private TextView miniTitle;
    private TextView miniArtist;
    private ImageButton miniBtnPrev;
    private ImageButton miniBtnPlayPause;
    private ImageButton miniBtnNext;

    private long pendingTargetPlaylistId = DatabaseHelper.BASE_PLAYLIST_ID;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            });

    private final ActivityResultLauncher<Intent> filePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                Intent data = result.getData();
                List<Uri> uris = extractUrisFromResult(data);
                if (uris.isEmpty()) return;

                long targetPid = pendingTargetPlaylistId;
                repository.importUris(uris, targetPid, (tracks, newCount) -> {
                    if (tracks.isEmpty()) {
                        Toast.makeText(this, "Не найдено поддерживаемых аудиофайлов", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String msg = "Добавлено: " + PlaylistAdapter.formatTrackCount(tracks.size());
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();

                    // Auto-load queue in mini-player if nothing is loaded yet
                    if (playerViewModel.getCurrentMediaItem().getValue() == null) {
                        repository.getTracksForPlaylistAsync(targetPid, playlistTracks -> {
                            if (!playlistTracks.isEmpty()) {
                                String name = targetPid == DatabaseHelper.BASE_PLAYLIST_ID
                                        ? DatabaseHelper.BASE_PLAYLIST_NAME : "Плейлист";
                                playerViewModel.playTracks(playlistTracks, 0, targetPid, name);
                            }
                        });
                    }
                });
            });

    private final ActivityResultLauncher<Intent> folderPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                Uri treeUri = result.getData().getData();
                if (treeUri == null) return;

                long targetPid = pendingTargetPlaylistId;
                Toast.makeText(this, "Сканирование папки…", Toast.LENGTH_SHORT).show();
                repository.importFolder(treeUri, targetPid, (tracks, newCount) -> {
                    if (tracks.isEmpty()) {
                        Toast.makeText(this, "В папке не найдено аудиофайлов", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(
                                this,
                                "Импортировано: " + PlaylistAdapter.formatTrackCount(tracks.size()),
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                });
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        repository = LibraryRepository.getInstance(this);
        playerViewModel = new ViewModelProvider(this).get(PlayerViewModel.class);

        setupEdgeToEdge();
        bindViews();
        setupNavigation(savedInstanceState);
        observeMiniPlayer();
        requestNotificationPermissionIfNeeded();

        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void setupEdgeToEdge() {
        View root = findViewById(R.id.root_container);
        BottomNavigationView nav = findViewById(R.id.bottom_nav);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            v.setPadding(sysBars.left, sysBars.top, sysBars.right, 0);
            nav.setPadding(0, 0, 0, sysBars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void bindViews() {
        bottomNav = findViewById(R.id.bottom_nav);
        miniPlayerContainer = findViewById(R.id.mini_player_container);
        miniSwipeContent = findViewById(R.id.mini_swipe_content);
        miniProgress = findViewById(R.id.mini_progress);
        miniCover = findViewById(R.id.mini_cover);
        miniTitle = findViewById(R.id.mini_title);
        miniArtist = findViewById(R.id.mini_artist);
        miniBtnPrev = findViewById(R.id.mini_btn_prev);
        miniBtnPlayPause = findViewById(R.id.mini_btn_play_pause);
        miniBtnNext = findViewById(R.id.mini_btn_next);

        // Spotify-like gesture: swipe left/right to change track, tap to expand full player
        HorizontalTrackSwipeHelper.attach(miniSwipeContent, new HorizontalTrackSwipeHelper.Callback() {
            @Override
            public void onSwipeLeftNext() {
                playerViewModel.seekToNext();
            }

            @Override
            public void onSwipeRightPrev() {
                playerViewModel.seekToPrevious();
            }

            @Override
            public void onTap() {
                openFullPlayer();
            }
        });

        miniBtnPrev.setOnClickListener(v -> playerViewModel.seekToPrevious());
        miniBtnPlayPause.setOnClickListener(v -> playerViewModel.togglePlayPause());
        miniBtnNext.setOnClickListener(v -> playerViewModel.seekToNext());
    }

    private void setupNavigation(@Nullable Bundle savedInstanceState) {
        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(R.id.nav_library);
            showTabFragment(R.id.nav_library);
        }

        bottomNav.setOnItemSelectedListener(item -> {
            showTabFragment(item.getItemId());
            return true;
        });
    }

    private void showTabFragment(int tabId) {
        FragmentManager fm = getSupportFragmentManager();
        fm.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);

        Fragment fragment;
        String tag;
        if (tabId == R.id.nav_playlists) {
            tag = TAG_PLAYLISTS;
            fragment = fm.findFragmentByTag(tag);
            if (fragment == null) fragment = new PlaylistsFragment();
        } else {
            tag = TAG_LIBRARY;
            fragment = fm.findFragmentByTag(tag);
            if (fragment == null) fragment = new LibraryFragment();
        }

        fm.beginTransaction()
                .replace(R.id.fragment_container, fragment, tag)
                .commit();
    }

    private void observeMiniPlayer() {
        playerViewModel.getCurrentMediaItem().observe(this, item -> {
            if (item == null) {
                miniPlayerContainer.setVisibility(View.GONE);
                return;
            }
            miniPlayerContainer.setVisibility(View.VISIBLE);
            CharSequence title = item.mediaMetadata.title;
            CharSequence artist = item.mediaMetadata.artist;
            miniTitle.setText(!TextUtils.isEmpty(title) ? title : "Без названия");
            miniArtist.setText(!TextUtils.isEmpty(artist) ? artist : "Неизвестный исполнитель");

            String coverPath = MediaItemMapper.getCoverPath(item);
            if (!TextUtils.isEmpty(coverPath) && new File(coverPath).exists()) {
                Bitmap bmp = BitmapFactory.decodeFile(coverPath);
                if (bmp != null) {
                    miniCover.setPadding(0, 0, 0, 0);
                    miniCover.setImageTintList(null);
                    miniCover.setImageBitmap(bmp);
                    return;
                }
            }
            setMiniPlaceholderCover();
        });

        playerViewModel.getIsPlaying().observe(this, playing ->
                miniBtnPlayPause.setImageResource(
                        Boolean.TRUE.equals(playing) ? R.drawable.ic_pause : R.drawable.ic_play
                ));

        playerViewModel.getPositionMs().observe(this, pos -> updateMiniProgress());
        playerViewModel.getDurationMs().observe(this, dur -> updateMiniProgress());
    }

    private void setMiniPlaceholderCover() {
        int pad = (int) (8 * getResources().getDisplayMetrics().density);
        miniCover.setPadding(pad, pad, pad, pad);
        miniCover.setImageResource(R.drawable.ic_music_note);
        miniCover.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.accent_primary)
        ));
    }

    private void updateMiniProgress() {
        Long pos = playerViewModel.getPositionMs().getValue();
        Long dur = playerViewModel.getDurationMs().getValue();
        if (pos == null || dur == null || dur <= 0) {
            miniProgress.setProgress(0);
            return;
        }
        int p = (int) Math.max(0L, Math.min(1000L, (pos * 1000L) / dur));
        miniProgress.setProgress(p);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void handleIncomingIntent(@Nullable Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_VIEW.equals(action)) return;

        List<Uri> uris = extractUrisFromResult(intent);
        if (uris.isEmpty()) return;

        intent.setAction(null);

        repository.importUris(uris, DatabaseHelper.BASE_PLAYLIST_ID, (importedTracks, newCount) -> {
            if (importedTracks.isEmpty()) {
                Toast.makeText(this, "Не удалось открыть аудиофайл", Toast.LENGTH_SHORT).show();
                return;
            }
            Track target = importedTracks.get(0);
            repository.getTracksForPlaylistAsync(DatabaseHelper.BASE_PLAYLIST_ID, allBaseTracks -> {
                if (allBaseTracks.isEmpty()) return;
                int startIndex = 0;
                for (int i = 0; i < allBaseTracks.size(); i++) {
                    if (allBaseTracks.get(i).getId() == target.getId()) {
                        startIndex = i;
                        break;
                    }
                }
                playerViewModel.playTracks(
                        allBaseTracks,
                        startIndex,
                        DatabaseHelper.BASE_PLAYLIST_ID,
                        DatabaseHelper.BASE_PLAYLIST_NAME
                );
                openFullPlayer();
            });
        });
    }

    private List<Uri> extractUrisFromResult(Intent data) {
        List<Uri> uris = new ArrayList<>();
        ClipData clipData = data.getClipData();
        if (clipData != null) {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                Uri uri = clipData.getItemAt(i).getUri();
                if (uri != null) uris.add(uri);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        return uris;
    }

    @Override
    public void openFilePicker(long targetPlaylistId) {
        pendingTargetPlaylistId = targetPlaylistId;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "audio/*",
                "application/ogg",
                "application/x-ogg",
                "application/itunes",
                "application/octet-stream"
        });
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        filePickerLauncher.launch(intent);
    }

    @Override
    public void openFolderPicker(long targetPlaylistId) {
        pendingTargetPlaylistId = targetPlaylistId;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        folderPickerLauncher.launch(intent);
    }

    @Override
    public void openPlaylistDetail(long playlistId) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, PlaylistDetailFragment.newInstance(playlistId))
                .addToBackStack("playlist_detail")
                .commit();
    }

    @Override
    public void openFullPlayer() {
        Fragment existing = getSupportFragmentManager().findFragmentByTag(FullPlayerBottomSheet.TAG);
        if (existing == null) {
            new FullPlayerBottomSheet().show(getSupportFragmentManager(), FullPlayerBottomSheet.TAG);
        }
    }
}
