package app.schermtijd;

import android.annotation.SuppressLint;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;

/** De toestemmingen die de app nodig heeft. */
class Toegang {
    static boolean gebruik(Context c) {
        return c.getSystemService(AppOpsManager.class).checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    static boolean overlay(Context c) { return Settings.canDrawOverlays(c); }

    /** Mag de adresbalk van browsers gelezen worden? */
    static boolean web(Context c) {
        String aan = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (aan != null) for (String s : aan.split(":"))
            if (new ComponentName(c, WebWacht.class).equals(ComponentName.unflattenFromString(s))) return true;
        return false;
    }

    static void vraagWeb(Context c) {
        c.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    static boolean meldingen(Context c) {
        return c.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    static boolean accu(Context c) {
        return c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName());
    }

    private static Intent met(Context c, String actie) {
        return new Intent(actie, Uri.fromParts("package", c.getPackageName(), null));
    }

    static void open(Context c, Intent eerst, Intent anders) {
        try {
            c.startActivity(eerst);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            c.startActivity(anders);
        }
    }

    static void vraagGebruik(Context c) {
        open(c, met(c, Settings.ACTION_USAGE_ACCESS_SETTINGS), new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
    }

    static void vraagOverlay(Context c) {
        open(c, met(c, Settings.ACTION_MANAGE_OVERLAY_PERMISSION), new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
    }

    @SuppressLint("BatteryLife")
    static void vraagAccu(Context c) {
        open(c, met(c, Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS),
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    static void vraagMeldingen(Context c) {
        c.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName()));
    }

    static Intent appInfoIntent(Context c) { return met(c, Settings.ACTION_APPLICATION_DETAILS_SETTINGS); }

    static void appInfo(Context c) {
        c.startActivity(appInfoIntent(c));
    }
}
