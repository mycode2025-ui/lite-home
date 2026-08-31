package com.local.litehome;

import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;

/** Turns a mouse into a small TV remote without adding touch-only UI. */
final class MouseRemote {
    interface KeyHandler {
        boolean handle(int keyCode);
    }

    interface TapHandler {
        boolean handle(float x, float y);
    }

    private static final long LONG_CLICK_MS = 650L;
    private float downX;
    private float downY;
    private long downAt;
    private long suppressTapUntil;

    boolean handleTouch(MotionEvent event, float density, KeyHandler handler,
                        TapHandler tapHandler) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            downAt = event.getEventTime();
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return true;
        if (event.getEventTime() <= suppressTapUntil) return true;

        float dx = event.getX() - downX;
        float dy = event.getY() - downY;
        float threshold = 36f * Math.max(1f, density);
        if (Math.max(Math.abs(dx), Math.abs(dy)) >= threshold) {
            if (Math.abs(dx) > Math.abs(dy)) {
                return handler.handle(dx < 0 ? KeyEvent.KEYCODE_DPAD_LEFT
                        : KeyEvent.KEYCODE_DPAD_RIGHT);
            }
            return handler.handle(dy < 0 ? KeyEvent.KEYCODE_DPAD_UP
                    : KeyEvent.KEYCODE_DPAD_DOWN);
        }
        if (event.getEventTime() - downAt >= LONG_CLICK_MS) {
            return handler.handle(KeyEvent.KEYCODE_MENU);
        }
        return tapHandler == null
                ? handler.handle(KeyEvent.KEYCODE_DPAD_CENTER)
                : tapHandler.handle(event.getX(), event.getY());
    }

    boolean handleGeneric(MotionEvent event, KeyHandler handler, TapHandler tapHandler) {
        if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            float vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            float horizontal = event.getAxisValue(MotionEvent.AXIS_HSCROLL);
            if (Math.abs(horizontal) > Math.abs(vertical) && horizontal != 0f) {
                return handler.handle(horizontal > 0 ? KeyEvent.KEYCODE_DPAD_LEFT
                        : KeyEvent.KEYCODE_DPAD_RIGHT);
            }
            if (vertical != 0f) {
                return handler.handle(vertical > 0 ? KeyEvent.KEYCODE_DPAD_UP
                        : KeyEvent.KEYCODE_DPAD_DOWN);
            }
        }
        if (event.getActionMasked() == MotionEvent.ACTION_BUTTON_RELEASE) {
            int button = event.getActionButton();
            if (button == MotionEvent.BUTTON_PRIMARY) {
                suppressTapUntil = SystemClock.uptimeMillis() + 180L;
                return tapHandler == null
                        ? handler.handle(KeyEvent.KEYCODE_DPAD_CENTER)
                        : tapHandler.handle(event.getX(), event.getY());
            }
            if (button == MotionEvent.BUTTON_SECONDARY) {
                suppressTapUntil = SystemClock.uptimeMillis() + 180L;
                return handler.handle(KeyEvent.KEYCODE_BACK);
            }
            if (button == MotionEvent.BUTTON_TERTIARY) {
                suppressTapUntil = SystemClock.uptimeMillis() + 180L;
                return handler.handle(KeyEvent.KEYCODE_MENU);
            }
        }
        return false;
    }
}
