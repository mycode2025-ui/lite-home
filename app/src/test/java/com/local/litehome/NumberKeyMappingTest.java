package com.local.litehome;

import android.view.KeyEvent;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class NumberKeyMappingTest {
    @Test public void mapsMainDigitRow() {
        assertEquals(0, NumberKeyMapping.digitForKeyCode(KeyEvent.KEYCODE_0));
        assertEquals(9, NumberKeyMapping.digitForKeyCode(KeyEvent.KEYCODE_9));
        assertEquals(5, NumberKeyMapping.digitForKeyCode(KeyEvent.KEYCODE_5));
    }

    @Test public void mapsNumpadDigits() {
        assertEquals(0, NumberKeyMapping.digitForKeyCode(KeyEvent.KEYCODE_NUMPAD_0));
        assertEquals(9, NumberKeyMapping.digitForKeyCode(KeyEvent.KEYCODE_NUMPAD_9));
    }

    @Test public void rejectsNonDigitKeys() {
        assertEquals(-1, NumberKeyMapping.digitForKeyCode(KeyEvent.KEYCODE_DPAD_CENTER));
        assertEquals(-1, NumberKeyMapping.digitForKeyCode(KeyEvent.KEYCODE_BACK));
        assertEquals(-1, NumberKeyMapping.digitForKeyCode(KeyEvent.KEYCODE_A));
    }

    @Test public void prefKeysAreDistinctPerDigit() {
        assertEquals("number_key_0", NumberKeyMapping.prefKey(0));
        assertEquals("number_key_9", NumberKeyMapping.prefKey(9));
    }
}
