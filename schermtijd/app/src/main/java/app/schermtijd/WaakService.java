package app.schermtijd;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Kijkt met het scherm aan regelmatig welke app open is en grijpt in als de tijd op is. */
public class WaakService extends Service {
    private static final String STIL = "stand", ALARM = "waarschuwing";
    private static final int ID_STAND = 1, ID_WAARSCHUWING = 2;
    private static final long WAARSCHUW = 5 * 60_000L;

    private final Handler klok = new Handler(Looper.getMainLooper());
    private final Set<String> gewaarschuwd = new HashSet<>();
    private BlokScherm blokScherm;
    private String laatsteTekst = "";
    private long widgetMinuut, wachttijd = 1000;
    private static WaakService actief;

    static void start(Context c) {
        if (!Toegang.gebruik(c)) return;
        try {
            c.startForegroundService(new Intent(c, WaakService.class));
        } catch (IllegalStateException | SecurityException e) {
            // Android weigert soms een start vanaf de achtergrond; bij het openen van de app lukt het alsnog.
            Log.w("Schermtijd", "Bewaking niet gestart", e);
        }
    }

    private final Runnable tik = new Runnable() {
        @Override
        public void run() {
            klok.removeCallbacks(this);
            if (!getSystemService(PowerManager.class).isInteractive()) return;
            wachttijd = 1000;
            try {
                controleer();
            } catch (RuntimeException e) {
                // Een hapering in het systeem mag de bewaking niet stilleggen.
                Log.e("Schermtijd", "Controle mislukt", e);
            }
            klok.postDelayed(this, wachttijd);
        }
    };

    private final BroadcastReceiver scherm = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) tik.run();
            else {
                klok.removeCallbacks(tik);
                blokScherm.weg();
            }
        }
    };

    @Override
    public void onCreate() {
        actief = this;
        blokScherm = new BlokScherm(this);
        NotificationManager m = getSystemService(NotificationManager.class);
        NotificationChannel stil = new NotificationChannel(STIL, "Tijd over (vaste melding)", NotificationManager.IMPORTANCE_LOW);
        stil.setShowBadge(false);
        m.createNotificationChannel(stil);
        m.createNotificationChannel(new NotificationChannel(ALARM, "Bijna op", NotificationManager.IMPORTANCE_HIGH));
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(scherm, f);
    }

    @Override
    public int onStartCommand(Intent i, int vlaggen, int id) {
        Notification n = standMelding("Schermtijd is actief", "", -1);
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID_STAND, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(ID_STAND, n);
        laatsteTekst = "";
        tik.run();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        actief = null;
        klok.removeCallbacks(tik);
        unregisterReceiver(scherm);
        blokScherm.weg();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    /**
     * Is er een app dicht, dan moet het openen ervan meteen opvallen: elke seconde. Anders hoeft het
     * pas weer als de eerste app dicht kan gaan, met een bovengrens om de tijd over bij te houden.
     */
    static long wacht(List<Stand> standen) {
        if (standen.isEmpty()) return 60_000;
        return Math.max(1000, Math.min(10_000, standen.get(0).status.over));
    }

    /** Na een wijziging van de regels meteen kijken. */
    static void kijkNu() {
        if (actief != null) actief.klok.post(actief.tik);
    }

    private void controleer() {
        if (!Toegang.gebruik(this)) return;
        Meter.bijwerken(this);
        Regels regels = Regels.van(this);
        ZoneId z = ZoneId.systemDefault();
        long nu = Tijd.nu();
        Map<String, Long> gebruik = Meter.vandaag();
        Set<String> open = Meter.inBeeld();

        if (blokScherm.zichtbaar()) {
            // Ga opzij voor bijvoorbeeld een inkomend gesprek.
            for (String app : open)
                if (!app.equals(Meter.thuis()) && !app.equals(blokScherm.app()) && !regels.heeftRegel(app)) {
                    blokScherm.weg();
                    break;
                }
        }

        String nuOpen = null;
        for (String app : open) {
            if (app.equals(getPackageName()) || app.equals(Meter.thuis()) || !regels.heeftRegel(app)) continue;
            Regels.Status s = regels.status(app, gebruik.getOrDefault(app, 0L), nu, z);
            if (s.over == Regels.Status.ONBEPERKT) continue;
            if (s.geblokkeerd) {
                if (!blokScherm.zichtbaar()) blokScherm.toon(app, s);
                continue;
            }
            nuOpen = app;
            if (s.over <= WAARSCHUW && !s.extra) {
                boolean doorLimiet = s.limiet >= 0 && s.limiet - s.gebruikt <= s.over;
                String sleutel = app + (doorLimiet ? "|" + Tijd.vandaag() + "|" + s.limiet : "|" + s.straksVan);
                if (gewaarschuwd.add(sleutel)) waarschuw(app, s, doorLimiet, z);
            }
        }
        List<Stand> standen = Stand.metRegel(this);
        toonStand(nuOpen, standen, z);
        wachttijd = wacht(standen);
        if (nu / 60_000 != widgetMinuut) {
            widgetMinuut = nu / 60_000;
            TijdWidget.werkBij(this);
        }
    }

    private void toonStand(String nuOpen, List<Stand> standen, ZoneId z) {
        String kop = "Schermtijd is actief", tekst = "Nog geen limieten ingesteld";
        int procent = -1;
        List<Stand.Regel> l = Stand.overzicht(this, standen);
        Stand open = null;
        for (Stand s : standen) if (s.id.equals(nuOpen)) open = s;
        if (open != null) {
            Regels.Status s = open.status;
            kop = open.naam + ": " + Tijd.stand(s, z);
            tekst = Tijd.duur(s.gebruikt) + (s.limiet > 0 ? " van " + Tijd.duur(s.limiet) + " gebruikt" : " vandaag");
            if (s.limiet > 0) procent = (int) Math.max(0, 100 - 100 * s.gebruikt / s.limiet);
        } else if (!l.isEmpty()) {
            kop = l.get(0).naam + ": " + l.get(0).tekst;
            StringBuilder rest = new StringBuilder();
            for (int i = 1; i < Math.min(3, l.size()); i++)
                rest.append(i > 1 ? " · " : "").append(l.get(i).naam).append(": ").append(l.get(i).tekst);
            if (l.size() > 3) rest.append(" · +").append(l.size() - 3);
            tekst = rest.toString();
        }
        String alles = kop + "\n" + tekst;
        if (alles.equals(laatsteTekst)) return;
        laatsteTekst = alles;
        getSystemService(NotificationManager.class).notify(ID_STAND, standMelding(kop, tekst, procent));
    }

    private PendingIntent opent(Intent i, int code) {
        return PendingIntent.getActivity(this, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification standMelding(String kop, String tekst, int procent) {
        Notification.Builder b = new Notification.Builder(this, STIL)
                .setSmallIcon(R.drawable.ic_melding).setColor(getColor(R.color.accent))
                .setContentTitle(kop).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setContentIntent(opent(new Intent(this, HoofdActivity.class), 0));
        if (!tekst.isEmpty()) b.setContentText(tekst);
        if (procent >= 0) b.setProgress(100, procent, false);
        return b.build();
    }

    private void waarschuw(String app, Regels.Status s, boolean doorLimiet, ZoneId z) {
        getSystemService(NotificationManager.class).notify(ID_WAARSCHUWING, new Notification.Builder(this, ALARM)
                .setSmallIcon(R.drawable.ic_melding).setColor(getColor(R.color.let_op))
                .setContentTitle(Apps.naam(this, app) + ": nog " + Tijd.over(s.over))
                .setContentText(doorLimiet ? "Daarna is je tijd voor vandaag op."
                        : "Om " + Tijd.klok(s.straksVan, z) + " begint " + s.straks.naam + ".")
                .setAutoCancel(true).setTimeoutAfter(WAARSCHUW)
                .setContentIntent(opent(AppActivity.voor(this, app), 1))
                .build());
    }
}
