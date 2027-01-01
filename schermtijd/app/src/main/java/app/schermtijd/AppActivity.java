package app.schermtijd;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Eén app: tijd over, gebruik per dag, limiet en bloktijden. */
public class AppActivity extends Activity {
    private final Handler klok = new Handler(Looper.getMainLooper());
    private final Runnable tik = new Runnable() {
        @Override public void run() { ververs(); klok.postDelayed(this, 1000); }
    };
    private String app;
    private TextView groot, uitleg, pauze;
    private Ui.Balk balk;
    private Ui.Week week;
    private LinearLayout regels;

    static Intent voor(Context c, String app) { return new Intent(c, AppActivity.class).putExtra("app", app); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        app = getIntent().getStringExtra("app");
        LinearLayout l = Ui.scherm(this, Apps.naam(this, app));

        LinearLayout k = Ui.kaart(this);
        LinearLayout rij = Ui.rij(this);
        ImageView i = new ImageView(this);
        i.setImageDrawable(Apps.icoon(this, app));
        rij.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 16), 0, 0, 0);
        groot = Ui.tekst(this, "", 26, R.color.tekst, true);
        uitleg = Ui.tekst(this, "", 14, R.color.zacht, false);
        t.addView(groot);
        t.addView(uitleg);
        rij.addView(t, Ui.rest());
        k.addView(rij);
        balk = new Ui.Balk(this);
        LinearLayout.LayoutParams p = Ui.breed(this, 14);
        p.height = Ui.dp(this, 8);
        k.addView(balk, p);
        l.addView(k, Ui.breed(this, 8));
        pauze = Ui.knop(this, "", false, v -> {
            Regels r = Regels.van(this);
            if (r.pauzeIsStreng(app, Tijd.nu())) return;
            if (r.heeftPauze(app, Tijd.nu())) Slot.vraag(this, () -> Ui.stopTimeout(this, r.grill.lopend(app), () -> { r.zetPauze(app, "", 0, false); ververs(); }));
            else Ui.vraagTimeout(this, Apps.naam(this, app), (tot, streng) -> { r.zetPauze(app, Apps.naam(this, app), tot, streng); ververs(); });
        });
        l.addView(pauze, Ui.breed(this, 8));

        regels = new LinearLayout(this);
        regels.setOrientation(LinearLayout.VERTICAL);
        l.addView(regels);

        kop(l, "Afgelopen 7 dagen");
        LinearLayout wk = Ui.kaart(this);
        week = new Ui.Week(this);
        wk.addView(week, new LinearLayout.LayoutParams(-1, Ui.dp(this, 150)));
        l.addView(wk, Ui.breed(this, 8));
        if (Web.is(app)) l.addView(Ui.knop(this, "Website weghalen", false, v -> Slot.vraag(this, this::weghalen)), Ui.breed(this, 24));
    }

    private void weghalen() {
        Regels r = Regels.van(this);
        long tot = r.status(app, Meter.vandaag(), Tijd.nu(), ZoneId.systemDefault()).pauzeTot;
        if (tot > 0 && tot != Groep.TOT_AAN) {
            Toast.makeText(this, "Dat kan niet tijdens een time-out", Toast.LENGTH_SHORT).show();
            return;
        }
        r.verwijderSite(Apps.naam(this, app));
        finish();
    }

    private void kop(LinearLayout l, String s) { l.addView(Ui.tekst(this, s, 16, R.color.tekst, true), Ui.breed(this, 24)); }

    @Override
    protected void onResume() {
        super.onResume();
        toonRegels();
        tik.run();
        if (Toegang.gebruik(this)) {
            Context c = getApplicationContext();
            new Thread(() -> {
                Teller d = Meter.week(c);
                klok.post(() -> toonWeek(d));
            }).start();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        klok.removeCallbacks(tik);
    }

    void toonWeek(Teller t) {
        List<Map<String, Long>> d = t.dagen;
        long[] ms = new long[d.size()];
        String[] dag = new String[d.size()];
        LocalDate nu = Tijd.vandaag();
        for (int i = 0; i < ms.length; i++) {
            ms[i] = d.get(i).getOrDefault(app, 0L);
            dag[i] = Blok.DAG[nu.minusDays(ms.length - 1 - i).getDayOfWeek().getValue() - 1];
        }
        week.zet(ms, dag, ms.length - 1, null);
    }

    private void ververs() {
        if (Toegang.gebruik(this)) Meter.bijwerken(this);
        ZoneId z = ZoneId.systemDefault();
        Regels.Status s = Regels.van(this).status(app, Meter.vandaag(), Tijd.nu(), z);
        String st = Tijd.stand(s, z);
        groot.setText(st.isEmpty() ? Tijd.duur(s.gebruikt) + " vandaag" : s.limietOp() && s.geblokkeerd && s.dichtTot() == 0 ? s.limiet == 0 ? "Vandaag dicht" : "Tijd is op"
                : st.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + st.substring(1));
        groot.setTextColor(getColor(st.isEmpty() ? R.color.tekst : Ui.kleur(s)));
        String u = Tijd.gebruik(s);
        if (Meter.keren(app) > 0) u += " · " + Meter.keren(app) + "× geopend";
        if (s.geblokkeerd && s.pauzeTot > 0) u += s.pauzeVan == null ? " · time-out" : " · " + s.pauzeVan;
        pauze.setText(Regels.van(this).pauzeIsStreng(app, Tijd.nu()) ? "Strenge time-out loopt" : Regels.van(this).heeftPauze(app, Tijd.nu()) ? "Time-out stoppen" : "Time-out geven");
        if (s.extra) u += " · extra tijd";
        uitleg.setText(u);
        balk.setVisibility(s.limiet > 0 ? View.VISIBLE : View.GONE);
        if (s.limiet > 0) balk.zet(s.geblokkeerd ? 0 : 1 - s.limietGebruikt / (float) s.limiet, Ui.kleur(s));
    }

    private void toonRegels() {
        regels.removeAllViews();
        Regels r = Regels.van(this);
        int[] l = r.limieten.getOrDefault(app, new int[]{-1, -1});
        kop(regels, "Limiet per dag");
        LinearLayout k = Ui.kaart(this);
        LinearLayout limiet = new LinearLayout(this);
        limiet.setOrientation(LinearLayout.VERTICAL);
        Ui.limietKaart(limiet, l, false, n -> { r.zetLimiet(app, n[0], n[1]); ververs(); });
        k.addView(limiet);
        for (Groep g : r.groepen)
            if (g.apps.contains(app) && g.heeftLimiet()) k.addView(Ui.tekst(this, "Telt ook mee voor de limiet van " + g.naam
                    + " (" + Tijd.limiet(g.limiet(Tijd.vandaag())).toLowerCase(java.util.Locale.ROOT) + " vandaag).", 14, R.color.zacht, false), Ui.breed(this, 8));
        regels.addView(k, Ui.breed(this, 8));

        kop(regels, "Bloktijden");
        k = Ui.kaart(this);
        if (r.blokken.isEmpty()) k.addView(Ui.tekst(this, "Je hebt nog geen bloktijden.", 15, R.color.zacht, false));
        for (Blok b : r.blokken) {
            Switch s = Ui.schakelaar(this, b.apps.contains(app), aan -> {
                if (aan) b.apps.add(app); else b.apps.remove(app);
                r.bewaar();
                ververs();
            });
            s.setText(b.naam + "\n" + b.tijden() + ", " + b.dagTekst() + (b.aan ? "" : " (staat uit)"));
            s.setTextSize(15);
            s.setTextColor(getColor(R.color.tekst));
            s.setMinHeight(Ui.dp(this, 56));
            k.addView(s, Ui.breed(this, 0));
        }
        k.addView(Ui.knop(this, "Nieuwe bloktijd voor deze " + (Web.is(app) ? "site" : "app"), false,
                v -> Slot.start(this, new Intent(this, BlokActivity.class).putExtra("app", app))), Ui.breed(this, 12));
        regels.addView(k, Ui.breed(this, 8));
    }
}
