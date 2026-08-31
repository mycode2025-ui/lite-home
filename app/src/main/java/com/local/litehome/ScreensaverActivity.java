package com.local.litehome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Idle standby screen: large clock over a cycling wallpaper slideshow. Any key or tap
 * dismisses it so the user lands back on the home desktop.
 */
public final class ScreensaverActivity extends Activity {
    private static final long SLIDE_MS = 20_000L;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(new SaverView());
    }

    @Override protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations()) finish();
    }

    @Override public void onBackPressed() {
        finish();
    }

    final class SaverView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Handler ui = new Handler(Looper.getMainLooper());
        private final Drawable defaultWallpaper;
        private final int[] slides;
        private Bitmap customWallpaperBitmap;
        private boolean customLoadRequested;
        private Drawable activeWallpaper;
        private LinearGradient blueGradient;
        private LinearGradient purpleGradient;
        private int gradientWidth;
        private int gradientHeight;
        private int activeWallpaperId = Integer.MIN_VALUE;
        private int slideIndex;
        private boolean destroyed;

        private final Runnable clockTick = new Runnable() {
            @Override public void run() {
                if (destroyed) return;
                invalidate();
                ui.postDelayed(this, 1_000L);
            }
        };
        private final Runnable nextSlide = new Runnable() {
            @Override public void run() {
                if (destroyed || slides.length == 0) return;
                slideIndex = (slideIndex + 1) % slides.length;
                invalidate();
                ui.postDelayed(this, SLIDE_MS);
            }
        };

        SaverView() {
            super(ScreensaverActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setContentDescription("待机屏保，按任意键退出");
            defaultWallpaper = getDrawable(R.drawable.bg_launcher_default_new);
            boolean hasCustom = new File(getFilesDir(), LocalHttpServer.CUSTOM_WALLPAPER_FILE).exists();
            slides = hasCustom
                    ? new int[] {0, 1, 2, 3, 4, 5, 6}
                    : new int[] {0, 1, 2, 3, 4, 5};
            int current = getSharedPreferences("home", MODE_PRIVATE).getInt("wallpaper", 0);
            slideIndex = 0;
            for (int i = 0; i < slides.length; i++) {
                if (slides[i] == current) {
                    slideIndex = i;
                    break;
                }
            }
            ui.post(clockTick);
            if (slides.length > 1) ui.postDelayed(nextSlide, SLIDE_MS);
        }

        @Override protected void onDetachedFromWindow() {
            destroyed = true;
            ui.removeCallbacksAndMessages(null);
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            int selected = slides[slideIndex];
            Drawable drawable = wallpaper(selected);
            if (drawable != null) {
                drawable.setBounds(0, 0, width, height);
                drawable.draw(canvas);
            } else {
                if (gradientWidth != width || gradientHeight != height) {
                    gradientWidth = width;
                    gradientHeight = height;
                    blueGradient = new LinearGradient(0, 0, width, height, 0xff075b88,
                            0xff112b48, Shader.TileMode.CLAMP);
                    purpleGradient = new LinearGradient(0, 0, width, height, 0xff55336e,
                            0xff1c112b, Shader.TileMode.CLAMP);
                }
                paint.setShader(selected == 4 ? blueGradient : purpleGradient);
                canvas.drawRect(0, 0, width, height, paint);
                paint.setShader(null);
            }
            paint.setShader(new LinearGradient(0, height * .18f, 0, height * .82f,
                    0x00000000, 0x99000000, Shader.TileMode.CLAMP));
            canvas.drawRect(0, height * .18f, width, height, paint);
            paint.setShader(null);

            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(height * .18f);
            canvas.drawText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()),
                    width / 2f, height * .48f, paint);
            paint.setTextSize(height * .045f);
            paint.setColor(0xdeffffff);
            canvas.drawText(new SimpleDateFormat("MM月dd日", Locale.CHINA).format(new Date())
                            + "  " + weekday(),
                    width / 2f, height * .58f, paint);
            paint.setTextSize(height * .028f);
            paint.setColor(0x99ffffff);
            canvas.drawText("按任意键退出", width / 2f, height * .92f, paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        private Drawable wallpaper(int selected) {
            if (selected == activeWallpaperId) return activeWallpaper;
            if (selected == 0) activeWallpaper = defaultWallpaper;
            else if (selected == 1) activeWallpaper = getDrawable(R.drawable.wall_ocean_boat);
            else if (selected == 2) activeWallpaper = getDrawable(R.drawable.wall_ocean_lagoon);
            else if (selected == 3) activeWallpaper = getDrawable(R.drawable.wall_ocean_island);
            else if (selected == 6) activeWallpaper = customWallpaperDrawable();
            else activeWallpaper = null;
            activeWallpaperId = selected;
            return activeWallpaper;
        }

        private Drawable customWallpaperDrawable() {
            if (customWallpaperBitmap != null) {
                return new BitmapDrawable(getResources(), customWallpaperBitmap);
            }
            if (!customLoadRequested) {
                customLoadRequested = true;
                final int targetWidth = Math.max(1, getWidth());
                final int targetHeight = Math.max(1, getHeight());
                new Thread(() -> {
                    Bitmap decoded = decodeSampledCustomWallpaper(targetWidth, targetHeight);
                    ui.post(() -> {
                        customLoadRequested = false;
                        if (destroyed) return;
                        customWallpaperBitmap = decoded;
                        if (slides[slideIndex] == 6) {
                            activeWallpaperId = Integer.MIN_VALUE;
                            invalidate();
                        }
                    });
                }, "litehome-screensaver-wallpaper").start();
            }
            return null;
        }

        private Bitmap decodeSampledCustomWallpaper(int targetWidth, int targetHeight) {
            File file = new File(getFilesDir(), LocalHttpServer.CUSTOM_WALLPAPER_FILE);
            if (!file.exists()) return null;
            String path = file.getAbsolutePath();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > targetWidth * 2
                    || bounds.outHeight / sample > targetHeight * 2) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, options);
        }

        private String weekday() {
            String[] days = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
            return days[Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1];
        }

        private void dismiss() {
            finish();
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            dismiss();
            return true;
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) dismiss();
            return true;
        }
    }
}
