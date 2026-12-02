package com.example;

public class PdfTool {
    private String id;
    private String title;
    private String description;
    private String category;
    private int iconResId;
    private String badge;

    public PdfTool(String id, String title, String description, String category, int iconResId, String badge) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.category = category;
        this.iconResId = iconResId;
        this.badge = badge;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getCategory() { return category; }
    public int getIconResId() { return iconResId; }
    public String getBadge() { return badge; }
}
