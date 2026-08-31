package com.local.litehome;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

public final class BootReceiver extends BroadcastReceiver {
    @SuppressLint("ApplySharedPref") // The boot hand-off must be durable before goAsync() finishes.
    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        SharedPreferences preferences = context.getSharedPreferences("home", Context.MODE_PRIVATE);
        if (!preferences.getBoolean("boot_enabled", true)) return;
        PendingResult pendingResult = goAsync();
        new Thread(() -> {
            try {
                String packageName = selectedPackage(context);
                if (!packageName.isEmpty() && AppCatalog.launchIntent(context, packageName) != null) {
                    preferences.edit()
                            .putString("autostart_pkg", packageName)
                            .putString("boot_launch_pkg", packageName)
                            .putLong("boot_pending_at", System.currentTimeMillis())
                            .commit();
                }
            } finally {
                pendingResult.finish();
            }
        }, "litehome-boot-selection").start();
    }

    static String selectedPackage(Context context) {
        SharedPreferences preferences = context.getSharedPreferences("home", Context.MODE_PRIVATE);
        String selected = preferences.getString("autostart_pkg", "");
        if (!selected.isEmpty()) return selected;
        File file = new File(context.getFilesDir(), "autostart.conf");
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            for (String line; (line = reader.readLine()) != null; ) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    preferences.edit().putString("autostart_pkg", line).apply();
                    return line;
                }
            }
        } catch (Exception ignored) {}
        return "";
    }
}
