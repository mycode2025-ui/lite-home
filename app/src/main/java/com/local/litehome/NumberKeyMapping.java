package com.local.litehome;

import android.view.KeyEvent;

/** Maps remote-control digit keys (0-9) to a saved shortcut app package. */
final class NumberKeyMapping {
    static final int DIGIT_COUNT = 10;

    private NumberKeyMapping() {}

    /** Returns 0-9 for a digit key (including numpad), or -1 when the key is not a digit. */
    static int digitForKeyCode(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            return keyCode - KeyEvent.KEYCODE_0;
        }
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) {
            return keyCode - KeyEvent.KEYCODE_NUMPAD_0;
        }
        return -1;
    }

    static String prefKey(int digit) {
        return "number_key_" + digit;
    }
}
