package com.local.litehome;

final class GridNavigation {
    private GridNavigation() {}

    static int down(int selected, int size, int columns) {
        if (selected < 0 || selected >= size || columns <= 0) return selected;
        int nextRowStart = (selected / columns + 1) * columns;
        if (nextRowStart >= size) return selected;
        return Math.min(nextRowStart + selected % columns, size - 1);
    }
}
