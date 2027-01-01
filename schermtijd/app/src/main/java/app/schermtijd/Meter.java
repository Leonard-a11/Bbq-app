package app.schermtijd;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.time.ZoneId;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/** Leest de gebruiksgegevens van Android. Alleen vanaf de hoofdthread gebruiken (behalve week). */
class Meter {
    private static Teller teller;
    private static ZoneId zone;
    /** Tijd van de laatst verwerkte gebeurtenis en hoeveel er op precies die tijd al verwerkt zijn. */
    private static long tot;
    private static int opTot;
    private static String thuis;
    private static long thuisGezien;

    static void bijwerken(Context c) {
        Web.laad(c);
        long nu = Tijd.nu();
        ZoneId z = ZoneId.systemDefault();
        if (teller == null || !z.equals(zone) || nu < tot) {
            // Vanaf gisteren, zodat een app die om middernacht open stond meetelt.
            zone = z;
            teller = new Teller(Teller.datum(nu, z).minusDays(1), z);
            tot = Teller.datum(nu, z).minusDays(1).atStartOfDay(z).toInstant().toEpochMilli();
            opTot = 0;
        }
        // Het startscherm verandert zelden; niet bij elke controle opnieuw opzoeken.
        if (thuis == null || Math.abs(nu - thuisGezien) > 60_000) {
            thuis = startscherm(c);
            thuisGezien = nu;
        }
        UsageEvents ev = c.getSystemService(UsageStatsManager.class).queryEvents(tot, nu + 1);
        if (ev != null) {
            UsageEvents.Event e = new UsageEvents.Event();
            int overslaan = opTot;
            long begin = tot;
            while (ev.getNextEvent(e)) {
                long t = e.getTimeStamp();
                if (t < begin) continue;
                if (t == begin && overslaan > 0) { overslaan--; continue; }
                if (t == tot) opTot++;
                else if (t > tot) { tot = t; opTot = 1; }
                verwerk(teller, e, thuis);
            }
        }
        teller.naar(nu);
    }

    private static void verwerk(Teller teller, UsageEvents.Event e, String thuis) {
        teller.gebeurtenis(e.getEventType(), e.getPackageName(), e.getClassName(), e.getTimeStamp());
        if (e.getEventType() == Teller.OPEN && e.getPackageName() != null && e.getPackageName().equals(thuis))
            teller.alleen(thuis, e.getTimeStamp());
    }

    /** Opnieuw beginnen, bijvoorbeeld nadat toegang is gegeven. */
    static void opnieuw() { teller = null; }

    static Map<String, Long> vandaag() {
        if (teller == null) return Collections.emptyMap();
        Map<String, Long> g = teller.vandaag(Tijd.nu());
        Web.voegToe(g, Tijd.vandaag());
        return g;
    }

    static Set<String> inBeeld() {
        return teller == null ? Collections.emptySet() : teller.inBeeld();
    }

    static int keren(String app) { return teller == null ? 0 : teller.keren.getOrDefault(app, 0); }

    static int ontgrendeld() { return teller == null ? 0 : teller.ontgrendeld; }

    static String thuis() { return thuis; }

    static String startscherm(Context c) {
        ResolveInfo r = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r == null ? null : r.activityInfo.packageName;
    }

    /** Gebruik van de afgelopen 7 dagen, vandaag als laatste. Mag op een achtergrondthread. */
    static Teller week(Context c) {
        long nu = Tijd.nu();
        ZoneId z = ZoneId.systemDefault();
        Teller t = new Teller(Teller.datum(nu, z).minusDays(6), z);
        String thuis = startscherm(c);
        long begin = Teller.datum(nu, z).minusDays(6).atStartOfDay(z).toInstant().toEpochMilli();
        UsageEvents ev = c.getSystemService(UsageStatsManager.class).queryEvents(begin, nu + 1);
        if (ev != null) {
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.getNextEvent(e)) verwerk(t, e, thuis);
        }
        t.rondAf(nu);
        Web.laad(c);
        for (int i = 0; i < t.dagen.size(); i++) Web.voegToe(t.dagen.get(i), Teller.datum(nu, z).minusDays(t.dagen.size() - 1 - i));
        return t;
    }
}
