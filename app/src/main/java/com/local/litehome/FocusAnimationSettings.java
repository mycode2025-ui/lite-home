package com.local.litehome;

final class FocusAnimationSettings {
    static final String PREF_KEY = "focus_animation_ms";
    static final int DEFAULT_MS = 300;
    private static final int[] OPTIONS = {0, 100, 200, 300, 400, 500};

    private FocusAnimationSettings() {}

    static int normalize(int value) {
        for (int option : OPTIONS) if (value == option) return value;
        return DEFAULT_MS;
    }

    static int step(int current, int direction) {
        int normalized = normalize(current);
        int index = 0;
        while (index < OPTIONS.length && OPTIONS[index] != normalized) index++;
        int next = Math.max(0, Math.min(OPTIONS.length - 1, index + Integer.signum(direction)));
        return OPTIONS[next];
    }

    static String label(int value) {
        int normalized = normalize(value);
        return normalized == 0 ? "关闭" : normalized + " ms";
    }
}
