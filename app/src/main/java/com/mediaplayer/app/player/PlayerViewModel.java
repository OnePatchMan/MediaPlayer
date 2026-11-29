package com.mediaplayer.app.player;

import android.app.Application;
import android.content.ComponentName;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;
import com.mediaplayer.app.data.DatabaseHelper;
import com.mediaplayer.app.data.LibraryRepository;
import com.mediaplayer.app.data.PlayerPreferences;
import com.mediaplayer.app.model.Track;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

public class PlayerViewModel extends AndroidViewModel {

    private final LibraryRepository repository;
    private final PlayerPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private ListenableFuture<MediaController> controllerFuture;
    @Nullable
    private MediaController controller;
    @Nullable
    private Runnable pendingControllerAction;

    private final MutableLiveData<MediaItem> currentMediaItem = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isPlaying = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> playbackState = new MutableLiveData<>(Player.STATE_IDLE);
    private final MutableLiveData<Integer> repeatMode = new MutableLiveData<>(Player.REPEAT_MODE_OFF);
    private final MutableLiveData<Boolean> shuffleEnabled = new MutableLiveData<>(false);
    private final MutableLiveData<Float> playbackSpeed = new MutableLiveData<>(1.0f);
    private final MutableLiveData<Long> positionMs = new MutableLiveData<>(0L);
    private final MutableLiveData<Long> durationMs = new MutableLiveData<>(0L);
    private final MutableLiveData<Long> currentTrackId = new MutableLiveData<>(-1L);
    private final MutableLiveData<Long> currentPlaylistId = new MutableLiveData<>(DatabaseHelper.BASE_PLAYLIST_ID);
    private final MutableLiveData<Integer> currentIndex = new MutableLiveData<>(0);
    private final MutableLiveData<List<MediaItem>> queueItems = new MutableLiveData<>(new ArrayList<>());

    private boolean isUserScrubbing = false;

    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            if (controller != null && !isUserScrubbing) {
                long pos = Math.max(0L, controller.getCurrentPosition());
                long dur = Math.max(0L, controller.getDuration());
                positionMs.setValue(pos);
                if (dur > 0) {
                    durationMs.setValue(dur);
                }
            }
            if (controller != null && controller.isPlaying()) {
                handler.postDelayed(this, 250L);
            }
        }
    };

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onIsPlayingChanged(boolean playing) {
            isPlaying.setValue(playing);
            handler.removeCallbacks(progressUpdater);
            if (playing) {
                handler.post(progressUpdater);
            } else {
                syncPositionNow();
            }
        }

        @Override
        public void onPlaybackStateChanged(int state) {
            playbackState.setValue(state);
            syncPositionNow();
        }

        @Override
        public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
            syncFullState();
        }

        @Override
        public void onTimelineChanged(@NonNull Timeline timeline, int reason) {
            syncQueue();
            syncPositionNow();
        }

        @Override
        public void onRepeatModeChanged(int mode) {
            repeatMode.setValue(mode);
        }

        @Override
        public void onShuffleModeEnabledChanged(boolean enabled) {
            shuffleEnabled.setValue(enabled);
        }

        @Override
        public void onPlaybackParametersChanged(@NonNull PlaybackParameters params) {
            playbackSpeed.setValue(params.speed);
        }

        @Override
        public void onPositionDiscontinuity(
                @NonNull Player.PositionInfo oldPosition,
                @NonNull Player.PositionInfo newPosition,
                int reason
        ) {
            syncPositionNow();
        }
    };

    public PlayerViewModel(@NonNull Application application) {
        super(application);
        repository = LibraryRepository.getInstance(application);
        prefs = new PlayerPreferences(application);
        repeatMode.setValue(prefs.getRepeatMode());
        shuffleEnabled.setValue(prefs.isShuffleEnabled());
        playbackSpeed.setValue(prefs.getPlaybackSpeed());
        connectController();
    }

    private void connectController() {
        Application app = getApplication();
        SessionToken token = new SessionToken(app, new ComponentName(app, PlaybackService.class));
        controllerFuture = new MediaController.Builder(app, token).buildAsync();
        controllerFuture.addListener(() -> {
            try {
                controller = controllerFuture.get();
                controller.addListener(playerListener);
                if (pendingControllerAction != null) {
                    Runnable action = pendingControllerAction;
                    pendingControllerAction = null;
                    action.run();
                }
                syncFullState();
                if (controller.isPlaying()) {
                    handler.post(progressUpdater);
                }
            } catch (ExecutionException | InterruptedException ignored) {
            }
        }, ContextCompat.getMainExecutor(app));
    }

    private void syncFullState() {
        if (controller == null) return;
        MediaItem item = controller.getCurrentMediaItem();
        currentMediaItem.setValue(item);
        isPlaying.setValue(controller.isPlaying());
        playbackState.setValue(controller.getPlaybackState());
        repeatMode.setValue(controller.getRepeatMode());
        shuffleEnabled.setValue(controller.getShuffleModeEnabled());
        playbackSpeed.setValue(controller.getPlaybackParameters().speed);
        currentIndex.setValue(controller.getCurrentMediaItemIndex());
        currentTrackId.setValue(MediaItemMapper.getTrackId(item));
        long pid = MediaItemMapper.getPlaylistId(item);
        if (pid > 0) {
            currentPlaylistId.setValue(pid);
        }
        syncQueue();
        syncPositionNow();
    }

    private void syncQueue() {
        if (controller == null) return;
        int count = controller.getMediaItemCount();
        List<MediaItem> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(controller.getMediaItemAt(i));
        }
        queueItems.setValue(list);
        currentIndex.setValue(controller.getCurrentMediaItemIndex());
    }

    private void syncPositionNow() {
        if (controller == null) return;
        if (!isUserScrubbing) {
            positionMs.setValue(Math.max(0L, controller.getCurrentPosition()));
        }
        long dur = controller.getDuration();
        if (dur > 0) {
            durationMs.setValue(dur);
        } else {
            MediaItem item = controller.getCurrentMediaItem();
            if (item != null && item.mediaMetadata.extras != null) {
                durationMs.setValue(item.mediaMetadata.extras.getLong(MediaItemMapper.EXTRA_DURATION_MS, 0L));
            } else {
                durationMs.setValue(0L);
            }
        }
    }

    public LiveData<MediaItem> getCurrentMediaItem() {
        return currentMediaItem;
    }

    public LiveData<Boolean> getIsPlaying() {
        return isPlaying;
    }

    public LiveData<Integer> getPlaybackState() {
        return playbackState;
    }

    public LiveData<Integer> getRepeatMode() {
        return repeatMode;
    }

    public LiveData<Boolean> getShuffleEnabled() {
        return shuffleEnabled;
    }

    public LiveData<Float> getPlaybackSpeed() {
        return playbackSpeed;
    }

    public LiveData<Long> getPositionMs() {
        return positionMs;
    }

    public LiveData<Long> getDurationMs() {
        return durationMs;
    }

    public LiveData<Long> getCurrentTrackId() {
        return currentTrackId;
    }

    public LiveData<Long> getCurrentPlaylistId() {
        return currentPlaylistId;
    }

    public LiveData<Integer> getCurrentIndex() {
        return currentIndex;
    }

    public LiveData<List<MediaItem>> getQueueItems() {
        return queueItems;
    }

    public void setUserScrubbing(boolean scrubbing) {
        isUserScrubbing = scrubbing;
        if (!scrubbing) {
            syncPositionNow();
        }
    }

    public void playTracks(@NonNull List<Track> tracks, int startIndex, long playlistId, String playlistName) {
        if (tracks.isEmpty()) return;
        if (controller == null) {
            pendingControllerAction = () -> playTracks(tracks, startIndex, playlistId, playlistName);
            return;
        }
        // Save current track position before switching
        MediaItem prevItem = controller.getCurrentMediaItem();
        if (prevItem != null) {
            long prevId = MediaItemMapper.getTrackId(prevItem);
            if (prevId > 0) {
                repository.updateTrackPositionAsync(
                        prevId,
                        Math.max(0L, controller.getCurrentPosition()),
                        Math.max(0L, controller.getDuration()),
                        true
                );
            }
        }

        int safeIndex = Math.max(0, Math.min(startIndex, tracks.size() - 1));
        Track target = tracks.get(safeIndex);

        // If tapping the currently loaded track in the same playlist, just ensure playback
        if (prevItem != null
                && MediaItemMapper.getTrackId(prevItem) == target.getId()
                && MediaItemMapper.getPlaylistId(prevItem) == playlistId
                && controller.getMediaItemCount() > 0) {
            if (!controller.isPlaying()) {
                if (controller.getPlaybackState() == Player.STATE_ENDED) {
                    controller.seekTo(0L);
                }
                controller.play();
            }
            return;
        }

        long startPos = 0L;
        if (target.isAudiobook()) {
            long saved = target.getLastPositionMs();
            Map<Long, Long> cache = repository.getTrackPositionsLiveData().getValue();
            if (cache != null && cache.containsKey(target.getId())) {
                Long cachedPos = cache.get(target.getId());
                if (cachedPos != null) {
                    saved = cachedPos;
                }
            }
            long dur = target.getDurationMs();
            if (saved > 0 && (dur <= 0 || saved < dur - 3000L)) {
                startPos = saved;
            }
        }

        List<MediaItem> items = MediaItemMapper.toMediaItems(tracks, playlistId, playlistName);
        controller.setMediaItems(items, safeIndex, startPos);
        controller.prepare();
        controller.play();
    }

    public void playPlaylist(long playlistId, boolean enableShuffle) {
        repository.getPlaylistByIdAsync(playlistId, playlist -> {
            String name = playlist != null ? playlist.getName() : DatabaseHelper.BASE_PLAYLIST_NAME;
            repository.getTracksForPlaylistAsync(playlistId, tracks -> {
                if (tracks.isEmpty() || controller == null) return;
                controller.setShuffleModeEnabled(enableShuffle);
                playTracks(tracks, 0, playlistId, name);
            });
        });
    }

    public void togglePlayPause() {
        if (controller == null) return;
        if (controller.isPlaying()) {
            controller.pause();
        } else {
            if (controller.getPlaybackState() == Player.STATE_ENDED && controller.getMediaItemCount() > 0) {
                controller.seekTo(0, 0L);
            }
            controller.play();
        }
    }

    public void seekToNext() {
        if (controller == null) return;
        if (controller.hasNextMediaItem() || controller.getRepeatMode() == Player.REPEAT_MODE_ALL) {
            controller.seekToNext();
        }
    }

    public void seekToPrevious() {
        if (controller == null) return;
        // Delegates to PlaybackService's ForwardingPlayer (>= 3s restarts current track)
        controller.seekToPrevious();
    }

    public void seekBack10() {
        if (controller == null) return;
        controller.seekBack();
        syncPositionNow();
    }

    public void seekForward10() {
        if (controller == null) return;
        controller.seekForward();
        syncPositionNow();
    }

    public void seekTo(long posMs) {
        if (controller == null) return;
        long clamped = Math.max(0L, posMs);
        controller.seekTo(clamped);
        positionMs.setValue(clamped);
        MediaItem cur = controller.getCurrentMediaItem();
        if (cur != null) {
            long trackId = MediaItemMapper.getTrackId(cur);
            if (trackId > 0) {
                repository.updateTrackPositionAsync(trackId, clamped, Math.max(0L, controller.getDuration()), false);
            }
        }
    }

    public void cycleRepeatMode() {
        if (controller == null) return;
        int current = controller.getRepeatMode();
        int next;
        if (current == Player.REPEAT_MODE_OFF) {
            next = Player.REPEAT_MODE_ALL;
        } else if (current == Player.REPEAT_MODE_ALL) {
            next = Player.REPEAT_MODE_ONE;
        } else {
            next = Player.REPEAT_MODE_OFF;
        }
        controller.setRepeatMode(next);
    }

    public void toggleShuffle() {
        if (controller == null) return;
        controller.setShuffleModeEnabled(!controller.getShuffleModeEnabled());
    }

    public void setPlaybackSpeed(float speed) {
        if (controller == null) return;
        float clamped = Math.max(0.25f, Math.min(3.0f, speed));
        controller.setPlaybackSpeed(clamped);
    }

    public void jumpToQueueIndex(int index) {
        if (controller == null) return;
        if (index >= 0 && index < controller.getMediaItemCount()) {
            controller.seekTo(index, 0L);
            controller.play();
        }
    }

    @Override
    protected void onCleared() {
        handler.removeCallbacks(progressUpdater);
        if (controller != null) {
            controller.removeListener(playerListener);
        }
        if (controllerFuture != null) {
            MediaController.releaseFuture(controllerFuture);
        }
        super.onCleared();
    }
}
