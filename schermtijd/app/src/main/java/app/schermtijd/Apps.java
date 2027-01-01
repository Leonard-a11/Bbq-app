package app.schermtijd;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.telecom.TelecomManager;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** De apps die op het startscherm staan. */
class Apps {
    static class App {
        String id, naam;
        Drawable icoon;
    }

    static List<App> lijst = Collections.emptyList();
    /** Namen worden elke seconde gevraagd; Android ernaar vragen is duur. Lege naam = niet geinstalleerd. */
    private static final Map<String, String> namen = new HashMap<>();

    /** Laadt de lijst op de achtergrond en roept daarna klaar aan op de hoofdthread. */
    static void laad(Context context, Runnable klaar) {
        Context c = context.getApplicationContext();
        new Thread(() -> {
            List<App> l = lees(c);
            new Handler(Looper.getMainLooper()).post(() -> { lijst = l; namen.clear(); klaar.run(); });
        }).start();
    }

    static List<App> lees(Context c) {
        PackageManager pm = c.getPackageManager();
        String thuis = Meter.startscherm(c);
        Set<String> gezien = new HashSet<>();
        List<App> l = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String id = r.activityInfo.packageName;
            if (id.equals(c.getPackageName()) || id.equals(thuis) || !gezien.add(id)) continue;
            App a = new App();
            a.id = id;
            a.naam = r.activityInfo.applicationInfo.loadLabel(pm).toString();
            a.icoon = r.activityInfo.applicationInfo.loadIcon(pm);
            l.add(a);
        }
        for (String s : Regels.van(c).sites) {
            App a = new App();
            a.id = Web.VOOR + s;
            a.naam = s;
            a.icoon = c.getDrawable(R.drawable.site);
            l.add(a);
        }
        Collator co = Collator.getInstance(new Locale("nl"));
        l.sort((a, b) -> co.compare(a.naam, b.naam));
        return l;
    }

    /** Alle apps behalve bellen en instellingen; die wil je altijd kunnen gebruiken. */
    static Set<String> zonderVaste(Context c) {
        String bellen = c.getSystemService(TelecomManager.class).getDefaultDialerPackage();
        Set<String> s = new HashSet<>();
        for (App a : lijst) if (!a.id.equals(bellen) && !a.id.equals("com.android.settings")) s.add(a.id);
        return s;
    }

    private static String zoekNaam(Context c, String id) {
        return namen.computeIfAbsent(id, k -> {
            try {
                PackageManager pm = c.getPackageManager();
                return pm.getApplicationInfo(k, 0).loadLabel(pm).toString();
            } catch (PackageManager.NameNotFoundException e) {
                return "";
            }
        });
    }

    static String naam(Context c, String id) {
        if (Web.is(id)) return id.substring(Web.VOOR.length());
        String n = zoekNaam(c, id);
        return n.isEmpty() ? id : n;
    }

    static Drawable icoon(Context c, String id) {
        if (Web.is(id)) return c.getDrawable(R.drawable.site);
        try {
            return c.getPackageManager().getApplicationIcon(id);
        } catch (PackageManager.NameNotFoundException e) {
            return c.getPackageManager().getDefaultActivityIcon();
        }
    }

    static boolean geinstalleerd(Context c, String id) {
        return Web.is(id) || !zoekNaam(c, id).isEmpty();
    }
}
