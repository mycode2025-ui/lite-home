package com.local.litehome;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import java.io.IOException;
import java.util.List;

/**
 * Shows a connection card (LAN address + port + one-time PIN) and runs {@link LocalHttpServer}
 * only while this screen is in the foreground. The server (and its PIN) stop the moment the user
 * leaves this screen, so the WebUI is never reachable unless someone is looking at the TV.
 */
public final class RemoteConfigActivity extends Activity {
    private LocalHttpServer server;
    private ConfigView configView;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        server = new LocalHttpServer(this);
        configView = new ConfigView();
        setContentView(configView);
    }

    @Override protected void onResume() {
        super.onResume();
        try {
            server.start();
        } catch (IOException error) {
            Toast.makeText(this, "远程配置服务启动失败", Toast.LENGTH_SHORT).show();
        }
        if (configView != null) configView.refresh();
    }

    @Override protected void onPause() {
        server.stop();
        super.onPause();
    }

    @Override public void onBackPressed() {
        finish();
    }

    final class ConfigView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF card = new RectF();

        ConfigView() {
            super(RemoteConfigActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        void refresh() {
            updateAccessibility();
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("远程配置", width * .08f, height * .09f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("保持本页打开，用浏览器访问地址并输入 PIN；离开本页服务会立即关闭",
                    width * .08f, height * .135f, paint);

            List<String> ips = server.isRunning() ? LocalHttpServer.localIpAddresses() : java.util.Collections.emptyList();
            boolean emulatorNetwork = false;
            for (String ip : ips) if (ip.startsWith("10.0.2.")) emulatorNetwork = true;
            int extraIps = server.isRunning() ? Math.max(0, ips.size() - 1) : 0;
            float cardTop = height * .20f;
            float cardHeight = height * .30f + extraIps * height * .045f
                    + (emulatorNetwork ? height * .05f : 0f);
            card.set(width * .16f, cardTop, width * .84f, cardTop + cardHeight);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(TvTheme.SURFACE);
            canvas.drawRoundRect(card, TvTheme.CORNER_RADIUS * unit, TvTheme.CORNER_RADIUS * unit, paint);

            float pad = width * .028f;
            float leftX = card.left + pad;
            float midX = card.centerX() + pad * .2f;
            float labelY = card.top + height * .07f;
            float valueY = labelY + height * .07f;

            if (!server.isRunning()) {
                paint.setColor(TvTheme.TEXT_SECONDARY);
                paint.setTextSize(TvTheme.CARD_TITLE_SIZE * unit);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("服务未启动", card.centerX(), card.centerY(), paint);
                paint.setTextAlign(Paint.Align.LEFT);
                return;
            }

            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("地址", leftX, labelY, paint);
            canvas.drawText("PIN 码", midX, labelY, paint);

            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.CARD_TITLE_SIZE * unit);
            if (ips.isEmpty()) {
                canvas.drawText("未检测到局域网连接", leftX, valueY, paint);
            } else {
                float ipY = valueY;
                int port = server.port();
                for (String ip : ips) {
                    canvas.drawText("http://" + ip + ":" + port, leftX, ipY, paint);
                    ipY += height * .045f;
                }
            }

            paint.setColor(TvTheme.ACCENT);
            paint.setTextSize(48 * unit);
            canvas.drawText(server.pin(), midX, valueY + height * .012f, paint);

            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            if (emulatorNetwork) {
                canvas.drawText("模拟器地址手机打不开，电脑请打开  http://127.0.0.1:" + server.port(),
                        leftX, card.bottom - height * .055f, paint);
                canvas.drawText("（需执行 adb forward tcp:" + server.port() + " tcp:" + server.port() + "）",
                        leftX, card.bottom - height * .028f, paint);
            } else {
                canvas.drawText("服务仅在本页打开时有效", leftX, card.bottom - height * .035f, paint);
            }
        }

        private void updateAccessibility() {
            String text = server.isRunning()
                    ? "远程配置服务已启动，PIN 码 " + server.pin()
                    : "远程配置服务未启动";
            setContentDescription(text);
        }
    }
}
