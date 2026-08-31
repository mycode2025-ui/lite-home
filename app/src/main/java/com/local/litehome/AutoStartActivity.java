package com.local.litehome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;

public final class AutoStartActivity extends Activity {
    private Picker picker;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        picker = new Picker();
        setContentView(picker);
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        return picker.key(keyCode) || super.onKeyDown(keyCode, event);
    }

    @Override public void onBackPressed() {
        finish();
    }

    final class Picker extends View {
        private static final int PAGE_SIZE = 20;
        private static final int COLUMNS = 5;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF drawRect = new RectF();
        private final MouseRemote mouseRemote = new MouseRemote();
        private final ArrayList<AppEntry> apps = AppCatalog.load(AutoStartActivity.this);
        private int focus;
        private String selectedPackage;

        Picker() {
            super(AutoStartActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            selectedPackage = BootReceiver.selectedPackage(AutoStartActivity.this);
            for (int i = 0; i < apps.size(); i++) {
                if (apps.get(i).packageName.equals(selectedPackage)) {
                    focus = i;
                    break;
                }
            }
            updateAccessibility(false);
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            drawRect.set(width * .06f, height * .05f, width * .94f, height * .95f);
            RectF panel = drawRect;
            paint.setColor(TvTheme.SURFACE);
            canvas.drawRoundRect(panel, TvTheme.CORNER_RADIUS * unit,
                    TvTheme.CORNER_RADIUS * unit, paint);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("选择一个开机应用", panel.left + width * .025f,
                    panel.top + height * .055f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("确认键选择并立即保存，返回键取消；在设置中可关闭开机/唤醒启动",
                    panel.left + width * .025f, panel.top + height * .095f, paint);
            if (apps.isEmpty()) {
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setColor(Color.WHITE);
                paint.setTextSize(28 * unit);
                canvas.drawText("没有可选择的应用", width / 2f, height / 2f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
                return;
            }
            int page = focus / PAGE_SIZE;
            int start = page * PAGE_SIZE;
            int end = Math.min(start + PAGE_SIZE, apps.size());
            for (int index = start; index < end; index++) {
                appRect(index, width, height, drawRect);
                boolean focused = index == focus;
                RectF rect = TvTheme.focusedRect(drawRect, focused);
                AppEntry app = apps.get(index);
                TvTheme.drawCard(canvas, paint, rect, focused, TvTheme.SURFACE_MUTED, unit);
                Drawable icon = app.icon;
                int iconSize = (int) (rect.height() * .66f);
                icon.setBounds((int) rect.centerX() - iconSize / 2,
                        (int) rect.centerY() - iconSize / 2,
                        (int) rect.centerX() + iconSize / 2,
                        (int) rect.centerY() + iconSize / 2);
                icon.draw(canvas);
                if (app.packageName.equals(selectedPackage)) {
                    paint.setColor(TvTheme.ACCENT);
                    canvas.drawCircle(rect.right - rect.height() * .14f,
                            rect.top + rect.height() * .14f, rect.height() * .10f, paint);
                    paint.setColor(Color.WHITE);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTextSize(22 * unit);
                    canvas.drawText("✓", rect.right - rect.height() * .14f,
                            rect.top + rect.height() * .21f, paint);
                }
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setColor(focused ? TvTheme.TEXT_PRIMARY : TvTheme.TEXT_SECONDARY);
                paint.setTextSize(TvTheme.BODY_SIZE * unit);
                canvas.drawText(shortLabel(app.label), rect.centerX(), rect.bottom + height * .035f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
            int pages = (apps.size() + PAGE_SIZE - 1) / PAGE_SIZE;
            if (pages > 1) {
                paint.setTextAlign(Paint.Align.RIGHT);
                paint.setColor(0xffdddddd);
                paint.setTextSize(21 * unit);
                canvas.drawText((page + 1) + " / " + pages, width * .91f, height * .91f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
        }

        private String shortLabel(String value) {
            int points = value.codePointCount(0, value.length());
            if (points <= 10) return value;
            int end = value.offsetByCodePoints(0, 9);
            return value.substring(0, end) + "…";
        }

        private void appRect(int index, int width, int height, RectF out) {
            int local = index % PAGE_SIZE, row = local / COLUMNS, column = local % COLUMNS;
            float left = width * .085f, right = width * .915f;
            float gapX = width * .035f, gapY = height * .075f;
            float cardW = (right - left - gapX * (COLUMNS - 1)) / COLUMNS;
            float cardH = height * .13f, top = height * .19f;
            out.set(left + column * (cardW + gapX), top + row * (cardH + gapY),
                    left + column * (cardW + gapX) + cardW,
                    top + row * (cardH + gapY) + cardH);
        }

        @Override public boolean performClick() {
            super.performClick();
            return key(KeyEvent.KEYCODE_DPAD_CENTER);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent event) {
            return mouseRemote.handleTouch(event, getResources().getDisplayMetrics().density,
                    this::key, this::handleMouseTap);
        }

        @Override public boolean onGenericMotionEvent(MotionEvent event) {
            return mouseRemote.handleGeneric(event, this::key, this::handleMouseTap)
                    || super.onGenericMotionEvent(event);
        }

        private boolean handleMouseTap(float x, float y) {
            int page = Math.max(0, focus) / PAGE_SIZE;
            int start = page * PAGE_SIZE;
            int end = Math.min(start + PAGE_SIZE, apps.size());
            RectF hit = new RectF();
            for (int index = start; index < end; index++) {
                appRect(index, getWidth(), getHeight(), hit);
                if (hit.contains(x, y)) {
                    focus = index;
                    updateAccessibility(false);
                    invalidate();
                    return performClick();
                }
            }
            return true;
        }

        boolean key(int keyCode) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                finish();
                return true;
            }
            if (apps.isEmpty()) return true;
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && focus % COLUMNS > 0) focus--;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    && focus % COLUMNS + 1 < COLUMNS && focus + 1 < apps.size()) focus++;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_UP && focus >= COLUMNS) focus -= COLUMNS;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                int next = GridNavigation.down(focus, apps.size(), COLUMNS);
                if (next == focus) return true;
                focus = next;
            }
            else if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                save(apps.get(focus));
                return true;
            } else return true;
            updateAccessibility(true);
            invalidate();
            return true;
        }

        private void save(AppEntry app) {
            selectedPackage = app.packageName;
            SharedPreferences preferences = getSharedPreferences("home", MODE_PRIVATE);
            preferences.edit().putString("autostart_pkg", selectedPackage).apply();
            try (PrintWriter writer = new PrintWriter(new File(getFilesDir(), "autostart.conf"))) {
                writer.println("# LiteHome 4.0 single autostart package");
                writer.println(selectedPackage);
            } catch (Exception error) {
                Toast.makeText(AutoStartActivity.this, "开机应用保存失败", Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(AutoStartActivity.this, "已选择 " + app.label, Toast.LENGTH_SHORT).show();
            finish();
        }

        private void updateAccessibility(boolean announce) {
            String text = apps.isEmpty() ? "没有可选择的开机应用"
                    : "开机应用，" + apps.get(focus).label + "，第 " + (focus + 1)
                    + " 项，共 " + apps.size() + " 项，按确认键选择并保存";
            setContentDescription(text);
            if (announce) {
                AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (manager != null && manager.isEnabled()) announceForAccessibility(text);
            }
        }
    }
}
