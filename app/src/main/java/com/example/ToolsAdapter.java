package com.example;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class ToolsAdapter extends RecyclerView.Adapter<ToolsAdapter.ToolViewHolder> {

    public interface OnToolClickListener {
        void onToolClick(PdfTool tool);
    }

    private List<PdfTool> toolList;
    private OnToolClickListener listener;

    public ToolsAdapter(List<PdfTool> toolList, OnToolClickListener listener) {
        this.toolList = toolList;
        this.listener = listener;
    }

    public void setTools(List<PdfTool> newTools) {
        this.toolList = newTools;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ToolViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_tool_card, parent, false);
        return new ToolViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ToolViewHolder holder, int position) {
        PdfTool tool = toolList.get(position);
        holder.txtTitle.setText(tool.getTitle());
        holder.txtDesc.setText(tool.getDescription());
        holder.imgIcon.setImageResource(tool.getIconResId());

        if (tool.getBadge() != null && !tool.getBadge().isEmpty()) {
            holder.txtBadge.setVisibility(View.VISIBLE);
            holder.txtBadge.setText(tool.getBadge());
        } else {
            holder.txtBadge.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onToolClick(tool);
            }
        });
    }

    @Override
    public int getItemCount() {
        return toolList != null ? toolList.size() : 0;
    }

    static class ToolViewHolder extends RecyclerView.ViewHolder {
        ImageView imgIcon;
        TextView txtTitle, txtDesc, txtBadge;

        public ToolViewHolder(@NonNull View itemView) {
            super(itemView);
            imgIcon = itemView.findViewById(R.id.imgToolIcon);
            txtTitle = itemView.findViewById(R.id.txtToolTitle);
            txtDesc = itemView.findViewById(R.id.txtToolDesc);
            txtBadge = itemView.findViewById(R.id.txtBadge);
        }
    }
}
