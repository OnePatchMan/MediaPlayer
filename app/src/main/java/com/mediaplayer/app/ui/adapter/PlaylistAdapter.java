package com.mediaplayer.app.ui.adapter;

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
import com.mediaplayer.app.model.Playlist;
import com.mediaplayer.app.util.TimeUtils;

import java.util.ArrayList;
import java.util.List;

public class PlaylistAdapter extends RecyclerView.Adapter<PlaylistAdapter.PlaylistViewHolder> {

    public interface Listener {
        void onPlaylistClick(Playlist playlist);
        void onPlaylistMoreClick(Playlist playlist, View anchor);
    }

    private final List<Playlist> items = new ArrayList<>();
    private final Listener listener;

    public PlaylistAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submitList(List<Playlist> playlists) {
        items.clear();
        if (playlists != null) {
            items.addAll(playlists);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PlaylistViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_playlist, parent, false);
        return new PlaylistViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull PlaylistViewHolder holder, int position) {
        Playlist playlist = items.get(position);
        holder.name.setText(playlist.getName());
        holder.baseBadge.setVisibility(playlist.isBase() ? View.VISIBLE : View.GONE);

        String info = formatTrackCount(playlist.getTrackCount());
        if (playlist.getTotalDurationMs() > 0) {
            info += " • " + TimeUtils.formatTime(playlist.getTotalDurationMs());
        }
        holder.info.setText(info);

        int iconRes = playlist.isBase() ? R.drawable.ic_library_music : R.drawable.ic_playlist_play;
        int tint = ContextCompat.getColor(
                holder.itemView.getContext(),
                playlist.isBase() ? R.color.accent_secondary : R.color.accent_primary
        );
        holder.icon.setImageResource(iconRes);
        holder.icon.setImageTintList(android.content.res.ColorStateList.valueOf(tint));

        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onPlaylistClick(items.get(pos));
            }
        });

        holder.more.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onPlaylistMoreClick(items.get(pos), v);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static String formatTrackCount(int count) {
        int mod100 = count % 100;
        int mod10 = count % 10;
        if (mod100 >= 11 && mod100 <= 14) return count + " треков";
        if (mod10 == 1) return count + " трек";
        if (mod10 >= 2 && mod10 <= 4) return count + " трека";
        return count + " треков";
    }

    static class PlaylistViewHolder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView name;
        final TextView baseBadge;
        final TextView info;
        final ImageButton more;

        PlaylistViewHolder(@NonNull View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.playlist_icon);
            name = itemView.findViewById(R.id.playlist_name);
            baseBadge = itemView.findViewById(R.id.playlist_base_badge);
            info = itemView.findViewById(R.id.playlist_info);
            more = itemView.findViewById(R.id.playlist_more);
        }
    }
}

