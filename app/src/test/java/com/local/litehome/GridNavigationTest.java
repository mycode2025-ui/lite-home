package com.local.litehome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GridNavigationTest {
    @Test public void downKeepsColumnInCompleteRows() {
        assertEquals(17, GridNavigation.down(12, 20, 5));
    }

    @Test public void downChoosesNearestIconInPartialLastRow() {
        assertEquals(17, GridNavigation.down(14, 18, 5));
    }

    @Test public void downStopsOnLastRow() {
        assertEquals(17, GridNavigation.down(17, 18, 5));
    }
}
