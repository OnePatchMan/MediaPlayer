package com.mediaplayer.app.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.recyclerview.widget.RecyclerView;

import com.mediaplayer.app.R;

import java.util.ArrayList;
import java.util.List;

public class QueueAdapter extends RecyclerView.Adapter<QueueAdapter.QueueViewHolder> {

    public interface Listener {
        void onQueueItemClick(int index);
    }

    private final List<MediaItem> items = new ArrayList<>();
    private final Listener listener;
    private int currentIndex = 0;

    public QueueAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<MediaItem> queue, int currentIndex) {
        items.clear();
        if (queue != null) {
            items.addAll(queue);
        }
        this.currentIndex = currentIndex;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public QueueViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_queue_track, parent, false);
        return new QueueViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull QueueViewHolder holder, int position) {
        MediaItem item = items.get(position);
        boolean isCurrent = position == currentIndex;

        holder.index.setText(String.valueOf(position + 1));
        CharSequence title = item.mediaMetadata.title != null ? item.mediaMetadata.title : "Без названия";
        CharSequence artist = item.mediaMetadata.artist != null ? item.mediaMetadata.artist : "";
        holder.title.setText(title);
        holder.artist.setText(artist);

        holder.playingBadge.setVisibility(isCurrent ? View.VISIBLE : View.GONE);
        int color = ContextCompat.getColor(
                holder.itemView.getContext(),
                isCurrent ? R.color.accent_secondary : R.color.text_primary
        );
        holder.title.setTextColor(color);

        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onQueueItemClick(pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class QueueViewHolder extends RecyclerView.ViewHolder {
        final TextView index;
        final TextView title;
        final TextView artist;
        final TextView playingBadge;

        QueueViewHolder(@NonNull View itemView) {
            super(itemView);
            index = itemView.findViewById(R.id.queue_index);
            title = itemView.findViewById(R.id.queue_title);
            artist = itemView.findViewById(R.id.queue_artist);
            playingBadge = itemView.findViewById(R.id.queue_playing_badge);
        }
    }
}

