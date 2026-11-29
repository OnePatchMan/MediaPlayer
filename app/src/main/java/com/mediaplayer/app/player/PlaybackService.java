package com.mediaplayer.app.player;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.ForwardingPlayer;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.CommandButton;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionResult;

import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.mediaplayer.app.R;
import com.mediaplayer.app.data.DatabaseHelper;
import com.mediaplayer.app.data.LibraryRepository;
import com.mediaplayer.app.data.PlayerPreferences;
import com.mediaplayer.app.model.Playlist;
import com.mediaplayer.app.model.Track;
import com.mediaplayer.app.ui.MainActivity;

import java.util.List;

@OptIn(markerClass = UnstableApi.class)
public class PlaybackService extends MediaSessionService {

    public static final long SEEK_INCREMENT_MS = 10_000L;
    public static final long PREVIOUS_THRESHOLD_MS = 3_000L;

    public static final String CUSTOM_CMD_SEEK_BACK = "com.mediaplayer.app.SEEK_BACK_10";
    public static final String CUSTOM_CMD_SEEK_FORWARD = "com.mediaplayer.app.SEEK_FORWARD_10";

    private ExoPlayer exoPlayer;
    private ForwardingPlayer forwardingPlayer;
    private MediaSession mediaSession;
    private PlayerPreferences prefs;
    private LibraryRepository repository;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable savePositionRunnable = new Runnable() {
        @Override
        public void run() {
            saveCurrentPlaybackPosition(false);
            if (exoPlayer != null && exoPlayer.isPlaying()) {
                handler.postDelayed(this, 2000L);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new PlayerPreferences(this);
        repository = LibraryRepository.getInstance(this);

        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build();

        exoPlayer = new ExoPlayer.Builder(this)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
                .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
                .setMaxSeekToPreviousPositionMs(PREVIOUS_THRESHOLD_MS)
                .build();

        exoPlayer.setRepeatMode(prefs.getRepeatMode());
        exoPlayer.setShuffleModeEnabled(prefs.isShuffleEnabled());
        exoPlayer.setPlaybackSpeed(prefs.getPlaybackSpeed());

        forwardingPlayer = new ForwardingPlayer(exoPlayer) {
            @Override
            public void seekToPrevious() {
                // Requirement 13: if >= 3 seconds have played, return to start of current track
                if (getCurrentPosition() >= PREVIOUS_THRESHOLD_MS) {
                    seekTo(0L);
                } else {
                    super.seekToPrevious();
                }
            }

            @Override
            public void play() {
                restartIfEnded();
                super.play();
            }

            @Override
            public void setPlayWhenReady(boolean playWhenReady) {
                if (playWhenReady) {
                    restartIfEnded();
                }
                super.setPlayWhenReady(playWhenReady);
            }

            private void restartIfEnded() {
                if (getPlaybackState() == Player.STATE_ENDED && getMediaItemCount() > 0) {
                    seekTo(0, 0L);
                }
            }
        };

        exoPlayer.addListener(new Player.Listener() {
            @Override
            public void onRepeatModeChanged(int repeatMode) {
                prefs.setRepeatMode(repeatMode);
            }

            @Override
            public void onShuffleModeEnabledChanged(boolean shuffleModeEnabled) {
                prefs.setShuffleEnabled(shuffleModeEnabled);
            }

            @Override
            public void onPlaybackParametersChanged(@NonNull PlaybackParameters playbackParameters) {
                prefs.setPlaybackSpeed(playbackParameters.speed);
            }

            @Override
            public void onPositionDiscontinuity(
                    @NonNull Player.PositionInfo oldPosition,
                    @NonNull Player.PositionInfo newPosition,
                    int reason
            ) {
                if (oldPosition.mediaItem != null
                        && (oldPosition.mediaItemIndex != newPosition.mediaItemIndex
                        || reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION)) {
                    long oldTrackId = MediaItemMapper.getTrackId(oldPosition.mediaItem);
                    if (oldTrackId > 0) {
                        repository.updateTrackPositionAsync(oldTrackId, oldPosition.positionMs, 0L, true);
                    }
                }
            }

            @Override
            public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
                if (mediaItem != null) {
                    long trackId = MediaItemMapper.getTrackId(mediaItem);
                    long playlistId = MediaItemMapper.getPlaylistId(mediaItem);
                    if (trackId > 0) prefs.setLastTrackId(trackId);
                    if (playlistId > 0) prefs.setLastPlaylistId(playlistId);

                    if (trackId > 0 && (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
                            || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)) {
                        repository.getTrackByIdAsync(trackId, track -> {
                            if (exoPlayer == null || track == null || !track.isAudiobook()) return;
                            MediaItem active = exoPlayer.getCurrentMediaItem();
                            if (active == null || MediaItemMapper.getTrackId(active) != trackId) return;
                            long saved = track.getLastPositionMs();
                            long dur = track.getDurationMs() > 0 ? track.getDurationMs() : exoPlayer.getDuration();
                            if (saved > 0 && (dur <= 0 || saved < dur - 3000L)
                                    && exoPlayer.getCurrentPosition() < 2000L) {
                                exoPlayer.seekTo(saved);
                            }
                        });
                    }
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                handler.removeCallbacks(savePositionRunnable);
                if (isPlaying) {
                    handler.postDelayed(savePositionRunnable, 2000L);
                } else {
                    saveCurrentPlaybackPosition(true);
                }
            }

            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_ENDED) {
                    saveCurrentPlaybackPosition(true);
                } else if (playbackState == Player.STATE_READY) {
                    saveCurrentPlaybackPosition(false);
                }
            }
        });

        Intent openAppIntent = new Intent(this, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent sessionActivity = PendingIntent.getActivity(
                this,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        SessionCommand seekBackCmd = new SessionCommand(CUSTOM_CMD_SEEK_BACK, Bundle.EMPTY);
        SessionCommand seekForwardCmd = new SessionCommand(CUSTOM_CMD_SEEK_FORWARD, Bundle.EMPTY);

        CommandButton seekBackButton = new CommandButton.Builder()
                .setDisplayName("-10с")
                .setIconResId(R.drawable.ic_replay_10)
                .setSessionCommand(seekBackCmd)
                .build();

        CommandButton seekForwardButton = new CommandButton.Builder()
                .setDisplayName("+10с")
                .setIconResId(R.drawable.ic_forward_10)
                .setSessionCommand(seekForwardCmd)
                .build();

        mediaSession = new MediaSession.Builder(this, forwardingPlayer)
                .setSessionActivity(sessionActivity)
                .setCustomLayout(ImmutableList.of(seekBackButton, seekForwardButton))
                .setCallback(new MediaSession.Callback() {
                    @NonNull
                    @Override
                    public MediaSession.ConnectionResult onConnect(
                            @NonNull MediaSession session,
                            @NonNull MediaSession.ControllerInfo controller
                    ) {
                        MediaSession.ConnectionResult defaultResult =
                                MediaSession.Callback.super.onConnect(session, controller);
                        return new MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                                .setAvailableSessionCommands(
                                        defaultResult.availableSessionCommands.buildUpon()
                                                .add(seekBackCmd)
                                                .add(seekForwardCmd)
                                                .build()
                                )
                                .setAvailablePlayerCommands(defaultResult.availablePlayerCommands)
                                .build();
                    }

                    @NonNull
                    @Override
                    public ListenableFuture<SessionResult> onCustomCommand(
                            @NonNull MediaSession session,
                            @NonNull MediaSession.ControllerInfo controller,
                            @NonNull SessionCommand customCommand,
                            @NonNull Bundle args
                    ) {
                        if (CUSTOM_CMD_SEEK_BACK.equals(customCommand.customAction)) {
                            forwardingPlayer.seekBack();
                            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
                        } else if (CUSTOM_CMD_SEEK_FORWARD.equals(customCommand.customAction)) {
                            forwardingPlayer.seekForward();
                            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
                        }
                        return MediaSession.Callback.super.onCustomCommand(
                                session, controller, customCommand, args);
                    }
                })
                .build();

        restoreLastQueueIfEmpty();
    }

    private void restoreLastQueueIfEmpty() {
        if (exoPlayer.getMediaItemCount() > 0) return;
        long lastPlaylistId = prefs.getLastPlaylistId();
        long lastTrackId = prefs.getLastTrackId();
        long lastPosMs = prefs.getLastPositionMs();

        repository.getPlaylistByIdAsync(lastPlaylistId, playlist -> {
            long targetPlaylistId = playlist != null ? playlist.getId() : DatabaseHelper.BASE_PLAYLIST_ID;
            String playlistName = playlist != null ? playlist.getName() : DatabaseHelper.BASE_PLAYLIST_NAME;

            repository.getTracksForPlaylistAsync(targetPlaylistId, tracks -> {
                if (exoPlayer == null || exoPlayer.getMediaItemCount() > 0 || tracks.isEmpty()) {
                    return;
                }
                int startIndex = 0;
                for (int i = 0; i < tracks.size(); i++) {
                    if (tracks.get(i).getId() == lastTrackId) {
                        startIndex = i;
                        break;
                    }
                }
                List<MediaItem> items = MediaItemMapper.toMediaItems(tracks, targetPlaylistId, playlistName);
                exoPlayer.setMediaItems(items, startIndex, lastPosMs);
                exoPlayer.prepare();
            });
        });
    }

    private void saveCurrentPlaybackPosition(boolean refreshPlaylists) {
        if (exoPlayer == null || exoPlayer.getMediaItemCount() == 0) return;
        MediaItem current = exoPlayer.getCurrentMediaItem();
        if (current == null) return;
        long pos = Math.max(0L, exoPlayer.getCurrentPosition());
        long dur = Math.max(0L, exoPlayer.getDuration());
        long trackId = MediaItemMapper.getTrackId(current);
        long playlistId = MediaItemMapper.getPlaylistId(current);
        if (trackId > 0) {
            prefs.setLastTrackId(trackId);
            repository.updateTrackPositionAsync(trackId, pos, dur, refreshPlaylists);
        }
        if (playlistId > 0) {
            prefs.setLastPlaylistId(playlistId);
        }
        prefs.setLastPositionMs(pos);
    }

    @Nullable
    @Override
    public MediaSession onGetSession(@NonNull MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onTaskRemoved(@Nullable Intent rootIntent) {
        Player player = mediaSession != null ? mediaSession.getPlayer() : null;
        if (player == null
                || !player.getPlayWhenReady()
                || player.getMediaItemCount() == 0
                || player.getPlaybackState() == Player.STATE_ENDED) {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(savePositionRunnable);
        saveCurrentPlaybackPosition(true);
        if (mediaSession != null) {
            mediaSession.release();
            mediaSession = null;
        }
        if (exoPlayer != null) {
            exoPlayer.release();
            exoPlayer = null;
        }
        super.onDestroy();
    }
}
