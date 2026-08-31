package com.local.litehome;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

final class AppEntry {
    final String packageName;
    final ComponentName component;
    final String label;
    final Drawable icon;
    final boolean tvOptimized;
    int color;

    AppEntry(String packageName, ComponentName component, String label, Drawable icon,
             boolean tvOptimized) {
        this.packageName = packageName;
        this.component = component;
        this.label = label;
        this.icon = icon;
        this.tvOptimized = tvOptimized;
    }

    String stableId() {
        return component.flattenToString();
    }
}
