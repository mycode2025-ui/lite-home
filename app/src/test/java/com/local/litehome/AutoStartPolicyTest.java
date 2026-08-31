package com.local.litehome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AutoStartPolicyTest {
    @Test public void acceptsFreshBootOrWakeEvent() {
        assertTrue(AutoStartPolicy.shouldLaunch(10_000L, 9_000L, 0L, 120_000L, 30_000L));
    }

    @Test public void rejectsStaleOrFutureEvent() {
        assertFalse(AutoStartPolicy.shouldLaunch(200_000L, 1_000L, 0L, 120_000L, 30_000L));
        assertFalse(AutoStartPolicy.shouldLaunch(10_000L, 11_000L, 0L, 120_000L, 30_000L));
    }

    @Test public void debouncesRepeatedLaunch() {
        assertFalse(AutoStartPolicy.shouldLaunch(20_000L, 19_000L, 10_000L, 120_000L, 30_000L));
        assertTrue(AutoStartPolicy.shouldLaunch(50_000L, 49_000L, 10_000L, 120_000L, 30_000L));
    }
}
