package com.local.litehome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

import java.io.File;

public final class WallpaperActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new Gallery());
    }

    final class Gallery extends View {
        private static final int COLUMNS = 3;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Path thumbnailClip = new Path();
        private final RectF drawRect = new RectF();
        private final MouseRemote mouseRemote = new MouseRemote();
        private final Bitmap[] thumbnails = new Bitmap[7];
        private final int[] colors = {0xffd08a2e, 0xff1596e8, 0xff0f8ca0,
                0xff27a8be, 0xff15689a, 0xff6b487b};
        private final String[] names = {"当贝沙漠", "碧海小舟", "海岛度假",
                "椰林海湾", "深海蓝", "暮色紫", "自定义图片"};
        private final int[] pictures = {R.drawable.bg_launcher_default_new, R.drawable.wall_ocean_boat,
                R.drawable.wall_ocean_lagoon, R.drawable.wall_ocean_island, 0, 0, 0};
        private final boolean hasCustom;
        private final int itemCount;
        private int focus;
        private boolean active = true;

        Gallery() {
            super(WallpaperActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            hasCustom = new File(getFilesDir(), LocalHttpServer.CUSTOM_WALLPAPER_FILE).exists();
            itemCount = hasCustom ? 7 : 6;
            focus = Math.max(0, Math.min(itemCount - 1,
                    getSharedPreferences("home", MODE_PRIVATE).getInt("wallpaper", 0)));
            updateAccessibility(false);
            new Thread(() -> {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 4;
                for (int i = 0; i < 4 && active; i++) {
                    Bitmap decoded = BitmapFactory.decodeResource(getResources(), pictures[i], options);
                    if (!active) {
                        if (decoded != null) decoded.recycle();
                        break;
                    }
                    thumbnails[i] = decoded;
                }
                if (active && hasCustom) {
                    Bitmap custom = decodeCustomThumbnail();
                    if (active) thumbnails[6] = custom;
                }
                if (active) postInvalidate();
            }, "litehome-wallpaper-thumbnails").start();
        }

        private Bitmap decodeCustomThumbnail() {
            File file = new File(getFilesDir(), LocalHttpServer.CUSTOM_WALLPAPER_FILE);
            String path = file.getAbsolutePath();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > 480 || bounds.outHeight / sample > 480) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, options);
        }

        @Override protected void onDetachedFromWindow() {
            active = false;
            for (Bitmap bitmap : thumbnails) if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("壁纸库", width * .08f, height * .09f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("选择首页背景，确认键立即应用", width * .08f, height * .135f, paint);
            float left = width * .08f, top = height * .20f;
            float cardW = width * .25f, cardH = height * .23f;
            float gapX = width * .045f, rowStep = height * .35f;
            int selectedWallpaper = getSharedPreferences("home", MODE_PRIVATE)
                    .getInt("wallpaper", 0);
            for (int index = 0; index < itemCount; index++) {
                int row = index / COLUMNS, column = index % COLUMNS;
                drawRect.set(left + column * (cardW + gapX), top + row * rowStep,
                        left + column * (cardW + gapX) + cardW, top + row * rowStep + cardH);
                boolean focused = index == focus;
                RectF rect = TvTheme.focusedRect(drawRect, focused);
                TvTheme.drawCard(canvas, paint, rect, focused, TvTheme.SURFACE, unit);
                if ((pictures[index] != 0 || index == 6) && thumbnails[index] != null) {
                    thumbnailClip.reset();
                    thumbnailClip.addRoundRect(rect, TvTheme.CORNER_RADIUS * unit,
                            TvTheme.CORNER_RADIUS * unit, Path.Direction.CW);
                    int save = canvas.save();
                    canvas.clipPath(thumbnailClip);
                    canvas.drawBitmap(thumbnails[index], null, rect, paint);
                    canvas.restoreToCount(save);
                } else {
                    paint.setColor(pictures[index] == 0 ? colors[index % colors.length] : 0xff3d4c55);
                    canvas.drawRoundRect(rect, TvTheme.CORNER_RADIUS * unit,
                            TvTheme.CORNER_RADIUS * unit, paint);
                }
                if (focused) TvTheme.drawFocusOutline(canvas, paint, rect, unit);
                if (index == selectedWallpaper) {
                    paint.setColor(TvTheme.ACCENT);
                    canvas.drawCircle(rect.right - rect.height() * .10f,
                            rect.top + rect.height() * .12f, rect.height() * .075f, paint);
                    paint.setColor(Color.WHITE);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTextSize(18 * unit);
                    canvas.drawText("✓", rect.right - rect.height() * .10f,
                            rect.top + rect.height() * .15f, paint);
                }
                paint.setColor(focused ? TvTheme.TEXT_PRIMARY : TvTheme.TEXT_SECONDARY);
                paint.setTextSize(TvTheme.CARD_TITLE_SIZE * unit);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(names[index], rect.centerX(), rect.bottom + height * .050f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                finish();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && focus % COLUMNS > 0) focus--;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    && focus % COLUMNS + 1 < COLUMNS && focus + 1 < itemCount) focus++;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_UP && focus >= COLUMNS) focus -= COLUMNS;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                int next = GridNavigation.down(focus, itemCount, COLUMNS);
                if (next == focus) return true;
                focus = next;
            }
            else if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                getSharedPreferences("home", MODE_PRIVATE).edit().putInt("wallpaper", focus).apply();
                Toast.makeText(WallpaperActivity.this, "壁纸已设置", Toast.LENGTH_SHORT).show();
                finish();
                return true;
            } else return true;
            updateAccessibility(true);
            invalidate();
            return true;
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

        private RectF wallpaperRect(int index) {
            float left = getWidth() * .08f, top = getHeight() * .20f;
            float cardW = getWidth() * .25f, cardH = getHeight() * .23f;
            float gapX = getWidth() * .045f, rowStep = getHeight() * .35f;
            int row = index / COLUMNS, column = index % COLUMNS;
            return new RectF(left + column * (cardW + gapX), top + row * rowStep,
                    left + column * (cardW + gapX) + cardW, top + row * rowStep + cardH);
        }

        private boolean handleMouseTap(float x, float y) {
            for (int index = 0; index < itemCount; index++) {
                if (wallpaperRect(index).contains(x, y)) {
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

        private void updateAccessibility(boolean announce) {
            String text = "壁纸，" + names[focus] + "，第 " + (focus + 1) + " 项，共 " + itemCount + " 项";
            setContentDescription(text);
            if (announce) {
                AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (manager != null && manager.isEnabled()) announceForAccessibility(text);
            }
        }
    }
}

