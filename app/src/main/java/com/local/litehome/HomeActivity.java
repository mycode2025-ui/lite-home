package com.local.litehome;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HomeActivity extends Activity {
    private HomeView home;
    private boolean centerLongPressed;
    private boolean receiverRegistered;
    private boolean screenReceiverRegistered;

    private final BroadcastReceiver appChangeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (home != null) home.reloadApps();
        }
    };

    private final BroadcastReceiver screenStateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (home == null) return;
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) home.onScreenOff();
            else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) home.onScreenOn();
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        home = new HomeView();
        setContentView(home);
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(appChangeReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(appChangeReceiver, filter);
        receiverRegistered = true;
        IntentFilter screenFilter = new IntentFilter();
        screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
        screenFilter.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenStateReceiver, screenFilter,
                Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenStateReceiver, screenFilter);
        screenReceiverRegistered = true;
    }

    @Override protected void onResume() {
        super.onResume();
        if (home != null) home.onHostResume();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (home != null) home.onHomeIntent();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (home == null) return;
        if (hasFocus) home.consumeAutoStart();
        else home.cancelScheduledAutoStart(false);
    }

    @Override protected void onStop() {
        if (home != null) home.onHostStop();
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(appChangeReceiver);
            receiverRegistered = false;
        }
        if (screenReceiverRegistered) {
            unregisterReceiver(screenStateReceiver);
            screenReceiverRegistered = false;
        }
        if (home != null) home.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (home != null) home.key(KeyEvent.KEYCODE_BACK);
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (event.getRepeatCount() == 0 && home != null) {
            home.noteUserActivity();
            home.cancelScheduledAutoStart(true);
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (home != null) home.key(keyCode);
            return true;
        }
        if (event.getRepeatCount() == 0 && home != null && home.numberKeyPressed(keyCode)) return true;
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            if (event.getRepeatCount() == 0) event.startTracking();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            home.menu();
            return true;
        }
        return home.key(keyCode) || super.onKeyDown(keyCode, event);
    }

    @Override public boolean onKeyLongPress(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            centerLongPressed = true;
            home.menu();
            return true;
        }
        return super.onKeyLongPress(keyCode, event);
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            if (!centerLongPressed && !event.isCanceled()) home.activate();
            centerLongPressed = false;
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    final class HomeView extends View {
        private static final int PAGE_SIZE = 20;
        private static final int COLUMNS = 5;
        private static final int HOME_FOCUS_BASE = 100_000;
        private static final int ALL_APPS_FOCUS_BASE = 200_000;
        private static final int PICKER_FOCUS_BASE = 300_000;
        private static final long BOOT_PENDING_MAX_AGE_MS = 120_000L;
        private static final long AUTO_START_DELAY_MS = 1_000L;
        private static final long AUTO_START_DEBOUNCE_MS = 30_000L;
        private static final int TOP_FOCUS_WIFI = -4;
        private static final int TOP_FOCUS_SETTINGS = -1;
        private final String[] topButtons = {"Wi-Fi", "蓝牙", "显示", "设置"};

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Path popupPointer = new Path();
        private final MouseRemote mouseRemote = new MouseRemote();
        private final ArrayList<AppEntry> apps = new ArrayList<>();
        private final ArrayList<AppEntry> shortcuts = new ArrayList<>();
        private final Handler ui = new Handler(Looper.getMainLooper());
        private final ExecutorService weatherExecutor = Executors.newSingleThreadExecutor();
        private final Drawable defaultWallpaper;
        private final int[] colors = {
                0xffef5454, 0xff1596e8, 0xffffd236, 0xffff8d18, 0xfff45b1e,
                0xff8755df, 0xff12a86b, 0xffe93868, 0xff4388e8, 0xff5a6ee2
        };

        private Drawable activeWallpaper;
        private LinearGradient blueGradient;
        private LinearGradient purpleGradient;
        private Bitmap customWallpaperBitmap;
        private boolean customWallpaperLoadRequested;
        private int gradientWidth;
        private int gradientHeight;
        private int activeWallpaperId = Integer.MIN_VALUE;
        private int focus;
        private int popup;
        private int popupFocus;
        private int shortcutSlot;
        private int bootPolls;
        private int loadGeneration;
        private boolean allApps;
        private boolean loadingApps = true;
        private boolean weatherLoading;
        private boolean weatherRefreshPending;
        private boolean destroyed;
        private boolean autoStartSuppressed;
        private String scheduledAutoStartPackage = "";
        private String weather = "天气加载中";
        private String place = "正在定位";
        private long focusAnimationStartedAt;
        private int lastVisualFocus = Integer.MIN_VALUE;
        private int animationFromFocus = Integer.MIN_VALUE;
        private int animationToFocus = Integer.MIN_VALUE;
        private float animationFromEmphasis = 1f;
        private float animationToEmphasis;
        private int pageSlideDirection;
        private int focusAnimationMs = FocusAnimationSettings.DEFAULT_MS;
        private int focusScalePercent = FocusScaleSettings.DEFAULT_PERCENT;
        private long lastUserActivityAt;

        private final Runnable clockTick = new Runnable() {
            @Override public void run() {
                if (destroyed) return;
                invalidate();
                ui.postDelayed(this, 1_000L);
            }
        };
        private final Runnable weatherTick = () -> requestWeather(false);
        private final Runnable autoStartPoll = this::consumeAutoStart;
        private final Runnable screensaverIdle = this::maybeStartScreensaver;
        private final Runnable delayedAutoStart = () -> {
            String packageName = scheduledAutoStartPackage;
            scheduledAutoStartPackage = "";
            if (destroyed || autoStartSuppressed || packageName.isEmpty()
                    || !hasWindowFocus() || !isInteractive()) return;
            SharedPreferences preferences = preferences();
            if (!preferences.getBoolean("boot_enabled", true)
                    || !packageName.equals(BootReceiver.selectedPackage(HomeActivity.this))) return;
            Intent launch = AppCatalog.launchIntent(HomeActivity.this, packageName);
            if (launch == null) {
                Toast.makeText(HomeActivity.this, "无法启动自启动应用", Toast.LENGTH_SHORT).show();
                reloadApps();
                return;
            }
            preferences.edit().putLong("last_autostart_at", System.currentTimeMillis()).apply();
            safeStart(launch, "无法启动自启动应用");
        };

        HomeView() {
            super(HomeActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            defaultWallpaper = getDrawable(R.drawable.bg_launcher_default_new);
            SharedPreferences preferences = preferences();
            focusAnimationMs = FocusAnimationSettings.normalize(preferences.getInt(
                    FocusAnimationSettings.PREF_KEY, FocusAnimationSettings.DEFAULT_MS));
            focusScalePercent = FocusScaleSettings.normalize(preferences.getInt(
                    FocusScaleSettings.PREF_KEY, FocusScaleSettings.DEFAULT_PERCENT));
            place = preferences.getString("weather_place", place);
            weather = WeatherClient.translate(preferences.getString("weather_text", weather));
            updateAccessibility(false);
            settleFocusAnimation();
            reloadApps();
            ui.post(clockTick);
            requestWeather(false);
            noteUserActivity();
        }

        void onHostResume() {
            SharedPreferences preferences = preferences();
            focusAnimationMs = FocusAnimationSettings.normalize(preferences.getInt(
                    FocusAnimationSettings.PREF_KEY, FocusAnimationSettings.DEFAULT_MS));
            focusScalePercent = FocusScaleSettings.normalize(preferences.getInt(
                    FocusScaleSettings.PREF_KEY, FocusScaleSettings.DEFAULT_PERCENT));
            long screenOffAt = preferences.getLong("screen_off_at", 0L);
            if (isInteractive() && screenOffAt > preferences.getLong("last_autostart_at", 0L)) {
                autoStartSuppressed = false;
                preferences.edit().putLong("wake_pending_at", System.currentTimeMillis()).apply();
            }
            if (preferences.getBoolean("weather_refresh", false)) {
                preferences.edit().remove("weather_refresh").apply();
                requestWeather(true);
            }
            if (preferences.getBoolean("wallpaper_custom_dirty", false)) {
                preferences.edit().remove("wallpaper_custom_dirty").apply();
                customWallpaperBitmap = null;
                customWallpaperLoadRequested = false;
                if (activeWallpaperId == 6) activeWallpaperId = Integer.MIN_VALUE;
            }
            if (preferences.getBoolean("shortcuts_dirty", false)) {
                preferences.edit().remove("shortcuts_dirty").apply();
                shortcuts.clear();
                loadShortcuts();
                if (!allApps) focus = clamp(focus, shortcuts.size());
            }
            noteUserActivity();
            invalidate();
        }

        void onHomeIntent() {
            // HOME must reuse the existing view. Close transient launcher layers without
            // rebuilding the activity, rescanning apps or reloading the wallpaper.
            cancelScheduledAutoStart(true);
            noteUserActivity();
            allApps = false;
            popup = 0;
            popupFocus = 0;
            shortcutSlot = -1;
            focus = shortcuts.isEmpty() ? 0 : Math.max(0, Math.min(focus, shortcuts.size() - 1));
            settleFocusAnimation();
            updateAccessibility(false);
            invalidate();
        }

        void onHostStop() {
            ui.removeCallbacks(screensaverIdle);
            if (!isInteractive()) onScreenOff();
        }

        void onScreenOff() {
            cancelScheduledAutoStart(false);
            autoStartSuppressed = true;
            preferences().edit().putLong("screen_off_at", System.currentTimeMillis())
                    .remove("wake_pending_at").apply();
        }

        void onScreenOn() {
            autoStartSuppressed = false;
            preferences().edit().putLong("wake_pending_at", System.currentTimeMillis()).apply();
            consumeAutoStart();
        }

        private boolean isInteractive() {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            return power == null || power.isInteractive();
        }

        void noteUserActivity() {
            lastUserActivityAt = SystemClock.elapsedRealtime();
            scheduleScreensaver();
        }

        private void scheduleScreensaver() {
            ui.removeCallbacks(screensaverIdle);
            if (destroyed) return;
            int timeout = ScreensaverSettings.normalize(preferences().getInt(
                    ScreensaverSettings.PREF_KEY, ScreensaverSettings.DEFAULT_MS));
            if (timeout <= 0) return;
            ui.postDelayed(screensaverIdle, timeout);
        }

        private void maybeStartScreensaver() {
            if (destroyed || !hasWindowFocus() || !isInteractive()) return;
            int timeout = ScreensaverSettings.normalize(preferences().getInt(
                    ScreensaverSettings.PREF_KEY, ScreensaverSettings.DEFAULT_MS));
            if (timeout <= 0) return;
            if (SystemClock.elapsedRealtime() - lastUserActivityAt < timeout) {
                scheduleScreensaver();
                return;
            }
            ui.removeCallbacks(screensaverIdle);
            startActivity(new Intent(HomeActivity.this, ScreensaverActivity.class));
        }

        void close() {
            destroyed = true;
            loadGeneration++;
            ui.removeCallbacksAndMessages(null);
            weatherExecutor.shutdownNow();
        }

        SharedPreferences preferences() {
            return getSharedPreferences("home", MODE_PRIVATE);
        }

        void reloadApps() {
            final int generation = ++loadGeneration;
            if (apps.isEmpty()) loadingApps = true;
            new Thread(() -> {
                ArrayList<AppEntry> fresh = AppCatalog.load(HomeActivity.this);
                applyCustomAppOrder(fresh);
                for (int i = 0; i < fresh.size(); i++) {
                    fresh.get(i).color = iconColor(fresh.get(i).icon, colors[i % colors.length]);
                }
                ui.post(() -> {
                    if (destroyed || generation != loadGeneration) return;
                    apps.clear();
                    apps.addAll(fresh);
                    shortcuts.clear();
                    loadShortcuts();
                    loadingApps = false;
                    if (allApps) focus = clamp(focus, apps.size());
                    else focus = clamp(focus, shortcuts.size());
                    settleFocusAnimation();
                    updateAccessibility(false);
                    invalidate();
                });
            }, "litehome-app-catalog").start();
        }

        /** Reorders a freshly scanned (alphabetical) app list according to any saved custom
         *  order from {@link #moveApp}, appending newly installed apps (not yet ordered) at the
         *  end in their alphabetical position, and silently dropping ids of uninstalled apps. */
        private void applyCustomAppOrder(ArrayList<AppEntry> fresh) {
            ArrayList<String> savedOrder = new ArrayList<>();
            File file = new File(getFilesDir(), "app_order.conf");
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                for (String line; (line = reader.readLine()) != null; ) {
                    line = line.trim();
                    if (!line.isEmpty() && !line.startsWith("#")) savedOrder.add(line);
                }
            } catch (Exception ignored) {}
            if (savedOrder.isEmpty()) return;
            Map<String, AppEntry> byId = new LinkedHashMap<>();
            for (AppEntry app : fresh) byId.put(app.stableId(), app);
            ArrayList<AppEntry> ordered = new ArrayList<>();
            for (String id : savedOrder) {
                AppEntry app = byId.remove(id);
                if (app != null) ordered.add(app);
            }
            ordered.addAll(byId.values());
            fresh.clear();
            fresh.addAll(ordered);
        }

        private void saveAppOrder() {
            try (PrintWriter writer = new PrintWriter(new File(getFilesDir(), "app_order.conf"))) {
                writer.println("# LiteHome 4.0 all-apps custom order");
                for (AppEntry app : apps) writer.println(app.stableId());
            } catch (Exception error) {
                Toast.makeText(HomeActivity.this, "应用顺序保存失败", Toast.LENGTH_SHORT).show();
            }
        }

        private void moveApp(int from, int to) {
            java.util.Collections.swap(apps, from, to);
            focus = to;
            saveAppOrder();
        }

        private int clamp(int value, int size) {
            if (size <= 0) return 0;
            return Math.max(0, Math.min(value, size - 1));
        }

        private void loadShortcuts() {
            Set<String> saved = new LinkedHashSet<>();
            File file = new File(getFilesDir(), "home_apps.conf");
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                for (String line; (line = reader.readLine()) != null; ) {
                    line = line.trim();
                    if (!line.isEmpty() && !line.startsWith("#")) saved.add(line);
                }
            } catch (Exception ignored) {}
            Set<String> added = new LinkedHashSet<>();
            for (String id : saved) {
                AppEntry app = AppCatalog.findBySavedId(apps, id);
                if (app != null && added.add(app.stableId())) shortcuts.add(app);
                if (shortcuts.size() == 5) break;
            }
            // Close gaps left by an uninstalled app and refill the five home positions.
            for (AppEntry app : apps) {
                if (shortcuts.size() == 5) break;
                if (added.add(app.stableId())) shortcuts.add(app);
            }
            ArrayList<String> normalized = new ArrayList<>();
            for (AppEntry app : shortcuts) normalized.add(app.stableId());
            if (!normalized.equals(new ArrayList<>(saved))) {
                saveShortcuts();
            }
        }

        private void saveShortcuts() {
            try (PrintWriter writer = new PrintWriter(new File(getFilesDir(), "home_apps.conf"))) {
                writer.println("# LiteHome 4.0 shortcut components");
                for (AppEntry app : shortcuts) writer.println(app.stableId());
            } catch (Exception error) {
                Toast.makeText(HomeActivity.this, "快捷应用保存失败", Toast.LENGTH_SHORT).show();
            }
        }

        void consumeAutoStart() {
            if (destroyed || autoStartSuppressed || !hasWindowFocus() || !isInteractive()) return;
            SharedPreferences preferences = preferences();
            if (!preferences.getBoolean("boot_enabled", true)) {
                clearAutoStartEvents(preferences);
                return;
            }
            long now = System.currentTimeMillis();
            String packageName = preferences.getString("boot_launch_pkg", "");
            long bootPendingAt = preferences.getLong("boot_pending_at", 0L);
            long wakePendingAt = preferences.getLong("wake_pending_at", 0L);
            long eventAt = packageName.isEmpty() ? wakePendingAt : bootPendingAt;
            if (packageName.isEmpty() && wakePendingAt > 0L) {
                packageName = BootReceiver.selectedPackage(HomeActivity.this);
            }
            if (eventAt <= 0L) {
                if (bootPolls++ < 120) ui.postDelayed(autoStartPoll, 500L);
                return;
            }
            bootPolls = 0;
            clearAutoStartEvents(preferences);
            if (packageName.isEmpty() || !AutoStartPolicy.shouldLaunch(now, eventAt,
                    preferences.getLong("last_autostart_at", 0L),
                    BOOT_PENDING_MAX_AGE_MS, AUTO_START_DEBOUNCE_MS)) return;
            scheduledAutoStartPackage = packageName;
            ui.removeCallbacks(delayedAutoStart);
            ui.postDelayed(delayedAutoStart, AUTO_START_DELAY_MS);
        }

        void cancelScheduledAutoStart(boolean suppressUntilNextWake) {
            ui.removeCallbacks(delayedAutoStart);
            ui.removeCallbacks(autoStartPoll);
            scheduledAutoStartPackage = "";
            if (suppressUntilNextWake) {
                autoStartSuppressed = true;
                clearAutoStartEvents(preferences());
            }
        }

        private void clearAutoStartEvents(SharedPreferences preferences) {
            preferences.edit().remove("boot_launch_pkg").remove("boot_pending_at")
                    .remove("wake_pending_at").remove("screen_off_at").apply();
        }

        private int iconColor(Drawable icon, int fallback) {
            try {
                final int size = 64;
                Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                icon.setBounds(0, 0, size, size);
                icon.draw(canvas);
                int[] bins = new int[512];
                int samples = sampleIconEdge(bitmap, bins, 0, 12);
                // Transparent legacy icons have no painted outer edge. Move inward before
                // falling back to the icon's overall dominant colour.
                if (samples < 20) samples += sampleIconEdge(bitmap, bins, 12, 22);
                if (samples < 20) sampleIconEdge(bitmap, bins, 22, size / 2);
                bitmap.recycle();
                int best = 0;
                for (int i = 1; i < bins.length; i++) if (bins[i] > bins[best]) best = i;
                if (bins[best] == 0) return fallback;
                return Color.rgb(((best >> 6) & 7) * 32 + 16,
                        ((best >> 3) & 7) * 32 + 16, (best & 7) * 32 + 16);
            } catch (RuntimeException ignored) {
                return fallback;
            }
        }

        private int sampleIconEdge(Bitmap bitmap, int[] bins, int inner, int outer) {
            int size = bitmap.getWidth(), samples = 0;
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
                int edgeDistance = Math.min(Math.min(x, size - 1 - x),
                        Math.min(y, size - 1 - y));
                if (edgeDistance < inner || edgeDistance >= outer) continue;
                int value = bitmap.getPixel(x, y);
                if (Color.alpha(value) < 100) continue;
                int key = ((Color.red(value) >> 5) << 6)
                        | ((Color.green(value) >> 5) << 3) | (Color.blue(value) >> 5);
                bins[key]++;
                samples++;
            }
            return samples;
        }

        private int tileColor(int base, float emphasis) {
            float lift = .10f * Math.max(0f, Math.min(1f, emphasis));
            return Color.rgb(
                    Math.round(Color.red(base) + (255 - Color.red(base)) * lift),
                    Math.round(Color.green(base) + (255 - Color.green(base)) * lift),
                    Math.round(Color.blue(base) + (255 - Color.blue(base)) * lift));
        }

        void requestWeather(boolean force) {
            if (destroyed) return;
            if (weatherLoading) {
                weatherRefreshPending |= force;
                return;
            }
            weatherLoading = true;
            String city = preferences().getString("weather_city", "");
            String adcode = preferences().getString("weather_adcode", "");
            String cachedPlace = place;
            weatherExecutor.execute(() -> {
                WeatherClient.Result result = null;
                try {
                    result = WeatherClient.fetch(city, adcode, cachedPlace);
                } catch (Exception ignored) {}
                WeatherClient.Result finalResult = result;
                ui.post(() -> {
                    if (destroyed) return;
                    if (finalResult != null) {
                        place = finalResult.place;
                        weather = finalResult.weather;
                        preferences().edit().putString("weather_place", place)
                                .putString("weather_text", weather).apply();
                    } else if ("天气加载中".equals(weather)) {
                        weather = "天气暂不可用";
                    }
                    weatherLoading = false;
                    invalidate();
                    ui.removeCallbacks(weatherTick);
                    if (weatherRefreshPending) {
                        weatherRefreshPending = false;
                        requestWeather(false);
                    } else {
                        ui.postDelayed(weatherTick, 30 * 60 * 1_000L);
                    }
                });
            });
        }

        private float scale() {
            return Math.max(0.65f, Math.min(getWidth() / 1920f, getHeight() / 1080f));
        }

        private float focusProgress() {
            if (focusAnimationStartedAt == 0L || focusAnimationMs == 0) return 1f;
            return Math.min(1f, (SystemClock.uptimeMillis() - focusAnimationStartedAt)
                    / (float) focusAnimationMs);
        }

        private float easeOutCubic(float value) {
            float remaining = 1f - value;
            return 1f - remaining * remaining * remaining;
        }

        private float easeInOutCubic(float value) {
            if (value < .5f) return 4f * value * value * value;
            float shifted = -2f * value + 2f;
            return 1f - shifted * shifted * shifted / 2f;
        }

        private float easeOutBack(float value) {
            // A restrained overshoot: briefly grows past the 15% target, then settles.
            float overshoot = 1.15f;
            float shifted = value - 1f;
            return 1f + (overshoot + 1f) * shifted * shifted * shifted
                    + overshoot * shifted * shifted;
        }

        private int visualFocus() {
            if (popup == 2) return PICKER_FOCUS_BASE + popupFocus;
            if (allApps && focus >= 0) return ALL_APPS_FOCUS_BASE + focus;
            return focus >= 0 ? HOME_FOCUS_BASE + focus : Integer.MIN_VALUE;
        }

        private void settleFocusAnimation() {
            lastVisualFocus = visualFocus();
            animationFromFocus = lastVisualFocus;
            animationToFocus = lastVisualFocus;
            animationFromEmphasis = 1f;
            animationToEmphasis = 1f;
            focusAnimationStartedAt = 0L;
            pageSlideDirection = 0;
        }

        private void startFocusAnimationIfNeeded() {
            int next = visualFocus();
            if (next == lastVisualFocus) return;
            float oldProgress = focusProgress();
            float outgoingEmphasis = currentAnimatedEmphasis(lastVisualFocus, oldProgress);
            float incomingEmphasis = currentAnimatedEmphasis(next, oldProgress);
            animationFromFocus = lastVisualFocus;
            animationToFocus = next;
            animationFromEmphasis = outgoingEmphasis;
            animationToEmphasis = incomingEmphasis;
            pageSlideDirection = 0;
            if (animationFromFocus >= ALL_APPS_FOCUS_BASE
                    && animationFromFocus < PICKER_FOCUS_BASE
                    && animationToFocus >= ALL_APPS_FOCUS_BASE
                    && animationToFocus < PICKER_FOCUS_BASE) {
                int oldPage = (animationFromFocus - ALL_APPS_FOCUS_BASE) / PAGE_SIZE;
                int newPage = (animationToFocus - ALL_APPS_FOCUS_BASE) / PAGE_SIZE;
                pageSlideDirection = Integer.compare(newPage, oldPage);
            }
            lastVisualFocus = next;
            focusAnimationStartedAt = SystemClock.uptimeMillis();
        }

        private float currentAnimatedEmphasis(int visualKey, float progress) {
            if (progress < 1f && visualKey == animationFromFocus) {
                return animationFromEmphasis * (1f - easeInOutCubic(progress));
            }
            if (progress < 1f && visualKey == animationToFocus) {
                return animationToEmphasis
                        + (1f - animationToEmphasis) * easeOutBack(progress);
            }
            return visualKey == lastVisualFocus ? 1f : 0f;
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

        /** Lazily decodes the WebUI-uploaded wallpaper (see {@link LocalHttpServer}) in the
         *  background and caches the result; returns null (falling back to the gradient) until
         *  the first decode completes, then invalidates once if wallpaper 6 is still selected. */
        private Drawable customWallpaperDrawable() {
            if (customWallpaperBitmap != null) return new BitmapDrawable(getResources(), customWallpaperBitmap);
            if (!customWallpaperLoadRequested) {
                customWallpaperLoadRequested = true;
                final int targetWidth = Math.max(1, getWidth());
                final int targetHeight = Math.max(1, getHeight());
                new Thread(() -> {
                    Bitmap decoded;
                    try {
                        decoded = decodeSampledCustomWallpaper(targetWidth, targetHeight);
                    } catch (Throwable ignored) {
                        decoded = null;
                    }
                    Bitmap finalDecoded = decoded;
                    ui.post(() -> {
                        customWallpaperLoadRequested = false;
                        if (destroyed) return;
                        customWallpaperBitmap = finalDecoded;
                        if (preferences().getInt("wallpaper", 0) == 6) {
                            activeWallpaperId = Integer.MIN_VALUE;
                            invalidate();
                        }
                    });
                }, "litehome-custom-wallpaper").start();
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
            while (bounds.outWidth / sample > targetWidth * 2 || bounds.outHeight / sample > targetHeight * 2) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, options);
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            int selectedWallpaper = preferences().getInt("wallpaper", 0);
            Drawable drawable = wallpaper(selectedWallpaper);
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
                paint.setShader(selectedWallpaper == 4 ? blueGradient : purpleGradient);
                canvas.drawRect(0, 0, width, height, paint);
                paint.setShader(null);
            }
            TvTheme.drawHomeTextScrims(HomeActivity.this, canvas, paint, width, height);
            if (allApps) drawAllApps(canvas, width, height);
            else drawHome(canvas, width, height);
            if (popup > 0) drawPopup(canvas, width, height);
            if (focusProgress() < 1f) postInvalidateOnAnimation();
        }

        private void drawHome(Canvas canvas, int width, int height) {
            float unit = scale();
            float left = width * .04f, top = height * .16f;
            float cardWidth = width * .38f, cardHeight = height * .31f;
            RectF weatherCard = new RectF(left, top, left + cardWidth, top + cardHeight);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(TvTheme.weatherSurface(WeatherClient.iconFor(weather)));
            canvas.drawRoundRect(weatherCard, 26 * unit, 26 * unit, paint);
            paint.setColor(Color.WHITE);
            paint.setTextSize(height * .09f);
            canvas.drawText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()),
                    left + cardWidth * .12f, top + cardHeight * .43f, paint);
            paint.setTextSize(Math.max(18 * unit, height * .026f));
            canvas.drawText(new SimpleDateFormat("MM月dd日", Locale.CHINA).format(new Date()),
                    left + cardWidth * .12f, top + cardHeight * .74f, paint);
            canvas.drawText(weekday(), left + cardWidth * .12f, top + cardHeight * .90f, paint);
            drawWeatherIcon(canvas, left + cardWidth * .76f, top + cardHeight * .30f,
                    cardHeight * .19f, WeatherClient.iconFor(weather));
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(ellipsize(place, cardWidth * .38f), left + cardWidth * .91f,
                    top + cardHeight * .74f, paint);
            canvas.drawText(ellipsize(weather, cardWidth * .42f), left + cardWidth * .91f,
                    top + cardHeight * .90f, paint);
            paint.setTextAlign(Paint.Align.LEFT);

            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(Math.max(20 * unit, height * .024f));
            for (int index = 0; index < topButtons.length; index++) {
                RectF button = topButtonRect(width, height, index);
                boolean selected = !allApps && focus == topFocusForIndex(index);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.WHITE);
                canvas.drawText(topButtons[index], button.centerX(),
                        button.centerY() + height * .012f, paint);
                if (selected) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3 * unit);
                    canvas.drawRoundRect(button, 12 * unit, 12 * unit, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
            paint.setTextAlign(Paint.Align.LEFT);

            float margin = width * .047f, gap = width * .032f;
            float cardW = (width - margin * 2 - gap * 4) / 5f;
            float cardH = height * .155f, y = height * .72f;
            for (int index = 0; index < 5; index++) {
                AppEntry app = index < shortcuts.size() ? shortcuts.get(index) : null;
                drawTile(canvas, index, new RectF(margin + index * (cardW + gap), y,
                        margin + index * (cardW + gap) + cardW, y + cardH), app,
                        (popup == 0 || popup == 1) && focus == index,
                        HOME_FOCUS_BASE + index);
            }
            if (loadingApps) drawStatus(canvas, "正在加载应用…", width, height);
            else if (apps.isEmpty()) drawStatus(canvas, "未发现可启动的应用", width, height);
        }

        private void drawWeatherIcon(Canvas canvas, float cx, float cy, float size, int icon) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Math.max(3f * scale(), size * .10f));
            if (icon == WeatherClient.ICON_SUNNY) {
                paint.setColor(0xffffd45a);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, size * .48f, paint);
                paint.setStyle(Paint.Style.STROKE);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * i / 4d;
                    canvas.drawLine(cx + (float) Math.cos(angle) * size * .68f,
                            cy + (float) Math.sin(angle) * size * .68f,
                            cx + (float) Math.cos(angle) * size,
                            cy + (float) Math.sin(angle) * size, paint);
                }
            } else if (icon == WeatherClient.ICON_FOG) {
                drawWeatherCloud(canvas, cx, cy - size * .38f, size * .68f);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(Math.max(3f * scale(), size * .085f));
                paint.setColor(0xffe4edf2);
                canvas.drawLine(cx - size * .82f, cy + size * .38f,
                        cx + size * .82f, cy + size * .38f, paint);
                canvas.drawLine(cx - size * .62f, cy + size * .72f,
                        cx + size * .62f, cy + size * .72f, paint);
            } else {
                drawWeatherCloud(canvas, cx, cy - size * .18f, size);
                if (icon == WeatherClient.ICON_RAIN) {
                    paint.setColor(0xff78c8ff);
                    for (int i = -1; i <= 1; i++) {
                        float x = cx + i * size * .52f;
                        canvas.drawLine(x, cy + size * .55f, x - size * .14f,
                                cy + size, paint);
                    }
                } else if (icon == WeatherClient.ICON_SNOW) {
                    paint.setColor(Color.WHITE);
                    for (int i = -1; i <= 1; i++) {
                        float x = cx + i * size * .54f;
                        float y = cy + size * .78f;
                        canvas.drawLine(x - size * .14f, y, x + size * .14f, y, paint);
                        canvas.drawLine(x, y - size * .14f, x, y + size * .14f, paint);
                    }
                } else if (icon == WeatherClient.ICON_THUNDER) {
                    paint.setColor(0xffffd45a);
                    paint.setStyle(Paint.Style.FILL);
                    Path bolt = new Path();
                    bolt.moveTo(cx + size * .10f, cy + size * .35f);
                    bolt.lineTo(cx - size * .28f, cy + size * .84f);
                    bolt.lineTo(cx, cy + size * .80f);
                    bolt.lineTo(cx - size * .12f, cy + size * 1.25f);
                    bolt.lineTo(cx + size * .42f, cy + size * .62f);
                    bolt.lineTo(cx + size * .12f, cy + size * .66f);
                    bolt.close();
                    canvas.drawPath(bolt, paint);
                }
            }
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawWeatherCloud(Canvas canvas, float cx, float cy, float size) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffeaf2f6);
            canvas.drawCircle(cx - size * .38f, cy, size * .42f, paint);
            canvas.drawCircle(cx, cy - size * .25f, size * .58f, paint);
            canvas.drawCircle(cx + size * .48f, cy, size * .38f, paint);
            canvas.drawRoundRect(new RectF(cx - size * .78f, cy,
                    cx + size * .80f, cy + size * .42f), size * .18f, size * .18f, paint);
            paint.setStyle(Paint.Style.STROKE);
        }

        private void drawAllApps(Canvas canvas, int width, int height) {
            paint.setColor(0x99000000);
            canvas.drawRect(0, 0, width, height, paint);
            // Keep the invoking tile highlighted so the context menu stays visually anchored to it.
            drawGrid(canvas, width, height, apps, focus, popup == 0 || popup == 3,
                    "全部应用", ALL_APPS_FOCUS_BASE);
        }

        private void drawGrid(Canvas canvas, int width, int height, List<AppEntry> list,
                              int selected, boolean active, String title, int focusBase) {
            float unit = scale();
            paint.setColor(Color.WHITE);
            paint.setTextSize(28 * unit);
            canvas.drawText(title, width * .047f, height * .055f, paint);
            if (loadingApps) {
                drawStatus(canvas, "正在加载应用…", width, height);
                return;
            }
            if (list.isEmpty()) {
                drawStatus(canvas, "没有可显示的应用", width, height);
                return;
            }
            int page = Math.max(0, selected) / PAGE_SIZE;
            int start = page * PAGE_SIZE;
            int end = Math.min(start + PAGE_SIZE, list.size());
            float left = width * .047f, cardW = width * .148f, cardH = height * .135f;
            float gapX = width * .034f, gapY = height * .075f, top = height * .10f;
            int saveCount = 0;
            float progress = focusProgress();
            if (focusBase == ALL_APPS_FOCUS_BASE && pageSlideDirection != 0 && progress < 1f) {
                saveCount = canvas.saveLayerAlpha(0, top * .75f, width, height,
                        (int) (255f * (.72f + .28f * easeOutCubic(progress))));
                canvas.translate(pageSlideDirection * (1f - easeOutCubic(progress)) * width * .045f, 0);
            }
            for (int index = start; index < end; index++) {
                int local = index - start, row = local / COLUMNS, column = local % COLUMNS;
                RectF rect = new RectF(left + column * (cardW + gapX), top + row * (cardH + gapY),
                        left + column * (cardW + gapX) + cardW,
                        top + row * (cardH + gapY) + cardH);
                drawTile(canvas, index, rect, list.get(index), active && index == selected,
                        focusBase + index);
            }
            if (saveCount != 0) canvas.restoreToCount(saveCount);
            int pages = (list.size() + PAGE_SIZE - 1) / PAGE_SIZE;
            if (pages > 1) {
                paint.setTextAlign(Paint.Align.RIGHT);
                paint.setColor(0xffdddddd);
                paint.setTextSize(22 * unit);
                canvas.drawText((page + 1) + " / " + pages, width * .95f, height * .95f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
        }

        private void drawStatus(Canvas canvas, String text, int width, int height) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(0xffeeeeee);
            paint.setTextSize(28 * scale());
            canvas.drawText(text, width / 2f, height * .55f, paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        private void drawTile(Canvas canvas, int index, RectF source, AppEntry app,
                              boolean selected, int visualKey) {
            RectF rect = new RectF(source);
            float progress = focusProgress();
            float emphasis = progress < 1f
                    && (visualKey == animationFromFocus || visualKey == animationToFocus)
                    ? currentAnimatedEmphasis(visualKey, progress) : (selected ? 1f : 0f);
            if (emphasis > 0f) {
                // Scale evenly around the tile center; no upward-biased jump.
                // Half the configured percentage is added on each side of the card.
                float zoom = focusScalePercent / 200f * emphasis;
                rect.inset(-rect.width() * zoom, -rect.height() * zoom);
                RectF shadow = new RectF(rect);
                shadow.offset(0, source.height() * .060f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb((int) (88f * Math.min(1f, emphasis)), 0, 0, 0));
                canvas.drawRoundRect(shadow, rect.height() * .14f, rect.height() * .14f, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            int baseColor = app == null ? colors[index % colors.length] : app.color;
            paint.setColor(tileColor(baseColor, emphasis));
            canvas.drawRoundRect(rect, rect.height() * .14f, rect.height() * .14f, paint);
            if (emphasis <= 0f && app != null) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, scale()));
                paint.setColor(0x22ffffff);
                canvas.drawRoundRect(rect, rect.height() * .14f, rect.height() * .14f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            if (app == null) return;
            int iconSize = (int) (rect.height() * .64f);
            app.icon.setFilterBitmap(true);
            app.icon.setDither(true);
            app.icon.setBounds((int) rect.centerX() - iconSize / 2,
                    (int) rect.centerY() - iconSize / 2,
                    (int) rect.centerX() + iconSize / 2,
                    (int) rect.centerY() + iconSize / 2);
            app.icon.draw(canvas);
            paint.setTextSize(Math.max(18 * scale(), source.height() * .18f));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            canvas.drawText(ellipsize(app.label, source.width() * .95f), source.centerX(),
                    source.bottom + source.height() * .28f, paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        private String ellipsize(String value, float maxWidth) {
            if (value == null) return "";
            if (paint.measureText(value) <= maxWidth) return value;
            String suffix = "…";
            int end = value.length();
            while (end > 0 && paint.measureText(value.substring(0, end) + suffix) > maxWidth) end--;
            if (end > 0 && Character.isHighSurrogate(value.charAt(end - 1))) end--;
            return value.substring(0, Math.max(0, end)) + suffix;
        }

        private String[] popupItems() {
            return popup == 1
                    ? new String[]{"替换快捷应用", "向左移动", "向右移动"}
                    : new String[]{"打开", "向左移动", "向右移动", "应用信息", "卸载"};
        }

        private void drawPopup(Canvas canvas, int width, int height) {
            if (popup == 2) {
                paint.setColor(0xee202a30);
                canvas.drawRoundRect(new RectF(width * .06f, height * .04f,
                        width * .94f, height * .96f), 24 * scale(), 24 * scale(), paint);
                drawGrid(canvas, width, height, apps, popupFocus, true,
                        "选择快捷应用", PICKER_FOCUS_BASE);
                return;
            }
            String[] items = popupItems();
            RectF anchor = popup == 1 ? shortcutTileRect(width, height, shortcutSlot)
                    : allAppsTileRect(width, height, focus);
            paint.setStyle(Paint.Style.FILL);
            if (popup == 1 && shortcutSlot >= 0 && shortcutSlot < shortcuts.size()) {
                drawTile(canvas, shortcutSlot, anchor, shortcuts.get(shortcutSlot), true,
                        HOME_FOCUS_BASE + shortcutSlot);
            } else if (popup == 3 && focus >= 0 && focus < apps.size()) {
                drawTile(canvas, focus, anchor, apps.get(focus), true,
                        ALL_APPS_FOCUS_BASE + focus);
            }
            float unit = scale();
            float textSize = 21 * unit;
            paint.setTextSize(textSize);
            float maxTextWidth = 0f;
            for (String item : items) maxTextWidth = Math.max(maxTextWidth, paint.measureText(item));
            // Size the menu to its longest label instead of a fixed fraction of the tile, so a
            // short menu (all-apps) is noticeably narrower than the anchoring tile.
            float horizontalPadding = 22f * unit;
            float popupWidth = Math.min(anchor.width() * .78f,
                    Math.max(anchor.width() * .38f, maxTextWidth + horizontalPadding * 2f));
            float rowHeight = height * .062f;
            float popupHeight = items.length * rowHeight;
            PopupLayout.Box box = PopupLayout.place(width, height,
                    anchor.left, anchor.top, anchor.right, anchor.bottom,
                    popupWidth, popupHeight, width * .02f, height * .018f);
            float panelPaddingX = anchor.width() * .03f, panelPaddingY = height * .010f;
            RectF panel = new RectF(box.left - panelPaddingX, box.top - panelPaddingY,
                    box.right + panelPaddingX, box.bottom + panelPaddingY);
            RectF shadow = new RectF(panel);
            shadow.offset(0, height * .008f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x66000000);
            canvas.drawRoundRect(shadow, 18 * unit, 18 * unit, paint);
            paint.setColor(TvTheme.SURFACE);
            canvas.drawRoundRect(panel, 18 * unit, 18 * unit, paint);
            drawPopupPointer(canvas, anchor, box, panelPaddingY);
            // A flat list with a thin divider between rows and a soft highlight only on the
            // focused item reads far cleaner on a TV than a stack of individually bordered cards.
            for (int i = 0; i < items.length; i++) {
                RectF row = new RectF(box.left, box.top + i * rowHeight, box.right,
                        box.top + (i + 1) * rowHeight);
                if (i > 0) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(1f, unit));
                    paint.setColor(0x1cffffff);
                    canvas.drawLine(row.left + 16 * unit, row.top, row.right - 16 * unit, row.top, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                if (i == popupFocus) {
                    RectF highlight = new RectF(row);
                    highlight.inset(6 * unit, 5 * unit);
                    paint.setColor(TvTheme.FOCUS_SURFACE);
                    canvas.drawRoundRect(highlight, 12 * unit, 12 * unit, paint);
                }
                paint.setTextSize(textSize);
                paint.setColor(TvTheme.TEXT_PRIMARY);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(items[i], row.centerX(),
                        row.centerY() - (paint.ascent() + paint.descent()) / 2f, paint);
            }
            paint.setTextAlign(Paint.Align.LEFT);
        }

        private void drawPopupPointer(Canvas canvas, RectF anchor, PopupLayout.Box box,
                                      float panelPadding) {
            float halfWidth = getWidth() * .010f;
            float center = Math.max(box.left + halfWidth * 1.5f,
                    Math.min(anchor.centerX(), box.right - halfWidth * 1.5f));
            float baseY = box.belowAnchor ? box.top - panelPadding : box.bottom + panelPadding;
            float tipY = box.belowAnchor ? anchor.bottom : anchor.top;
            popupPointer.reset();
            popupPointer.moveTo(center - halfWidth, baseY);
            popupPointer.lineTo(center + halfWidth, baseY);
            popupPointer.lineTo(center, tipY);
            popupPointer.close();
            paint.setColor(TvTheme.SURFACE);
            canvas.drawPath(popupPointer, paint);
        }

        private RectF shortcutTileRect(int width, int height, int selected) {
            float margin = width * .047f, gap = width * .032f;
            float cardW = (width - margin * 2 - gap * 4) / 5f;
            float cardH = height * .155f, top = height * .72f;
            float left = margin + Math.max(0, selected) * (cardW + gap);
            return new RectF(left, top, left + cardW, top + cardH);
        }

        private RectF allAppsTileRect(int width, int height, int selected) {
            int local = Math.max(0, selected) % PAGE_SIZE;
            int row = local / COLUMNS, column = local % COLUMNS;
            float left = width * .047f, cardW = width * .148f, cardH = height * .135f;
            float gapX = width * .034f, gapY = height * .075f, top = height * .10f;
            float tileLeft = left + column * (cardW + gapX);
            float tileTop = top + row * (cardH + gapY);
            return new RectF(tileLeft, tileTop, tileLeft + cardW, tileTop + cardH);
        }

        void menu() {
            if (popup > 0) return;
            if (loadingApps || apps.isEmpty()) {
                Toast.makeText(HomeActivity.this, "应用仍在加载", Toast.LENGTH_SHORT).show();
                return;
            }
            if (allApps && focus >= 0 && focus < apps.size()) {
                popup = 3;
                popupFocus = 0;
            } else if (focus < 0) {
                activateTopButton();
                return;
            } else if (focus < shortcuts.size()) {
                popup = 1;
                shortcutSlot = focus;
                popupFocus = 0;
            }
            changed(true);
        }

        boolean key(int keyCode) {
            if (popup > 0) return popupKey(keyCode);
            int size = allApps ? apps.size() : shortcuts.size();
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (allApps) {
                    allApps = false;
                    focus = clamp(focus, shortcuts.size());
                    changed(true);
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && !allApps) {
                if (focus < 0) focus = 0;
                else if (!apps.isEmpty()) {
                    allApps = true;
                    focus = clamp(focus, apps.size());
                }
                changed(true);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (allApps && focus >= COLUMNS) focus -= COLUMNS;
                else if (allApps) {
                    allApps = false;
                    focus = clamp(focus, shortcuts.size());
                } else if (focus >= 0) focus = TOP_FOCUS_SETTINGS;
                changed(true);
                return true;
            }
            if (!allApps && focus < 0 && keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    && focus > TOP_FOCUS_WIFI) {
                focus--;
                changed(true);
                return true;
            }
            if (!allApps && focus < 0 && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    && focus < TOP_FOCUS_SETTINGS) {
                focus++;
                changed(true);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && focus > 0
                    && (!allApps || focus % COLUMNS > 0)) {
                focus--;
                changed(true);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && focus >= 0 && focus + 1 < size
                    && (!allApps || focus % COLUMNS + 1 < COLUMNS)) {
                focus++;
                changed(true);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && allApps) {
                int next = GridNavigation.down(focus, size, COLUMNS);
                if (next == focus) return false;
                focus = next;
                changed(true);
                return true;
            }
            return false;
        }

        private boolean popupKey(int keyCode) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                popup = 0;
                changed(true);
                return true;
            }
            if (popup == 2) {
                int size = apps.size();
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && popupFocus % COLUMNS > 0) popupFocus--;
                else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                        && popupFocus % COLUMNS + 1 < COLUMNS && popupFocus + 1 < size) popupFocus++;
                else if (keyCode == KeyEvent.KEYCODE_DPAD_UP && popupFocus >= COLUMNS) popupFocus -= COLUMNS;
                else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    int next = GridNavigation.down(popupFocus, size, COLUMNS);
                    if (next == popupFocus) return false;
                    popupFocus = next;
                }
                else return false;
                changed(true);
                return true;
            }
            int max = popupItems().length - 1;
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && popupFocus < max) popupFocus++;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_UP && popupFocus > 0) popupFocus--;
            else return false;
            changed(true);
            return true;
        }

        private RectF topButtonRect(int width, int height, int index) {
            float unit = scale();
            paint.setTextSize(Math.max(20 * unit, height * .024f));
            float pad = width * .006f;
            float gap = width * .003f;
            float top = height * .018f, bottom = height * .085f;
            float right = width * .982f;
            for (int i = topButtons.length - 1; i >= index; i--) {
                float buttonWidth = paint.measureText(topButtons[i]) + pad * 2f;
                if (i == index) return new RectF(right - buttonWidth, top, right, bottom);
                right -= buttonWidth + gap;
            }
            return new RectF();
        }

        private int topFocusForIndex(int index) {
            return TOP_FOCUS_WIFI + index;
        }

        private int topIndexForFocus() {
            return focus - TOP_FOCUS_WIFI;
        }

        private void activateTopButton() {
            int index = topIndexForFocus();
            if (index < 0 || index >= topButtons.length) {
                startActivity(new Intent(HomeActivity.this, SettingsActivity.class));
                return;
            }
            if (index == topButtons.length - 1) {
                startActivity(new Intent(HomeActivity.this, SettingsActivity.class));
                return;
            }
            String label = topButtons[index];
            String action = index == 0 ? Settings.ACTION_WIFI_SETTINGS
                    : index == 1 ? Settings.ACTION_BLUETOOTH_SETTINGS
                    : Settings.ACTION_DISPLAY_SETTINGS;
            try {
                startActivity(new Intent(action));
            } catch (RuntimeException ignored) {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (RuntimeException error) {
                    Toast.makeText(HomeActivity.this, "无法打开" + label, Toast.LENGTH_SHORT).show();
                }
            }
        }

        void activate() {
            if (popup > 0) {
                confirmPopup();
                return;
            }
            if (focus < 0) {
                activateTopButton();
                return;
            }
            List<AppEntry> source = allApps ? apps : shortcuts;
            if (focus < 0 || focus >= source.size()) {
                Toast.makeText(HomeActivity.this,
                        loadingApps ? "应用仍在加载" : "此位置没有应用", Toast.LENGTH_SHORT).show();
                return;
            }
            launch(source.get(focus));
        }

        private void confirmPopup() {
            if (popup == 2) {
                if (popupFocus >= 0 && popupFocus < apps.size() && shortcutSlot < shortcuts.size()) {
                    AppEntry chosen = apps.get(popupFocus);
                    int duplicate = shortcuts.indexOf(chosen);
                    if (duplicate >= 0 && duplicate != shortcutSlot) shortcuts.set(duplicate, shortcuts.get(shortcutSlot));
                    shortcuts.set(shortcutSlot, chosen);
                    saveShortcuts();
                    focus = shortcutSlot;
                    popup = 0;
                    Toast.makeText(HomeActivity.this, "快捷应用已保存", Toast.LENGTH_SHORT).show();
                }
                changed(true);
                return;
            }
            if (popup == 1) {
                if (popupFocus == 0) {
                    popup = 2;
                    AppEntry current = shortcutSlot < shortcuts.size() ? shortcuts.get(shortcutSlot) : null;
                    popupFocus = current == null ? 0 : Math.max(0, apps.indexOf(current));
                } else if (popupFocus == 1 && shortcutSlot > 0) {
                    java.util.Collections.swap(shortcuts, shortcutSlot, shortcutSlot - 1);
                    focus = --shortcutSlot;
                    saveShortcuts();
                    popup = 0;
                } else if (popupFocus == 2 && shortcutSlot + 1 < shortcuts.size()) {
                    java.util.Collections.swap(shortcuts, shortcutSlot, shortcutSlot + 1);
                    focus = ++shortcutSlot;
                    saveShortcuts();
                    popup = 0;
                }
                changed(true);
                return;
            }
            if (popup == 3 && focus >= 0 && focus < apps.size()) {
                AppEntry app = apps.get(focus);
                if (popupFocus == 0) {
                    popup = 0;
                    launch(app);
                    changed(false);
                } else if (popupFocus == 1 && focus > 0) {
                    moveApp(focus, focus - 1);
                    popup = 0;
                    changed(true);
                } else if (popupFocus == 2 && focus + 1 < apps.size()) {
                    moveApp(focus, focus + 1);
                    popup = 0;
                    changed(true);
                } else if (popupFocus == 3) {
                    popup = 0;
                    Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + app.packageName));
                    safeStart(details, "无法打开应用信息");
                    changed(false);
                } else if (popupFocus == 4) {
                    popup = 0;
                    Intent uninstall = new Intent(Intent.ACTION_DELETE,
                            Uri.parse("package:" + app.packageName));
                    safeStart(uninstall, "无法打开系统卸载界面");
                    changed(false);
                } else {
                    // Move requested at an edge of the list (nothing to swap with); leave the
                    // menu open rather than silently closing on an action that did nothing.
                    changed(true);
                }
            }
        }

        /** Launches the app bound to a remote digit key. Returns false when the key isn't a
         *  digit, nothing is bound, or a popup/menu is currently open, so the caller can fall
         *  back to normal key handling instead of swallowing the press. */
        boolean numberKeyPressed(int keyCode) {
            if (popup > 0) return false;
            int digit = NumberKeyMapping.digitForKeyCode(keyCode);
            if (digit < 0) return false;
            String packageName = preferences().getString(NumberKeyMapping.prefKey(digit), "");
            if (packageName.isEmpty()) return false;
            Intent intent = AppCatalog.launchIntent(HomeActivity.this, packageName);
            if (intent == null) {
                Toast.makeText(HomeActivity.this, "无法启动数字键 " + digit + " 绑定的应用",
                        Toast.LENGTH_SHORT).show();
            } else safeStart(intent, "无法启动数字键 " + digit + " 绑定的应用");
            return true;
        }

        private void launch(AppEntry app) {
            Intent intent = AppCatalog.launchIntent(HomeActivity.this, app);
            if (intent == null) {
                Toast.makeText(HomeActivity.this, "无法启动 " + app.label, Toast.LENGTH_SHORT).show();
                reloadApps();
            } else safeStart(intent, "无法启动 " + app.label);
        }

        private void safeStart(Intent intent, String message) {
            try {
                startActivity(intent);
            } catch (RuntimeException error) {
                Toast.makeText(HomeActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        }

        private String weekday() {
            String[] days = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
            return days[Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1];
        }

        private void changed(boolean announce) {
            startFocusAnimationIfNeeded();
            invalidate();
            updateAccessibility(announce);
        }

        private void updateAccessibility(boolean announce) {
            String description;
            if (popup == 2) description = apps.isEmpty() ? "选择快捷应用，没有应用" :
                    "选择快捷应用，" + apps.get(clamp(popupFocus, apps.size())).label;
            else if (popup > 0) {
                String[] items = popupItems();
                int index = clamp(popupFocus, items.length);
                description = "操作菜单，" + items[index] + "，第 " + (index + 1)
                        + " 项，共 " + items.length + " 项";
            }
            else if (focus < 0) {
                int index = Math.max(0, Math.min(topButtons.length - 1, topIndexForFocus()));
                description = topButtons[index] + "，按确认键打开";
            }
            else {
                List<AppEntry> source = allApps ? apps : shortcuts;
                description = source.isEmpty() ? (loadingApps ? "正在加载应用" : "没有应用")
                        : (allApps ? "全部应用，" : "桌面快捷应用，")
                        + source.get(clamp(focus, source.size())).label
                        + "，第 " + (clamp(focus, source.size()) + 1) + " 项";
            }
            setContentDescription(description);
            if (announce) {
                AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (manager != null && manager.isEnabled()) announceForAccessibility(description);
            }
        }

        @Override public boolean performClick() {
            super.performClick();
            activate();
            return true;
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) noteUserActivity();
            if (event.getAction() == MotionEvent.ACTION_UP && !allApps) {
                int tapped = topButtonAt(event.getX(), event.getY());
                if (tapped >= 0) {
                    focus = topFocusForIndex(tapped);
                    performClick();
                    return true;
                }
            }
            return mouseRemote.handleTouch(event, getResources().getDisplayMetrics().density,
                    this::handleMouseKey, this::handleMouseTap);
        }

        @Override public boolean onGenericMotionEvent(MotionEvent event) {
            return mouseRemote.handleGeneric(event, this::handleMouseKey, this::handleMouseTap)
                    || super.onGenericMotionEvent(event);
        }

        private boolean handleMouseTap(float x, float y) {
            if (popup > 0) return handleMouseKey(KeyEvent.KEYCODE_DPAD_CENTER);
            if (allApps) {
                int page = Math.max(0, focus) / PAGE_SIZE;
                int start = page * PAGE_SIZE;
                int end = Math.min(start + PAGE_SIZE, apps.size());
                for (int index = start; index < end; index++) {
                    if (allAppsTileRect(getWidth(), getHeight(), index).contains(x, y)) {
                        focus = index;
                        changed(false);
                        activate();
                        return true;
                    }
                }
                return true;
            }
            int tapped = topButtonAt(x, y);
            if (tapped >= 0) {
                focus = topFocusForIndex(tapped);
                changed(false);
                activate();
                return true;
            }
            for (int index = 0; index < Math.min(5, shortcuts.size()); index++) {
                if (shortcutTileRect(getWidth(), getHeight(), index).contains(x, y)) {
                    focus = index;
                    changed(false);
                    activate();
                    return true;
                }
            }
            return true;
        }

        private int topButtonAt(float x, float y) {
            int width = getWidth(), height = getHeight();
            for (int index = 0; index < topButtons.length; index++) {
                if (topButtonRect(width, height, index).contains(x, y)) return index;
            }
            return -1;
        }

        private boolean handleMouseKey(int keyCode) {
            noteUserActivity();
            cancelScheduledAutoStart(true);
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
                activate();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MENU) {
                menu();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                key(keyCode);
                return true;
            }
            return key(keyCode);
        }
    }
}
