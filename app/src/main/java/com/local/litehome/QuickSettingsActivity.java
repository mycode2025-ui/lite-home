package com.local.litehome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

/** Jumps into system Wi-Fi, Bluetooth, or display settings from Lite Home. */
public final class QuickSettingsActivity extends Activity {
    private static final String[] TITLES = {"Wi-Fi", "蓝牙", "显示"};
    private static final String[] SUBTITLES = {
            "打开系统无线网络设置",
            "打开系统蓝牙设置",
            "打开系统显示与屏幕设置"
    };
    private static final String[] ACTIONS = {
            Settings.ACTION_WIFI_SETTINGS,
            Settings.ACTION_BLUETOOTH_SETTINGS,
            Settings.ACTION_DISPLAY_SETTINGS
    };

    private QuickView quickView;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        quickView = new QuickView();
        setContentView(quickView);
    }

    @Override public void onBackPressed() {
        finish();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (quickView != null && event.getAction() == KeyEvent.ACTION_DOWN
                && event.getRepeatCount() == 0 && isConfirmKey(event.getKeyCode())) {
            quickView.confirmSelection();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private static boolean isConfirmKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                || keyCode == KeyEvent.KEYCODE_BUTTON_A
                || keyCode == KeyEvent.KEYCODE_BUTTON_SELECT
                || keyCode == KeyEvent.KEYCODE_SPACE;
    }

    final class QuickView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final MouseRemote mouseRemote = new MouseRemote();
        private int row;

        QuickView() {
            super(QuickSettingsActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            updateAccessibility(false);
        }

        void confirmSelection() {
            performClick();
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("系统快捷设置", width * .08f, height * .09f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("跳转到系统设置，免去在全部应用里翻找", width * .08f, height * .135f, paint);
            for (int index = 0; index < TITLES.length; index++) {
                drawRow(canvas, rowRect(width, height, index), TITLES[index], SUBTITLES[index],
                        index == row, unit);
            }
        }

        private RectF rowRect(int width, int height, int index) {
            float left = width * .16f, right = width * .84f;
            float top = height * .22f, rowHeight = height * .14f, gap = height * .03f;
            float y = top + index * (rowHeight + gap);
            return new RectF(left, y, right, y + rowHeight);
        }

        private void drawRow(Canvas canvas, RectF rect, String title, String subtitle,
                             boolean selected, float unit) {
            rect = TvTheme.focusedRect(rect, selected);
            TvTheme.drawCard(canvas, paint, rect, selected, TvTheme.SURFACE, unit);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.CARD_TITLE_SIZE * unit);
            canvas.drawText(title, rect.left + rect.width() * .055f, rect.top + rect.height() * .43f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText(subtitle, rect.left + rect.width() * .055f, rect.top + rect.height() * .72f, paint);
            paint.setTextSize(34 * unit);
            canvas.drawText("›", rect.right - rect.width() * .075f, rect.top + rect.height() * .58f, paint);
        }

        private void openSelected() {
            String label = TITLES[row];
            try {
                startActivity(new Intent(ACTIONS[row]));
            } catch (RuntimeException ignored) {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (RuntimeException error) {
                    Toast.makeText(QuickSettingsActivity.this, "无法打开" + label, Toast.LENGTH_SHORT).show();
                }
            }
        }

        @Override public boolean performClick() {
            super.performClick();
            openSelected();
            return true;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent event) {
            return mouseRemote.handleTouch(event, getResources().getDisplayMetrics().density,
                    this::handleMouseKey, this::handleMouseTap);
        }

        @Override public boolean onGenericMotionEvent(MotionEvent event) {
            return mouseRemote.handleGeneric(event, this::handleMouseKey, this::handleMouseTap)
                    || super.onGenericMotionEvent(event);
        }

        private boolean handleMouseTap(float x, float y) {
            for (int index = 0; index < TITLES.length; index++) {
                if (rowRect(getWidth(), getHeight(), index).contains(x, y)) {
                    row = index;
                    updateAccessibility(false);
                    invalidate();
                    return performClick();
                }
            }
            return true;
        }

        private boolean handleMouseKey(int keyCode) {
            return onKeyDown(keyCode, new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                finish();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP && row > 0) row--;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && row + 1 < TITLES.length) row++;
            else if (isConfirmKey(keyCode)) {
                performClick();
                return true;
            } else return true;
            updateAccessibility(true);
            invalidate();
            return true;
        }

        private void updateAccessibility(boolean announce) {
            String text = TITLES[row] + "，" + SUBTITLES[row]
                    + "，第 " + (row + 1) + " 项，共 " + TITLES.length + " 项";
            setContentDescription(text);
            if (announce) {
                AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (manager != null && manager.isEnabled()) announceForAccessibility(text);
            }
        }
    }
}
