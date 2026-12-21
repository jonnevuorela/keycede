package dev.jonnevuorela.keycede;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finds the apps that can be launched from a TV launcher. */
final class AppCatalog {
    static final class AppEntry {
        final String label;
        final String packageName;
        final String component;
        final Drawable icon;

        AppEntry(String label, String packageName, String component, Drawable icon) {
            this.label = label;
            this.packageName = packageName;
            this.component = component;
            this.icon = icon;
        }
    }

    private AppCatalog() {
    }

    static List<AppEntry> load(Context context) {
        PackageManager pm = context.getPackageManager();
        Map<String, AppEntry> found = new LinkedHashMap<>();

        Intent leanback = new Intent(Intent.ACTION_MAIN);
        leanback.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        addAll(pm, leanback, found, context.getPackageName());

        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        addAll(pm, launcher, found, context.getPackageName());

        List<AppEntry> apps = new ArrayList<>(found.values());
        final Collator collator = Collator.getInstance();
        Collections.sort(apps, (a, b) -> collator.compare(a.label, b.label));
        return apps;
    }

    private static void addAll(PackageManager pm, Intent intent, Map<String, AppEntry> out,
                               String excludePackage) {
        List<ResolveInfo> infos;
        try {
            infos = pm.queryIntentActivities(intent, 0);
        } catch (Exception e) {
            return;
        }
        for (ResolveInfo info : infos) {
            if (info == null || info.activityInfo == null) {
                continue;
            }
            String packageName = info.activityInfo.packageName;
            if (packageName == null || packageName.equals(excludePackage)
                    || out.containsKey(packageName)) {
                continue;
            }
            CharSequence rawLabel = info.loadLabel(pm);
            String label = rawLabel == null ? "" : rawLabel.toString().trim();
            if (label.isEmpty()) {
                label = packageName;
            }
            Drawable icon;
            try {
                icon = info.loadIcon(pm);
            } catch (Exception e) {
                icon = null;
            }
            if (icon == null) {
                icon = pm.getDefaultActivityIcon();
            }
            String component = packageName + "/" + info.activityInfo.name;
            out.put(packageName, new AppEntry(label, packageName, component, icon));
        }
    }
}
