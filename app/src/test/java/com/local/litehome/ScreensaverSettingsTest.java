package com.local.litehome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class ScreensaverSettingsTest {
    @Test public void invalidValueUsesOff() {
        assertEquals(0, ScreensaverSettings.normalize(90_000));
    }

    @Test public void stepsAndClampsIdlePresets() {
        assertEquals(60_000, ScreensaverSettings.step(0, 1));
        assertEquals(0, ScreensaverSettings.step(0, -1));
        assertEquals(180_000, ScreensaverSettings.step(60_000, 1));
        assertEquals(600_000, ScreensaverSettings.step(600_000, 1));
        assertEquals(300_000, ScreensaverSettings.step(600_000, -1));
    }

    @Test public void labelsOffAndMinutes() {
        assertEquals("关闭", ScreensaverSettings.label(0));
        assertEquals("1 分钟", ScreensaverSettings.label(60_000));
        assertEquals("3 分钟", ScreensaverSettings.label(180_000));
        assertEquals("5 分钟", ScreensaverSettings.label(300_000));
        assertEquals("10 分钟", ScreensaverSettings.label(600_000));
        assertEquals("关闭", ScreensaverSettings.label(12_000));
    }
}
