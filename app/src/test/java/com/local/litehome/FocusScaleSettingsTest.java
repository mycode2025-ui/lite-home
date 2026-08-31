package com.local.litehome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class FocusScaleSettingsTest {
    @Test public void invalidValueUsesFifteenPercent() {
        assertEquals(15, FocusScaleSettings.normalize(17));
    }

    @Test public void stepsAndClampsScalePresets() {
        assertEquals(20, FocusScaleSettings.step(15, 1));
        assertEquals(10, FocusScaleSettings.step(15, -1));
        assertEquals(5, FocusScaleSettings.step(5, -1));
        assertEquals(25, FocusScaleSettings.step(25, 1));
    }
}
