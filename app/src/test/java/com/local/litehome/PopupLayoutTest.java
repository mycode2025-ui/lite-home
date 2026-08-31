package com.local.litehome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PopupLayoutTest {
    @Test public void placesMenuBelowTopRowAndAboveBottomRow() {
        PopupLayout.Box top = PopupLayout.place(1920, 1080, 100, 100, 380, 250,
                420, 300, 38, 18);
        PopupLayout.Box bottom = PopupLayout.place(1920, 1080, 100, 780, 380, 930,
                420, 300, 38, 18);
        assertTrue(top.belowAnchor);
        assertFalse(bottom.belowAnchor);
    }

    @Test public void clampsBothEdgesWithoutChangingMenuSize() {
        PopupLayout.Box left = PopupLayout.place(1920, 1080, 0, 100, 200, 250,
                420, 300, 38, 18);
        PopupLayout.Box right = PopupLayout.place(1920, 1080, 1750, 100, 1910, 250,
                420, 300, 38, 18);
        assertEquals(38f, left.left, .01f);
        assertEquals(1882f, right.right, .01f);
        assertEquals(420f, left.right - left.left, .01f);
        assertEquals(420f, right.right - right.left, .01f);
    }
}
