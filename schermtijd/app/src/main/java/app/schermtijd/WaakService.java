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

/** Kijkt elke seconde (alleen met het scherm aan) welke app open is en grijpt in als de tijd op is. */
public class WaakService extends Service {
    private static final String STIL = "stand", ALARM = "waarschuwing";
    private static final int ID_STAND = 1, ID_WAARSCHUWING = 2;
    private static final long WAARSCHUW = 5 * 60_000L;

    private final Handler klok = new Handler(Looper.getMainLooper());
    private final Set<String> gewaarschuwd = new HashSet<>();
    private BlokScherm blokScherm;
    private String laatsteTekst = "";
    private long widgetMinuut;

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
            try {
                controleer();
            } catch (RuntimeException e) {
                // Een hapering in het systeem mag de bewaking niet stilleggen.
                Log.e("Schermtijd", "Controle mislukt", e);
            }
            klok.postDelayed(this, 1000);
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
        Notification n = standMelding("Schermtijd is actief", null);
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID_STAND, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(ID_STAND, n);
        laatsteTekst = "";
        tik.run();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        klok.removeCallbacks(tik);
        unregisterReceiver(scherm);
        blokScherm.weg();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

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
        toonStand(nuOpen, z);
        if (nu / 60_000 != widgetMinuut) {
            widgetMinuut = nu / 60_000;
            TijdWidget.werkBij(this);
        }
    }

    private void toonStand(String nuOpen, ZoneId z) {
        List<Stand> l = Stand.metRegel(this);
        String kop = l.isEmpty() ? "Nog geen limieten ingesteld" : null;
        StringBuilder alles = new StringBuilder();
        int n = 0;
        for (Stand s : l) {
            String regel = s.naam + ": " + Tijd.stand(s.status, z);
            if (s.id.equals(nuOpen)) kop = regel;
            if (++n > 8) continue;
            if (alles.length() > 0) alles.append('\n');
            alles.append(regel);
        }
        if (kop == null) kop = l.get(0).naam + ": " + Tijd.stand(l.get(0).status, z);
        String tekst = kop + "\n" + alles;
        if (tekst.equals(laatsteTekst)) return;
        laatsteTekst = tekst;
        getSystemService(NotificationManager.class).notify(ID_STAND, standMelding(kop, alles.toString()));
    }

    private PendingIntent opent(Intent i, int code) {
        return PendingIntent.getActivity(this, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification standMelding(String kop, String alles) {
        Notification.Builder b = new Notification.Builder(this, STIL)
                .setSmallIcon(R.drawable.ic_melding).setColor(getColor(R.color.accent))
                .setContentTitle(kop).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setContentIntent(opent(new Intent(this, HoofdActivity.class), 0));
        if (alles != null && !alles.isEmpty()) b.setStyle(new Notification.BigTextStyle().bigText(alles));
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
