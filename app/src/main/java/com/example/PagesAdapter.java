package com.example;

import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.PageViewHolder> {

    public interface OnPageActionListener {
        void onDeletePage(int position);
        void onMoveLeft(int position);
        void onMoveRight(int position);
    }

    public static class PageItem {
        public int originalPageIndex;
        public Bitmap thumbnail;

        public PageItem(int originalPageIndex, Bitmap thumbnail) {
            this.originalPageIndex = originalPageIndex;
            this.thumbnail = thumbnail;
        }
    }

    private List<PageItem> pageItems;
    private OnPageActionListener listener;

    public PagesAdapter(List<PageItem> pageItems, OnPageActionListener listener) {
        this.pageItems = pageItems;
        this.listener = listener;
    }

    @NonNull
    @Override
    public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_page_thumbnail, parent, false);
        return new PageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
        PageItem item = pageItems.get(position);
        holder.txtLabel.setText("Page " + (position + 1) + " (Orig #" + (item.originalPageIndex + 1) + ")");
        holder.imgThumb.setImageBitmap(item.thumbnail);

        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDeletePage(holder.getAdapterPosition());
        });

        holder.btnMoveLeft.setOnClickListener(v -> {
            if (listener != null) listener.onMoveLeft(holder.getAdapterPosition());
        });

        holder.btnMoveRight.setOnClickListener(v -> {
            if (listener != null) listener.onMoveRight(holder.getAdapterPosition());
        });
    }

    @Override
    public int getItemCount() {
        return pageItems != null ? pageItems.size() : 0;
    }

    static class PageViewHolder extends RecyclerView.ViewHolder {
        ImageView imgThumb;
        TextView txtLabel;
        ImageButton btnDelete, btnMoveLeft, btnMoveRight;

        public PageViewHolder(@NonNull View itemView) {
            super(itemView);
            imgThumb = itemView.findViewById(R.id.imgPageThumbnail);
            txtLabel = itemView.findViewById(R.id.txtPageNumberLabel);
            btnDelete = itemView.findViewById(R.id.btnDeletePage);
            btnMoveLeft = itemView.findViewById(R.id.btnMoveLeft);
            btnMoveRight = itemView.findViewById(R.id.btnMoveRight);
        }
    }
}
