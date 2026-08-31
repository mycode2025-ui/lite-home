package com.local.litehome;

final class AutoStartPolicy {
    private AutoStartPolicy() {}

    static boolean shouldLaunch(long now, long eventAt, long lastLaunchAt,
                                long maximumEventAge, long debounceWindow) {
        return eventAt > 0L && now >= eventAt && now - eventAt <= maximumEventAge
                && (lastLaunchAt <= 0L || now < lastLaunchAt
                || now - lastLaunchAt >= debounceWindow);
    }
}
