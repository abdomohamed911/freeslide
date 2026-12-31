package com.freeslide;

/** An app's own label from the phone, falling back to the human name built from its package. */
public final class Apps {

    private Apps() {
    }

    public static String label(android.content.Context ctx, String pkg) {
        String p = pkg == null ? "" : pkg.trim();
        if (p.isEmpty() || ctx == null) return AppNames.human(p);
        try {
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            android.content.pm.ApplicationInfo info = pm.getApplicationInfo(p, 0);
            CharSequence l = pm.getApplicationLabel(info);
            if (l != null && l.length() > 0) return l.toString();
        } catch (Throwable ignored) {
        }
        return AppNames.human(p);
    }
}
