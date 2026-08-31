package com.local.litehome;

final class ScreensaverSettings {
    static final String PREF_KEY = "screensaver_idle_ms";
    static final int DEFAULT_MS = 0;
    private static final int[] OPTIONS = {0, 60_000, 180_000, 300_000, 600_000};

    private ScreensaverSettings() {}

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
        if (normalized == 0) return "关闭";
        if (normalized == 60_000) return "1 分钟";
        if (normalized == 180_000) return "3 分钟";
        if (normalized == 300_000) return "5 分钟";
        return "10 分钟";
    }
}
