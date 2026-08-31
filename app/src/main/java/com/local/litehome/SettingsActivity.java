package com.local.litehome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

public final class SettingsActivity extends Activity {
    private SettingsView settingsView;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        settingsView = new SettingsView();
        setContentView(settingsView);
    }

    @Override protected void onResume() {
        super.onResume();
        if (settingsView != null) settingsView.reloadSettings();
    }

    @Override public void onBackPressed() {
        finish();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (settingsView != null && event.getAction() == KeyEvent.ACTION_DOWN
                && event.getRepeatCount() == 0 && isConfirmKey(event.getKeyCode())) {
            settingsView.confirmSelection();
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

    final class SettingsView extends View {
        private static final int ROWS = 7;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final MouseRemote mouseRemote = new MouseRemote();
        private int row;
        private int pendingScalePercent;
        private int pendingAnimationMs;

        SettingsView() {
            super(SettingsActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            loadPendingSettings();
            updateAccessibility(false);
        }

        private void loadPendingSettings() {
            pendingScalePercent = savedScalePercent();
            pendingAnimationMs = savedAnimationMs();
        }

        void reloadSettings() {
            loadPendingSettings();
            refresh();
        }

        void refresh() {
            updateAccessibility(false);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("通用设置", width * .08f, height * .09f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("管理启动、天气和桌面外观", width * .08f, height * .135f, paint);
            String[] titles = {"自启动应用", "数字键快捷启动", "开机/唤醒启动", "天气城市", "壁纸库",
                    "图标放大比例", "焦点动画时长"};
            String[] subtitles = {
                    selectedAppLabel(),
                    "为遥控器数字键 0-9 绑定应用",
                    bootEnabled() ? "已开启：桌面显示 1 秒后打开所选应用" : "已关闭：开机和唤醒后仅显示桌面",
                    "选择天气城市或使用 IP 自动定位",
                    "选择首页背景壁纸",
                    settingSubtitle(FocusScaleSettings.label(pendingScalePercent),
                            pendingScalePercent == savedScalePercent()),
                    settingSubtitle(FocusAnimationSettings.label(pendingAnimationMs),
                            pendingAnimationMs == savedAnimationMs())
            };
            for (int index = 0; index < ROWS; index++) {
                drawRow(canvas, rowRect(width, height, index), titles[index], subtitles[index],
                        index, index == row, unit);
            }
        }

        private RectF rowRect(int width, int height, int index) {
            float left = width * .16f, right = width * .84f;
            float top = height * .155f, rowHeight = height * .082f, gap = height * .014f;
            float y = top + index * (rowHeight + gap);
            return new RectF(left, y, right, y + rowHeight);
        }

        private void drawRow(Canvas canvas, RectF rect, String title, String subtitle,
                             int index, boolean selected, float unit) {
            rect = TvTheme.focusedRect(rect, selected);
            TvTheme.drawCard(canvas, paint, rect, selected, TvTheme.SURFACE, unit);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.CARD_TITLE_SIZE * unit);
            canvas.drawText(title, rect.left + rect.width() * .055f, rect.top + rect.height() * .43f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText(subtitle, rect.left + rect.width() * .055f, rect.top + rect.height() * .72f, paint);
            if (index == 2) drawSwitch(canvas, rect, bootEnabled(), unit);
            else {
                paint.setColor(TvTheme.TEXT_SECONDARY);
                paint.setTextSize((index >= 5 ? 28 : 34) * unit);
                canvas.drawText(index >= 5 ? "‹    ›" : "›", rect.right - rect.width() * .075f,
                        rect.top + rect.height() * .58f, paint);
            }
        }

        private String settingSubtitle(String value, boolean saved) {
            return (saved ? "当前：" : "选择：") + value
                    + (saved ? "；左右键选择" : "；按确定键保存");
        }

        private void drawSwitch(Canvas canvas, RectF rowRect, boolean enabled, float unit) {
            float width = rowRect.height() * .78f, height = rowRect.height() * .34f;
            RectF track = new RectF(rowRect.right - rowRect.width() * .055f - width,
                    rowRect.centerY() - height / 2f,
                    rowRect.right - rowRect.width() * .055f,
                    rowRect.centerY() + height / 2f);
            paint.setColor(enabled ? TvTheme.ACCENT : 0xff4b5963);
            canvas.drawRoundRect(track, height / 2f, height / 2f, paint);
            float radius = height * .38f;
            paint.setColor(Color.WHITE);
            canvas.drawCircle(enabled ? track.right - height / 2f : track.left + height / 2f,
                    track.centerY(), radius, paint);
        }

        private SharedPreferences preferences() {
            return getSharedPreferences("home", MODE_PRIVATE);
        }

        private boolean bootEnabled() {
            return preferences().getBoolean("boot_enabled", true);
        }

        private int savedAnimationMs() {
            return FocusAnimationSettings.normalize(preferences().getInt(
                    FocusAnimationSettings.PREF_KEY, FocusAnimationSettings.DEFAULT_MS));
        }

        private int savedScalePercent() {
            return FocusScaleSettings.normalize(preferences().getInt(
                    FocusScaleSettings.PREF_KEY, FocusScaleSettings.DEFAULT_PERCENT));
        }

        private void adjustSelectedSetting(int direction) {
            if (row == 5) pendingScalePercent = FocusScaleSettings.step(pendingScalePercent, direction);
            else if (row == 6) pendingAnimationMs = FocusAnimationSettings.step(pendingAnimationMs, direction);
            refresh();
        }

        private void saveSelectedSetting() {
            if (row == 5) preferences().edit().putInt(
                    FocusScaleSettings.PREF_KEY, pendingScalePercent).apply();
            else if (row == 6) preferences().edit().putInt(
                    FocusAnimationSettings.PREF_KEY, pendingAnimationMs).apply();
            refresh();
        }

        private String selectedAppLabel() {
            String packageName = BootReceiver.selectedPackage(SettingsActivity.this);
            if (packageName.isEmpty()) return "尚未选择开机应用";
            try {
                PackageManager pm = getPackageManager();
                ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
                return "已选择：" + pm.getApplicationLabel(info);
            } catch (PackageManager.NameNotFoundException ignored) {
                return "所选应用已卸载，请重新选择";
            }
        }

        private void activate() {
            if (row == 0) startActivity(new Intent(SettingsActivity.this, AutoStartActivity.class));
            else if (row == 1) startActivity(new Intent(SettingsActivity.this, NumberKeyActivity.class));
            else if (row == 2) {
                boolean enabled = !bootEnabled();
                preferences().edit().putBoolean("boot_enabled", enabled).apply();
                Toast.makeText(SettingsActivity.this,
                        enabled ? "开机/唤醒启动已开启" : "开机/唤醒启动已关闭", Toast.LENGTH_SHORT).show();
                refresh();
            } else if (row == 3) startActivity(new Intent(SettingsActivity.this, WeatherActivity.class));
            else if (row == 4) startActivity(new Intent(SettingsActivity.this, WallpaperActivity.class));
            else saveSelectedSetting();
        }

        @Override public boolean performClick() {
            super.performClick();
            activate();
            return true;
        }

        void confirmSelection() {
            performClick();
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
            for (int index = 0; index < ROWS; index++) {
                if (rowRect(getWidth(), getHeight(), index).contains(x, y)) {
                    row = index;
                    if (row >= 5) {
                        adjustSelectedSetting(1);
                        saveSelectedSetting();
                        return true;
                    }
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
            else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && row + 1 < ROWS) row++;
            else if (row >= 5 && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                adjustSelectedSetting(-1);
                return true;
            } else if (row >= 5 && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                adjustSelectedSetting(1);
                return true;
            }
            else if (isConfirmKey(keyCode)) {
                performClick();
                return true;
            } else return true;
            updateAccessibility(true);
            invalidate();
            return true;
        }

        private void updateAccessibility(boolean announce) {
            String[] descriptions = {
                    "自启动应用，" + selectedAppLabel(),
                    "数字键快捷启动，为遥控器数字键 0-9 绑定应用",
                    "开机和唤醒启动，" + (bootEnabled() ? "已开启" : "已关闭"),
                    "天气城市",
                    "壁纸库",
                    "图标放大比例，选择" + FocusScaleSettings.label(pendingScalePercent),
                    "焦点动画时长，选择" + FocusAnimationSettings.label(pendingAnimationMs)
            };
            String text = descriptions[row] + "，第 " + (row + 1) + " 项，共 " + ROWS + " 项";
            setContentDescription(text);
            if (announce) {
                AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (manager != null && manager.isEnabled()) announceForAccessibility(text);
            }
        }
    }
}
