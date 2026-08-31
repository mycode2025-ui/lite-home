package com.local.litehome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class FocusAnimationSettingsTest {
    @Test public void invalidValueUsesDefault() {
        assertEquals(300, FocusAnimationSettings.normalize(275));
    }

    @Test public void stepsWithinTvFriendlyPresets() {
        assertEquals(400, FocusAnimationSettings.step(300, 1));
        assertEquals(200, FocusAnimationSettings.step(300, -1));
        assertEquals(0, FocusAnimationSettings.step(0, -1));
        assertEquals(500, FocusAnimationSettings.step(500, 1));
    }

    @Test public void labelsOffAndMilliseconds() {
        assertEquals("关闭", FocusAnimationSettings.label(0));
        assertEquals("300 ms", FocusAnimationSettings.label(300));
    }
}
