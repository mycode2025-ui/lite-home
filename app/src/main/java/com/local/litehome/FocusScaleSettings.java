package com.local.litehome;

final class FocusScaleSettings {
    static final String PREF_KEY = "focus_scale_percent";
    static final int DEFAULT_PERCENT = 15;
    private static final int[] OPTIONS = {5, 10, 15, 20, 25};

    private FocusScaleSettings() {}

    static int normalize(int value) {
        for (int option : OPTIONS) if (value == option) return value;
        return DEFAULT_PERCENT;
    }

    static int step(int current, int direction) {
        int normalized = normalize(current);
        int index = 0;
        while (index < OPTIONS.length && OPTIONS[index] != normalized) index++;
        int next = Math.max(0, Math.min(OPTIONS.length - 1, index + Integer.signum(direction)));
        return OPTIONS[next];
    }

    static String label(int value) {
        return normalize(value) + "%";
    }
}
