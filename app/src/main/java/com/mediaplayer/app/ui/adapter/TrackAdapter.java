package com.mediaplayer.app.ui.adapter;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.mediaplayer.app.R;
import com.mediaplayer.app.model.Track;
import com.mediaplayer.app.util.TimeUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class TrackAdapter extends RecyclerView.Adapter<TrackAdapter.TrackViewHolder> {

    public interface Listener {
        void onTrackClick(Track track, int position);
        void onTrackMoreClick(Track track, int position, View anchor);
    }

    private final List<Track> items = new ArrayList<>();
    private final Listener listener;
    private long activeTrackId = -1L;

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
            notifyDataSetChanged();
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
        holder.duration.setText(track.getDurationMs() > 0 ? TimeUtils.formatTime(track.getDurationMs()) : "--:--");

        int titleColor = ContextCompat.getColor(
                holder.itemView.getContext(),
                isActive ? R.color.accent_secondary : R.color.text_primary
        );
        holder.title.setTextColor(titleColor);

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
        final TextView duration;
        final ImageButton more;

        TrackViewHolder(@NonNull View itemView) {
            super(itemView);
            cover = itemView.findViewById(R.id.item_cover);
            title = itemView.findViewById(R.id.item_title);
            artist = itemView.findViewById(R.id.item_artist);
            format = itemView.findViewById(R.id.item_format);
            duration = itemView.findViewById(R.id.item_duration);
            more = itemView.findViewById(R.id.item_more);
        }
    }
}

