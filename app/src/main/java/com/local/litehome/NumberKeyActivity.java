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

import java.util.ArrayList;

/** Lets the user bind remote-control digit keys 0-9 to installed apps. */
public final class NumberKeyActivity extends Activity {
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
        if (!picker.backFromGrid()) finish();
    }

    final class Picker extends View {
        private static final int PAGE_SIZE = 20;
        private static final int COLUMNS = 5;
        private static final int CLEAR_INDEX = 0;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF drawRect = new RectF();
        private final MouseRemote mouseRemote = new MouseRemote();
        private final ArrayList<AppEntry> apps = AppCatalog.load(NumberKeyActivity.this);
        private final String[] boundPackages = new String[NumberKeyMapping.DIGIT_COUNT];
        private boolean inGrid;
        private int digitFocus;
        private int gridFocus;

        Picker() {
            super(NumberKeyActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            loadBindings();
            updateAccessibility(false);
        }

        private void loadBindings() {
            SharedPreferences preferences = getSharedPreferences("home", MODE_PRIVATE);
            for (int digit = 0; digit < NumberKeyMapping.DIGIT_COUNT; digit++) {
                boundPackages[digit] = preferences.getString(NumberKeyMapping.prefKey(digit), "");
            }
        }

        private String boundLabel(int digit) {
            String packageName = boundPackages[digit];
            if (packageName == null || packageName.isEmpty()) return "未绑定";
            for (AppEntry app : apps) if (app.packageName.equals(packageName)) return app.label;
            return "所选应用已卸载";
        }

        @Override protected void onDraw(Canvas canvas) {
            if (inGrid) drawGrid(canvas); else drawDigitList(canvas);
        }

        private void drawDigitList(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("数字键快捷启动", width * .08f, height * .09f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("确定键选择应用；在应用列表中确定键绑定，返回键清除并取消",
                    width * .08f, height * .135f, paint);
            for (int digit = 0; digit < NumberKeyMapping.DIGIT_COUNT; digit++) {
                drawDigitRow(canvas, digitRowRect(width, height, digit), digit,
                        digit == digitFocus, unit);
            }
        }

        private RectF digitRowRect(int width, int height, int index) {
            float left = width * .16f, right = width * .84f;
            float top = height * .17f, rowHeight = height * .068f, gap = height * .012f;
            float y = top + index * (rowHeight + gap);
            return new RectF(left, y, right, y + rowHeight);
        }

        private void drawDigitRow(Canvas canvas, RectF rect, int digit, boolean selected, float unit) {
            rect = TvTheme.focusedRect(rect, selected);
            TvTheme.drawCard(canvas, paint, rect, selected, TvTheme.SURFACE, unit);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.CARD_TITLE_SIZE * unit);
            canvas.drawText("数字键 " + digit, rect.left + rect.width() * .055f,
                    rect.top + rect.height() * .43f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText(boundLabel(digit), rect.left + rect.width() * .055f,
                    rect.top + rect.height() * .78f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(34 * unit);
            canvas.drawText("›", rect.right - rect.width() * .045f,
                    rect.top + rect.height() * .58f, paint);
        }

        private void drawGrid(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            drawRect.set(width * .06f, height * .05f, width * .94f, height * .95f);
            paint.setColor(TvTheme.SURFACE);
            canvas.drawRoundRect(drawRect, TvTheme.CORNER_RADIUS * unit,
                    TvTheme.CORNER_RADIUS * unit, paint);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("数字键 " + digitFocus + " 绑定的应用", drawRect.left + width * .025f,
                    drawRect.top + height * .055f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("确认键选择并立即保存，返回键取消", drawRect.left + width * .025f,
                    drawRect.top + height * .095f, paint);
            int itemCount = apps.size() + 1; // slot 0 clears the binding
            int page = gridFocus / PAGE_SIZE;
            int start = page * PAGE_SIZE;
            int end = Math.min(start + PAGE_SIZE, itemCount);
            for (int index = start; index < end; index++) {
                gridItemRect(index, width, height, drawRect);
                boolean focused = index == gridFocus;
                RectF rect = TvTheme.focusedRect(drawRect, focused);
                TvTheme.drawCard(canvas, paint, rect, focused, TvTheme.SURFACE_MUTED, unit);
                if (index == CLEAR_INDEX) {
                    drawClearIcon(canvas, rect);
                } else {
                    AppEntry app = apps.get(index - 1);
                    Drawable icon = app.icon;
                    int iconSize = (int) (rect.height() * .66f);
                    icon.setBounds((int) rect.centerX() - iconSize / 2,
                            (int) rect.centerY() - iconSize / 2,
                            (int) rect.centerX() + iconSize / 2,
                            (int) rect.centerY() + iconSize / 2);
                    icon.draw(canvas);
                    if (app.packageName.equals(boundPackages[digitFocus])) {
                        paint.setColor(TvTheme.ACCENT);
                        canvas.drawCircle(rect.right - rect.height() * .14f,
                                rect.top + rect.height() * .14f, rect.height() * .10f, paint);
                        paint.setColor(Color.WHITE);
                        paint.setTextAlign(Paint.Align.CENTER);
                        paint.setTextSize(22 * unit);
                        canvas.drawText("✓", rect.right - rect.height() * .14f,
                                rect.top + rect.height() * .21f, paint);
                        paint.setTextAlign(Paint.Align.LEFT);
                    }
                }
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setColor(focused ? TvTheme.TEXT_PRIMARY : TvTheme.TEXT_SECONDARY);
                paint.setTextSize(TvTheme.BODY_SIZE * unit);
                String label = index == CLEAR_INDEX ? "清除绑定" : shortLabel(apps.get(index - 1).label);
                canvas.drawText(label, rect.centerX(), rect.bottom + height * .035f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
            int pages = (itemCount + PAGE_SIZE - 1) / PAGE_SIZE;
            if (pages > 1) {
                paint.setTextAlign(Paint.Align.RIGHT);
                paint.setColor(0xffdddddd);
                paint.setTextSize(21 * unit);
                canvas.drawText((page + 1) + " / " + pages, width * .91f, height * .91f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
        }

        private void drawClearIcon(Canvas canvas, RectF rect) {
            float radius = rect.height() * .22f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xff4b5963);
            canvas.drawCircle(rect.centerX(), rect.centerY(), radius, paint);
            paint.setColor(Color.WHITE);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Math.max(2f, radius * .22f));
            float cross = radius * .42f;
            canvas.drawLine(rect.centerX() - cross, rect.centerY() - cross,
                    rect.centerX() + cross, rect.centerY() + cross, paint);
            canvas.drawLine(rect.centerX() - cross, rect.centerY() + cross,
                    rect.centerX() + cross, rect.centerY() - cross, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeWidth(0f);
        }

        private String shortLabel(String value) {
            int points = value.codePointCount(0, value.length());
            if (points <= 10) return value;
            int end = value.offsetByCodePoints(0, 9);
            return value.substring(0, end) + "…";
        }

        private void gridItemRect(int index, int width, int height, RectF out) {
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
            if (inGrid) {
                int itemCount = apps.size() + 1;
                int page = Math.max(0, gridFocus) / PAGE_SIZE;
                int start = page * PAGE_SIZE;
                int end = Math.min(start + PAGE_SIZE, itemCount);
                RectF hit = new RectF();
                for (int index = start; index < end; index++) {
                    gridItemRect(index, getWidth(), getHeight(), hit);
                    if (hit.contains(x, y)) {
                        gridFocus = index;
                        updateAccessibility(false);
                        invalidate();
                        return performClick();
                    }
                }
                return true;
            }
            for (int digit = 0; digit < NumberKeyMapping.DIGIT_COUNT; digit++) {
                if (digitRowRect(getWidth(), getHeight(), digit).contains(x, y)) {
                    digitFocus = digit;
                    updateAccessibility(false);
                    invalidate();
                    return performClick();
                }
            }
            return true;
        }

        boolean backFromGrid() {
            if (inGrid) {
                inGrid = false;
                updateAccessibility(true);
                invalidate();
                return true;
            }
            return false;
        }

        boolean key(int keyCode) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                return backFromGrid();
            }
            if (inGrid) return gridKey(keyCode);
            return digitListKey(keyCode);
        }

        private boolean digitListKey(int keyCode) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP && digitFocus > 0) digitFocus--;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                    && digitFocus + 1 < NumberKeyMapping.DIGIT_COUNT) digitFocus++;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                inGrid = true;
                gridFocus = 0;
                String bound = boundPackages[digitFocus];
                if (bound != null && !bound.isEmpty()) {
                    for (int i = 0; i < apps.size(); i++) {
                        if (apps.get(i).packageName.equals(bound)) {
                            gridFocus = i + 1;
                            break;
                        }
                    }
                }
            } else return true;
            updateAccessibility(true);
            invalidate();
            return true;
        }

        private boolean gridKey(int keyCode) {
            int itemCount = apps.size() + 1;
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && gridFocus % COLUMNS > 0) gridFocus--;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    && gridFocus % COLUMNS + 1 < COLUMNS && gridFocus + 1 < itemCount) gridFocus++;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_UP && gridFocus >= COLUMNS) gridFocus -= COLUMNS;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                int next = GridNavigation.down(gridFocus, itemCount, COLUMNS);
                if (next == gridFocus) return true;
                gridFocus = next;
            } else if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                if (gridFocus == CLEAR_INDEX) save(digitFocus, null);
                else save(digitFocus, apps.get(gridFocus - 1));
                return true;
            } else return true;
            updateAccessibility(true);
            invalidate();
            return true;
        }

        private void save(int digit, AppEntry app) {
            boundPackages[digit] = app == null ? "" : app.packageName;
            SharedPreferences preferences = getSharedPreferences("home", MODE_PRIVATE);
            SharedPreferences.Editor editor = preferences.edit();
            if (app == null) editor.remove(NumberKeyMapping.prefKey(digit));
            else editor.putString(NumberKeyMapping.prefKey(digit), app.packageName);
            editor.apply();
            Toast.makeText(NumberKeyActivity.this,
                    app == null ? "已清除数字键 " + digit + " 的绑定"
                            : "数字键 " + digit + " 已绑定 " + app.label, Toast.LENGTH_SHORT).show();
            inGrid = false;
            updateAccessibility(true);
            invalidate();
        }

        private void updateAccessibility(boolean announce) {
            String text = inGrid
                    ? "数字键 " + digitFocus + " 绑定应用，"
                    + (gridFocus == CLEAR_INDEX ? "清除绑定" : apps.get(gridFocus - 1).label)
                    : "数字键 " + digitFocus + "，" + boundLabel(digitFocus)
                    + "，第 " + (digitFocus + 1) + " 项，共 " + NumberKeyMapping.DIGIT_COUNT + " 项";
            setContentDescription(text);
            if (announce) {
                AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (manager != null && manager.isEnabled()) announceForAccessibility(text);
            }
        }
    }
}
