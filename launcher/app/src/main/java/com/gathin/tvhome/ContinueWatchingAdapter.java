package com.gathin.tvhome;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** RecyclerView adapter for the native Continue watching strip. */
public final class ContinueWatchingAdapter
        extends RecyclerView.Adapter<ContinueWatchingAdapter.ViewHolder> {
    public interface Listener { void onContinueClick(WatchNextItem item); }

    private final PosterLoader loader;
    private final Listener listener;
    private final List<WatchNextItem> items = new ArrayList<>();
    private final Set<ImageView> boundPosters = Collections.newSetFromMap(
            new IdentityHashMap<ImageView, Boolean>());

    public ContinueWatchingAdapter(PosterLoader loader, Listener listener) {
        this.loader = loader;
        this.listener = listener;
        setHasStableIds(true);
    }

    public void submitItems(List<WatchNextItem> source) {
        items.clear();
        if (source != null) items.addAll(source);
        notifyDataSetChanged();
    }

    public void clear() {
        for (ImageView poster : new ArrayList<>(boundPosters)) loader.cancel(poster);
        boundPosters.clear();
        items.clear();
        notifyDataSetChanged();
    }

    public int positionOfRowId(long rowId) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).rowId == rowId) return i;
        }
        return -1;
    }

    @Override public long getItemId(int position) { return items.get(position).rowId; }
    @Override public int getItemCount() { return items.size(); }

    @NonNull @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(
                R.layout.continue_watching_item, parent, false);
        return new ViewHolder(view);
    }

    @Override public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        WatchNextItem item = items.get(position);
        holder.item = item;
        holder.card.setOnClickListener(v -> {
            if (listener != null && holder.item != null) listener.onContinueClick(holder.item);
        });
        loader.cancel(holder.poster);
        boundPosters.add(holder.poster);
        holder.poster.setImageResource(R.drawable.continue_watching_placeholder);
        holder.poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        holder.poster.setPadding(0, 0, 0, 0);
        holder.title.setText(item.displayTitle());
        holder.app.setText(item.applicationLabel == null ? "" : item.applicationLabel);
        if (item.posterArtUri != null && !item.posterArtUri.trim().isEmpty()) {
            loader.load(item.posterArtUri, holder.poster);
        } else {
            // History rows (e.g. YouTube) have no poster: show the app's icon on the card.
            try {
                android.content.pm.ApplicationInfo ai = holder.poster.getContext().getPackageManager()
                        .getApplicationInfo(item.packageName, 0);
                android.graphics.drawable.Drawable icon = holder.poster.getContext().getPackageManager()
                        .getApplicationIcon(ai);
                if (icon != null) {
                    float d = holder.poster.getContext().getResources().getDisplayMetrics().density;
                    holder.poster.setPadding((int) (44 * d), (int) (12 * d), (int) (44 * d), (int) (12 * d));
                    holder.poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    holder.poster.setImageDrawable(icon);
                }
            } catch (Exception ignored) { }
        }
    }

    @Override public void onViewRecycled(@NonNull ViewHolder holder) {
        loader.cancel(holder.poster);
        boundPosters.remove(holder.poster);
        holder.item = null;
        super.onViewRecycled(holder);
    }

    public static final class ViewHolder extends RecyclerView.ViewHolder {
        final View card;
        final ImageView poster;
        final TextView title;
        final TextView app;
        WatchNextItem item;

        ViewHolder(@NonNull View view) {
            super(view);
            card = view.findViewById(R.id.cw_card);
            poster = view.findViewById(R.id.cw_poster);
            title = view.findViewById(R.id.cw_title);
            app = view.findViewById(R.id.cw_app);
        }
    }
}
