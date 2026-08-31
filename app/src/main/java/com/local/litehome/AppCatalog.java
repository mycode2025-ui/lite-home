package com.local.litehome;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class AppCatalog {
    private AppCatalog() {}

    static ArrayList<AppEntry> load(Context context) {
        PackageManager pm = context.getPackageManager();
        Map<String, Candidate> packages = new LinkedHashMap<>();
        collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, true, packages, context.getPackageName());
        collect(pm, Intent.CATEGORY_LAUNCHER, false, packages, context.getPackageName());

        ArrayList<AppEntry> result = new ArrayList<>();
        for (Candidate candidate : packages.values()) {
            ResolveInfo info = candidate.info;
            if (info.activityInfo == null || !info.activityInfo.enabled
                    || !info.activityInfo.applicationInfo.enabled) continue;
            String label = String.valueOf(info.loadLabel(pm)).trim();
            if (label.isEmpty()) label = info.activityInfo.packageName;
            result.add(new AppEntry(
                    info.activityInfo.packageName,
                    new ComponentName(info.activityInfo.packageName, info.activityInfo.name),
                    label,
                    Build.VERSION.SDK_INT >= 26 ? info.activityInfo.loadUnbadgedIcon(pm) : info.loadIcon(pm),
                    candidate.tvOptimized));
        }
        Collections.sort(result, (left, right) -> left.label.toLowerCase(Locale.ROOT)
                .compareTo(right.label.toLowerCase(Locale.ROOT)));
        return result;
    }

    private static void collect(PackageManager pm, String category, boolean tvOptimized,
                                Map<String, Candidate> packages, String ownPackage) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
        List<ResolveInfo> matches = pm.queryIntentActivities(query, 0);
        for (ResolveInfo info : matches) {
            if (info.activityInfo == null || ownPackage.equals(info.activityInfo.packageName)) continue;
            // Prefer the TV-specific front door when a package exposes both kinds of launcher activity.
            if (!packages.containsKey(info.activityInfo.packageName)) {
                packages.put(info.activityInfo.packageName, new Candidate(info, tvOptimized));
            }
        }
    }

    static Intent launchIntent(Context context, AppEntry entry) {
        Intent explicit = new Intent(Intent.ACTION_MAIN)
                .setComponent(entry.component)
                .addCategory(entry.tvOptimized
                        ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (context.getPackageManager().resolveActivity(explicit, 0) != null) return explicit;
        return launchIntent(context, entry.packageName);
    }

    static Intent launchIntent(Context context, String packageName) {
        PackageManager pm = context.getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(packageName);
        if (intent == null) intent = pm.getLaunchIntentForPackage(packageName);
        if (intent != null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return intent;
    }

    static AppEntry findBySavedId(List<AppEntry> apps, String savedId) {
        if (savedId == null || savedId.trim().isEmpty()) return null;
        for (AppEntry app : apps) if (savedId.equals(app.stableId())) return app;
        // Migration path for 2.4, which stored package names only.
        for (AppEntry app : apps) if (savedId.equals(app.packageName)) return app;
        return null;
    }

    private static final class Candidate {
        final ResolveInfo info;
        final boolean tvOptimized;
        Candidate(ResolveInfo info, boolean tvOptimized) {
            this.info = info;
            this.tvOptimized = tvOptimized;
        }
    }
}
