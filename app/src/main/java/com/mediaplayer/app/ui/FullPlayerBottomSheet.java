package com.mediaplayer.app.ui;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.slider.Slider;
import com.mediaplayer.app.R;
import com.mediaplayer.app.data.DatabaseHelper;
import com.mediaplayer.app.data.LibraryRepository;
import com.mediaplayer.app.model.Track;
import com.mediaplayer.app.player.MediaItemMapper;
import com.mediaplayer.app.player.PlayerViewModel;
import com.mediaplayer.app.ui.adapter.QueueAdapter;
import com.mediaplayer.app.util.TimeUtils;

import java.io.File;
import java.util.List;

public class FullPlayerBottomSheet extends BottomSheetDialogFragment {

    public static final String TAG = "full_player_sheet";

    private LibraryRepository repository;
    private PlayerViewModel playerViewModel;

    private TextView textPlaylistSource;
    private TextView textQueuePos;
    private TextView textFormatBadge;
    private View coverCard;
    private ImageView imageCover;
    private TextView textTitle;
    private TextView textArtist;
    private SeekBar seekBar;
    private TextView textCurrentTime;
    private TextView textTotalTime;

    private ImageButton btnCollapse;
    private LinearLayout btnToggleAudiobook;
    private ImageView iconAudiobook;
    private TextView textAudiobookToggle;

    private ImageButton btnPrevious;
    private ImageButton btnReplay10;
    private ImageButton btnPlayPause;
    private ImageButton btnForward10;
    private ImageButton btnNext;
    private ImageButton btnQueue;

    private LinearLayout btnShuffle;
    private ImageView iconShuffle;
    private TextView textShuffle;

    private LinearLayout btnRepeat;
    private ImageView iconRepeat;
    private TextView textRepeat;

    private LinearLayout btnSpeed;
    private TextView textSpeed;
    private MaterialButton btnQuickAddFiles;

    private long activeTrackId = -1L;
    private boolean activeTrackIsAudiobook = false;

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(d -> {
            FrameLayout bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.bg_primary));
                ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                bottomSheet.setLayoutParams(lp);

                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setDraggable(true);
            }
            Window window = dialog.getWindow();
            if (window != null) {
                window.setNavigationBarColor(ContextCompat.getColor(requireContext(), R.color.bg_primary));
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_player, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = LibraryRepository.getInstance(requireContext());
        playerViewModel = new ViewModelProvider(requireActivity()).get(PlayerViewModel.class);

        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, sys.top, 0, sys.bottom);
            return insets;
        });

        bindViews(view);
        setupListeners();
        observeViewModel();
    }

    private void bindViews(View view) {
        btnCollapse = view.findViewById(R.id.btn_collapse_player);
        textPlaylistSource = view.findViewById(R.id.text_playlist_source);
        textQueuePos = view.findViewById(R.id.text_track_position_in_queue);
        textFormatBadge = view.findViewById(R.id.text_format_badge);
        btnToggleAudiobook = view.findViewById(R.id.btn_toggle_audiobook);
        iconAudiobook = view.findViewById(R.id.icon_audiobook);
        textAudiobookToggle = view.findViewById(R.id.text_audiobook_toggle);

        coverCard = view.findViewById(R.id.cover_card);
        imageCover = view.findViewById(R.id.image_cover);
        textTitle = view.findViewById(R.id.text_title);
        textArtist = view.findViewById(R.id.text_artist);
        seekBar = view.findViewById(R.id.seek_bar);
        textCurrentTime = view.findViewById(R.id.text_current_time);
        textTotalTime = view.findViewById(R.id.text_total_time);

        btnPrevious = view.findViewById(R.id.btn_previous);
        btnReplay10 = view.findViewById(R.id.btn_replay_10);
        btnPlayPause = view.findViewById(R.id.btn_play_pause);
        btnForward10 = view.findViewById(R.id.btn_forward_10);
        btnNext = view.findViewById(R.id.btn_next);
        btnQueue = view.findViewById(R.id.btn_queue);

        btnShuffle = view.findViewById(R.id.btn_shuffle);
        iconShuffle = view.findViewById(R.id.icon_shuffle);
        textShuffle = view.findViewById(R.id.text_shuffle);

        btnRepeat = view.findViewById(R.id.btn_repeat);
        iconRepeat = view.findViewById(R.id.icon_repeat);
        textRepeat = view.findViewById(R.id.text_repeat);

        btnSpeed = view.findViewById(R.id.btn_speed);
        textSpeed = view.findViewById(R.id.text_speed);
        btnQuickAddFiles = view.findViewById(R.id.btn_quick_add_files);
    }

    private void setupListeners() {
        btnCollapse.setOnClickListener(v -> dismiss());
        btnPlayPause.setOnClickListener(v -> playerViewModel.togglePlayPause());
        btnPrevious.setOnClickListener(v -> playerViewModel.seekToPrevious());
        btnNext.setOnClickListener(v -> playerViewModel.seekToNext());
        btnReplay10.setOnClickListener(v -> playerViewModel.seekBack10());
        btnForward10.setOnClickListener(v -> playerViewModel.seekForward10());

        HorizontalTrackSwipeHelper.attach(coverCard, new HorizontalTrackSwipeHelper.Callback() {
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
                playerViewModel.togglePlayPause();
            }
        });

        btnToggleAudiobook.setOnClickListener(v -> {
            if (activeTrackId <= 0) return;
            boolean nextState = !activeTrackIsAudiobook;
            repository.setTrackAudiobookAsync(activeTrackId, nextState, () -> {
                if (!isAdded()) return;
                activeTrackIsAudiobook = nextState;
                renderAudiobookToggle(nextState);
                Toast.makeText(
                        requireContext(),
                        nextState ? "Отмечено как аудиокнига (прогресс сохраняется)" : "Отметка аудиокниги снята",
                        Toast.LENGTH_SHORT
                ).show();
            });
        });

        btnShuffle.setOnClickListener(v -> playerViewModel.toggleShuffle());
        btnRepeat.setOnClickListener(v -> playerViewModel.cycleRepeatMode());
        btnSpeed.setOnClickListener(v -> showSpeedBottomSheet());
        btnQueue.setOnClickListener(v -> showQueueBottomSheet());

        btnQuickAddFiles.setOnClickListener(v -> {
            dismiss();
            if (getActivity() instanceof MainHost) {
                ((MainHost) getActivity()).openFilePicker(DatabaseHelper.BASE_PLAYLIST_ID);
            }
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    textCurrentTime.setText(TimeUtils.formatTime(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                playerViewModel.setUserScrubbing(true);
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                playerViewModel.seekTo(bar.getProgress());
                playerViewModel.setUserScrubbing(false);
            }
        });
    }

    private void observeViewModel() {
        playerViewModel.getCurrentMediaItem().observe(getViewLifecycleOwner(), this::renderMediaItem);

        repository.getBaseTracksLiveData().observe(getViewLifecycleOwner(), tracks -> {
            if (activeTrackId > 0 && tracks != null) {
                for (Track t : tracks) {
                    if (t.getId() == activeTrackId) {
                        activeTrackIsAudiobook = t.isAudiobook();
                        renderAudiobookToggle(activeTrackIsAudiobook);
                        break;
                    }
                }
            }
        });

        playerViewModel.getIsPlaying().observe(getViewLifecycleOwner(), playing ->
                btnPlayPause.setImageResource(Boolean.TRUE.equals(playing) ? R.drawable.ic_pause : R.drawable.ic_play));

        playerViewModel.getDurationMs().observe(getViewLifecycleOwner(), duration -> {
            long safeDur = duration != null ? Math.max(0L, duration) : 0L;
            seekBar.setMax((int) Math.min(Integer.MAX_VALUE, Math.max(1L, safeDur)));
            seekBar.setEnabled(safeDur > 0);
            textTotalTime.setText(TimeUtils.formatTime(safeDur));
        });

        playerViewModel.getPositionMs().observe(getViewLifecycleOwner(), pos -> {
            long safePos = pos != null ? Math.max(0L, pos) : 0L;
            seekBar.setProgress((int) Math.min(Integer.MAX_VALUE, safePos));
            textCurrentTime.setText(TimeUtils.formatTime(safePos));
        });

        playerViewModel.getRepeatMode().observe(getViewLifecycleOwner(), this::renderRepeatMode);
        playerViewModel.getShuffleEnabled().observe(getViewLifecycleOwner(), this::renderShuffleMode);
        playerViewModel.getPlaybackSpeed().observe(getViewLifecycleOwner(), speed -> {
            float s = speed != null ? speed : 1.0f;
            textSpeed.setText(TimeUtils.formatSpeed(s));
        });

        playerViewModel.getQueueItems().observe(getViewLifecycleOwner(), items -> updateQueuePositionLabel());
        playerViewModel.getCurrentIndex().observe(getViewLifecycleOwner(), idx -> updateQueuePositionLabel());
    }

    private void renderMediaItem(@Nullable MediaItem item) {
        if (item == null) {
            activeTrackId = -1L;
            activeTrackIsAudiobook = false;
            btnToggleAudiobook.setVisibility(View.GONE);
            textTitle.setText(R.string.no_track_title);
            textArtist.setText(R.string.no_track_subtitle);
            textPlaylistSource.setText(DatabaseHelper.BASE_PLAYLIST_NAME);
            textFormatBadge.setVisibility(View.GONE);
            btnQuickAddFiles.setVisibility(View.VISIBLE);
            showPlaceholderArtwork();
            return;
        }

        btnQuickAddFiles.setVisibility(View.GONE);
        btnToggleAudiobook.setVisibility(View.VISIBLE);
        activeTrackId = MediaItemMapper.getTrackId(item);
        activeTrackIsAudiobook = MediaItemMapper.isAudiobook(item);

        // Sync latest audiobook status from library repository cache
        List<Track> baseTracks = repository.getBaseTracksLiveData().getValue();
        if (baseTracks != null) {
            for (Track t : baseTracks) {
                if (t.getId() == activeTrackId) {
                    activeTrackIsAudiobook = t.isAudiobook();
                    break;
                }
            }
        }
        renderAudiobookToggle(activeTrackIsAudiobook);

        CharSequence title = item.mediaMetadata.title;
        CharSequence artist = item.mediaMetadata.artist;
        textTitle.setText(!TextUtils.isEmpty(title) ? title : "Без названия");
        textArtist.setText(!TextUtils.isEmpty(artist) ? artist : "Неизвестный исполнитель");

        String playlistName = MediaItemMapper.getPlaylistName(item);
        textPlaylistSource.setText(!TextUtils.isEmpty(playlistName) ? playlistName : DatabaseHelper.BASE_PLAYLIST_NAME);

        String fmt = MediaItemMapper.getFormatLabel(item);
        textFormatBadge.setText(fmt);
        textFormatBadge.setVisibility(View.VISIBLE);

        String coverPath = MediaItemMapper.getCoverPath(item);
        if (!TextUtils.isEmpty(coverPath) && new File(coverPath).exists()) {
            Bitmap bmp = BitmapFactory.decodeFile(coverPath);
            if (bmp != null) {
                imageCover.setPadding(0, 0, 0, 0);
                imageCover.setImageTintList(null);
                imageCover.setImageBitmap(bmp);
                return;
            }
        }
        showPlaceholderArtwork();
    }

    private void renderAudiobookToggle(boolean isAudiobook) {
        int color = ContextCompat.getColor(
                requireContext(),
                isAudiobook ? R.color.accent_secondary : R.color.text_secondary
        );
        iconAudiobook.setImageTintList(ColorStateList.valueOf(color));
        textAudiobookToggle.setTextColor(color);
        btnToggleAudiobook.setBackgroundTintList(isAudiobook
                ? ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.accent_container))
                : null);
    }

    private void showPlaceholderArtwork() {
        int pad = (int) (64 * getResources().getDisplayMetrics().density);
        imageCover.setPadding(pad, pad, pad, pad);
        imageCover.setImageResource(R.drawable.ic_music_note);
        imageCover.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.accent_primary)
        ));
    }

    private void updateQueuePositionLabel() {
        List<MediaItem> queue = playerViewModel.getQueueItems().getValue();
        Integer index = playerViewModel.getCurrentIndex().getValue();
        int total = queue != null ? queue.size() : 0;
        int current = (index != null && total > 0) ? (index + 1) : 0;
        textQueuePos.setText(current + " / " + total);
    }

    private void renderShuffleMode(@Nullable Boolean enabled) {
        boolean active = Boolean.TRUE.equals(enabled);
        int color = ContextCompat.getColor(
                requireContext(),
                active ? R.color.accent_secondary : R.color.text_secondary
        );
        iconShuffle.setImageTintList(ColorStateList.valueOf(color));
        textShuffle.setTextColor(color);
        btnShuffle.setBackgroundTintList(active
                ? ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.accent_container))
                : null);
    }

    private void renderRepeatMode(@Nullable Integer mode) {
        int m = mode != null ? mode : Player.REPEAT_MODE_OFF;
        if (m == Player.REPEAT_MODE_ALL) {
            iconRepeat.setImageResource(R.drawable.ic_repeat);
            textRepeat.setText("Повтор списка");
            applyRepeatActiveStyle(true);
        } else if (m == Player.REPEAT_MODE_ONE) {
            iconRepeat.setImageResource(R.drawable.ic_repeat_one);
            textRepeat.setText("Повтор трека");
            applyRepeatActiveStyle(true);
        } else {
            iconRepeat.setImageResource(R.drawable.ic_repeat);
            textRepeat.setText("1 раз");
            applyRepeatActiveStyle(false);
        }
    }

    private void applyRepeatActiveStyle(boolean active) {
        int color = ContextCompat.getColor(
                requireContext(),
                active ? R.color.accent_secondary : R.color.text_secondary
        );
        iconRepeat.setImageTintList(ColorStateList.valueOf(color));
        textRepeat.setTextColor(color);
        btnRepeat.setBackgroundTintList(active
                ? ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.accent_container))
                : null);
    }

    private void showSpeedBottomSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View sheetView = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_speed, null);
        dialog.setContentView(sheetView);

        TextView valueText = sheetView.findViewById(R.id.text_speed_value);
        Slider slider = sheetView.findViewById(R.id.slider_speed);
        ChipGroup chipGroup = sheetView.findViewById(R.id.chip_group_speed);
        MaterialButton resetBtn = sheetView.findViewById(R.id.btn_speed_reset);

        Float currentSpeedObj = playerViewModel.getPlaybackSpeed().getValue();
        float currentSpeed = currentSpeedObj != null ? currentSpeedObj : 1.0f;
        float snapped = Math.max(0.5f, Math.min(3.0f, Math.round(currentSpeed * 20f) / 20f));

        slider.setValue(snapped);
        valueText.setText(TimeUtils.formatSpeed(snapped));

        slider.addOnChangeListener((s, value, fromUser) -> {
            valueText.setText(TimeUtils.formatSpeed(value));
            if (fromUser) {
                playerViewModel.setPlaybackSpeed(value);
            }
        });

        float[] presets = new float[]{0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f};
        for (float preset : presets) {
            Chip chip = new Chip(requireContext());
            chip.setText(TimeUtils.formatSpeed(preset));
            chip.setCheckable(true);
            chip.setChecked(Math.abs(snapped - preset) < 0.03f);
            chip.setChipBackgroundColor(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(),
                            chip.isChecked() ? R.color.accent_container : R.color.bg_surface_elevated)
            ));
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            chip.setOnClickListener(v -> {
                slider.setValue(preset);
                valueText.setText(TimeUtils.formatSpeed(preset));
                playerViewModel.setPlaybackSpeed(preset);
                dialog.dismiss();
            });
            chipGroup.addView(chip);
        }

        resetBtn.setOnClickListener(v -> {
            slider.setValue(1.0f);
            valueText.setText("1.0x");
            playerViewModel.setPlaybackSpeed(1.0f);
            dialog.dismiss();
        });

        dialog.show();
    }

    private void showQueueBottomSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View sheetView = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_queue, null);
        dialog.setContentView(sheetView);

        TextView header = sheetView.findViewById(R.id.text_queue_header);
        RecyclerView recycler = sheetView.findViewById(R.id.recycler_queue);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));

        QueueAdapter adapter = new QueueAdapter(index -> {
            playerViewModel.jumpToQueueIndex(index);
            dialog.dismiss();
        });
        recycler.setAdapter(adapter);

        List<MediaItem> queue = playerViewModel.getQueueItems().getValue();
        Integer currentIdx = playerViewModel.getCurrentIndex().getValue();
        int idx = currentIdx != null ? currentIdx : 0;
        adapter.submit(queue, idx);
        int count = queue != null ? queue.size() : 0;
        header.setText(getString(R.string.queue_title) + " (" + count + ")");
        if (idx > 0 && idx < count) {
            recycler.scrollToPosition(idx);
        }

        dialog.show();
    }
}

