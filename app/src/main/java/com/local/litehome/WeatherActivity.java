package com.local.litehome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

public final class WeatherActivity extends Activity {
    private static final int COLUMNS = 4;
    private static final int SEARCH_INDEX = 1;
    private static final String[] CITIES = {
            "自动定位", "搜索城市", "北京", "上海", "广州",
            "深圳", "成都", "杭州", "石家庄", "南京"
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new CityView());
    }

    final class CityView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF drawRect = new RectF();
        private final MouseRemote mouseRemote = new MouseRemote();
        private int focus;
        private String savedCity;
        private String savedAdcode;

        CityView() {
            super(WeatherActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            SharedPreferences preferences = getSharedPreferences("home", MODE_PRIVATE);
            savedCity = preferences.getString("weather_city", "").trim();
            savedAdcode = preferences.getString("weather_adcode", "").trim();
            focus = savedCity.isEmpty() ? 0 : SEARCH_INDEX;
            for (int i = 2; i < CITIES.length; i++) {
                if (CITIES[i].equals(savedCity)) focus = i;
            }
            updateAccessibility(false);
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("天气城市", width * .08f, height * .09f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            String current = savedCity.isEmpty() ? "自动定位" : savedCity;
            canvas.drawText("当前：" + current + "    选择后返回首页立即刷新",
                    width * .08f, height * .135f, paint);

            float cardW = width * .18f, cardH = height * .13f;
            float gapX = width * .035f, gapY = height * .065f;
            float top = height * .225f;
            for (int index = 0; index < CITIES.length; index++) {
                int row = index / COLUMNS;
                int rowStart = row * COLUMNS;
                int rowCount = Math.min(COLUMNS, CITIES.length - rowStart);
                float rowWidth = rowCount * cardW + (rowCount - 1) * gapX;
                float rowLeft = (width - rowWidth) / 2f;
                int column = index - rowStart;
                drawRect.set(rowLeft + column * (cardW + gapX), top + row * (cardH + gapY),
                        rowLeft + column * (cardW + gapX) + cardW,
                        top + row * (cardH + gapY) + cardH);
                boolean selected = index == focus;
                RectF rect = TvTheme.focusedRect(drawRect, selected);
                TvTheme.drawCard(canvas, paint, rect, selected, TvTheme.SURFACE, unit);
                paint.setColor(TvTheme.TEXT_PRIMARY);
                paint.setTextSize(TvTheme.CARD_TITLE_SIZE * unit);
                paint.setTextAlign(Paint.Align.CENTER);
                String label = index == SEARCH_INDEX && !savedCity.isEmpty()
                        && !isDefaultCity(savedCity) ? "搜索：" + savedCity : CITIES[index];
                canvas.drawText(ellipsize(label, rect.width() * .88f), rect.centerX(),
                        rect.centerY() - (paint.ascent() + paint.descent()) / 2f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
        }

        private String ellipsize(String value, float width) {
            if (paint.measureText(value) <= width) return value;
            int end = value.length();
            while (end > 0 && paint.measureText(value.substring(0, end) + "…") > width) end--;
            return value.substring(0, Math.max(0, end)) + "…";
        }

        private void cityRect(int index, int width, int height, RectF out) {
            float cardW = width * .18f, cardH = height * .13f;
            float gapX = width * .035f, gapY = height * .065f;
            int row = index / COLUMNS;
            int rowStart = row * COLUMNS;
            int rowCount = Math.min(COLUMNS, CITIES.length - rowStart);
            float rowWidth = rowCount * cardW + (rowCount - 1) * gapX;
            float rowLeft = (width - rowWidth) / 2f;
            int column = index - rowStart;
            float top = height * .225f;
            out.set(rowLeft + column * (cardW + gapX), top + row * (cardH + gapY),
                    rowLeft + column * (cardW + gapX) + cardW,
                    top + row * (cardH + gapY) + cardH);
        }

        @Override public boolean performClick() {
            super.performClick();
            return handleMouseKey(KeyEvent.KEYCODE_DPAD_CENTER);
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
            RectF hit = new RectF();
            for (int index = 0; index < CITIES.length; index++) {
                cityRect(index, getWidth(), getHeight(), hit);
                if (hit.contains(x, y)) {
                    focus = index;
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
            if (keyCode == KeyEvent.KEYCODE_SEARCH) {
                showCitySearch();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && focus % COLUMNS > 0) focus--;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    && focus % COLUMNS + 1 < COLUMNS && focus + 1 < CITIES.length) focus++;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_UP && focus >= COLUMNS) focus -= COLUMNS;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                int next = GridNavigation.down(focus, CITIES.length, COLUMNS);
                if (next == focus) return true;
                focus = next;
            } else if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                if (focus == SEARCH_INDEX) showCitySearch();
                else saveCity(focus == 0 ? "" : CITIES[focus], "");
                return true;
            } else return true;
            updateAccessibility(true);
            invalidate();
            return true;
        }

        private void showCitySearch() {
            EditText input = new EditText(WeatherActivity.this);
            input.setSingleLine(true);
            input.setHint("输入城市名，例如：苏州");
            input.setInputType(InputType.TYPE_CLASS_TEXT);
            if (!savedCity.isEmpty() && !isDefaultCity(savedCity)) {
                input.setText(savedCity);
                input.setSelection(savedCity.length());
            }
            int padding = Math.max(24, (int) (getResources().getDisplayMetrics().density * 28));
            FrameLayout inputContainer = new FrameLayout(WeatherActivity.this);
            inputContainer.setPadding(padding, 0, padding, 0);
            inputContainer.addView(input, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
            AlertDialog dialog = new AlertDialog.Builder(WeatherActivity.this)
                    .setTitle("搜索天气城市")
                    .setMessage("支持中文城市名、区县名或拼音")
                    .setView(inputContainer)
                    .setNegativeButton("取消", null)
                    .setPositiveButton("确定", null)
                    .create();
            dialog.setOnShowListener(ignored -> {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
                    String city = input.getText().toString().trim();
                    if (city.isEmpty()) {
                        input.setError("请输入城市名");
                        return;
                    }
                    button.setEnabled(false);
                    input.setEnabled(false);
                    input.setHint("正在查询行政区…");
                    new Thread(() -> {
                        WeatherClient.SearchResult result = null;
                        try {
                            result = WeatherClient.searchCity(city);
                        } catch (Exception searchError) {}
                        WeatherClient.SearchResult finalResult = result;
                        runOnUiThread(() -> {
                            if (isFinishing() || !dialog.isShowing()) return;
                            button.setEnabled(true);
                            input.setEnabled(true);
                            if (finalResult == null) {
                                input.setError("未找到该城市或区县，请检查名称");
                                input.requestFocus();
                                return;
                            }
                            dialog.dismiss();
                            saveCity(finalResult.name, finalResult.adcode);
                        });
                    }, "weather-city-search").start();
                });
                input.requestFocus();
                InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (keyboard != null) input.postDelayed(() ->
                        keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT), 200L);
            });
            dialog.setOnDismissListener(ignored -> requestFocus());
            dialog.show();
            if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }

        private void saveCity(String city, String adcode) {
            savedCity = city.trim();
            savedAdcode = adcode == null ? "" : adcode.trim();
            SharedPreferences.Editor editor = getSharedPreferences("home", MODE_PRIVATE).edit();
            if (savedCity.isEmpty()) editor.remove("weather_city").remove("weather_adcode");
            else {
                editor.putString("weather_city", savedCity);
                if (savedAdcode.isEmpty()) editor.remove("weather_adcode");
                else editor.putString("weather_adcode", savedAdcode);
            }
            editor.putBoolean("weather_refresh", true).apply();
            Toast.makeText(WeatherActivity.this,
                    savedCity.isEmpty() ? "已启用自动定位" : "天气城市已设为 " + savedCity,
                    Toast.LENGTH_SHORT).show();
            finish();
        }

        private boolean isDefaultCity(String city) {
            for (int i = 2; i < CITIES.length; i++) if (CITIES[i].equals(city)) return true;
            return false;
        }

        private void updateAccessibility(boolean announce) {
            String label = focus == SEARCH_INDEX && !savedCity.isEmpty() && !isDefaultCity(savedCity)
                    ? "搜索城市，当前 " + savedCity : CITIES[focus];
            String text = "天气城市，" + label + "，第 " + (focus + 1)
                    + " 项，共 " + CITIES.length + " 项";
            setContentDescription(text);
            if (announce) {
                AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (manager != null && manager.isEnabled()) announceForAccessibility(text);
            }
        }
    }
}
