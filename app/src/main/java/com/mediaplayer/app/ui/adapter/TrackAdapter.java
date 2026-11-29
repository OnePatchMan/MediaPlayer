package com.mediaplayer.app.ui.adapter;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.mediaplayer.app.R;
import com.mediaplayer.app.model.Track;
import com.mediaplayer.app.util.TimeUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TrackAdapter extends RecyclerView.Adapter<TrackAdapter.TrackViewHolder> {

    public interface Listener {
        void onTrackClick(Track track, int position);
        void onTrackMoreClick(Track track, int position, View anchor);
    }

    private final List<Track> items = new ArrayList<>();
    private final Map<Long, Long> cachedPositions = new HashMap<>();
    private final Listener listener;

    private long activeTrackId = -1L;
    private long activePositionMs = -1L;
    private long activeDurationMs = 0L;

    public TrackAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submitList(List<Track> tracks) {
        items.clear();
        if (tracks != null) {
            items.addAll(tracks);
        }
        notifyDataSetChanged();
    }

    public void setActiveTrackId(long trackId) {
        if (this.activeTrackId != trackId) {
            this.activeTrackId = trackId;
            this.activePositionMs = -1L;
            this.activeDurationMs = 0L;
            notifyDataSetChanged();
        }
    }

    public void setTrackPositions(Map<Long, Long> positions) {
        if (positions == null) return;
        cachedPositions.clear();
        cachedPositions.putAll(positions);
        for (int i = 0; i < items.size(); i++) {
            Track t = items.get(i);
            if (t.isAudiobook() && positions.containsKey(t.getId())) {
                notifyItemChanged(i);
            }
        }
    }

    public void updateActivePlaybackProgress(long posMs, long durMs) {
        if (activeTrackId <= 0) return;
        long oldSec = activePositionMs / 1000L;
        long newSec = posMs / 1000L;
        this.activePositionMs = posMs;
        if (durMs > 0) this.activeDurationMs = durMs;
        if (oldSec == newSec) return;

        for (int i = 0; i < items.size(); i++) {
            Track t = items.get(i);
            if (t.getId() == activeTrackId) {
                if (t.isAudiobook()) {
                    notifyItemChanged(i);
                }
                break;
            }
        }
    }

    @NonNull
    @Override
    public TrackViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_track, parent, false);
        return new TrackViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull TrackViewHolder holder, int position) {
        Track track = items.get(position);
        boolean isActive = track.getId() == activeTrackId;

        holder.title.setText(track.getTitle());
        holder.artist.setText(track.getArtist());
        holder.format.setText(!TextUtils.isEmpty(track.getFormatLabel()) ? track.getFormatLabel() : "AUDIO");

        long dur = (isActive && activeDurationMs > 0) ? activeDurationMs : track.getDurationMs();
        holder.duration.setText(dur > 0 ? TimeUtils.formatTime(dur) : "--:--");

        int titleColor = ContextCompat.getColor(
                holder.itemView.getContext(),
                isActive ? R.color.accent_secondary : R.color.text_primary
        );
        holder.title.setTextColor(titleColor);

        if (track.isAudiobook()) {
            holder.audiobookBadge.setVisibility(View.VISIBLE);
            holder.audiobookProgressContainer.setVisibility(View.VISIBLE);

            long pos = track.getLastPositionMs();
            if (isActive && activePositionMs >= 0) {
                pos = activePositionMs;
            } else if (cachedPositions.containsKey(track.getId())) {
                Long cached = cachedPositions.get(track.getId());
                if (cached != null) pos = cached;
            }

            int pct = Track.computeProgressPercent(pos, dur);
            holder.audiobookProgressBar.setProgress(pct);
            String label = dur > 0
                    ? pct + "% • " + TimeUtils.formatTime(pos)
                    : TimeUtils.formatTime(pos);
            holder.audiobookProgressText.setText(label);
        } else {
            holder.audiobookBadge.setVisibility(View.GONE);
            holder.audiobookProgressContainer.setVisibility(View.GONE);
        }

        if (!TextUtils.isEmpty(track.getCoverPath()) && new File(track.getCoverPath()).exists()) {
            Bitmap bmp = BitmapFactory.decodeFile(track.getCoverPath());
            if (bmp != null) {
                holder.cover.setPadding(0, 0, 0, 0);
                holder.cover.setImageTintList(null);
                holder.cover.setImageBitmap(bmp);
            } else {
                bindPlaceholderCover(holder, isActive);
            }
        } else {
            bindPlaceholderCover(holder, isActive);
        }

        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onTrackClick(items.get(pos), pos);
            }
        });

        holder.more.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onTrackMoreClick(items.get(pos), pos, v);
            }
        });
    }

    private void bindPlaceholderCover(TrackViewHolder holder, boolean isActive) {
        int pad = (int) (10 * holder.itemView.getResources().getDisplayMetrics().density);
        holder.cover.setPadding(pad, pad, pad, pad);
        holder.cover.setImageResource(R.drawable.ic_music_note);
        int tint = ContextCompat.getColor(
                holder.itemView.getContext(),
                isActive ? R.color.accent_secondary : R.color.accent_primary
        );
        holder.cover.setImageTintList(android.content.res.ColorStateList.valueOf(tint));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class TrackViewHolder extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title;
        final TextView artist;
        final TextView format;
        final TextView audiobookBadge;
        final View audiobookProgressContainer;
        final ProgressBar audiobookProgressBar;
        final TextView audiobookProgressText;
        final TextView duration;
        final ImageButton more;

        TrackViewHolder(@NonNull View itemView) {
            super(itemView);
            cover = itemView.findViewById(R.id.item_cover);
            title = itemView.findViewById(R.id.item_title);
            artist = itemView.findViewById(R.id.item_artist);
            format = itemView.findViewById(R.id.item_format);
            audiobookBadge = itemView.findViewById(R.id.item_audiobook_badge);
            audiobookProgressContainer = itemView.findViewById(R.id.item_audiobook_progress_container);
            audiobookProgressBar = itemView.findViewById(R.id.item_audiobook_progress_bar);
            audiobookProgressText = itemView.findViewById(R.id.item_audiobook_progress_text);
            duration = itemView.findViewById(R.id.item_duration);
            more = itemView.findViewById(R.id.item_more);
        }
    }
}
