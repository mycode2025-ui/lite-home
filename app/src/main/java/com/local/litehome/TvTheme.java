package com.local.litehome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

final class TvTheme {
    static final int BACKGROUND = 0xff0d171f;
    static final int SURFACE = 0xf023313b;
    static final int SURFACE_MUTED = 0xe632424d;
    static final int FOCUS_SURFACE = 0xff52738a;
    static final int ACCENT = 0xff7194ad;
    static final int TEXT_PRIMARY = Color.WHITE;
    static final int TEXT_SECONDARY = 0xadffffff;
    static final float TITLE_SIZE = 36f;
    static final float BODY_SIZE = 19f;
    static final float CARD_TITLE_SIZE = 25f;
    static final float CORNER_RADIUS = 16f;

    private TvTheme() {}

    static float unit(int width, int height) {
        return Math.max(.65f, Math.min(width / 1920f, height / 1080f));
    }

    static void drawPageBackground(Canvas canvas) {
        canvas.drawColor(BACKGROUND);
    }

    static void drawHomeTextScrims(Context context, Canvas canvas, Paint paint,
                                   int width, int height) {
        int wallpaper = context.getSharedPreferences("home", Context.MODE_PRIVATE)
                .getInt("wallpaper", 0);
        int strong = wallpaper <= 3 ? 0xb0000000 : 0x80000000;
        int transparent = strong & 0x00ffffff;
        paint.setShader(new LinearGradient(0, 0, 0, height * .22f,
                strong, transparent, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height * .22f, paint);
        paint.setShader(new LinearGradient(0, height * .52f, 0, height,
                transparent, strong, Shader.TileMode.CLAMP));
        canvas.drawRect(0, height * .52f, width, height, paint);
        paint.setShader(null);
    }

    static int weatherSurface(int icon) {
        if (icon == WeatherClient.ICON_SUNNY) return 0x806a5528;
        if (icon == WeatherClient.ICON_RAIN) return 0x80506b82;
        if (icon == WeatherClient.ICON_SNOW) return 0x8062737d;
        if (icon == WeatherClient.ICON_THUNDER) return 0x805b5572;
        if (icon == WeatherClient.ICON_FOG) return 0x80545f63;
        return 0x80455360;
    }

    static RectF focusedRect(RectF source, boolean selected) {
        RectF result = new RectF(source);
        if (selected) {
            result.inset(-source.width() * .032f, -source.height() * .032f);
        }
        return result;
    }

    static void drawCard(Canvas canvas, Paint paint, RectF rect, boolean selected,
                         int baseColor, float unit) {
        paint.setStyle(Paint.Style.FILL);
        if (selected) {
            RectF shadow = new RectF(rect);
            shadow.offset(0, rect.height() * .055f);
            paint.setColor(0x52000000);
            canvas.drawRoundRect(shadow, CORNER_RADIUS * unit, CORNER_RADIUS * unit, paint);
        }
        paint.setColor(selected ? FOCUS_SURFACE : baseColor);
        canvas.drawRoundRect(rect, CORNER_RADIUS * unit, CORNER_RADIUS * unit, paint);
        if (selected) drawFocusOutline(canvas, paint, rect, unit);
        else drawHairline(canvas, paint, rect, unit);
    }

    static void drawFocusOutline(Canvas canvas, Paint paint, RectF rect, float unit) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.8f, 2.2f * unit));
        paint.setColor(0xe8ffffff);
        canvas.drawRoundRect(rect, CORNER_RADIUS * unit, CORNER_RADIUS * unit, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    static void drawHairline(Canvas canvas, Paint paint, RectF rect, float unit) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, unit));
        paint.setColor(0x20ffffff);
        canvas.drawRoundRect(rect, CORNER_RADIUS * unit, CORNER_RADIUS * unit, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
